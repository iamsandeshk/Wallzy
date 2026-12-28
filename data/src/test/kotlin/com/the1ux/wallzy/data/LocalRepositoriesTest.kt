package com.the1ux.wallzy.data

import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.the1ux.wallzy.domain.AutoChange
import com.the1ux.wallzy.domain.ChangeEvery
import com.the1ux.wallzy.domain.ChangeSource
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.SceneSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalRepositoriesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), WallzyDatabase::class.java)
        .allowMainThreadQueries().build()

    @After
    fun close() = database.close()

    @Test
    fun `favourites toggle and list newest first`() = runBlocking {
        val repository = RoomFavouritesRepository(database.favourites())
        repository.toggle("a")
        repository.toggle("b")
        assertEquals(listOf("b", "a"), repository.ids.first())
        repository.toggle("b")
        assertEquals(listOf("a"), repository.ids.first())
    }

    @Test
    fun `presets keep the whole clock and skip unreadable rows`() = runBlocking {
        val repository = RoomPresetRepository(database.presets())
        val clock = ClockSpec(styleId = "duo", weight = 300, minutesInFront = true)
        repository.save("Mine", clock)
        database.presets().insert(PresetEntity(name = "broken", clock = "{"))
        val saved = repository.presets.first().single()
        assertEquals("Mine" to clock, saved.name to saved.clock)
        repository.delete(saved.id)
        assertTrue(repository.presets.first().isEmpty())
    }

    @Test
    fun `settings persist`() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("s.preferences_pb") }
        val repository = DataStoreSettingsRepository(store)
        repository.update { it.copy(glassTint = 0.9f, clockVisibility = ClockVisibility.BOTH, previewPro = true) }
        val read = DataStoreSettingsRepository(store)
        assertEquals(0.9f, read.settings.first().glassTint, 0f)
        assertEquals(ClockVisibility.BOTH, read.settings.first().clockVisibility)
        assertTrue(read.isPro.first())
    }

    @Test
    fun `looks keep their wallpaper and scene`() = runBlocking {
        val repository = RoomLooksRepository(database.looks())
        val scene = SceneSpec(ClockSpec(styleId = "duo", centerY = 0.31f, color = 0xFF112233.toInt()), depth = false)
        val first = repository.add(FavouriteLook(0, "wave", null, true, scene))
        val second = repository.add(FavouriteLook(0, null, "stored", false, SceneSpec()))
        assertEquals(
            listOf(FavouriteLook(second, null, "stored", false, SceneSpec()), FavouriteLook(first, "wave", null, true, scene)),
            repository.looks.first(),
        )
        repository.remove(second)
        assertEquals(first, repository.looks.first().single().id)
    }

    @Test
    fun `favourites and presets survive the update that added looks`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE `favourites` (`wallpaperId` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`wallpaperId`))")
            db.execSQL("CREATE TABLE `presets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `clock` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES(42, '59fb1abf73a18fce58379c8b4fbea7e5')")
            db.execSQL("INSERT INTO favourites VALUES('wave', 1)")
            db.version = 1
        }
        val updated = Room.databaseBuilder(context, WallzyDatabase::class.java, "old.db")
            .addMigrations(*WallzyDatabase.MIGRATIONS).allowMainThreadQueries().build()
        try {
            assertEquals(listOf("wave"), RoomFavouritesRepository(updated.favourites()).ids.first())
            RoomLooksRepository(updated.looks()).add(FavouriteLook(0, "wave", null, true, SceneSpec()))
            assertEquals(1, updated.looks().all().first().size)
        } finally {
            updated.close()
        }
    }

    @Test
    fun `a new schedule counts from now, other changes leave it alone`() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("a.preferences_pb") }
        val repository = DataStoreAutoChangeRepository(store)
        assertEquals(AutoChange(), repository.config.first())
        val before = System.currentTimeMillis()
        repository.update { it.copy(enabled = true, every = ChangeEvery.HOURS) }
        assertTrue(repository.status.first().lastMillis >= before)
        repository.setStatus { it.copy(lastMillis = 5, lastKey = "k") }
        repository.update { it.copy(shuffle = false, source = ChangeSource.FOLDER, folder = "content://x") }
        assertEquals(5, repository.status.first().lastMillis)
        repository.update { it.copy(minutes = 15) }
        assertTrue(repository.status.first().lastMillis >= before)
        assertEquals("k", repository.status.first().lastKey)
    }
}
