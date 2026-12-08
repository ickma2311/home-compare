package com.ickma.homecompare.data

import java.util.Locale

enum class SortKey(val label: String) {
    RECENT("Newest"),
    PRICE("Price"),
    SIZE("Size"),
    PRICE_PER_SIZE("Price / size"),
    SCORE("Checklist"),
    RATING("Rating"),
    VISIT("Visit date"),
}

data class HomeFilter(
    val text: String = "",
    val favoritesOnly: Boolean = false,
    /** Empty: all statuses. */
    val statuses: Set<HomeStatus> = emptySet(),
    val minBeds: Int? = null,
    val maxPrice: Long? = null,
    /** Null: rent and buy. */
    val priceKind: PriceKind? = null,
) {
    val isActive: Boolean
        get() =
            text.isNotBlank() ||
                favoritesOnly ||
                statuses.isNotEmpty() ||
                minBeds != null ||
                maxPrice != null ||
                priceKind != null
}

/** Pure functions for search, filter, sort and compare. No Android code, so unit tests run on the JVM. */
object HomeQuery {
    fun pricePerSize(home: Home): Double? {
        val p = home.price ?: return null
        val s = home.size ?: return null
        return if (s > 0) p / s else null
    }

    /** Checked items that still exist in the checklist, and the checklist size. */
    fun score(home: Home, checklist: List<ChecklistItem>): Pair<Int, Int> {
        val ids = checklist.map { it.id }.toSet()
        return home.checkedItemIds.count { it in ids } to checklist.size
    }

    fun matches(home: Home, filter: HomeFilter): Boolean {
        val q = filter.text.trim().lowercase(Locale.ROOT)
        if (q.isNotEmpty()) {
            val hay =
                listOf(home.title, home.address, home.summary, home.notes)
                    .joinToString(" ")
                    .lowercase(Locale.ROOT)
            if (q.split(Regex("\\s+")).any { it !in hay }) return false
        }
        if (filter.favoritesOnly && !home.favorite) return false
        if (filter.statuses.isNotEmpty() && home.status !in filter.statuses) return false
        if (filter.minBeds != null && (home.beds ?: -1) < filter.minBeds) return false
        if (filter.maxPrice != null && (home.price == null || home.price > filter.maxPrice)) return false
        if (filter.priceKind != null && home.priceKind != filter.priceKind) return false
        return true
    }

    /**
     * Filters and sorts. Homes with no value for the sort key go last in both directions. Ties keep
     * the newest home first. "Newest" uses the time the home was added, so a card does not jump
     * when the user edits it.
     */
    fun apply(
        homes: List<Home>,
        checklist: List<ChecklistItem>,
        filter: HomeFilter,
        sort: SortKey,
        ascending: Boolean,
    ): List<Home> {
        val filtered = homes.filter { matches(it, filter) }
        val recentFirst = filtered.sortedByDescending { it.createdAt }
        if (sort == SortKey.RECENT) return if (ascending) recentFirst.reversed() else recentFirst
        val key: (Home) -> Double? =
            when (sort) {
                SortKey.PRICE -> { h -> h.price?.toDouble() }
                SortKey.SIZE -> { h -> h.size }
                SortKey.PRICE_PER_SIZE -> { h -> pricePerSize(h) }
                SortKey.SCORE -> { h -> score(h, checklist).first.toDouble() }
                SortKey.RATING -> { h -> h.rating.takeIf { it > 0 }?.toDouble() }
                SortKey.VISIT -> { h -> h.visit?.atMillis?.toDouble() }
                SortKey.RECENT -> { h -> h.createdAt.toDouble() }
            }
        val (known, unknown) = recentFirst.partition { key(it) != null }
        val sorted = if (ascending) known.sortedBy { key(it)!! } else known.sortedByDescending { key(it)!! }
        return sorted + unknown
    }

    /** Which direction is "better" for a compare row. */
    enum class Better { LOWER, HIGHER }

    /** Ids of the homes with the best value in a row. Empty when fewer than 2 homes have a value. */
    fun bestIds(homes: List<Home>, better: Better, value: (Home) -> Double?): Set<String> {
        val values = homes.mapNotNull { h -> value(h)?.let { h.id to it } }
        if (values.size < 2) return emptySet()
        val best = if (better == Better.LOWER) values.minOf { it.second } else values.maxOf { it.second }
        if (values.all { it.second == best }) return emptySet()
        return values.filter { it.second == best }.map { it.first }.toSet()
    }
}
