package com.the1ux.wallzy.engine.clock

import android.content.Context
import android.icu.text.MessageFormat
import android.text.format.DateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

/** One minute, and everything needed to put it into words. */
data class ClockMoment(val time: LocalDateTime, val is24Hour: Boolean, val locale: Locale) {

    /** Hour as shown: 0-23, or 1-12 on a 12-hour clock. */
    val displayHour: Int get() = if (is24Hour) time.hour else (time.hour + 11) % 12 + 1

    fun hours(padded: Boolean) = number(displayHour, padded || is24Hour)

    fun minutes() = number(time.minute, padded = true)

    fun text(token: String): String = when {
        token == "hours" -> hours(padded = false)
        token == "hours2" -> hours(padded = true)
        token == "minutes" -> minutes()
        token == "h1" -> hours(padded = true).take(1)
        token == "h2" -> hours(padded = true).drop(1)
        token == "m1" -> minutes().take(1)
        token == "m2" -> minutes().drop(1)
        token == "hourWords" -> words(displayHour).capitalised()
        token == "minuteWords" -> minuteWords()
        token.startsWith("date:") ->
            format(DateFormat.getBestDateTimePattern(locale, token.removePrefix("date:"))).capitalised()
        token.startsWith("raw:") -> format(token.removePrefix("raw:")).capitalised()
        else -> token.removePrefix("literal:")
    }

    /** Single letters for the week containing this day, in local order, and today's index. */
    fun week(): Pair<List<String>, Int> {
        val first = WeekFields.of(locale).firstDayOfWeek
        val days = (0L..6L).map { first.plus(it) }
        return days.map { it.getDisplayName(TextStyle.NARROW_STANDALONE, locale) } to days.indexOf(time.dayOfWeek)
    }

    private fun format(pattern: String) = DateTimeFormatter.ofPattern(pattern, locale).format(time)

    private fun number(value: Int, padded: Boolean) =
        String.format(locale, if (padded) "%02d" else "%d", value)

    private fun words(value: Int): String =
        MessageFormat("{0,spellout}", locale).format(arrayOf<Any>(value))

    private fun minuteWords(): String {
        val english = locale.language == "en"
        return when {
            english && time.minute == 0 -> "o’clock"
            english && time.minute < 10 -> "oh ${words(time.minute)}"
            else -> words(time.minute)
        }
    }

    private fun String.capitalised() = replaceFirstChar { it.titlecase(locale) }

    companion object {
        fun now(context: Context) = ClockMoment(
            LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES),
            DateFormat.is24HourFormat(context),
            context.resources.configuration.locales[0],
        )

        fun millisToNextMinute(epochMillis: Long): Long = 60_000L - Math.floorMod(epochMillis, 60_000L)
    }
}
