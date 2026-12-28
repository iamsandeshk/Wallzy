package com.the1ux.wallzy.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private val walls = listOf(
        Wallpaper("a", "First Light", "Nature", listOf("mountain", "blue")),
        Wallpaper("b", "Blue Hour", "City", listOf("skyline")),
    )

    @Test
    fun `matches word starts across name, category and tags`() {
        assertEquals(listOf("a", "b"), walls.search("BLU").map { it.id })
        assertEquals(listOf("b"), walls.search("blue city").map { it.id })
        assertEquals(emptyList<Wallpaper>(), walls.search("ight"))
        assertEquals(emptyList<Wallpaper>(), walls.search("  "))
    }
}
