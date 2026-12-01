/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.settings

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.playback.audioBitrateBps
import com.metrolist.music.playback.audioFormatLabel
import com.metrolist.music.playback.currentAudioFormat
import com.metrolist.music.playback.currentAudioOutputDevice
import com.metrolist.music.playback.systemOutputSampleRate
import com.metrolist.music.ui.component.DefaultDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

@Composable
fun AudioPipelineDialog(
    onDismiss: () -> Unit,
    dspBypass: Boolean,
    normalizationEnabled: Boolean,
    crossfadeEnabled: Boolean,
    skipSilenceEnabled: Boolean,
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata by (
        playerConnection?.mediaMetadata ?: remember { MutableStateFlow<MediaMetadata?>(null) }
        ).collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            refreshTick++
        }
    }

    val snapshot = remember(
        context,
        playerConnection,
        mediaMetadata?.id,
        refreshTick,
        dspBypass,
        normalizationEnabled,
        crossfadeEnabled,
        skipSilenceEnabled,
    ) {
        val player = runCatching { playerConnection?.player }.getOrNull()
        val format = player?.let { runCatching { it.currentAudioFormat() }.getOrNull() }
        val outputDevice = audioManager?.currentAudioOutputDevice()
        val equalizerEnabled =
            !dspBypass && runCatching { playerConnection?.service?.equalizerService?.isEnabled() ?: false }
                .getOrDefault(false)

        AudioPipelineSnapshot(
            sourceFormat = format?.audioFormatLabel(),
            sourceBitrateKbps = format?.audioBitrateBps()?.let { (it / 1000f).roundToInt() },
            sourceSampleRate = format?.sampleRate?.takeIf { it > 0 },
            channels = format?.channelCount?.takeIf { it > 0 },
            equalizerEnabled = equalizerEnabled,
            outputDevice = outputDevice,
            systemOutputSampleRate = audioManager?.systemOutputSampleRate(),
        )
    }

    val notExposed = stringResource(R.string.audio_pipeline_not_exposed)
    val onText = stringResource(R.string.audio_pipeline_on)
    val offText = stringResource(R.string.audio_pipeline_off)

    DefaultDialog(
        onDismiss = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        title = { Text(stringResource(R.string.audio_pipeline)) },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_source_format),
                value = snapshot.sourceFormat ?: notExposed,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_source_bitrate),
                value = snapshot.sourceBitrateKbps?.let { "$it kbps" } ?: notExposed,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_source_sample_rate),
                value = snapshot.sourceSampleRate?.let { "$it Hz" } ?: notExposed,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_channels),
                value = snapshot.channels?.toString() ?: notExposed,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_processing),
                value = if (dspBypass) {
                    stringResource(R.string.audio_pipeline_processing_bypass)
                } else {
                    stringResource(R.string.audio_pipeline_processing_active)
                },
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_equalizer),
                value = if (snapshot.equalizerEnabled) onText else offText,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_normalization),
                value = if (!dspBypass && normalizationEnabled) onText else offText,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_silence_processing),
                value = if (!dspBypass && skipSilenceEnabled) onText else offText,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_crossfade),
                value = stringResource(
                    R.string.audio_pipeline_crossfade_queue,
                    if (crossfadeEnabled) onText else offText,
                ),
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_output_device),
                value = snapshot.outputDevice?.let { device ->
                    val base = "${device.name} (${device.typeLabel})"
                    if (device.isRoutedDevice) {
                        base
                    } else {
                        "$base · ${stringResource(R.string.audio_pipeline_best_effort)}"
                    }
                } ?: notExposed,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_system_output_sample_rate),
                value = snapshot.systemOutputSampleRate?.let { "$it Hz" } ?: notExposed,
            )
            AudioPipelineRow(
                label = stringResource(R.string.audio_pipeline_bluetooth_codec),
                value = if (snapshot.outputDevice != null && !snapshot.outputDevice.isBluetooth) {
                    stringResource(R.string.not_applicable)
                } else {
                    stringResource(R.string.audio_pipeline_bluetooth_codec_system)
                },
            )
        }
    }
}

private data class AudioPipelineSnapshot(
    val sourceFormat: String?,
    val sourceBitrateKbps: Int?,
    val sourceSampleRate: Int?,
    val channels: Int?,
    val equalizerEnabled: Boolean,
    val outputDevice: com.metrolist.music.playback.AudioOutputDevice?,
    val systemOutputSampleRate: Int?,
)

@Composable
private fun AudioPipelineRow(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
