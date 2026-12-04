package dev.slne.surf.core.core.client.friends

import java.time.OffsetDateTime

/** What [planReconciliation] found: the list entries to remove and the stored ones to add. */
data class ReconciliationPlan<T>(val remove: Set<T>, val add: List<T>)

/**
 * How to bring the synchronized list [listed] in line with the database rows [stored] without
 * clearing it, so the other servers keep seeing every entry while a server starts.
 *
 * [listed] must be read before [stored]: writers store a row before they add it to the list, so an
 * entry listed earlier but no longer stored was deleted and is removed. A stored row that is not
 * listed may be an add still in flight; it is only added when it was created before [addBefore].
 * Entries listed more than once (left by older versions) are removed and the stored row is added
 * once.
 */
fun <T : Any, K : Any> planReconciliation(
    listed: List<T>,
    stored: List<T>,
    key: (T) -> K,
    createdAt: (T) -> OffsetDateTime,
    addBefore: OffsetDateTime,
): ReconciliationPlan<T> {
    val listedCounts = listed.groupingBy(key).eachCount()
    val duplicated = listedCounts.filterValues { it > 1 }.keys
    val storedKeys = stored.mapTo(HashSet(), key)

    val remove = listed.filterTo(LinkedHashSet()) { key(it) !in storedKeys || key(it) in duplicated }
    val add = stored.filter {
        val k = key(it)
        k in duplicated || (k !in listedCounts && createdAt(it).isBefore(addBefore))
    }

    return ReconciliationPlan(remove, add)
}
