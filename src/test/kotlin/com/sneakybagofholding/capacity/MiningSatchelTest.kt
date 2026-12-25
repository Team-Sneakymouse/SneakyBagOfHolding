package com.sneakybagofholding.capacity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MiningSatchelTest {
    @Test
    fun `a thousand more a level of stone, ore and rocks`() {
        assertEquals(0, MiningSatchel.bonus("item-stone") { 0 })
        assertEquals(1000, MiningSatchel.bonus("item-ore") { 1 })
        assertEquals(50_000, MiningSatchel.bonus("item-plumrock") { 50 })
        assertEquals(15, MiningSatchel.ITEMS.size)
    }

    @Test
    fun `nothing for anything else, bars included`() {
        for (id in listOf("item-steelbar", "item-goldbar", "item-banana")) assertEquals(0, MiningSatchel.bonus(id) { error("not asked") }, id)
    }
}
