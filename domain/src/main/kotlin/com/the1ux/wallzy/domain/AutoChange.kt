package com.the1ux.wallzy.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
enum class ChangeSource { FAVOURITES, FOLDER }

@Serializable
enum class ChangeEvery { HOURS, DAYS, WEEK }

/** How the wallpaper changes by itself. */
@Serializable
data class AutoChange(
    val enabled: Boolean = false,
    val source: ChangeSource = ChangeSource.FAVOURITES,
    /** A folder the user picked, as a document tree URI. */
    val folder: String? = null,
    val every: ChangeEvery = ChangeEvery.DAYS,
    /** For [ChangeEvery.HOURS]. */
    val minutes: Int = 60,
    /** For [ChangeEvery.DAYS]. */
    val days: Int = 1,
    /** For [ChangeEvery.WEEK]. */
    val weekdays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY),
    /** Time of day for days and weeks, in minutes after midnight. */
    val minuteOfDay: Int = 8 * 60,
    val shuffle: Boolean = true,
    /** Gives every picture from the folder a different clock style. */
    val newClock: Boolean = false,
) {
    private val time: LocalTime get() = LocalTime.of(minuteOfDay / 60 % 24, minuteOfDay % 60)

    /** When the change after one made at [last] is due. */
    fun nextAfter(last: ZonedDateTime): ZonedDateTime = when (every) {
        ChangeEvery.HOURS -> last.plusMinutes(minutes.coerceAtLeast(MIN_MINUTES).toLong())
        ChangeEvery.DAYS -> {
            val today = last.with(time)
            if (days <= 1 && today > last) today else last.plusDays(days.coerceAtLeast(1).toLong()).with(time)
        }
        ChangeEvery.WEEK -> (0L..7L).map { last.plusDays(it).with(time) }
            .firstOrNull { it > last && (weekdays.isEmpty() || it.dayOfWeek in weekdays) }
            ?: last.plusWeeks(1).with(time)
    }

    companion object {
        const val MIN_MINUTES = 15
    }
}

@Serializable
enum class ChangeProblem {
    /** There was nothing to choose from. */
    EMPTY,

    /** The pictures could not be opened, for example because the folder is gone. */
    UNREADABLE,
}

@Serializable
data class AutoChangeStatus(
    val lastMillis: Long = 0,
    /** What is showing now, so that the next one is different. */
    val lastKey: String? = null,
    val problem: ChangeProblem? = null,
)

/** When the next change is due, or null when automatic change is off. */
fun AutoChange.nextDue(status: AutoChangeStatus, now: ZonedDateTime): ZonedDateTime? {
    if (!enabled) return null
    val last = Instant.ofEpochMilli(status.lastMillis).atZone(now.zone)
    // A last change in the future means the phone's clock was set back.
    return if (last > now) nextAfter(now) else nextAfter(last)
}

interface AutoChangeRepository {
    val config: Flow<AutoChange>
    val status: Flow<AutoChangeStatus>

    /** Turning it on or changing the schedule starts counting from now. */
    suspend fun update(change: (AutoChange) -> AutoChange)

    suspend fun setStatus(change: (AutoChangeStatus) -> AutoChangeStatus)
}

fun nowHere(): ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
