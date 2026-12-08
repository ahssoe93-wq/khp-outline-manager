package com.khp.outline.manager.domain

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** One sellable preset: months, GB, price in Ks. v1.0.3. */
data class KeyPreset(val months: Int, val gb: Long, val priceKs: Long) {
    /**
     * v1.0.4: expiry keeps the ISSUE time of day (the time the key is
     * issued), months later — NOT 23:59. A key issued at 14:26 expires at
     * 14:26 on the expiry date.
     */
    fun expiryEpochMs(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, months)
        }
        return cal.timeInMillis
    }
}

object KeyPresets {
    /** His KHP presets: 1M 400GB 4,000 Ks / 2M 1000GB 7,000 Ks / 3M 1500GB 10,000 Ks. */
    val DEFAULTS = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

    private const val PREFS = "khp_prefs"
    private const val KEY = "key_presets"

    /** Serialise; empty list serialises as "[]" (never null). */
    fun toJson(presets: List<KeyPreset>): String {
        val arr = JSONArray()
        for (p in presets) {
            arr.put(JSONObject().apply {
                put("months", p.months)
                put("gb", p.gb)
                put("priceKs", p.priceKs)
            })
        }
        return arr.toString()
    }

    /** Parse stored JSON. Returns null when the text is invalid or any row is
     * nonsensical (months/gb <= 0, price < 0); callers fall back to DEFAULTS. */
    fun fromJson(json: String): List<KeyPreset>? {
        return try {
            val arr = JSONArray(json)
            if (arr.length() == 0) return null
            val out = mutableListOf<KeyPreset>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val months = o.getInt("months")
                val gb = o.getLong("gb")
                val priceKs = o.getLong("priceKs")
                if (months <= 0 || gb <= 0 || priceKs < 0) return null
                out += KeyPreset(months, gb, priceKs)
            }
            out
        } catch (e: Exception) {
            null
        }
    }

    fun load(context: Context): List<KeyPreset> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return DEFAULTS
        return fromJson(raw) ?: DEFAULTS
    }

    fun save(context: Context, presets: List<KeyPreset>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, toJson(presets)).apply()
    }
}
