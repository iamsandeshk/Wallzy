package com.the1ux.wallzy.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.the1ux.wallzy.domain.AutoChange
import com.the1ux.wallzy.domain.AutoChangeRepository
import com.the1ux.wallzy.domain.AutoChangeStatus
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Singleton
class DataStoreAutoChangeRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : AutoChangeRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val data = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val config: Flow<AutoChange> = data.map(::readConfig).distinctUntilChanged()
    override val status: Flow<AutoChangeStatus> = data.map(::readStatus).distinctUntilChanged()

    override suspend fun update(change: (AutoChange) -> AutoChange) {
        store.edit {
            val before = readConfig(it)
            val after = change(before)
            it[CONFIG] = json.encodeToString(AutoChange.serializer(), after)
            // Otherwise a schedule last used a week ago would fire the moment it is turned on.
            if (after.schedule != before.schedule) {
                val status = readStatus(it).copy(lastMillis = System.currentTimeMillis(), problem = null)
                it[STATUS] = json.encodeToString(AutoChangeStatus.serializer(), status)
            }
        }
    }

    override suspend fun setStatus(change: (AutoChangeStatus) -> AutoChangeStatus) {
        store.edit { it[STATUS] = json.encodeToString(AutoChangeStatus.serializer(), change(readStatus(it))) }
    }

    private val AutoChange.schedule get() = listOf(enabled, every, minutes, days, weekdays, minuteOfDay)

    private fun readConfig(p: Preferences) = decode(p[CONFIG], AutoChange.serializer()) ?: AutoChange()

    private fun readStatus(p: Preferences) = decode(p[STATUS], AutoChangeStatus.serializer()) ?: AutoChangeStatus()

    private fun <T> decode(text: String?, serializer: KSerializer<T>): T? = try {
        text?.let { json.decodeFromString(serializer, it) }
    } catch (_: SerializationException) {
        null
    }

    private companion object {
        val CONFIG = stringPreferencesKey("auto_change")
        val STATUS = stringPreferencesKey("auto_change_status")
    }
}
