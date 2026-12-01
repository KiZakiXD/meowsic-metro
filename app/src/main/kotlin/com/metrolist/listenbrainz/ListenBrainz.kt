package com.metrolist.listenbrainz

import com.metrolist.listenbrainz.models.ListenBrainzAdditionalInfo
import com.metrolist.listenbrainz.models.ListenBrainzPayload
import com.metrolist.listenbrainz.models.ListenBrainzSubmission
import com.metrolist.listenbrainz.models.ListenBrainzTokenValidation
import com.metrolist.listenbrainz.models.ListenBrainzTrackMetadata
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object ListenBrainz {
    const val API_BASE_URL = "https://api.listenbrainz.org/1/"

    var userToken: String? = null

    private val json = Json {
        explicitNulls = false
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(json)
            }
            defaultRequest { url(API_BASE_URL) }
            expectSuccess = false
        }
    }

    class ListenBrainzException(
        val statusCode: Int,
        override val message: String,
    ) : Exception(message) {
        override fun toString(): String = "ListenBrainzException(code=$statusCode, message=$message)"
    }

    suspend fun validateToken(token: String = userToken.orEmpty()): Result<ListenBrainzTokenValidation> =
        runCatching {
            val normalizedToken = token.trim()
            require(normalizedToken.isNotBlank()) { "ListenBrainz token is blank" }

            val response = client.get("validate-token") {
                header(HttpHeaders.Authorization, "Token $normalizedToken")
            }
            if (!response.status.isSuccess()) {
                throw ListenBrainzException(response.status.value, response.bodyAsText())
            }

            response.body<ListenBrainzTokenValidation>().also { validation ->
                if (!validation.valid) {
                    throw ListenBrainzException(
                        response.status.value,
                        validation.message ?: "Invalid ListenBrainz token",
                    )
                }
            }
        }

    suspend fun updateNowPlaying(
        artist: String,
        track: String,
        album: String? = null,
        durationMs: Long? = null,
    ): Result<Unit> = submitListen(
        listenType = "playing_now",
        artist = artist,
        track = track,
        album = album,
        durationMs = durationMs,
        listenedAt = null,
    )

    suspend fun scrobble(
        artist: String,
        track: String,
        timestamp: Long,
        album: String? = null,
        durationMs: Long? = null,
    ): Result<Unit> = submitListen(
        listenType = "single",
        artist = artist,
        track = track,
        album = album,
        durationMs = durationMs,
        listenedAt = timestamp,
    )

    private suspend fun submitListen(
        listenType: String,
        artist: String,
        track: String,
        album: String?,
        durationMs: Long?,
        listenedAt: Long?,
    ): Result<Unit> = runCatching {
        val token = userToken?.trim().orEmpty()
        require(token.isNotBlank()) { "ListenBrainz token is blank" }

        val submission = ListenBrainzSubmission(
            listenType = listenType,
            payload = listOf(
                ListenBrainzPayload(
                    listenedAt = listenedAt,
                    trackMetadata = ListenBrainzTrackMetadata(
                        artistName = artist,
                        trackName = track,
                        releaseName = album?.takeIf { it.isNotBlank() },
                        additionalInfo = durationMs
                            ?.takeIf { it > 0 }
                            ?.let { ListenBrainzAdditionalInfo(durationMs = it) },
                    ),
                ),
            ),
        )

        val response = client.post("submit-listens") {
            header(HttpHeaders.Authorization, "Token $token")
            contentType(ContentType.Application.Json)
            setBody(submission)
        }
        if (!response.status.isSuccess()) {
            throw ListenBrainzException(response.status.value, response.bodyAsText())
        }
    }
}
