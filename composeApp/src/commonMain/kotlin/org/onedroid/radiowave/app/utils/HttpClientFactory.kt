package org.onedroid.radiowave.app.utils

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object HttpClientFactory {
    fun create(engine: HttpClientEngine): HttpClient {
        return HttpClient(engine) {
            install(ContentNegotiation) {
                json(
                    json = Json {
                        ignoreUnknownKeys = true
                    }
                )
            }
            install(HttpTimeout) {
                socketTimeoutMillis = 20_000L
                requestTimeoutMillis = 20_000L
            }
            // Never follow an HTTPS -> HTTP redirect downgrade. Catalog,
            // Maspero and news endpoints are all HTTPS; a downgrade would
            // expose the request (and any signed URLs) in cleartext.
            install(HttpRedirect) {
                allowHttpsDowngrade = false
            }
            install(HttpCache)
            defaultRequest {
                contentType(ContentType.Application.Json)
            }
        }
    }
}
