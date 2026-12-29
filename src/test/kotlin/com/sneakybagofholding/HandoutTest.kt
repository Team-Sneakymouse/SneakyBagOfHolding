package com.sneakybagofholding

import com.sneakybagofholding.capacity.CapacityService
import com.sneakybagofholding.config.ItemDefinition
import com.sneakybagofholding.listener.PlayerDataListener
import com.sneakybagofholding.registry.ItemRegistry
import com.sneakybagofholding.registry.MagicItemResolver
import com.sneakybagofholding.service.BagService
import com.sneakybagofholding.storage.PlayerDataStore
import com.sneakyutils.handouts.Handouts
import com.sneakyutils.util.io.AtomicFiles
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.util.logging.Logger

/** Harvests and loot handed over by other plugins (SneakyUtils' `Handouts`). */
class HandoutTest {

    @TempDir
    lateinit var folder: File

    private lateinit var server: ServerMock
    private lateinit var player: PlayerMock
    private lateinit var store: PlayerDataStore
    private lateinit var bag: BagService
    private lateinit var registry: ItemRegistry
    private lateinit var plugin: SneakyBagOfHolding

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(SneakyBagOfHolding::class.java)
        registry = mock(ItemRegistry::class.java)
        `when`(registry.getItem(GRAPES)).thenReturn(ItemDefinition(id = GRAPES, categories = emptyList(), defaultCapacity = 100, display = null))
        `when`(registry.isRegistered(GRAPES)).thenReturn(true)
        `when`(registry.resolveItemId(any(ItemStack::class.java) ?: grapes(1))).thenAnswer {
            if (it.getArgument<ItemStack>(0).type == Material.SWEET_BERRIES) GRAPES else null
        }
        val resolver = mock(MagicItemResolver::class.java)
        `when`(resolver.createItem(GRAPES, 1)).thenAnswer { grapes(1) }
        store = PlayerDataStore(folder, Logger.getAnonymousLogger().apply { useParentHandlers = false }, AtomicFiles::writeUtf8)
        bag = BagService(registry, resolver, CapacityService(plugin.configManager, registry, store), store)
        player = server.addPlayer()
        Handouts.bag { p, s -> bag.storeHandout(p, s) }
    }

    @AfterEach
    fun tearDown() {
        Handouts.bag(null)
        store.close()
        MockBukkit.unmock()
    }

    @Test
    fun `goes to the inventory while collecting is off`() {
        Handouts.give(player, grapes(20))
        assertWent(bag = 0, inventory = 20)
    }

    @Test
    fun `goes into the bag while collecting is on`() {
        bag.toggleAutopickup(player, GRAPES)
        Handouts.give(player, grapes(20))
        assertWent(bag = 20, inventory = 0)
    }

    @Test
    fun `a nearly full bag takes what fits, the rest goes to the inventory`() {
        bag.toggleAutopickup(player, GRAPES)
        bag.depositDirect(player, GRAPES, 93)
        Handouts.give(player, grapes(20))
        assertWent(bag = 100, inventory = 13)
    }

    @Test
    fun `a full bag takes nothing`() {
        bag.toggleAutopickup(player, GRAPES)
        bag.depositDirect(player, GRAPES, 100)
        Handouts.give(player, grapes(20))
        assertWent(bag = 100, inventory = 20)
    }

    @Test
    fun `an item the bag doesn't know, or a stamped copy, never goes in`() {
        bag.toggleAutopickup(player, GRAPES)
        val stamped = grapes(1).apply {
            editMeta { it.persistentDataContainer.set(NamespacedKey("test", "serial"), PersistentDataType.STRING, "one of a kind") }
        }
        assertEquals(0, bag.storeHandout(player, stamped))
        assertEquals(0, bag.storeHandout(player, ItemStack(Material.DIAMOND, 3)))
        assertEquals(0, stored())
    }

    @Test
    fun `an unbound copy stays out when the bag would give it back bound`() {
        `when`(registry.getItem(GRAPES))
            .thenReturn(ItemDefinition(id = GRAPES, categories = emptyList(), defaultCapacity = 100, display = null, soulbound = true))
        bag.toggleAutopickup(player, GRAPES)
        Handouts.give(player, grapes(20))
        assertWent(bag = 0, inventory = 20)
    }

    @Test
    fun `the bag stays open for what is handed over while they quit, and rejoining at once keeps it`() {
        val listener = PlayerDataListener(plugin, store)
        bag.toggleAutopickup(player, GRAPES)
        val open = store.get(player)
        val quit = PlayerQuitEvent(player, null as Component?, PlayerQuitEvent.QuitReason.DISCONNECTED)
        listener.onQuit(quit)
        Handouts.give(player, grapes(20))
        server.scheduler.performOneTick()
        assertSame(open, store.get(player), "still online: not let go of")
        listener.onQuit(quit)
        player.disconnect()
        server.scheduler.performOneTick()
        assertNotSame(open, store.get(player.uniqueId))
        assertEquals(20, stored())
    }

    @Test
    fun `a bag that couldn't be read takes nothing`() {
        // a folder where the file should be: it's there and can't be read
        File(folder, "${player.uniqueId}.json").mkdirs()
        bag.toggleAutopickup(player, GRAPES)
        Handouts.give(player, grapes(20))
        assertWent(bag = 0, inventory = 20)
    }

    @Test
    fun `a harvest handed over while they log off is kept, once`() {
        bag.toggleAutopickup(player, GRAPES)
        Handouts.give(player, grapes(5))
        store.unload(player.uniqueId)   // the bag's own quit listener ran first
        assertNull(Handouts.store(player, grapes(20)))
        store.close()
        val again = PlayerDataStore(folder, Logger.getAnonymousLogger(), AtomicFiles::writeUtf8)
        assertEquals(25, again.get(player.uniqueId).getStored(GRAPES))
        again.close()
    }

    private fun grapes(n: Int) = ItemStack(Material.SWEET_BERRIES, n)

    private fun stored() = bag.getStoredAmount(player, GRAPES)

    private fun assertWent(bag: Int, inventory: Int) {
        assertEquals(bag, stored(), "in the bag")
        assertEquals(inventory, player.inventory.storageContents.sumOf { it?.amount ?: 0 }, "in the inventory")
    }

    private companion object {
        const val GRAPES = "item-grapes"
    }
}
