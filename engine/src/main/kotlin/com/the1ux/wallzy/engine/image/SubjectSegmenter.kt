package com.the1ux.wallzy.engine.image

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.the1ux.wallzy.engine.mask.Mask
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface SegmentationResult {
    class Found(val mask: Mask) : SegmentationResult

    data object NoSubject : SegmentationResult

    /** No Play services, the model could not be downloaded, or the model failed. */
    data object Unavailable : SegmentationResult
}

interface SubjectSegmenter {
    suspend fun segment(photo: Bitmap, onDownloadingModel: () -> Unit = {}): SegmentationResult
}

class MlKitSubjectSegmenter @Inject constructor(
    @ApplicationContext private val context: Context,
) : SubjectSegmenter {

    override suspend fun segment(photo: Bitmap, onDownloadingModel: () -> Unit): SegmentationResult =
        withContext(Dispatchers.Default) {
            try {
                run(photo, onDownloadingModel)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SegmentationResult.Unavailable
            }
        }

    private suspend fun run(photo: Bitmap, onDownloadingModel: () -> Unit): SegmentationResult {
        val options = SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build()
        return SubjectSegmentation.getClient(options).use { client ->
            val installer = ModuleInstall.getClient(context)
            if (!installer.areModulesAvailable(client).await().areModulesAvailable()) {
                onDownloadingModel()
                val finished = CompletableDeferred<Boolean>()
                val listener = InstallStatusListener { update ->
                    when (update.installState) {
                        InstallState.STATE_COMPLETED -> finished.complete(true)
                        InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> finished.complete(false)
                    }
                }
                try {
                    val request = ModuleInstallRequest.newBuilder().addApi(client).setListener(listener).build()
                    val response = installer.installModules(request).await()
                    val installed = response.areModulesAlreadyInstalled() ||
                        withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) { finished.await() } == true
                    if (!installed) return SegmentationResult.Unavailable
                } finally {
                    installer.unregisterListener(listener)
                }
            }

            val (w, h) = fitted(photo.width, photo.height, LayerBuilder.MASK_LONG_SIDE)
            val input = Bitmap.createScaledBitmap(photo, w, h, true)
            val confidence = client.process(InputImage.fromBitmap(input, 0)).await().foregroundConfidenceMask
                ?: return SegmentationResult.NoSubject
            val mask = Mask.fromConfidence(w, h, confidence)
            if (mask.coverage() in USABLE_COVERAGE) SegmentationResult.Found(mask) else SegmentationResult.NoSubject
        }
    }

    private companion object {
        const val DOWNLOAD_TIMEOUT_MS = 90_000L
        val USABLE_COVERAGE = 0.005f..0.95f
    }
}
