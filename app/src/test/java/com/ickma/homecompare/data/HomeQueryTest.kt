package com.ickma.homecompare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeQueryTest {
    private val checklist = listOf(ChecklistItem("a", "A"), ChecklistItem("b", "B"))

    private fun home(
        id: String,
        price: Long? = null,
        size: Double? = null,
        beds: Int? = null,
        created: Long = 0,
        kind: PriceKind = PriceKind.RENT,
        fav: Boolean = false,
        status: HomeStatus = HomeStatus.TO_VISIT,
        checked: Set<String> = emptySet(),
        title: String = id,
    ) = Home(id, title, kind, price, size, beds, favorite = fav, status = status, checkedItemIds = checked, createdAt = created)

    @Test
    fun textSearchNeedsAllWords() {
        val h = home("1", title = "Sunny loft").copy(address = "Main Street 5", notes = "near park")
        assertTrue(HomeQuery.matches(h, HomeFilter(text = "loft park")))
        assertTrue(HomeQuery.matches(h, HomeFilter(text = "  MAIN  ")))
        assertFalse(HomeQuery.matches(h, HomeFilter(text = "loft garage")))
    }

    @Test
    fun filters() {
        val h = home("1", price = 2000, beds = 2, fav = true, status = HomeStatus.VISITED)
        assertTrue(HomeQuery.matches(h, HomeFilter(favoritesOnly = true, minBeds = 2, maxPrice = 2000)))
        assertFalse(HomeQuery.matches(h, HomeFilter(maxPrice = 1999)))
        assertFalse(HomeQuery.matches(h, HomeFilter(minBeds = 3)))
        assertFalse(HomeQuery.matches(h, HomeFilter(statuses = setOf(HomeStatus.APPLIED))))
        assertFalse(HomeQuery.matches(h, HomeFilter(priceKind = PriceKind.BUY)))
        assertFalse(HomeQuery.matches(home("2"), HomeFilter(maxPrice = 5000)))
        assertFalse(HomeFilter().isActive)
        assertTrue(HomeFilter(minBeds = 1).isActive)
    }

    @Test
    fun sortPutsUnknownLast() {
        val homes = listOf(home("a", price = 300), home("b"), home("c", price = 100), home("d", price = 200))
        val asc = HomeQuery.apply(homes, checklist, HomeFilter(), SortKey.PRICE, ascending = true).map { it.id }
        val desc = HomeQuery.apply(homes, checklist, HomeFilter(), SortKey.PRICE, ascending = false).map { it.id }
        assertEquals(listOf("c", "d", "a", "b"), asc)
        assertEquals(listOf("a", "d", "c", "b"), desc)
    }

    @Test
    fun recentFirstByDefault() {
        val homes = listOf(home("old", created = 1), home("new", created = 9))
        assertEquals(listOf("new", "old"), HomeQuery.apply(homes, checklist, HomeFilter(), SortKey.RECENT, false).map { it.id })
        assertEquals(listOf("old", "new"), HomeQuery.apply(homes, checklist, HomeFilter(), SortKey.RECENT, true).map { it.id })
    }

    @Test
    fun scoreIgnoresDeletedItems() {
        assertEquals(1 to 2, HomeQuery.score(home("1", checked = setOf("a", "gone")), checklist))
    }

    @Test
    fun pricePerSize() {
        assertEquals(2.5, HomeQuery.pricePerSize(home("1", price = 1000, size = 400.0))!!, 1e-9)
        assertEquals(null, HomeQuery.pricePerSize(home("1", price = 1000, size = 0.0)))
        assertEquals(null, HomeQuery.pricePerSize(home("1", size = 10.0)))
    }

    @Test
    fun bestIds() {
        val homes = listOf(home("a", price = 100), home("b", price = 200), home("c"), home("d", price = 100))
        assertEquals(setOf("a", "d"), HomeQuery.bestIds(homes, HomeQuery.Better.LOWER) { it.price?.toDouble() })
        assertEquals(setOf("b"), HomeQuery.bestIds(homes, HomeQuery.Better.HIGHER) { it.price?.toDouble() })
        // All equal or only one value: no winner.
        assertEquals(emptySet<String>(), HomeQuery.bestIds(listOf(home("a", price = 1), home("b", price = 1)), HomeQuery.Better.LOWER) { it.price?.toDouble() })
        assertEquals(emptySet<String>(), HomeQuery.bestIds(listOf(home("a", price = 1), home("b")), HomeQuery.Better.LOWER) { it.price?.toDouble() })
    }
}
