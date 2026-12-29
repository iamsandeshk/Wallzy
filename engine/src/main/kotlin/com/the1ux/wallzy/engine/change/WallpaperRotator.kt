package com.the1ux.wallzy.engine.change

import android.content.Context
import android.net.Uri
import com.the1ux.wallzy.domain.AutoChange
import com.the1ux.wallzy.domain.AutoChangeRepository
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.domain.ChangeProblem
import com.the1ux.wallzy.domain.ChangeSource
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.SettingsRepository
import com.the1ux.wallzy.domain.TiltSpec
import com.the1ux.wallzy.domain.WallpaperCatalog
import com.the1ux.wallzy.domain.WallpaperRepository
import com.the1ux.wallzy.domain.nextDue
import com.the1ux.wallzy.domain.nowHere
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.engine.image.FavouriteLooks
import com.the1ux.wallzy.engine.image.LayerBuilder
import com.the1ux.wallzy.engine.image.PhotoLoader
import com.the1ux.wallzy.engine.image.SegmentationResult
import com.the1ux.wallzy.engine.image.SubjectSegmenter
import com.the1ux.wallzy.engine.image.WallpaperApplier
import com.the1ux.wallzy.engine.image.WallpaperImages
import com.the1ux.wallzy.engine.scene.ClockPlacement
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneTransform
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Moves on to another wallpaper when the schedule says so. The live wallpaper service asks it to:
 * a change nobody can see does not need to wake the phone.
 */
@Singleton
class WallpaperRotator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auto: AutoChangeRepository,
    private val looks: FavouriteLooks,
    private val favourites: FavouritesRepository,
    private val catalog: WallpaperCatalog,
    private val images: WallpaperImages,
    private val folder: PhotoFolder,
    private val photos: PhotoLoader,
    private val segmenter: SubjectSegmenter,
    private val applier: WallpaperApplier,
    private val applied: WallpaperRepository,
    private val settings: SettingsRepository,
    private val entitlements: Entitlements,
) {
    /** Something that can be shown. Its picture is only loaded once it is chosen. */
    private class Candidate(val key: String, val load: suspend () -> Pair<SceneLayers, SceneSpec>)

    private val busy = Mutex()

    suspend fun changeIfDue(now: ZonedDateTime = nowHere()) {
        val due = auto.config.first().nextDue(auto.status.first(), now) ?: return
        if (now >= due) change()
    }

    /** Returns what went wrong, or null when a new wallpaper is showing or already on its way. */
    suspend fun change(): ChangeProblem? {
        // The home and lock screens each have an engine asking.
        if (!busy.tryLock()) return null
        try {
            val config = auto.config.first()
            val previous = auto.status.first().lastKey
            var shown: String? = null
            val problem = try {
                val order = config.order(candidates(config), previous)
                shown = order.take(ATTEMPTS).firstOrNull { show(it) }?.key
                when {
                    shown != null -> null
                    order.isEmpty() -> ChangeProblem.EMPTY
                    else -> ChangeProblem.UNREADABLE
                }
            } catch (_: IOException) {
                ChangeProblem.UNREADABLE
            }
            // Counted even when it failed, so a missing folder is not tried again every minute.
            auto.setStatus { it.copy(lastMillis = System.currentTimeMillis(), lastKey = shown ?: it.lastKey, problem = problem) }
            return problem
        } finally {
            busy.unlock()
        }
    }

    private suspend fun show(candidate: Candidate): Boolean = try {
        val (layers, scene) = candidate.load()
        applier.apply(layers, scene)
        true
    } catch (_: IOException) {
        false
    } catch (_: OutOfMemoryError) {
        false
    }

    /** The order to try them in, starting after [previous] or at random. What is showing comes last. */
    private fun AutoChange.order(all: List<Candidate>, previous: String?): List<Candidate> {
        val current = all.indexOfFirst { it.key == previous }
        return if (shuffle) {
            all.filterIndexed { i, _ -> i != current }.shuffled() + listOfNotNull(all.getOrNull(current))
        } else {
            all.drop(current + 1) + all.take(current + 1)
        }
    }

    private suspend fun candidates(config: AutoChange): List<Candidate> = when (config.source) {
        ChangeSource.FAVOURITES -> favouriteCandidates()
        ChangeSource.FOLDER -> config.folder?.let(Uri::parse)?.let { uri ->
            folder.pictures(uri).map { Candidate("photo:$it") { fromPhoto(it, config.newClock) } }
        }.orEmpty()
    }

    private suspend fun favouriteCandidates(): List<Candidate> {
        val isPro = entitlements.isPro.first()
        val assets = ClockAssets.get(context)
        val known = (catalog.state.first { it != CatalogState.Loading } as? CatalogState.Ready)?.wallpapers.orEmpty()
            .associateBy { it.id }
        val defaults = settings.settings.first()
        val saved = looks.looks.first()
            .filter { isPro || (known[it.wallpaperId]?.isPro != true && !assets.style(it.scene.clock.styleId).isPro) }
            .map { look -> Candidate("look:${look.id}") { looks.layers(look) to look.scene } }
        val plain = favourites.ids.first().mapNotNull(known::get).filter { isPro || !it.isPro }.map { wallpaper ->
            Candidate("wallpaper:${wallpaper.id}") {
                val clock = wallpaper.clock.copy(visibility = defaults.clockVisibility)
                images.layers(wallpaper.id) to SceneSpec(clock, TiltSpec(enabled = defaults.tilt))
            }
        }
        return saved + plain
    }

    private suspend fun fromPhoto(uri: Uri, newClock: Boolean): Pair<SceneLayers, SceneSpec> {
        val photo = photos.load(uri)
        val current = applied.applied.first()?.scene
        val defaults = settings.settings.first()
        val base = current ?: SceneSpec(
            ClockSpec(styleId = PHOTO_STYLE, width = PHOTO_CLOCK_WIDTH, visibility = defaults.clockVisibility),
            TiltSpec(enabled = defaults.tilt),
        )
        val clock = if (newClock) {
            val isPro = entitlements.isPro.first()
            val styles = ClockAssets.get(context).styles.filter { (isPro || !it.isPro) && it.id != base.clock.styleId }
            ClockSpec(styleId = styles.random().id, width = PHOTO_CLOCK_WIDTH, visibility = base.clock.visibility)
        } else {
            base.clock
        }
        val found = segmenter.segment(photo) as? SegmentationResult.Found
            ?: return SceneLayers(photo, null) to base.copy(clock = clock)
        return withContext(Dispatchers.Default) {
            val transform = SceneTransform(photo.width, photo.height, TYPICAL_WIDTH, TYPICAL_HEIGHT)
            val centerY = ClockPlacement.suggestCenterY(found.mask, transform, clock.width)
            LayerBuilder.build(photo, found.mask) to base.copy(clock = clock.copy(centerY = centerY), depth = true)
        }
    }

    companion object {
        /** The clock a user's own photo starts with. */
        const val PHOTO_STYLE = "slash"
        const val PHOTO_CLOCK_WIDTH = 0.88f

        /** The exact screen is not known here; a tall phone is close enough to place the clock. */
        const val TYPICAL_WIDTH = 1080
        const val TYPICAL_HEIGHT = 2400
        private const val ATTEMPTS = 5
    }
}
