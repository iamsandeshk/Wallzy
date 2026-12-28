package com.the1ux.wallzy.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.WallpaperRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Singleton
class DataStoreWallpaperRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : WallpaperRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override val applied: Flow<AppliedWallpaper?> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[KEY]?.let(::decode) }
        .distinctUntilChanged()

    override suspend fun setApplied(wallpaper: AppliedWallpaper) {
        store.edit { it[KEY] = json.encodeToString(AppliedWallpaper.serializer(), wallpaper) }
    }

    private fun decode(text: String): AppliedWallpaper? = try {
        json.decodeFromString(AppliedWallpaper.serializer(), text)
    } catch (_: SerializationException) {
        null
    }

    private companion object {
        val KEY = stringPreferencesKey("applied_wallpaper")
    }
}
