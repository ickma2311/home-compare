package com.ickma.homecompare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TourSettingsTest {
    @Test
    fun defaults() {
        val s = Settings()
        assertEquals(12f, s.lookSpeedDegPerSec, 0f)
        assertEquals(0, s.photoFadeMs)
        assertEquals(3f, s.pinLabelScale, 0f)
        assertEquals(true, s.closeHomeWindowInTour)
        assertEquals(true, s.minimizeListInTour)
    }

    @Test
    fun lookSpeedStaysInRange() {
        assertEquals(4f, TourSettings.lookSpeed(1f), 0f)
        assertEquals(30f, TourSettings.lookSpeed(500f), 0f)
        assertEquals(12f, TourSettings.lookSpeed(Float.NaN), 0f)
        assertEquals(14f, TourSettings.stepLookSpeed(12f, up = true), 0f)
        assertEquals(10f, TourSettings.stepLookSpeed(12f, up = false), 0f)
        assertEquals(4f, TourSettings.stepLookSpeed(4f, up = false), 0f)
        assertEquals(30f, TourSettings.stepLookSpeed(30f, up = true), 0f)
        assertEquals(30, TourSettings.fullTurnSeconds(12f))
        assertEquals(90, TourSettings.fullTurnSeconds(0f)) // out of range: the lowest speed
    }

    @Test
    fun fadeStaysInRange() {
        assertEquals(0, TourSettings.fadeMs(-5))
        assertEquals(1500, TourSettings.fadeMs(99_999))
        assertEquals(100, TourSettings.stepFadeMs(0, up = true))
        assertEquals(0, TourSettings.stepFadeMs(0, up = false))
        assertEquals(1500, TourSettings.stepFadeMs(1500, up = true))
    }

    @Test
    fun pinScaleStaysInRange() {
        assertEquals(1f, TourSettings.pinScale(0f), 0f)
        assertEquals(5f, TourSettings.pinScale(40f), 0f)
        assertEquals(3f, TourSettings.pinScale(Float.POSITIVE_INFINITY), 0f)
        assertEquals(3.5f, TourSettings.stepPinScale(3f, up = true), 0f)
        assertEquals(1f, TourSettings.stepPinScale(1f, up = false), 0f)
    }

    @Test
    fun settingsRoundTrip() {
        val settings =
            Settings(
                areaUnit = AreaUnit.SQM,
                currencySymbol = "€",
                lookSpeedDegPerSec = 20f,
                photoFadeMs = 400,
                pinLabelScale = 4.5f,
                closeHomeWindowInTour = false,
                minimizeListInTour = false,
            )
        val back = JsonCodec.decode(JsonCodec.encode(AppData(settings = settings)))
        assertEquals(settings, back.settings)
    }

    @Test
    fun oldDataFileGetsTheDefaults() {
        // A data file of version 0.2.1 has no tour settings.
        val back = JsonCodec.decode("""{"formatVersion":1,"settings":{"areaUnit":"SQM","currencySymbol":"€"},"homes":[]}""")
        assertEquals(Settings(AreaUnit.SQM, "€"), back.settings)
    }

    @Test
    fun badSettingValuesAreLimited() {
        val back =
            JsonCodec.decode(
                """{"formatVersion":1,"settings":{"lookSpeedDegPerSec":900,"photoFadeMs":-20,"pinLabelScale":"x"},"homes":[]}"""
            )
        assertEquals(30f, back.settings.lookSpeedDegPerSec, 0f)
        assertEquals(0, back.settings.photoFadeMs)
        assertEquals(3f, back.settings.pinLabelScale, 0f)
    }

    @Test
    fun pinCountText() {
        assertEquals("0 pins", Format.pins(0))
        assertEquals("1 pin", Format.pins(1))
        assertEquals("2 pins", Format.pins(2))
    }

    @Test
    fun resolveFindsTheHomeAndRoom() {
        val rooms = listOf(Room("r1", "Living room", "asset:panoramas/a.jpg"), Room("r2", "Bedroom", "asset:panoramas/b.jpg"))
        val data = AppData(homes = listOf(Home("h1", "Loft", rooms = rooms), Home("h2", "Empty")))
        assertEquals("r2", TourState.resolve(data, TourState.Target("h1", "r2"), null)!!.room!!.id)
        // No room id, or a room that is gone: the first room.
        assertEquals("r1", TourState.resolve(data, TourState.Target("h1", null), null)!!.room!!.id)
        assertEquals("r1", TourState.resolve(data, TourState.Target("h1", "gone"), null)!!.room!!.id)
        // No target: the fallback home.
        assertEquals("h1", TourState.resolve(data, null, "h1")!!.home.id)
        // A home with no rooms, and a home that is gone.
        assertNull(TourState.resolve(data, TourState.Target("h2", null), null)!!.room)
        assertNull(TourState.resolve(data, TourState.Target("gone", null), "h1"))
        assertNull(TourState.resolve(data, null, null))
    }

    @Test
    fun unsavedDraftKeepsTheWindow() {
        assertEquals(false, TourState.hasUnsavedDraft("h9"))
        TourState.setUnsavedDraft("h9", true)
        assertEquals(true, TourState.hasUnsavedDraft("h9"))
        assertEquals(false, TourState.hasUnsavedDraft("other"))
        TourState.setUnsavedDraft("h9", false)
        assertEquals(false, TourState.hasUnsavedDraft("h9"))
    }
}
