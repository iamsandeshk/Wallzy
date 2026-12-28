package com.the1ux.wallzy.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favourites")
data class FavouriteEntity(@PrimaryKey val wallpaperId: String, val addedAt: Long)

@Entity(tableName = "presets")
data class PresetEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val clock: String)

@Dao
interface FavouriteDao {
    @Query("SELECT wallpaperId FROM favourites ORDER BY addedAt DESC, rowid DESC")
    fun ids(): Flow<List<String>>

    @Insert
    suspend fun insert(favourite: FavouriteEntity)

    @Query("DELETE FROM favourites WHERE wallpaperId = :id")
    suspend fun delete(id: String): Int

    @Transaction
    suspend fun toggle(id: String, now: Long) {
        if (delete(id) == 0) insert(FavouriteEntity(id, now))
    }
}

@Dao
interface PresetDao {
    @Query("SELECT * FROM presets ORDER BY id DESC")
    fun all(): Flow<List<PresetEntity>>

    @Insert
    suspend fun insert(preset: PresetEntity)

    @Query("DELETE FROM presets WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [FavouriteEntity::class, PresetEntity::class], version = 1)
abstract class WallzyDatabase : RoomDatabase() {
    abstract fun favourites(): FavouriteDao

    abstract fun presets(): PresetDao
}
