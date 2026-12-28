package com.the1ux.wallzy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.the1ux.wallzy.domain.AutoChangeRepository
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.LooksRepository
import com.the1ux.wallzy.domain.PresetRepository
import com.the1ux.wallzy.domain.SettingsRepository
import com.the1ux.wallzy.domain.WallpaperRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface DataModule {
    @Binds
    fun wallpaperRepository(impl: DataStoreWallpaperRepository): WallpaperRepository

    @Binds
    fun favourites(impl: RoomFavouritesRepository): FavouritesRepository

    @Binds
    fun presets(impl: RoomPresetRepository): PresetRepository

    @Binds
    fun looks(impl: RoomLooksRepository): LooksRepository

    @Binds
    fun autoChange(impl: DataStoreAutoChangeRepository): AutoChangeRepository

    @Binds
    fun settings(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    fun entitlements(impl: DataStoreSettingsRepository): Entitlements

    companion object {
        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): WallzyDatabase =
            Room.databaseBuilder(context, WallzyDatabase::class.java, "wallzy.db")
                .addMigrations(*WallzyDatabase.MIGRATIONS).build()

        @Provides
        fun favouriteDao(database: WallzyDatabase): FavouriteDao = database.favourites()

        @Provides
        fun presetDao(database: WallzyDatabase): PresetDao = database.presets()

        @Provides
        fun lookDao(database: WallzyDatabase): LookDao = database.looks()

        @Provides
        @Singleton
        fun preferences(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("wallzy") }
    }
}
