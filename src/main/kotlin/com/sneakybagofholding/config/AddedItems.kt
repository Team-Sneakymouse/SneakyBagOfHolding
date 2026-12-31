package com.sneakybagofholding.config

/**
 * Items the bag takes on every server without an entry in the server's own config.
 *
 * Each goes at the end of its category with the default capacity. An entry in the config wins, so a server can
 * still give one its own capacity or look.
 */
object AddedItems {

    /** Item id to category id. */
    val CATEGORIES: Map<String, String> = mapOf(
        // SneakySneakymon's Red Gem, thrown at wild Sneakymon
        "item-sneakymon-gem" to "other",
    )

    /**
     * The items to add to [configured]. One whose category the server doesn't have is left out: no page would show it.
     */
    fun missing(configured: Set<String>, categories: Set<String>, defaultCapacity: Int): Map<String, ItemDefinition> =
        CATEGORIES.filter { (id, category) -> id !in configured && category in categories }
            .mapValues { (id, category) -> ItemDefinition(id, listOf(category), defaultCapacity, display = null) }
}
