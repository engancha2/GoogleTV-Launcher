package com.mappscreen.tvlauncher.apps

/**
 * Resolves the "source" of an apps section of a template:
 *  - favorites          the user's favorites, in their order
 *  - all                every visible app
 *  - others             every visible app that is not a favorite
 *  - category:a,b       apps in those categories (games, video, music, photos, social,
 *                       news, maps, productivity, other)
 */
object AppLists {
    const val FAVORITES = "favorites"

    fun resolve(source: String, all: List<AppEntry>, prefs: LauncherPrefs): List<AppEntry> {
        val hidden = prefs.hidden
        val visible = all.filter { it.key !in hidden }
        val src = source.trim().lowercase()
        return when {
            src == FAVORITES -> {
                val byKey = visible.associateBy { it.key }
                prefs.favorites.mapNotNull { byKey[it] }
            }
            src == "others" -> {
                val favs = prefs.favorites.toSet()
                ordered(visible.filter { it.key !in favs }, prefs.order)
            }
            src.startsWith("category:") -> {
                val cats = src.removePrefix("category:").split(',')
                    .mapNotNull { AppCategory.of(it.trim()) }.toSet()
                ordered(visible.filter { it.category in cats }, prefs.order)
            }
            else -> ordered(visible, prefs.order)
        }
    }

    /** Custom order first; apps never ordered keep alphabetical order at the end. */
    fun ordered(list: List<AppEntry>, order: List<String>): List<AppEntry> {
        if (order.isEmpty()) return list
        val idx = HashMap<String, Int>(order.size)
        order.forEachIndexed { i, k -> idx.putIfAbsent(k, i) }
        return list.sortedWith(compareBy { idx[it.key] ?: Int.MAX_VALUE })
    }

    /**
     * Saves the new order of one section into the global order, keeping the relative position
     * of every app that is not in that section.
     */
    fun saveSectionOrder(sectionKeys: List<String>, all: List<AppEntry>, prefs: LauncherPrefs) {
        val global = ordered(all, prefs.order).map { it.key }.toMutableList()
        val members = sectionKeys.toSet()
        val positions = global.indices.filter { global[it] in members }
        val inGlobal = sectionKeys.filter { it in global }
        if (positions.size != inGlobal.size) return
        positions.forEachIndexed { i, p -> global[p] = inGlobal[i] }
        prefs.order = global
    }

    fun saveFavoritesOrder(visibleKeys: List<String>, prefs: LauncherPrefs) {
        val rest = prefs.favorites.filter { it !in visibleKeys }
        prefs.favorites = visibleKeys + rest
    }
}
