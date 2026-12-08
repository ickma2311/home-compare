package com.ickma.homecompare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCodecTest {
    private fun sample(): AppData {
        val demo = DemoData.create(1_000L)
        val first = demo.homes[0]
        val withAll =
            first.copy(
                favorite = true,
                status = HomeStatus.APPLIED,
                rating = 4,
                notes = "Line 1\nLine \"2\" ünïcode ✓",
                checkedItemIds = setOf("c-daylight", "c-quiet"),
                pins = listOf(Pin("pin-1", first.rooms[0].id, -45.5f, 10f, "Crack")),
                visit = Visit(1_800_000_000_000L, "Ana", "+1 555", "a@example.com", "Bring ID", null),
            )
        return demo.copy(
            homes = listOf(withAll) + demo.homes.drop(1),
            settings = Settings(AreaUnit.SQM, "€"),
        )
    }

    @Test
    fun roundTripKeepsAllFields() {
        val data = sample()
        assertEquals(data, JsonCodec.decode(JsonCodec.encode(data)))
    }

    @Test
    fun roundTripKeepsVisitWithReminder() {
        val data = sample()
        val h = data.homes[1].copy(visit = Visit(1_800_000_000_000L, reminderMinutesBefore = 1440))
        val d2 = data.copy(homes = listOf(data.homes[0], h))
        assertEquals(1440, JsonCodec.decode(JsonCodec.encode(d2)).homes[1].visit?.reminderMinutesBefore)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsText() {
        JsonCodec.decode("hello")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOtherJson() {
        JsonCodec.decode("""{"name": "x"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNewerVersion() {
        JsonCodec.decode("""{"formatVersion": 99, "homes": []}""")
    }

    @Test
    fun dropsPinsOfMissingRooms() {
        val data = sample()
        val h = data.homes[0]
        val bad = h.copy(pins = h.pins + Pin("pin-x", "no-such-room", 0f, 0f, "Lost"))
        val decoded = JsonCodec.decode(JsonCodec.encode(data.copy(homes = listOf(bad))))
        assertEquals(listOf("pin-1"), decoded.homes[0].pins.map { it.id })
    }

    @Test
    fun badFieldsFallBackToDefaults() {
        val text =
            """{"formatVersion":1,"homes":[{"id":"h1","title":"T","status":"WRONG","priceKind":"???","rating":42}]}"""
        val home = JsonCodec.decode(text).homes.single()
        assertEquals(HomeStatus.TO_VISIT, home.status)
        assertEquals(PriceKind.RENT, home.priceKind)
        assertTrue(home.rating in 0..5)
        assertNull(home.price)
    }
}
