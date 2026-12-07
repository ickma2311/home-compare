package com.ickma.homecompare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCatalogTest {
    @Test
    fun everyHomeHasARoomWithAPanorama() {
        assertTrue(HomeCatalog.homes.size >= 2)
        HomeCatalog.homes.forEach { home ->
            assertTrue(home.rooms.isNotEmpty())
            home.rooms.forEach { assertTrue(it.panoramaAsset.endsWith(".jpg")) }
        }
    }

    @Test
    fun homeIdsAreUnique() {
        val ids = HomeCatalog.homes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun findUnknownIdReturnsNull() {
        assertNull(HomeCatalog.find("nope"))
        assertNull(HomeCatalog.find(null))
    }

    @Test
    fun checkedCountCountsOnlyChecklistItems() {
        val n = HomeNotes(checks = mapOf(DEFAULT_CHECKLIST[0] to true, "other" to true, DEFAULT_CHECKLIST[1] to false))
        assertEquals(1, n.checkedCount)
    }
}
