package com.the1ux.wallzy.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreWallpaperRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `applied wallpaper round trips`() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            folder.root.resolve("a.preferences_pb")
        }
        val repository = DataStoreWallpaperRepository(store)
        assertNull(repository.applied.first())

        val wallpaper = AppliedWallpaper("id", true, SceneSpec(clock = ClockSpec(centerY = 0.4f)))
        repository.setApplied(wallpaper)
        assertEquals(wallpaper, repository.applied.first())
    }

    @Test
    fun `corrupt value reads as nothing applied`() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            folder.root.resolve("b.preferences_pb")
        }
        store.edit { it[stringPreferencesKey("applied_wallpaper")] = "{not json" }
        assertNull(DataStoreWallpaperRepository(store).applied.first())
    }
}
