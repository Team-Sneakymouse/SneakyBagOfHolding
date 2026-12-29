package com.sneakybagofholding.listener

import com.sneakybagofholding.storage.PlayerDataStore
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

/**
 * Loads player data on join, and saves and lets go of it a tick after they quit: other plugins hand over the harvests
 * they still hold while the player quits.
 */
class PlayerDataListener(private val plugin: Plugin, private val playerDataStore: PlayerDataStore) : Listener {

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        playerDataStore.get(event.player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        plugin.server.scheduler.runTask(plugin, Runnable {
            if (plugin.server.getPlayer(uuid) == null) playerDataStore.unload(uuid)
        })
    }
}
