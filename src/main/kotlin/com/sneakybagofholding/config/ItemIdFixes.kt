package com.sneakybagofholding.config

/**
 * Hard-coded fixes for bag item ids in server configs that don't match a real magic item.
 *
 * - [RENAMED]: old config ids that name no magic item (so the bag showed them as plain paper)
 *   mapped to the real item id. If the config already lists the real id, the old entry is dropped
 *   so the item shows only once.
 * - [HIDDEN]: ids that duplicate another entry and that players never get.
 * - [ADDED]: items every bag holds even when the server's config doesn't list them.
 */
object ItemIdFixes {

    val RENAMED: Map<String, String> = mapOf(
        "food-goattownstew" to "item-goattownstew",
        "food-grovestew" to "item-grovestew",
        "food-cheesesoup" to "item-cheesesoup",
        "food-bloodsoup" to "item-bloodsoup",
        "food-burntmuk" to "item-burntmuk",
    )

    /** "muk Pie": a valueless copy of Muk Pie that nothing hands out. */
    val HIDDEN: Set<String> = setOf("item-mukpiebroken")

    /**
     * Item id to its categories. A config entry with the same id wins.
     * SneakyBags' Bag Expander: SneakyChristmas puts 5 of them in every player's bag.
     */
    val ADDED: Map<String, List<String>> = mapOf("item-bagexpander" to listOf("other"))

    /**
     * Applies [RENAMED] and [HIDDEN] to config item ids, keeping config order.
     * @return pairs of (config id, final id) for the entries to load
     */
    fun apply(configIds: Collection<String>): List<Pair<String, String>> {
        val present = configIds.toSet()
        val seen = mutableSetOf<String>()
        val result = mutableListOf<Pair<String, String>>()
        for (id in configIds) {
            if (id in HIDDEN) continue
            val target = RENAMED[id]
            if (target != null && target in present) continue
            val finalId = target ?: id
            if (seen.add(finalId)) result += id to finalId
        }
        return result
    }

    /**
     * Moves stored amounts and autopickup flags from renamed ids onto their real ids.
     * Maps are nullable because Gson can leave a missing field null despite the Kotlin type.
     */
    fun migrate(stored: MutableMap<String, Int>?, autopickup: MutableMap<String, Boolean>?): Boolean {
        var changed = false
        for ((old, new) in RENAMED) {
            stored?.remove(old)?.let { amount ->
                if (amount > 0) stored[new] = (stored[new] ?: 0) + amount
                changed = true
            }
            autopickup?.remove(old)?.let { enabled ->
                if (enabled) autopickup[new] = true
                changed = true
            }
        }
        return changed
    }
}
