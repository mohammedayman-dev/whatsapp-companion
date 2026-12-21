package com.wa.beastclient.core.i18n

import android.text.format.DateFormat
import java.util.Locale

/**
 * How a date's fields are arranged in the app's language.
 *
 * "MMM d, yyyy" is an English order with an English comma. Arabic, French and most of the
 * other languages the app ships write the day before the month, so a fixed pattern reads
 * wrong even when the month name itself is translated. Asking the platform for the best
 * pattern for a skeleton ("yMMMMd", "EEEdMMM", "MMMd") keeps the order, the separators and
 * the direction marks right in every locale.
 *
 * Kept out of [DateFormatCache] on purpose: that class is plain Java and is covered by
 * JVM unit tests, while this one needs the Android framework.
 */
object LocaleDatePatterns {

    /** Field arrangement for [skeleton], e.g. `forSkeleton("yMMMMd")` in Arabic gives `d MMMM y`. */
    fun forSkeleton(skeleton: String, locale: Locale = Locale.getDefault()): String =
        DateFormat.getBestDateTimePattern(locale, skeleton)

    /** A date and a time in one line, joined with [separator]. */
    fun dateTime(
        dateSkeleton: String,
        timeSkeleton: String,
        separator: String = " · ",
        locale: Locale = Locale.getDefault()
    ): String = forSkeleton(dateSkeleton, locale) + separator + forSkeleton(timeSkeleton, locale)
}
