package com.the1ux.wallzy.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.the1ux.wallzy.domain.AppSettings
import com.the1ux.wallzy.domain.ClockPreset
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.LooksRepository
import com.the1ux.wallzy.domain.PresetRepository
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class RoomFavouritesRepository @Inject constructor(private val dao: FavouriteDao) : FavouritesRepository {
    override val ids: Flow<List<String>> = dao.ids()

    override suspend fun toggle(id: String) = dao.toggle(id, System.currentTimeMillis())
}

class RoomLooksRepository @Inject constructor(private val dao: LookDao) : LooksRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override val looks: Flow<List<FavouriteLook>> = dao.all().map { list ->
        list.mapNotNull { entity ->
            try {
                val scene = json.decodeFromString(SceneSpec.serializer(), entity.scene)
                FavouriteLook(entity.id, entity.wallpaperId, entity.layersId, entity.hasSubject, scene)
            } catch (_: SerializationException) {
                null // Written by a newer version of the app.
            }
        }
    }

    override suspend fun add(look: FavouriteLook): Long = dao.insert(
        LookEntity(
            wallpaperId = look.wallpaperId, layersId = look.layersId, hasSubject = look.hasSubject,
            scene = json.encodeToString(SceneSpec.serializer(), look.scene),
        ),
    )

    override suspend fun remove(id: Long) = dao.delete(id)
}

class RoomPresetRepository @Inject constructor(private val dao: PresetDao) : PresetRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override val presets: Flow<List<ClockPreset>> = dao.all().map { list ->
        list.mapNotNull { entity ->
            try {
                ClockPreset(entity.id, entity.name, json.decodeFromString(ClockSpec.serializer(), entity.clock))
            } catch (_: SerializationException) {
                null // Written by a newer version of the app.
            }
        }
    }

    override suspend fun save(name: String, clock: ClockSpec) =
        dao.insert(PresetEntity(name = name, clock = json.encodeToString(ClockSpec.serializer(), clock)))

    override suspend fun delete(id: Long) = dao.delete(id)
}

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository, Entitlements {
    override val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)
        .distinctUntilChanged()

    override val isPro: Flow<Boolean> = settings.map { it.previewPro }.distinctUntilChanged()

    override suspend fun update(change: (AppSettings) -> AppSettings) {
        store.edit { write(it, change(read(it))) }
    }

    private fun read(p: Preferences): AppSettings {
        val default = AppSettings()
        return AppSettings(
            glassTint = p[TINT] ?: default.glassTint,
            haptics = p[HAPTICS] ?: default.haptics,
            clockVisibility = ClockVisibility.entries.find { it.name == p[VISIBILITY] } ?: default.clockVisibility,
            tilt = p[TILT] ?: default.tilt,
            previewPro = p[PREVIEW_PRO] ?: default.previewPro,
        )
    }

    private fun write(p: MutablePreferences, s: AppSettings) {
        p[TINT] = s.glassTint
        p[HAPTICS] = s.haptics
        p[VISIBILITY] = s.clockVisibility.name
        p[TILT] = s.tilt
        p[PREVIEW_PRO] = s.previewPro
    }

    private companion object {
        val TINT = floatPreferencesKey("glass_tint")
        val HAPTICS = booleanPreferencesKey("haptics")
        val VISIBILITY = stringPreferencesKey("clock_visibility")
        val TILT = booleanPreferencesKey("tilt")
        val PREVIEW_PRO = booleanPreferencesKey("preview_pro")
    }
}
