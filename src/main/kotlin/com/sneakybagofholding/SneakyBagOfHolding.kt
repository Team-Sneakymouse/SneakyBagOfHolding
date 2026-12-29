package com.sneakybagofholding

import com.sneakybagofholding.api.BagOfHoldingApi
import com.sneakybagofholding.api.BagOfHoldingApiImpl
import com.sneakybagofholding.capacity.CapacityService
import com.sneakybagofholding.commands.BohCommand
import com.sneakybagofholding.config.ConfigManager
import com.sneakybagofholding.gui.GuiDisplayMarker
import com.sneakybagofholding.util.SoulboundTag
import com.sneakybagofholding.gui.MenuService
import com.sneakybagofholding.listener.AutoPickupListener
import com.sneakybagofholding.listener.BlockPlaceAutoRefillListener
import com.sneakybagofholding.listener.PlayerDataListener
import com.sneakybagofholding.listener.SneakyItemsHookListener
import com.sneakyutils.handouts.Handouts
import org.bukkit.Bukkit
import org.bukkit.Particle
import com.sneakybagofholding.registry.ItemRegistry
import com.sneakybagofholding.registry.MagicItemResolver
import com.sneakybagofholding.service.BagService
import com.sneakybagofholding.storage.PlayerDataStore
import org.bukkit.entity.Player
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin

open class SneakyBagOfHolding : JavaPlugin() {

    lateinit var configManager: ConfigManager
        private set
    lateinit var playerDataStore: PlayerDataStore
        private set
    lateinit var itemRegistry: ItemRegistry
        private set
    lateinit var magicItemResolver: MagicItemResolver
        private set
    lateinit var capacityService: CapacityService
        private set
    lateinit var bagService: BagService
        private set
    lateinit var menuService: MenuService
        private set

    override fun onLoad() {
        instance = this
    }

    override fun onEnable() {
        saveDefaultConfig()

        configManager = ConfigManager(this)
        playerDataStore = PlayerDataStore(this)
        magicItemResolver = MagicItemResolver(this)
        itemRegistry = ItemRegistry(configManager, magicItemResolver)
        capacityService = CapacityService(configManager, itemRegistry, playerDataStore)
        bagService = BagService(itemRegistry, magicItemResolver, capacityService, playerDataStore)
        Bukkit.getServicesManager().register(
            BagOfHoldingApi::class.java,
            BagOfHoldingApiImpl(bagService),
            this,
            ServicePriority.Normal,
        )
        Handouts.bag { player, stack ->
            bagService.storeHandout(player, stack).also { if (it > 0) runCatching { showStored(player) } } // stored by now: throwing would hand it out twice
        }
        menuService = MenuService(
            configManager,
            itemRegistry,
            magicItemResolver,
            capacityService,
            bagService,
            playerDataStore
        )

        configManager.reload()
        GuiDisplayMarker.init(this)
        SoulboundTag.init(this)
        registerCommands()
        server.pluginManager.registerEvents(menuService, this)
        server.pluginManager.registerEvents(AutoPickupListener(configManager, itemRegistry, bagService), this)
        server.pluginManager.registerEvents(BlockPlaceAutoRefillListener(itemRegistry, bagService), this)
        server.pluginManager.registerEvents(PlayerDataListener(this, playerDataStore), this)
        server.pluginManager.registerEvents(SneakyItemsHookListener(this), this)

        playerDataStore.startAutoSave(this)

        // SneakyItems may enable after us; hook now or when PluginEnableEvent fires
        if (!magicItemResolver.initialize()) {
            Bukkit.getScheduler().runTaskLater(this, Runnable { retrySneakyItemsHook() }, 1L)
        } else {
            itemRegistry.reload()
        }

        logger.info("SneakyBagOfHolding enabled.")
    }

    override fun onDisable() {
        Handouts.bag(null)
        Bukkit.getServicesManager().unregisterAll(this)
        if (::menuService.isInitialized) {
            menuService.closeAllMenus()
        }
        if (::playerDataStore.isInitialized) {
            playerDataStore.close()
        }
        logger.info("SneakyBagOfHolding disabled.")
    }

    fun reloadAll() {
        configManager.reload()
        GuiDisplayMarker.init(this)
        SoulboundTag.init(this)
        magicItemResolver.initialize()
        itemRegistry.reload()
        menuService.closeAllMenus()
    }

    /** The sparkle of a pickup, without its sound: whoever hands something over makes their own. */
    private fun showStored(player: Player) =
        player.spawnParticle(Particle.WITCH, player.location.add(0.0, 1.0, 0.0), 5, 0.1, 0.1, 0.1, 0.1)

    private fun retrySneakyItemsHook() {
        if (magicItemResolver.isAvailable()) return
        if (magicItemResolver.initialize()) {
            itemRegistry.reload()
        }
    }

    private fun registerCommands() {
        val handler = BohCommand(configManager, menuService, bagService, capacityService, playerDataStore) { reloadAll() }
        val aliases = configManager.getSettings().commandAliases
            .filter { !it.equals("boh", ignoreCase = true) }
        registerCommand(
            "boh",
            "Open the Bag of Holding or run admin subcommands",
            aliases,
            handler
        )
    }

    companion object {
        const val IDENTIFIER = "sneakybagofholding"
        lateinit var instance: SneakyBagOfHolding
            private set

        fun log(message: String) {
            instance.logger.info(message)
        }
    }
}
