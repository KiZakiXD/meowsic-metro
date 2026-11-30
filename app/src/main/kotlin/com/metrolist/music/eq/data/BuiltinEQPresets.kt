package com.metrolist.music.eq.data

/**
 * Built-in graphic EQ presets.
 *
 * Values are the 10-band (31 Hz - 16 kHz) dB table from FineTune
 * (ronitsingh10/FineTune, FineTune/Models/EQPreset.swift, open source),
 * mapped 1:1 onto Meowsic's parametric bands: one peaking (PK) filter
 * per band, Q 1.41 (FineTune uses Q 1.4).
 *
 * "Nightcore" is deliberately NOT here: in every open-source player that
 * has it, Nightcore is a playback speed + pitch preset (1.25x, +3
 * semitones), not an EQ curve.
 */
object BuiltinEQPresets {
    /** Center frequencies of the 10 bands, in Hz. */
    val FREQUENCIES = listOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

    const val MIN_GAIN_DB = -12.0
    const val MAX_GAIN_DB = 12.0
    const val MIN_PREAMP_DB = -12.0
    const val MAX_PREAMP_DB = 12.0
    const val DEFAULT_Q = 1.41

    /** Stable id for the live "Kustom" profile (unsaved slider tweaks). */
    const val CUSTOM_LIVE_ID = "custom_live"

    data class Preset(
        val id: String,
        val name: String,
        val gains: List<Double>,
    )

    val PRESETS = listOf(
        Preset("flat", "Flat", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("bass_boost", "Bass Boost", listOf(6.0, 6.0, 5.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        Preset("vocal", "Vokal", listOf(-4.0, -2.0, -1.0, -3.0, 0.0, 2.0, 4.0, 4.0, 1.0, 0.0)),
        Preset("rock", "Rock", listOf(4.0, 3.0, 2.0, 0.0, -1.0, 0.0, 2.0, 3.0, 2.0, 1.0)),
        Preset("pop", "Pop", listOf(3.0, 3.0, 2.0, 0.0, -1.0, 1.0, 2.0, 3.0, 3.0, 4.0)),
        Preset("electronic", "Elektronik", listOf(7.0, 6.0, 4.0, 0.0, -2.0, -2.0, 1.0, 3.0, 4.0, 3.0)),
        Preset("hip_hop", "Hip-Hop", listOf(6.0, 5.0, 4.0, 0.0, -1.0, 0.0, 2.0, 3.0, 4.0, 3.0)),
        Preset("jazz", "Jazz", listOf(3.0, 2.0, 1.0, 0.0, 0.0, 0.0, 1.0, 2.0, 2.0, 1.0)),
        Preset("classical", "Klasik", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 2.0, 2.0)),
        Preset("acoustic", "Akustik", listOf(0.0, 1.0, 2.0, 2.0, 1.0, 0.0, 1.0, 2.0, 2.0, 1.0)),
        Preset("treble_boost", "Treble Boost", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 2.0, 4.0, 5.0, 6.0)),
        Preset("loudness", "Loudness", listOf(5.0, 4.0, 2.0, 0.0, -2.0, -2.0, 0.0, 2.0, 4.0, 5.0)),
    )

    /** A preset as a SavedEQProfile, so it flows through EqualizerService unchanged. */
    fun Preset.toProfile(): SavedEQProfile =
        SavedEQProfile(
            id = "builtin_$id",
            name = name,
            deviceModel = name,
            bands =
                FREQUENCIES.zip(gains) { frequency, gain ->
                    ParametricEQBand(
                        frequency = frequency,
                        gain = gain,
                        q = DEFAULT_Q,
                        filterType = FilterType.PK,
                    )
                },
            preamp = 0.0,
            source = "builtin",
            isCustom = false,
        )

    fun isBuiltinId(profileId: String): Boolean = profileId.startsWith("builtin_")

    /** Gains on the 10-band grid as parametric bands (what the DSP plays). */
    fun bandsFromGains(gains: List<Double>): List<ParametricEQBand> =
        FREQUENCIES.zip(gains) { frequency, gain ->
            ParametricEQBand(
                frequency = frequency,
                gain = gain,
                q = DEFAULT_Q,
                filterType = FilterType.PK,
            )
        }

    /** Gains of a profile on the 10-band grid, in band order (missing bands read as 0). */
    fun gainsOf(profile: SavedEQProfile): List<Double> =
        FREQUENCIES.map { frequency ->
            profile.bands.find { it.frequency == frequency }?.gain ?: 0.0
        }
}
