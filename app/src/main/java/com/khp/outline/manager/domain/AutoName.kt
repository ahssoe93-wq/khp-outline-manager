package com.khp.outline.manager.domain

/**
 * One-tap key auto-naming: "Key 1", "Key 2", …
 *
 * N = max( largest numeric suffix among existing names matching `Key <n>`,
 *          largest numeric key id ) + 1.
 * Using the max of both avoids colliding with an existing "Key 5" when key
 * ids have already run past 5 (ids are not contiguous after deletes).
 */
object AutoName {

    private val KEY_NAME_REGEX = Regex("""^Key (\d+)$""")

    fun nextKeyName(existingNames: List<String>, existingIds: List<String>): String {
        val maxNameSuffix = existingNames.mapNotNull { name ->
            KEY_NAME_REGEX.matchEntire(name.trim())?.groupValues?.get(1)?.toLongOrNull()
        }.maxOrNull() ?: 0L
        val maxId = existingIds.mapNotNull { it.toLongOrNull() }.maxOrNull() ?: 0L
        return "Key ${maxOf(maxNameSuffix, maxId) + 1}"
    }

    /** Display fallback for a key whose server-side name is empty. */
    fun displayName(name: String, id: String): String =
        if (name.isBlank()) "Key $id" else name
}
