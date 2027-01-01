package org.onedroid.radiowave.presentation.home

import org.onedroid.radiowave.domain.Radio
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoritesOrderingTest {

    private fun radio(id: String) = Radio(
        id = id,
        name = id,
        url = "https://example.com/$id",
        urlResolved = null,
        homepage = null,
        imgUrl = null,
        tags = null,
        country = null,
        state = null,
        iso = null,
        language = null,
        codec = null,
        bitrate = null,
        hls = null,
        voteCount = null,
        clickCount = null,
        sslError = null,
        geoLat = null,
        geoLong = null,
        hasExtendedInfo = null
    )

    @Test
    fun favoritesFollowCatalogOrderNotAddedOrder() {
        val catalog = listOf(radio("a"), radio("b"), radio("c"), radio("d"))
        // Added in reverse catalog order.
        val favorites = listOf(radio("d"), radio("b"), radio("a"))

        val sorted = sortFavoritesByCatalogOrder(favorites, catalog)

        assertEquals(listOf("a", "b", "d"), sorted.map { it.id })
    }

    @Test
    fun favoritesMissingFromCatalogKeepSavedOrderAfterCatalogOnes() {
        val catalog = listOf(radio("a"), radio("b"))
        val favorites = listOf(radio("x"), radio("b"), radio("y"), radio("a"))

        val sorted = sortFavoritesByCatalogOrder(favorites, catalog)

        assertEquals(listOf("a", "b", "x", "y"), sorted.map { it.id })
    }

    @Test
    fun emptyCatalogKeepsSavedOrder() {
        val favorites = listOf(radio("b"), radio("a"))

        val sorted = sortFavoritesByCatalogOrder(favorites, emptyList())

        assertEquals(listOf("b", "a"), sorted.map { it.id })
    }
}
