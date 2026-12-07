package com.ickma.homecompare.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** The checklist items that each home is checked against. */
val DEFAULT_CHECKLIST: List<String> =
    listOf(
        "Enough daylight",
        "Enough power outlets",
        "Storage space",
        "Quiet street side",
        "Kitchen fits my use",
    )

/** Notes and checklist state for one home. */
data class HomeNotes(
    val text: String = "",
    val checks: Map<String, Boolean> = emptyMap(),
) {
    val checkedCount: Int
        get() = DEFAULT_CHECKLIST.count { checks[it] == true }
}

/**
 * Local store for notes. All windows run in one process, so one [StateFlow] keeps the home list
 * window, the notes window and the room in sync.
 */
object NotesStore {
    private const val PREFS = "home_compare_notes"
    private const val KEY = "notes_v1"

    private var prefs: SharedPreferences? = null
    private val _notes = MutableStateFlow<Map<String, HomeNotes>>(emptyMap())
    val notes: StateFlow<Map<String, HomeNotes>> = _notes.asStateFlow()

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _notes.value = decode(p.getString(KEY, null))
    }

    fun notesFor(homeId: String): HomeNotes = _notes.value[homeId] ?: HomeNotes()

    fun setText(homeId: String, text: String) = edit(homeId) { it.copy(text = text) }

    fun setCheck(homeId: String, item: String, checked: Boolean) =
        edit(homeId) { it.copy(checks = it.checks + (item to checked)) }

    private fun edit(homeId: String, change: (HomeNotes) -> HomeNotes) {
        _notes.update { all -> all + (homeId to change(all[homeId] ?: HomeNotes())) }
        prefs?.edit()?.putString(KEY, encode(_notes.value))?.apply()
    }

    internal fun encode(all: Map<String, HomeNotes>): String {
        val root = JSONObject()
        all.forEach { (id, n) ->
            val checks = JSONArray()
            n.checks.filterValues { it }.keys.forEach { checks.put(it) }
            root.put(id, JSONObject().put("text", n.text).put("checked", checks))
        }
        return root.toString()
    }

    internal fun decode(raw: String?): Map<String, HomeNotes> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
                val root = JSONObject(raw)
                root.keys().asSequence().associateWith { id ->
                    val o = root.getJSONObject(id)
                    val arr = o.optJSONArray("checked") ?: JSONArray()
                    val checks = (0 until arr.length()).associate { arr.getString(it) to true }
                    HomeNotes(text = o.optString("text", ""), checks = checks)
                }
            }
            .getOrDefault(emptyMap())
    }
}
