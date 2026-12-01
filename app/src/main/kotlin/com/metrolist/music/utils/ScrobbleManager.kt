/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import com.metrolist.lastfm.LastFM
import com.metrolist.listenbrainz.ListenBrainz
import com.metrolist.music.models.MediaMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.min

class ScrobbleManager(
    private val scope: CoroutineScope,
    var minSongDuration: Int = 30,
    var scrobbleDelayPercent: Float = 0.5f,
    var scrobbleDelaySeconds: Int = 50
) {
    private var scrobbleJob: Job? = null
    private var scrobbleRemainingMillis: Long = 0L
    private var scrobbleTimerStartedAt: Long = 0L
    private var songStartedAt: Long = 0L
    private var songStarted = false
    private var currentDurationMs: Long? = null
    var useLastFM = true
    var useListenBrainz = false
    var useNowPlaying = true
    var useListenBrainzNowPlaying = false

    fun destroy() {
        scrobbleJob?.cancel()
        scrobbleRemainingMillis = 0L
        scrobbleTimerStartedAt = 0L
        songStartedAt = 0L
        songStarted = false
        currentDurationMs = null
    }

    fun onSongStart(metadata: MediaMetadata?, duration: Long? = null) {
        if (metadata == null) return
        songStartedAt = System.currentTimeMillis() / 1000
        songStarted = true
        currentDurationMs = duration?.takeIf { it > 0 }
            ?: metadata.duration.takeIf { it > 0 }?.toLong()?.times(1000)
        startScrobbleTimer(metadata, duration)
        if ((useLastFM && useNowPlaying) || (useListenBrainz && useListenBrainzNowPlaying)) {
            updateNowPlaying(metadata)
        }
    }

    fun onSongResume(metadata: MediaMetadata) {
        resumeScrobbleTimer(metadata)
    }

    fun onSongPause() {
        pauseScrobbleTimer()
    }

    fun onSongStop() {
        stopScrobbleTimer()
        songStarted = false
    }

    private fun startScrobbleTimer(metadata: MediaMetadata, duration: Long? = null) {
        scrobbleJob?.cancel()
        val duration = duration?.toInt()?.div(1000) ?: metadata.duration

        if (duration <= minSongDuration) return

        val threshold = duration * 1000L * scrobbleDelayPercent
        scrobbleRemainingMillis = min(threshold.toLong(), scrobbleDelaySeconds * 1000L)

        if (scrobbleRemainingMillis <= 0) {
            scrobbleSong(metadata)
            return
        }
        scrobbleTimerStartedAt = System.currentTimeMillis()
        scrobbleJob = scope.launch {
            delay(scrobbleRemainingMillis)
            scrobbleSong(metadata)
            scrobbleJob = null
        }
    }

    private fun pauseScrobbleTimer() {
        scrobbleJob?.cancel()
        if (scrobbleTimerStartedAt != 0L) {
            val elapsed = System.currentTimeMillis() - scrobbleTimerStartedAt
            scrobbleRemainingMillis -= elapsed
            if (scrobbleRemainingMillis < 0) scrobbleRemainingMillis = 0
            scrobbleTimerStartedAt = 0L
        } else {
        }
    }

    private fun resumeScrobbleTimer(metadata: MediaMetadata) {
        if (scrobbleRemainingMillis <= 0) return
        scrobbleJob?.cancel()
        scrobbleTimerStartedAt = System.currentTimeMillis()
        scrobbleJob = scope.launch {
            delay(scrobbleRemainingMillis)
            scrobbleSong(metadata)
            scrobbleJob = null
        }
    }

    private fun stopScrobbleTimer() {
        scrobbleJob?.cancel()
        scrobbleJob = null
        scrobbleRemainingMillis = 0
    }

    private fun scrobbleSong(metadata: MediaMetadata) {
        val artist = metadata.artists.joinToString { it.name }
        val album = metadata.album?.title
        if (useLastFM) {
            scope.launch {
                LastFM.scrobble(
                    artist = artist,
                    track = metadata.title,
                    duration = metadata.duration,
                    timestamp = songStartedAt,
                    album = album,
                )
            }
        }
        if (useListenBrainz) {
            scope.launch {
                ListenBrainz.scrobble(
                    artist = artist,
                    track = metadata.title,
                    timestamp = songStartedAt,
                    album = album,
                    durationMs = currentDurationMs,
                ).onFailure { exception ->
                    Timber.tag("ListenBrainz").e(exception, "Failed to submit listen")
                }
            }
        }
    }

    private fun updateNowPlaying(metadata: MediaMetadata) {
        val artist = metadata.artists.joinToString { it.name }
        val album = metadata.album?.title
        if (useLastFM && useNowPlaying) {
            scope.launch {
                LastFM.updateNowPlaying(
                    artist = artist,
                    track = metadata.title,
                    album = album,
                    duration = metadata.duration
                )
            }
        }
        if (useListenBrainz && useListenBrainzNowPlaying) {
            scope.launch {
                ListenBrainz.updateNowPlaying(
                    artist = artist,
                    track = metadata.title,
                    album = album,
                    durationMs = currentDurationMs,
                ).onFailure { exception ->
                    Timber.tag("ListenBrainz").e(exception, "Failed to submit playing_now")
                }
            }
        }
    }

    fun onPlayerStateChanged(isPlaying: Boolean, metadata: MediaMetadata?, duration: Long? = null) {
        if (metadata == null) return
        if (isPlaying) {
            if (!songStarted) {
                onSongStart(metadata, duration)
            } else {
                onSongResume(metadata)
            }
        } else {
            onSongPause()
        }
    }
}
