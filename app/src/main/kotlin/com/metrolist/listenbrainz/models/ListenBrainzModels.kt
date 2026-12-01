package com.metrolist.listenbrainz.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ListenBrainzSubmission(
    @SerialName("listen_type")
    val listenType: String,
    val payload: List<ListenBrainzPayload>,
)

@Serializable
data class ListenBrainzPayload(
    @SerialName("listened_at")
    val listenedAt: Long? = null,
    @SerialName("track_metadata")
    val trackMetadata: ListenBrainzTrackMetadata,
)

@Serializable
data class ListenBrainzTrackMetadata(
    @SerialName("artist_name")
    val artistName: String,
    @SerialName("track_name")
    val trackName: String,
    @SerialName("release_name")
    val releaseName: String? = null,
    @SerialName("additional_info")
    val additionalInfo: ListenBrainzAdditionalInfo? = null,
)

@Serializable
data class ListenBrainzAdditionalInfo(
    @SerialName("duration_ms")
    val durationMs: Long? = null,
)

@Serializable
data class ListenBrainzTokenValidation(
    val valid: Boolean = false,
    val message: String? = null,
    @SerialName("user_name")
    val userName: String? = null,
)
