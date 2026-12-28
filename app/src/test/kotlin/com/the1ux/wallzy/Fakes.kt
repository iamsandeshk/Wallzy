package com.the1ux.wallzy

import com.the1ux.wallzy.domain.AppSettings
import com.the1ux.wallzy.domain.ClockPreset
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.LooksRepository
import com.the1ux.wallzy.domain.PresetRepository
import com.the1ux.wallzy.domain.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeSettings(initial: AppSettings = AppSettings()) : SettingsRepository, Entitlements {
    override val settings = MutableStateFlow(initial)
    override val isPro = settings.map { it.previewPro }

    override suspend fun update(change: (AppSettings) -> AppSettings) = settings.update(change)
}

class FakePresets : PresetRepository {
    override val presets = MutableStateFlow(emptyList<ClockPreset>())

    override suspend fun save(name: String, clock: ClockSpec) =
        presets.update { listOf(ClockPreset(it.size + 1L, name, clock)) + it }

    override suspend fun delete(id: Long) = presets.update { list -> list.filter { it.id != id } }
}

class FakeLooks : LooksRepository {
    override val looks = MutableStateFlow(emptyList<FavouriteLook>())

    override suspend fun add(look: FavouriteLook): Long {
        val id = (looks.value.maxOfOrNull { it.id } ?: 0) + 1
        looks.update { listOf(look.copy(id = id)) + it }
        return id
    }

    override suspend fun remove(id: Long) = looks.update { list -> list.filter { it.id != id } }
}

class FakeFavourites(vararg ids: String) : FavouritesRepository {
    override val ids = MutableStateFlow(ids.toList())

    override suspend fun toggle(id: String) = ids.update { if (id in it) it - id else listOf(id) + it }
}
