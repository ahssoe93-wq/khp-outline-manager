package com.khp.outline.manager.domain

/**
 * v1.0.16 (Phase 2, item 4): bulk key creation — many keys at once
 * from a pasted list of names, one preset for all of them. Pure /
 * unit-testable; the ViewModel does the network creates, one per name,
 * and a single refresh at the end.
 */

/** Split pasted text into names: one per line, trimmed, blanks dropped, de-duplicated (case-insensitive, first spelling wins). */
fun parseBulkNames(text: String): List<String> =
    text.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }

/** The bulk plan: names to create, and names skipped because they already exist on the server. */
data class BulkCreatePlan(
    val toCreate: List<String>,
    val skipped: List<String>,
)

/**
 * Split [names] (already parsed by [parseBulkNames]) into create vs
 * skip. A name is skipped when it already exists on the server — the
 * same plain, case-insensitive check as single-key creation
 * ([isDuplicateKeyName]) — or when it duplicates an earlier name in
 * the same list. Order is preserved.
 */
fun planBulkCreate(names: List<String>, existingNames: List<String>): BulkCreatePlan {
    val toCreate = mutableListOf<String>()
    val skipped = mutableListOf<String>()
    for (name in names) {
        if (isDuplicateKeyName(name, existingNames) || isDuplicateKeyName(name, toCreate)) {
            skipped += name
        } else {
            toCreate += name
        }
    }
    return BulkCreatePlan(toCreate, skipped)
}

/** The bulk run's outcome: how many keys were created, which names were skipped as duplicates, which failed (network/server error). */
data class BulkCreateResult(
    val created: Int,
    val skipped: List<String>,
    val failed: List<String> = emptyList(),
)
