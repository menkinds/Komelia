package snd.komelia.bookmarks

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The Komga server is too old to have the client settings api */
class BookmarksUnsupportedException : RuntimeException("Komga server does not support client settings")

interface BookmarkApi {
    suspend fun getAll(): List<PageBookmark>
    suspend fun add(bookmark: PageBookmark)
    suspend fun remove(bookmarks: List<PageBookmark>)
}

/**
 * Keeps bookmarks in the per user client settings of the Komga server.
 * One key per bookmark: devices never overwrite the bookmarks of each other.
 * [ktor] has to be configured with the server url and authentication, and to throw on error status.
 */
class KomgaBookmarkApi(private val ktor: HttpClient) : BookmarkApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun getAll(): List<PageBookmark> = supported {
        ktor.get("$SETTINGS_PATH/list").body<Map<String, ClientSetting>>()
            .filterKeys { it.startsWith(KEY_PREFIX) }
            .values
            // skip entries that this version can't read
            .mapNotNull { runCatching { json.decodeFromString<PageBookmark>(it.value) }.getOrNull() }
    }

    override suspend fun add(bookmark: PageBookmark) = supported {
        ktor.patch(SETTINGS_PATH) {
            contentType(ContentType.Application.Json)
            setBody(mapOf(bookmark.settingKey() to ClientSetting(json.encodeToString(bookmark))))
        }
        Unit
    }

    override suspend fun remove(bookmarks: List<PageBookmark>) = supported {
        ktor.delete(SETTINGS_PATH) {
            contentType(ContentType.Application.Json)
            setBody(bookmarks.map { it.settingKey() })
        }
        Unit
    }

    private suspend fun <T> supported(block: suspend () -> T): T = try {
        block()
    } catch (e: ClientRequestException) {
        if (e.response.status in unsupportedStatus) throw BookmarksUnsupportedException()
        throw e
    }

    /** Komga only accepts lowercase keys */
    private fun PageBookmark.settingKey() = "$KEY_PREFIX${bookId.lowercase()}.$page"

    @Serializable
    private data class ClientSetting(val value: String)

    private companion object {
        const val SETTINGS_PATH = "api/v1/client-settings/user"
        const val KEY_PREFIX = "pages.bookmark."
        val unsupportedStatus = setOf(HttpStatusCode.NotFound, HttpStatusCode.MethodNotAllowed)
    }
}
