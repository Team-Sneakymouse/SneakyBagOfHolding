package com.sneakybagofholding.storage

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.sneakybagofholding.config.ItemIdFixes
import com.sneakyutils.util.io.AtomicFiles
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Loads and saves per-player bag data as JSON files under `plugins/SneakyBagOfHolding/data/`.
 *
 * The main thread turns a bag into JSON; one save thread writes the files, so an older save never replaces a newer one.
 */
class PlayerDataStore internal constructor(
    private val dataFolder: File,
    private val logger: Logger,
    private val writeFile: (Path, String) -> Unit,
) {

    constructor(plugin: Plugin) : this(File(plugin.dataFolder, "data"), plugin.logger, AtomicFiles::writeUtf8)

    private val cache = ConcurrentHashMap<UUID, PlayerData>()
    private val dirty = ConcurrentHashMap.newKeySet<UUID>()

    /** Newest JSON per player that isn't on disk yet. Stays here until a write succeeds. */
    private val unwritten = ConcurrentHashMap<UUID, String>()

    /** Players whose file is there but couldn't be read. It must not be overwritten, so their bag takes nothing in. */
    private val unreadable = ConcurrentHashMap.newKeySet<UUID>()

    private val saveThread = Executors.newSingleThreadExecutor { task ->
        Thread(task, "SneakyBagOfHolding-save").apply { isDaemon = true }
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    /**
     * Returns cached player data, loading from disk if needed.
     */
    fun get(uuid: UUID): PlayerData = cache.computeIfAbsent(uuid) { load(uuid) }

    fun get(player: Player): PlayerData = get(player.uniqueId)

    /** False while the player's file can't be read; anything put in the bag would be lost. */
    fun canSave(uuid: UUID): Boolean {
        get(uuid)
        return uuid !in unreadable
    }

    fun markDirty(uuid: UUID) {
        dirty.add(uuid)
    }

    fun markDirty(player: Player) = markDirty(player.uniqueId)

    /**
     * Queues every changed bag for writing, and retries writes that failed before. Main thread only.
     */
    fun saveDirty() {
        for (uuid in dirty.toList()) snapshot(uuid)
        for (uuid in unwritten.keys) queueWrite(uuid)
    }

    fun unload(uuid: UUID) {
        if (uuid in dirty) {
            snapshot(uuid)
            queueWrite(uuid)
        }
        cache.remove(uuid)
        dirty.remove(uuid)
        unreadable.remove(uuid)
    }

    /** Saves everything and waits for the save thread to finish. */
    fun close() {
        saveDirty()
        saveThread.shutdown()
        if (!saveThread.awaitTermination(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            logger.severe("Bag saves were still running after $CLOSE_TIMEOUT_SECONDS seconds.")
        }
        if (unwritten.isNotEmpty()) logger.severe("Bags not saved: ${unwritten.keys.joinToString()}")
    }

    private fun snapshot(uuid: UUID) {
        val data = cache[uuid] ?: return
        if (uuid !in unreadable) unwritten[uuid] = gson.toJson(data)
        dirty.remove(uuid)
    }

    private fun queueWrite(uuid: UUID) {
        saveThread.execute {
            val json = unwritten[uuid] ?: return@execute
            try {
                writeFile(fileFor(uuid).toPath(), json)
                unwritten.remove(uuid, json)
            } catch (e: Exception) {
                logger.log(Level.SEVERE, "Failed to save the bag of $uuid; it will be tried again", e)
            }
        }
    }

    private fun load(uuid: UUID): PlayerData {
        // Rejoined before the save thread got to the last save: the file is still the old one.
        unwritten[uuid]?.let { return gson.fromJson(it, PlayerData::class.java) }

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
        val json = try {
            file.readText()
        } catch (e: IOException) {
            unreadable.add(uuid)
            logger.log(Level.SEVERE, "Can't read ${file.name}; this bag stays closed for deposits until a rejoin", e)
            return PlayerData()
        }
        try {
            // An empty file parses to null
            gson.fromJson(json, PlayerData::class.java)?.let { return it }
            logger.severe("Bag data in ${file.name} is empty")
        } catch (e: RuntimeException) {
            logger.log(Level.SEVERE, "Bag data in ${file.name} is damaged", e)
        }
        setAside(file, uuid)
        return PlayerData()
    }

    /** Keeps a damaged file under another name, so the new bag's save doesn't replace it. */
    private fun setAside(file: File, uuid: UUID) {
        val aside = File(file.parentFile, "${file.name}.damaged-${System.currentTimeMillis()}")
        try {
            Files.move(file.toPath(), aside.toPath())
            logger.severe("Kept the damaged file of $uuid as ${aside.name}; the player starts with an empty bag")
            // Write the new bag, or the next join could find an outdated undashed file instead.
            markDirty(uuid)
        } catch (e: IOException) {
            unreadable.add(uuid)
            logger.log(Level.SEVERE, "Can't move ${file.name}; this bag stays closed for deposits until a rejoin", e)
        }
    }

    /** Standard Paper/Java UUID filename (with dashes). */
    private fun fileFor(uuid: UUID) = File(dataFolder, "$uuid.json")

    /** Legacy migration output matching MagicSpells PLAYER_&lt;32hex&gt;.txt naming. */
    private fun fileForUndashed(uuid: UUID) =
        File(dataFolder, "${uuid.toString().replace("-", "")}.json")

    fun startAutoSave(plugin: Plugin, intervalTicks: Long = 20L * 60 * 5) {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { saveDirty() }, intervalTicks, intervalTicks)
    }

    private companion object {
        const val CLOSE_TIMEOUT_SECONDS = 20L
    }
}
