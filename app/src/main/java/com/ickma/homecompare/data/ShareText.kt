package com.ickma.homecompare.data

/** Plain text summaries for the Android share sheet (message, email, notes app). */
object ShareText {
    fun home(home: Home, data: AppData): String {
        val s = data.settings
        val (done, total) = HomeQuery.score(home, data.checklist)
        val lines = mutableListOf<String>()
        lines += home.title + if (home.favorite) " ★" else ""
        lines += "${Format.price(home, s)} · ${Format.facts(home, s)}"
        if (home.address.isNotBlank()) lines += home.address
        lines += "Status: ${home.status.label} · Rating: ${Format.stars(home.rating)}"
        lines += "Checklist: $done of $total"
        data.checklist.forEach { item ->
            lines += "  [${if (item.id in home.checkedItemIds) "x" else " "}] ${item.text}"
        }
        home.visit?.let { v ->
            lines += "Visit: ${Format.dateTime(v.atMillis)}" + if (v.contactName.isNotBlank()) " with ${v.contactName}" else ""
        }
        if (home.notes.isNotBlank()) lines += "Notes: ${home.notes.trim()}"
        val pinsByRoom = home.pins.filter { it.text.isNotBlank() }.groupBy { it.roomId }
        home.rooms.forEach { room ->
            pinsByRoom[room.id]?.forEach { lines += "  ${room.name}: ${it.text.trim()}" }
        }
        if (home.listingUrl.isNotBlank()) lines += home.listingUrl
        return lines.joinToString("\n")
    }

    fun all(homes: List<Home>, data: AppData): String =
        "Home Compare: ${homes.size} homes\n\n" + homes.joinToString("\n\n") { home(it, data) }
}
