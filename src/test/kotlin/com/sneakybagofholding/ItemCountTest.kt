package com.sneakybagofholding

import com.sneakybagofholding.capacity.CapacityService
import com.sneakybagofholding.config.ItemDefinition
import com.sneakybagofholding.gui.BagInventoryHolder
import com.sneakybagofholding.gui.MenuService
import com.sneakybagofholding.listener.AutoPickupListener
import com.sneakybagofholding.registry.ItemRegistry
import com.sneakybagofholding.service.BagService
import org.bukkit.Material
import org.bukkit.entity.Item
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.inventory.DragType
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.spy
import org.mockito.Mockito.`when`

/** The items a player owns (bag, inventory, cursor, ground) add up to the same count before and after each action. */
class ItemCountTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: SneakyBagOfHolding
    private lateinit var player: PlayerMock
    private lateinit var bagService: BagService
    private lateinit var menus: MenuService
    private lateinit var pickups: AutoPickupListener

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(SneakyBagOfHolding::class.java)
        val registry = mock(ItemRegistry::class.java)
        val apple = ItemDefinition(id = APPLE, categories = emptyList(), defaultCapacity = 100, display = null)
        `when`(registry.getItem(APPLE)).thenReturn(apple)
        `when`(registry.isRegistered(APPLE)).thenReturn(true)
        `when`(registry.resolveItemId(any(ItemStack::class.java) ?: ItemStack(Material.APPLE))).thenReturn(APPLE)
        val store = plugin.playerDataStore
        val capacity = CapacityService(plugin.configManager, registry, store)
        bagService = BagService(registry, plugin.magicItemResolver, capacity, store)
        menus = MenuService(plugin.configManager, registry, plugin.magicItemResolver, capacity, bagService, store)
        pickups = AutoPickupListener(plugin.configManager, registry, bagService)
        player = server.addPlayer()
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    @Test
    fun draggingOverTheBagMovesTheStackOnce() {
        drag(20)
        assertEquals(20, stored())
        assertTrue(player.itemOnCursor.type.isAir)
    }

    @Test
    fun draggingIntoAnAlmostFullBagKeepsTheRestOnTheCursor() {
        bagService.depositDirect(player, APPLE, 95)
        drag(20)
        assertEquals(100, stored())
        assertEquals(15, player.itemOnCursor.amount)
    }

    @Test
    fun dragDoesNothingOnceTheBagIsClosed() {
        drag(20) {
            player.openInventory(server.createInventory(null, 9))
            player.setItemOnCursor(ItemStack(Material.APPLE, 20))
        }
        assertEquals(0, stored())
        assertEquals(20, player.itemOnCursor.amount)
    }

    @Test
    fun autolootAlsoStoresWhatTheInventoryHasNoRoomFor() {
        bagService.toggleAutopickup(player, APPLE)
        val ground = groundItem(4)
        val event = EntityPickupItemEvent(player, ground, 16)
        pickups.onEntityPickupItem(event)
        assertEquals(20, stored())
        assertTrue(event.isCancelled)
        assertTrue(ground.isDead)
    }

    @Test
    fun autolootLeavesTheRestOnTheGroundWhenTheBagIsFull() {
        bagService.toggleAutopickup(player, APPLE)
        bagService.depositDirect(player, APPLE, 97)
        val ground = groundItem(4)
        val event = EntityPickupItemEvent(player, ground, 16)
        pickups.onEntityPickupItem(event)
        assertEquals(100, stored())
        assertFalse(event.isCancelled)
        assertEquals(17, ground.itemStack.amount)
    }

    /** MockBukkit has no `getThrower`, so that one answer is stubbed. */
    private fun groundItem(amount: Int): Item {
        val item = spy(player.world.dropItem(player.location, ItemStack(Material.APPLE, amount)))
        doReturn(null).`when`(item).thrower
        return item
    }

    private fun stored() = bagService.getStoredAmount(player, APPLE)

    /** Drags over two empty bag slots. Like the server, puts the cursor from before the event back when cancelled. */
    private fun drag(amount: Int, beforeNextTick: () -> Unit = {}) {
        val holder = BagInventoryHolder.MainMenu()
        val top = server.createInventory(holder, 54)
        holder.bind(top)
        val view = checkNotNull(player.openInventory(top))
        val held = ItemStack(Material.APPLE, amount)
        player.setItemOnCursor(held.clone())
        val halves = mapOf(1 to ItemStack(Material.APPLE, 1), 2 to ItemStack(Material.APPLE, 1))
        val event = InventoryDragEvent(view, null, held.clone(), false, halves)
        assertEquals(DragType.EVEN, event.type)
        menus.onInventoryDrag(event)
        assertTrue(event.isCancelled)
        player.setItemOnCursor(held.clone())
        beforeNextTick()
        server.scheduler.performTicks(2)
    }

    private companion object {
        const val APPLE = "item-apple"
    }
}
