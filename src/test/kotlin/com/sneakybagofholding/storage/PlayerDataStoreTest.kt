package com.sneakybagofholding.storage

import com.sneakyutils.util.io.AtomicFiles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.logging.Logger

class PlayerDataStoreTest {

    @TempDir
    lateinit var folder: File

    private val uuid = UUID.randomUUID()
    private val file get() = File(folder, "$uuid.json")

    private fun store(write: (Path, String) -> Unit = AtomicFiles::writeUtf8) =
        PlayerDataStore(folder, Logger.getAnonymousLogger().apply { useParentHandlers = false }, write)

    private fun PlayerDataStore.put(amount: Int) {
        get(uuid).setStored(APPLE, amount)
        markDirty(uuid)
    }

    private fun storedOnDisk() = store().get(uuid).getStored(APPLE)

    @Test
    fun savesAndLoads() {
        store().apply { put(5) }.close()
        assertEquals(5, storedOnDisk())
    }

    @Test
    fun changeWhileAnAutosaveIsWritingIsSavedOnQuit() {
        val writing = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val store = store { path, json ->
            writing.countDown()
            resume.await()
            AtomicFiles.writeUtf8(path, json)
        }
        store.put(5)
        store.saveDirty()
        writing.await()
        store.put(3)
        store.unload(uuid)
        assertEquals(3, store.get(uuid).getStored(APPLE), "a rejoin before the write is done sees the newest bag")
        resume.countDown()
        store.close()
        assertEquals(3, storedOnDisk())
    }

    @Test
    fun failedWriteIsTriedAgainAfterThePlayerLeft() {
        var broken = true
        val store = store { path, json ->
            if (broken) throw IOException("disk full")
            AtomicFiles.writeUtf8(path, json)
        }
        store.put(5)
        store.unload(uuid)
        assertEquals(5, store.get(uuid).getStored(APPLE))
        broken = false
        store.close()
        assertEquals(5, storedOnDisk())
    }

    @Test
    fun damagedFileIsKeptWhenTheNewBagIsSaved() {
        for (damaged in listOf("", "{\"stored\": {\"item-app")) {
            folder.listFiles()!!.forEach { it.delete() }
            file.writeText(damaged)
            val store = store()
            assertEquals(0, store.get(uuid).getStored(APPLE))
            assertTrue(store.canSave(uuid))
            store.put(2)
            store.close()
            assertEquals(2, storedOnDisk())
            assertEquals(damaged, folder.listFiles()!!.single { ".damaged-" in it.name }.readText())
        }
    }

    @Test
    fun damagedFileDoesNotBringBackAnOlderMigratedBag() {
        File(folder, "${uuid.toString().replace("-", "")}.json").writeText("{\"stored\": {\"$APPLE\": 50}}")
        file.writeText("")
        store().apply { get(uuid) }.close()
        assertEquals(0, storedOnDisk())
    }

    @Test
    fun fileThatCannotBeReadIsLeftAlone() {
        file.mkdirs() // reading a directory fails with an IOException
        val writes = mutableListOf<String>()
        val store = store { _, json -> writes += json }
        assertFalse(store.canSave(uuid))
        store.put(2)
        store.saveDirty()
        store.unload(uuid)
        store.close()
        assertEquals(emptyList<String>(), writes)
        assertTrue(file.isDirectory)
    }

    /** Files as the versions before the save thread wrote them, with and without a global capacity and dashes in the name. */
    @Test
    fun bagsSavedByOlderVersionsStillLoadAndKeepEverything() {
        val body = """
            "stored": {
              "item-acorn": 106,
              "$APPLE": 7
            },
            "autopickup": {
              "item-acorn": true
            },
            "itemCapacity": {
              "item-acorn": 500
            },
            "categoryCapacity": {
              "food": 64
            }"""
        val undashed = File(folder, "${uuid.toString().replace("-", "")}.json")
        for (old in listOf(file, undashed)) for (global in listOf(null, 32)) {
            folder.listFiles()!!.forEach { it.delete() }
            old.writeText("{$body${if (global == null) "" else ",\n\"globalCapacity\": $global"}\n}")
            val expected = PlayerData(
                mutableMapOf("item-acorn" to 106, APPLE to 7), mutableMapOf("item-acorn" to true),
                mutableMapOf("item-acorn" to 500), mutableMapOf("food" to 64), global,
            )
            store().apply {
                assertEquals(expected, get(uuid))
                markDirty(uuid)
            }.close()
            assertEquals(expected, store().get(uuid))
        }
    }

    private companion object {
        const val APPLE = "item-apple"
    }
}
