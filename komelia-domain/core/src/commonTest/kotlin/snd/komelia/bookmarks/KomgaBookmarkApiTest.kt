package snd.komelia.bookmarks

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KomgaBookmarkApiTest {
    // copied from ClientSettingsController of Komga
    private val komgaKeyRegex = Regex("""^[a-z](?:[a-z0-9_-]*[a-z0-9])*(?:\.[a-z0-9](?:[a-z0-9_-]*[a-z0-9])*)*$""")
    private val bookmark = PageBookmark("0A1BCDEFGHJKM", 12, "L1", "シリーズ", "第01巻 \"x\"", 100)

    private fun api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        KomgaBookmarkApi(HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            expectSuccess = true
        })

    @Test
    fun savedBookmarkIsReadBackAndOtherSettingsAreIgnored() = runTest {
        var saved = ""
        val api = api { request ->
            if (request.method == HttpMethod.Patch) {
                assertEquals("/api/v1/client-settings/user", request.url.encodedPath)
                saved = request.body.toByteArray().decodeToString()
                respond("", HttpStatusCode.NoContent)
            } else {
                assertEquals("/api/v1/client-settings/user/list", request.url.encodedPath)
                val others = """"webui.theme":{"value":"dark"},"pages.bookmark.broken.1":{"value":"?"},"""
                respond(
                    "{" + others + saved.removePrefix("{"),
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }
        api.add(bookmark)
        val key = Json.parseToJsonElement(saved).jsonObject.keys.single()
        assertTrue(komgaKeyRegex.matches(key), key)
        assertEquals(listOf(bookmark), api.getAll())
    }

    @Test
    fun removeSendsKeys() = runTest {
        val api = api { request ->
            assertEquals(HttpMethod.Delete, request.method)
            assertEquals("""["pages.bookmark.0a1bcdefghjkm.12"]""", request.body.toByteArray().decodeToString())
            respond("", HttpStatusCode.NoContent)
        }
        api.remove(listOf(bookmark))
    }

    @Test
    fun oldServerIsReportedAsUnsupported() = runTest {
        val api = api { respond("", HttpStatusCode.NotFound) }
        assertFailsWith<BookmarksUnsupportedException> { api.getAll() }
    }
}
