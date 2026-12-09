package com.khp.outline.manager.domain

/**
 * v1.0.15 (item 12): is this key name already used on the server?
 * Check only — the caller decides whether to warn or block.
 *
 * Names are compared PLAIN ([plainKeyName] strips any `_Exp_...`
 * suffix, so "FOK-SG_Exp_9_3_2027" matches "FOK-SG"), trimmed, and
 * case-insensitive. A blank name is never a duplicate (Add key falls
 * back to the auto name for a blank name).
 */
fun isDuplicateKeyName(name: String, existingNames: List<String>): Boolean {
    val plain = plainKeyName(name).trim()
    if (plain.isEmpty()) return false
    return existingNames.any { plainKeyName(it).trim().equals(plain, ignoreCase = true) }
}
