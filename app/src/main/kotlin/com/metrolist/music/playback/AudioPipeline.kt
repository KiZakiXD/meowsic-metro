/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import kotlin.math.roundToInt

/**
 * The selected audio track format reported by the player itself. This is the
 * encoded source format, not a decoded/output format inferred from it.
 */
fun Player.currentAudioFormat(): Format? {
    val tracks = currentTracks
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        for (index in 0 until group.length) {
            if (group.isTrackSelected(index)) {
                return group.getTrackFormat(index)
            }
        }
    }
    return null
}

fun Format.audioCodecLabel(): String {
    val codec = codecs?.lowercase().orEmpty()
    val mime = sampleMimeType?.lowercase().orEmpty()
    return when {
        "opus" in codec -> "Opus"
        "mp4a" in codec || "aac" in codec -> "AAC"
        "vorbis" in codec -> "Vorbis"
        "flac" in codec -> "FLAC"
        "mp3" in codec || mime == "audio/mpeg" -> "MP3"
        codec.isNotBlank() -> codec.substringBefore('.').uppercase()
        mime == "audio/webm" -> "WebM audio"
        mime == "audio/mp4" -> "MP4 audio"
        mime.isNotBlank() -> mime.substringAfter('/').uppercase()
        else -> "Unknown"
    }
}

fun Format.audioContainerLabel(): String? =
    when (sampleMimeType?.lowercase() ?: containerMimeType?.lowercase()) {
        "audio/webm", "video/webm" -> "WebM"
        "audio/mp4", "video/mp4" -> "MP4"
        "audio/ogg" -> "Ogg"
        "audio/mpeg" -> "MP3"
        "audio/flac" -> "FLAC"
        else -> null
    }

fun Format.audioBitrateBps(): Int? =
    when {
        averageBitrate > 0 -> averageBitrate
        peakBitrate > 0 -> peakBitrate
        else -> null
    }

fun Format.audioFormatLabel(): String {
    val codec = audioCodecLabel()
    val container = audioContainerLabel()
    return if (container != null && !codec.equals(container, ignoreCase = true)) {
        "$codec · $container"
    } else {
        codec
    }
}

/** One-line source summary for the player, or null when the player has no format yet. */
fun Format.audioQualityLine(): String? {
    val bitrate = audioBitrateBps()?.let { "${(it / 1000f).roundToInt()} kbps" }
    return listOfNotNull(audioFormatLabel(), bitrate).joinToString(" · ").ifBlank { null }
}

data class AudioOutputDevice(
    val name: String,
    val typeLabel: String,
    val isBluetooth: Boolean,
    val isRoutedDevice: Boolean,
)

private val bluetoothOutputTypes = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_HEARING_AID,
)

fun AudioDeviceInfo.isBluetoothOutput(): Boolean = type in bluetoothOutputTypes

fun AudioDeviceInfo.audioTypeLabel(): String =
    when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Built-in earpiece"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in speaker"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_DOCK -> "Dock"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Analog line output"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Digital line output"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE headset"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE speaker"
        AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing aid"
        AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> "Remote submix"
        else -> "Audio output"
    }

private fun AudioDeviceInfo.toAudioOutputDevice(isRoutedDevice: Boolean): AudioOutputDevice =
    AudioOutputDevice(
        name = productName?.toString()?.trim()?.ifBlank { null } ?: audioTypeLabel(),
        typeLabel = audioTypeLabel(),
        isBluetooth = isBluetoothOutput(),
        isRoutedDevice = isRoutedDevice,
    )

/**
 * Best available current output from AudioManager. An active playback
 * configuration is treated as the routed device; otherwise connected sinks
 * are considered in routing-priority order and marked as not routed.
 */
fun AudioManager.currentAudioOutputDevice(): AudioOutputDevice? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val routed = runCatching {
            activePlaybackConfigurations
                .asReversed()
                .firstOrNull { config ->
                    config.audioAttributes.usage == android.media.AudioAttributes.USAGE_MEDIA
                }
                ?.audioDeviceInfo
        }.getOrNull()
        if (routed != null) return routed.toAudioOutputDevice(isRoutedDevice = true)
    }

    val devices = runCatching { getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
        .getOrDefault(emptyArray())
        .filter { it.isSink }

    val preferredTypes = listOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_DOCK,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    )

    val fallback = when {
        isBluetoothA2dpOn -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        isBluetoothScoOn -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        isWiredHeadsetOn -> devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        else -> preferredTypes.firstNotNullOfOrNull { preferredType ->
            devices.firstOrNull { it.type == preferredType }
        }
    }

    return fallback?.toAudioOutputDevice(isRoutedDevice = false)
}

fun AudioManager.systemOutputSampleRate(): Int? =
    runCatching { getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() }
        .getOrNull()
        ?.takeIf { it > 0 }
