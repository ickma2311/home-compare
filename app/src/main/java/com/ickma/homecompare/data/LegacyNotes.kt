package com.ickma.homecompare.data

import org.json.JSONObject

/**
 * Version 0.1.0 kept notes and checks for the two demo homes in SharedPreferences
 * (`home_compare_notes`, key `notes_v1`). This moves them into the new data once.
 */
object LegacyNotes {
    const val PREFS = "home_compare_notes"
    const val KEY = "notes_v1"

    private val homeIds = mapOf("glass-loft" to "demo-glass-loft", "city-studio" to "demo-city-studio")
    private val itemIds =
        mapOf(
            "Enough daylight" to "c-daylight",
            "Enough power outlets" to "c-outlets",
            "Storage space" to "c-storage",
            "Quiet street side" to "c-quiet",
            "Kitchen fits my use" to "c-kitchen",
        )

    /** Returns [data] with the old notes and checks added. Bad or empty input changes nothing. */
    fun merge(data: AppData, raw: String?): AppData {
        if (raw.isNullOrBlank()) return data
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return data
        return data.copy(
            homes =
                data.homes.map { home ->
                    val oldId = homeIds.entries.firstOrNull { it.value == home.id }?.key ?: return@map home
                    val o = root.optJSONObject(oldId) ?: return@map home
                    val text = o.optString("text").trim()
                    val arr = o.optJSONArray("checked")
                    val checked =
                        if (arr == null) emptySet()
                        else (0 until arr.length()).mapNotNull { itemIds[arr.optString(it)] }.toSet()
                    home.copy(
                        notes = if (text.isEmpty()) home.notes else text,
                        checkedItemIds = home.checkedItemIds + checked,
                    )
                }
        )
    }
}
