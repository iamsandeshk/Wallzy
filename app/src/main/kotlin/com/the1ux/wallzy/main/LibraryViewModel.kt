package com.the1ux.wallzy.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.the1ux.wallzy.domain.AppSettings
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.LooksRepository
import com.the1ux.wallzy.domain.SettingsRepository
import com.the1ux.wallzy.domain.Wallpaper
import com.the1ux.wallzy.domain.WallpaperCatalog
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryState(
    val catalog: CatalogState = CatalogState.Loading,
    val favouriteIds: List<String> = emptyList(),
    val isPro: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val looks: List<FavouriteLook> = emptyList(),
) {
    val wallpapers: List<Wallpaper> get() = (catalog as? CatalogState.Ready)?.wallpapers.orEmpty()

    /** In the order they were added. A favourite no longer in the catalogue is left out. */
    val favourites: List<Wallpaper>
        get() = wallpapers.associateBy { it.id }.let { byId -> favouriteIds.mapNotNull(byId::get) }
}

/** What Home, Categories, Search, Favourites and Settings all read from. */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val catalog: WallpaperCatalog,
    private val favourites: FavouritesRepository,
    private val settings: SettingsRepository,
    looks: LooksRepository,
    entitlements: Entitlements,
) : ViewModel() {
    val state = combine(catalog.state, favourites.ids, entitlements.isPro, settings.settings, looks.looks, ::LibraryState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryState())

    fun retry() {
        viewModelScope.launch { catalog.refresh() }
    }

    fun update(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settings.update(change) }
    }
}
