package com.sneakybagofholding.capacity

import com.sneakyleveling.api.SneakyLevelingApi
import org.bukkit.Bukkit
import java.util.UUID

/**
 * SneakyLeveling's Mining Satchel perk (Mining 1a): room for more of every stone, ore and rock, per level. The rank is
 * the account's. Optional: without SneakyLeveling, or for someone who isn't online, it adds nothing.
 */
object MiningSatchel {
    /** As the perk's text in SneakyLeveling's `skills/mining.yml` says. */
    const val PER_LEVEL = 1000

    val ITEMS: Set<String> = setOf(
        "item-stone", "item-ore", "item-goldOre",
        "item-alestone", "item-cherryrock", "item-eggstone", "item-koboldrock", "item-moltenflow", "item-moonstone",
        "item-mossystone", "item-plumrock", "item-ramstone", "item-riverrock", "item-skipstone", "item-omegastone",
    )

    /** What [itemId] gets on top of its capacity. [rank] is only asked for an item the perk is about. */
    inline fun bonus(itemId: String, rank: () -> Int): Int =
        if (itemId in ITEMS) rank().coerceAtLeast(0) * PER_LEVEL else 0

    fun bonus(playerId: UUID, itemId: String): Int = bonus(itemId) { rank(playerId) }

    private fun rank(playerId: UUID): Int {
        if (!Bukkit.getPluginManager().isPluginEnabled("SneakyLeveling")) return 0
        val player = Bukkit.getPlayer(playerId) ?: return 0
        return try {
            SneakyLevelingApi.nodeRank(player, "mining", "mining_satchel")
        } catch (_: LinkageError) {
            0
        } catch (_: RuntimeException) {
            0
        }
    }
}
