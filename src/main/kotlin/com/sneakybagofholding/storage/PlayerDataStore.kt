package com.sneakybagofholding.storage

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.sneakybagofholding.SneakyBagOfHolding
import com.sneakybagofholding.config.ItemIdFixes
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads and saves per-player bag data as JSON files under `plugins/SneakyBagOfHolding/data/`.
 */
class PlayerDataStore(private val plugin: SneakyBagOfHolding) {

    private val cache = ConcurrentHashMap<UUID, PlayerData>()
    private val dirty = ConcurrentHashMap.newKeySet<UUID>()
    private val dataFolder: File
        get() = File(plugin.dataFolder, "data").also { it.mkdirs() }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    /**
     * Returns cached player data, loading from disk if needed.
     */
    fun get(uuid: UUID): PlayerData = cache.computeIfAbsent(uuid) { load(uuid) }

    fun get(player: Player): PlayerData = get(player.uniqueId)

    fun markDirty(uuid: UUID) {
        dirty.add(uuid)
    }

    fun markDirty(player: Player) = markDirty(player.uniqueId)

    /**
     * Saves all dirty player files synchronously.
     */
    fun saveDirty() {
        val toSave = dirty.toList()
        for (uuid in toSave) {
            save(uuid)
            dirty.remove(uuid)
        }
    }

    // Runs on the async autosave thread, serializing the live PlayerData, and writes the file in place. Rework with a
    // snapshot taken on the main thread and SneakyUtils AtomicFiles; on a corrupt read, move the file aside rather
    // than returning empty data that the next save would overwrite.
    fun save(uuid: UUID) {
        val data = cache[uuid] ?: return
        val file = fileFor(uuid)
        file.writeText(gson.toJson(data))
    }

    fun unload(uuid: UUID) {
        if (dirty.contains(uuid)) save(uuid)
        cache.remove(uuid)
        dirty.remove(uuid)
    }

    private fun load(uuid: UUID): PlayerData {
        val dashedFile = fileFor(uuid)
        if (dashedFile.exists()) {
            val data = readFile(dashedFile, uuid)
            if (ItemIdFixes.migrate(data.stored, data.autopickup)) markDirty(uuid)
            return data
        }
        // Migrated files from MagicSpells may use undashed UUID filenames
        val undashedFile = fileForUndashed(uuid)
        if (undashedFile.exists()) {
            val data = readFile(undashedFile, uuid)
            ItemIdFixes.migrate(data.stored, data.autopickup)
            markDirty(uuid)
            return data
        }
        return PlayerData()
    }

    private fun readFile(file: File, uuid: UUID): PlayerData {
        return try {
            gson.fromJson(file.readText(), PlayerData::class.java) ?: PlayerData()
        } catch (e: Exception) {
            plugin.logger.warning("Failed to load data for $uuid from ${file.name}: ${e.message}")
            PlayerData()
        }
    }

    /** Standard Paper/Java UUID filename (with dashes). */
    private fun fileFor(uuid: UUID) = File(dataFolder, "$uuid.json")

    /** Legacy migration output matching MagicSpells PLAYER_&lt;32hex&gt;.txt naming. */
    private fun fileForUndashed(uuid: UUID) =
        File(dataFolder, "${uuid.toString().replace("-", "")}.json")

    fun startAutoSave(intervalTicks: Long = 20L * 60 * 5) {
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, Runnable { saveDirty() }, intervalTicks, intervalTicks)
    }
}
