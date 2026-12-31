package com.sneakybagofholding.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AddedItemsTest {

    private val gem = "item-sneakymon-gem"

    @Test
    fun `red gems go in Other with the default capacity`() {
        val added = AddedItems.missing(setOf("item-ore"), setOf("food", "other"), 1000)
        assertEquals(ItemDefinition(gem, listOf("other"), 1000, display = null), added[gem])
    }

    @Test
    fun `an entry in the server's config wins`() {
        assertTrue(gem !in AddedItems.missing(setOf(gem), setOf("other"), 1000))
    }

    @Test
    fun `nothing is added to a category the server doesn't have`() {
        assertTrue(AddedItems.missing(emptySet(), setOf("fish"), 1000).isEmpty())
    }
}
