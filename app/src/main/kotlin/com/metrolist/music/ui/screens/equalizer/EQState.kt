package com.metrolist.music.ui.screens.equalizer

import com.metrolist.music.eq.data.BuiltinEQPresets
import com.metrolist.music.eq.data.SavedEQProfile

/**
 * UI State for EQ Screen
 */
data class EQState(
    val profiles: List<SavedEQProfile> = emptyList(),
    val builtinPresets: List<SavedEQProfile> = emptyList(),
    val activeProfileId: String? = null,
    /** Current slider gains on the 10-band grid (null = follow the active profile). */
    val liveGains: List<Double>? = null,
    val livePreamp: Double = 0.0,
    /** True once the user drags a slider away from the active preset's curve. */
    val isCustomLive: Boolean = false,
    /** Preset the sliders were dragged away from (Reset goes back to it). */
    val lastPresetId: String? = null,
    val importStatus: String? = null,
    val error: String? = null,
) {
    /** Gains the graph and sliders show right now. */
    fun currentGains(): List<Double> =
        liveGains ?: activeProfile()?.let { BuiltinEQPresets.gainsOf(it) }
            ?: List(BuiltinEQPresets.FREQUENCIES.size) { 0.0 }

    fun activeProfile(): SavedEQProfile? =
        (builtinPresets + profiles).find { it.id == activeProfileId }
}
