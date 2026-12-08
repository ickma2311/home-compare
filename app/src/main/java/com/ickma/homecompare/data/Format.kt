package com.ickma.homecompare.data

import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

/** Text for prices, sizes and dates. */
object Format {
    private fun whole(n: Number): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

    fun price(home: Home, settings: Settings): String =
        home.price?.let { "${settings.currencySymbol}${whole(it)}${home.priceKind.suffix}" } ?: "Price not set"

    fun size(home: Home, settings: Settings): String =
        home.size?.let { "${trim(it)} ${settings.areaUnit.label}" } ?: "Size not set"

    fun pricePerSize(home: Home, settings: Settings): String =
        HomeQuery.pricePerSize(home)?.let {
            val v = if (it >= 100) whole(Math.round(it)) else String.format(Locale.US, "%.2f", it)
            "${settings.currencySymbol}$v / ${settings.areaUnit.label}"
        } ?: "–"

    fun beds(home: Home): String =
        when (val b = home.beds) {
            null -> "Beds not set"
            0 -> "Studio"
            1 -> "1 bed"
            else -> "$b beds"
        }

    fun baths(home: Home): String = home.baths?.let { "${trim(it)} bath" } ?: ""

    fun facts(home: Home, settings: Settings): String =
        listOf(beds(home), baths(home), size(home, settings)).filter { it.isNotBlank() }.joinToString(" · ")

    /** "1 pin", "2 pins". */
    fun pins(count: Int): String = if (count == 1) "1 pin" else "$count pins"

    fun stars(rating: Int): String = if (rating <= 0) "Not rated" else "★".repeat(rating) + "☆".repeat(5 - rating)

    fun dateTime(millis: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

    fun date(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

    fun trim(d: Double): String =
        if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else String.format(Locale.US, "%.1f", d)
}
