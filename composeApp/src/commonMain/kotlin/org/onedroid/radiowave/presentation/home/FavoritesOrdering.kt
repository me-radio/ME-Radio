package org.onedroid.radiowave.presentation.home

import org.onedroid.radiowave.domain.Radio

/**
 * Orders [favorites] by their position in [catalog] (the all-stations
 * order) instead of the order they were added in. Favorites that are not
 * in the catalog keep their relative saved order, after catalog favorites.
 * Sorting is stable, so equal keys preserve the input order.
 */
internal fun sortFavoritesByCatalogOrder(
    favorites: List<Radio>,
    catalog: List<Radio>
): List<Radio> {
    if (favorites.size < 2 || catalog.isEmpty()) return favorites
    val catalogIndex = HashMap<String, Int>(catalog.size)
    catalog.forEachIndexed { index, station ->
        if (station.id !in catalogIndex) catalogIndex[station.id] = index
    }
    return favorites.sortedBy { catalogIndex[it.id] ?: Int.MAX_VALUE }
}
