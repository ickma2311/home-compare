package com.ickma.homecompare.data

import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes [AppData] as JSON. Unknown or bad fields fall back to defaults. */
object JsonCodec {
    const val FORMAT_VERSION = 1

    /** The only photo sources the app accepts. A backup cannot point at other files. */
    private val SAFE_PANORAMA = Regex("^(asset:panoramas/[A-Za-z0-9_-]{1,64}|file:panoramas/[A-Za-z0-9-]{1,64})\\.jpg$")

    fun isSafePanorama(ref: String): Boolean = SAFE_PANORAMA.matches(ref)

    fun encode(data: AppData): String {
        val root = JSONObject()
        root.put("formatVersion", FORMAT_VERSION)
        root.put(
            "settings",
            JSONObject()
                .put("areaUnit", data.settings.areaUnit.name)
                .put("currencySymbol", data.settings.currencySymbol)
                .put("lookSpeedDegPerSec", data.settings.lookSpeedDegPerSec.toDouble())
                .put("photoFadeMs", data.settings.photoFadeMs)
                .put("pinLabelScale", data.settings.pinLabelScale.toDouble())
                .put("closeHomeWindowInTour", data.settings.closeHomeWindowInTour)
                .put("minimizeListInTour", data.settings.minimizeListInTour),
        )
        root.put(
            "checklist",
            JSONArray().apply {
                data.checklist.forEach { put(JSONObject().put("id", it.id).put("text", it.text)) }
            },
        )
        root.put("homes", JSONArray().apply { data.homes.forEach { put(encodeHome(it)) } })
        return root.toString(2)
    }

    /** Throws [IllegalArgumentException] when the text is not Home Compare data. */
    fun decode(text: String): AppData {
        val root =
            try {
                JSONObject(text)
            } catch (e: Exception) {
                throw IllegalArgumentException("Not a Home Compare data file", e)
            }
        if (!root.has("homes")) throw IllegalArgumentException("Not a Home Compare data file")
        val version = root.optInt("formatVersion", 1)
        if (version > FORMAT_VERSION) {
            throw IllegalArgumentException("Data file is from a newer app version ($version)")
        }
        val s = root.optJSONObject("settings") ?: JSONObject()
        val settings =
            Settings(
                areaUnit = enumOr(s.optString("areaUnit"), AreaUnit.SQFT),
                currencySymbol = s.optString("currencySymbol", "$").ifBlank { "$" },
                lookSpeedDegPerSec =
                    TourSettings.lookSpeed(s.optDouble("lookSpeedDegPerSec", TourSettings.LOOK_SPEED_DEFAULT.toDouble()).toFloat()),
                photoFadeMs = TourSettings.fadeMs(s.optInt("photoFadeMs", TourSettings.FADE_DEFAULT_MS)),
                pinLabelScale = TourSettings.pinScale(s.optDouble("pinLabelScale", TourSettings.PIN_SCALE_DEFAULT.toDouble()).toFloat()),
                closeHomeWindowInTour = s.optBoolean("closeHomeWindowInTour", true),
                minimizeListInTour = s.optBoolean("minimizeListInTour", true),
            )
        val checklist =
            root.optJSONArray("checklist").objects().mapNotNull { o ->
                val id = o.optString("id")
                if (id.isBlank()) null else ChecklistItem(id, o.optString("text"))
            }.distinctBy { it.id }
        // Repeated ids would break the lists (each id must be unique), so keep the first one.
        val homes = root.optJSONArray("homes").objects().mapNotNull { decodeHome(it) }.distinctBy { it.id }
        return AppData(homes = homes, checklist = checklist, settings = settings)
    }

    private fun encodeHome(h: Home): JSONObject =
        JSONObject()
            .put("id", h.id)
            .put("title", h.title)
            .put("priceKind", h.priceKind.name)
            .putOpt("price", h.price)
            .putOpt("size", h.size)
            .putOpt("beds", h.beds)
            .putOpt("baths", h.baths)
            .put("address", h.address)
            .put("listingUrl", h.listingUrl)
            .put("summary", h.summary)
            .put("favorite", h.favorite)
            .put("status", h.status.name)
            .put("rating", h.rating)
            .put("notes", h.notes)
            .put("checked", JSONArray(h.checkedItemIds.sorted()))
            .put(
                "rooms",
                JSONArray().apply {
                    h.rooms.forEach {
                        put(
                            JSONObject()
                                .put("id", it.id)
                                .put("name", it.name)
                                .put("panorama", it.panorama)
                                .put("yawOffsetDeg", it.yawOffsetDeg.toDouble())
                        )
                    }
                },
            )
            .put(
                "pins",
                JSONArray().apply {
                    h.pins.forEach {
                        put(
                            JSONObject()
                                .put("id", it.id)
                                .put("roomId", it.roomId)
                                .put("yawDeg", it.yawDeg.toDouble())
                                .put("pitchDeg", it.pitchDeg.toDouble())
                                .put("text", it.text)
                        )
                    }
                },
            )
            .putOpt(
                "visit",
                h.visit?.let {
                    JSONObject()
                        .put("atMillis", it.atMillis)
                        .put("contactName", it.contactName)
                        .put("phone", it.phone)
                        .put("email", it.email)
                        .put("note", it.note)
                        .putOpt("reminderMinutesBefore", it.reminderMinutesBefore)
                },
            )
            .put("isDemo", h.isDemo)
            .put("createdAt", h.createdAt)
            .put("updatedAt", h.updatedAt)

    private fun decodeHome(o: JSONObject): Home? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        val rooms =
            o.optJSONArray("rooms").objects().mapNotNull { r ->
                val rid = r.optString("id")
                val pano = r.optString("panorama")
                if (rid.isBlank() || !isSafePanorama(pano)) null
                else
                    Room(
                        id = rid,
                        name = r.optString("name", "Room"),
                        panorama = pano,
                        yawOffsetDeg = r.optDouble("yawOffsetDeg", 0.0).toFloat().takeIf { it.isFinite() } ?: 0f,
                    )
            }.distinctBy { it.id }
        val roomIds = rooms.map { it.id }.toSet()
        val pins =
            o.optJSONArray("pins").objects().mapNotNull { p ->
                val pid = p.optString("id")
                val roomId = p.optString("roomId")
                if (pid.isBlank() || roomId !in roomIds) null
                else
                    Pin(
                        id = pid,
                        roomId = roomId,
                        yawDeg = p.optDouble("yawDeg", 0.0).toFloat(),
                        pitchDeg = p.optDouble("pitchDeg", 0.0).toFloat(),
                        text = p.optString("text"),
                    )
            }.distinctBy { it.id }
        val visit =
            o.optJSONObject("visit")?.let { v ->
                if (!v.has("atMillis")) null
                else
                    Visit(
                        atMillis = v.optLong("atMillis"),
                        contactName = v.optString("contactName"),
                        phone = v.optString("phone"),
                        email = v.optString("email"),
                        note = v.optString("note"),
                        reminderMinutesBefore =
                            if (v.has("reminderMinutesBefore") && !v.isNull("reminderMinutesBefore"))
                                v.optInt("reminderMinutesBefore")
                            else null,
                    )
            }
        val checked = o.optJSONArray("checked")
        return Home(
            id = id,
            title = o.optString("title", "Home"),
            priceKind = enumOr(o.optString("priceKind"), PriceKind.RENT),
            price = o.optLongOrNull("price"),
            size = o.optDoubleOrNull("size"),
            beds = o.optLongOrNull("beds")?.toInt(),
            baths = o.optDoubleOrNull("baths"),
            address = o.optString("address"),
            listingUrl = o.optString("listingUrl"),
            summary = o.optString("summary"),
            favorite = o.optBoolean("favorite", false),
            status = enumOr(o.optString("status"), HomeStatus.TO_VISIT),
            rating = o.optInt("rating", 0).coerceIn(0, 5),
            notes = o.optString("notes"),
            checkedItemIds =
                if (checked == null) emptySet()
                else (0 until checked.length()).map { checked.optString(it) }.filter { it.isNotBlank() }.toSet(),
            rooms = rooms,
            pins = pins,
            visit = visit,
            isDemo = o.optBoolean("isDemo", false),
            createdAt = o.optLong("createdAt", 0L),
            updatedAt = o.optLong("updatedAt", 0L),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (has(key) && !isNull(key)) optLong(key) else null

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null
}
