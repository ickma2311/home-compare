package com.ickma.homecompare.data

import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTextTest {
    @Test
    fun homeSummaryHasKeyFacts() {
        val data = DemoData.create(0L)
        val h = data.homes[0].copy(checkedItemIds = setOf("c-daylight"), notes = "Nice view", favorite = true)
        val text = ShareText.home(h, data)
        assertTrue(text, text.startsWith(h.title + " ★"))
        assertTrue(text, text.contains("$2,850 / month"))
        assertTrue(text, text.contains("Checklist: 1 of 5"))
        assertTrue(text, text.contains("[x] Enough daylight"))
        assertTrue(text, text.contains("Notes: Nice view"))
    }

    @Test
    fun allSummaryCountsHomes() {
        val data = DemoData.create(0L)
        assertTrue(ShareText.all(data.homes, data).startsWith("Home Compare: 2 homes"))
    }
}
