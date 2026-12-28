package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.text.format.DateFormat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The strings on the clock face for one minute. */
data class ClockText(val time: String, val date: String) {
    companion object {
        fun now(context: Context): ClockText {
            val locale = context.resources.configuration.locales[0]
            return at(ZonedDateTime.now(), DateFormat.is24HourFormat(context), locale)
        }

        fun at(moment: ZonedDateTime, is24Hour: Boolean, locale: Locale): ClockText {
            val datePattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMMM")
            return ClockText(
                time = DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm", locale).format(moment),
                date = DateTimeFormatter.ofPattern(datePattern, locale).format(moment),
            )
        }

        fun millisToNextMinute(epochMillis: Long): Long = 60_000L - Math.floorMod(epochMillis, 60_000L)
    }
}
