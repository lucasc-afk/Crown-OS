package com.nuvio.tv.crownos

import android.content.Context

/**
 * Persists the user's ordered list of pinned home screen app shortcuts in SharedPreferences.
 */
object CrownShortcutsStore {
    private const val PREFS_NAME = "crownos_pinned_shortcuts"
    private const val KEY_PACKAGES = "pinned_packages_v1"

    fun load(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PACKAGES, "")
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun save(context: Context, packages: List<String>) {
        val serialized = packages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PACKAGES, serialized)
            .apply()
    }

    fun toggle(context: Context, packageName: String): List<String> {
        val current = load(context).toMutableList()
        if (current.contains(packageName)) {
            current.remove(packageName)
        } else {
            current.add(packageName)
        }
        save(context, current)
        return current
    }

    fun remove(context: Context, packageName: String): List<String> {
        val current = load(context).toMutableList()
        current.remove(packageName)
        save(context, current)
        return current
    }

    fun move(context: Context, packageName: String, delta: Int): List<String> {
        val current = load(context).toMutableList()
        val idx = current.indexOf(packageName)
        if (idx < 0) return current
        val target = (idx + delta).coerceIn(0, current.lastIndex)
        if (target == idx) return current
        val item = current.removeAt(idx)
        current.add(target, item)
        save(context, current)
        return current
    }
}
