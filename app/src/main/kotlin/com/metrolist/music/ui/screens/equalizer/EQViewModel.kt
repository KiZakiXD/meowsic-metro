package com.metrolist.music.ui.screens.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.music.eq.EqualizerService
import com.metrolist.music.eq.data.BuiltinEQPresets
import com.metrolist.music.eq.data.EQProfileRepository
import com.metrolist.music.eq.data.ParametricEQBand
import com.metrolist.music.eq.data.ParametricEQParser
import com.metrolist.music.eq.data.SavedEQProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import javax.inject.Inject

/**
 * ViewModel for EQ Screen
 * Manages EQ profiles and applies them to the EqualizerService
 */
@HiltViewModel
class EQViewModel @Inject constructor(
    private val eqProfileRepository: EQProfileRepository,
    private val equalizerService: EqualizerService
) : ViewModel() {

    private val _state = MutableStateFlow(EQState())
    val state: StateFlow<EQState> = _state.asStateFlow()

    init {
        loadProfiles()
    }

    /**
     * Load all saved EQ profiles (sorted: AutoEQ first, then custom)
     */
    private fun loadProfiles() {
        // Observe profiles changes
        viewModelScope.launch {
            eqProfileRepository.profiles.collect { all ->
                val sortedProfiles = eqProfileRepository.getSortedProfiles()
                _state.update {
                    it.copy(
                        profiles = sortedProfiles,
                        builtinPresets = all.filter { profile -> BuiltinEQPresets.isBuiltinId(profile.id) },
                    )
                }
            }
        }

        // Observe active profile changes separately
        viewModelScope.launch {
            eqProfileRepository.activeProfile.collect { activeProfile ->
                _state.update {
                    it.copy(
                        activeProfileId = activeProfile?.id,
                        liveGains = activeProfile?.let { profile -> BuiltinEQPresets.gainsOf(profile) },
                        livePreamp = activeProfile?.preamp ?: 0.0,
                        isCustomLive = activeProfile?.id == BuiltinEQPresets.CUSTOM_LIVE_ID,
                    )
                }
            }
        }
    }

    /**
     * Select and apply an EQ profile (built-in preset or saved profile).
     * Pass null to disable EQ
     */
    fun selectProfile(profileId: String?) {
        viewModelScope.launch {
            if (profileId == null) {
                // Disable EQ
                equalizerService.disable()
                eqProfileRepository.setActiveProfile(null)
                _state.update { it.copy(lastPresetId = null) }
            } else {
                // Apply the selected profile
                val profile = _state.value.run {
                    builtinPresets.find { it.id == profileId }
                        ?: profiles.find { it.id == profileId }
                }
                if (profile != null) {
                    val result = equalizerService.applyProfile(profile)
                    result.onSuccess {
                        eqProfileRepository.setActiveProfile(profileId)
                        _state.update { it.copy(lastPresetId = profileId) }
                    }.onFailure { e ->
                        _state.update { it.copy(error = e.message ?: "Unknown error") }
                    }
                }
            }
        }
    }

    /** Drag a band slider: update the live curve and apply it immediately. */
    fun updateBand(index: Int, gain: Double) {
        val current = _state.value.currentGains()
        if (index !in current.indices) return
        val gains = current.toMutableList().also { it[index] = gain }
        _state.update { it.copy(liveGains = gains, isCustomLive = true) }
        applyLive(gains, _state.value.livePreamp)
    }

    /** Drag the preamp slider: update and apply immediately. */
    fun updatePreamp(preamp: Double) {
        _state.update { it.copy(livePreamp = preamp, isCustomLive = true) }
        applyLive(_state.value.currentGains(), preamp)
    }

    /** Apply the current slider gains + preamp without touching saved profiles. */
    private fun applyLive(gains: List<Double>, preamp: Double) {
        viewModelScope.launch {
            val profile = SavedEQProfile(
                id = "live",
                name = "Kustom",
                deviceModel = "Kustom",
                bands = gridBands(gains),
                preamp = preamp,
                isCustom = true,
            )
            val result = equalizerService.applyProfile(profile)
            result.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "Unknown error") }
            }
        }
    }

    /** Slider released: persist the tweaked curve as the "Kustom" profile. */
    fun persistLiveCustom() {
        val state = _state.value
        if (!state.isCustomLive) return
        viewModelScope.launch {
            val profile = SavedEQProfile(
                id = BuiltinEQPresets.CUSTOM_LIVE_ID,
                name = "Kustom",
                deviceModel = "Kustom",
                bands = gridBands(state.currentGains()),
                preamp = state.livePreamp,
                isCustom = true,
            )
            eqProfileRepository.saveProfile(profile)
            eqProfileRepository.setActiveProfile(profile.id)
            // lastPresetId stays: Reset goes back to the preset we came from.
        }
    }

    /** Reset the sliders to the preset they were dragged away from. */
    fun resetLive() {
        val lastPresetId = _state.value.lastPresetId
        if (lastPresetId != null) {
            selectProfile(lastPresetId)
        } else {
            selectProfile(null)
        }
    }

    /** Save the current slider curve as a named preset. */
    fun saveLiveAsPreset(name: String) {
        val trimmed = name.trim().ifEmpty { "Kustom" }
        viewModelScope.launch {
            val id = "custom_${System.currentTimeMillis()}_${trimmed.hashCode()}"
            val profile = SavedEQProfile(
                id = id,
                name = trimmed,
                deviceModel = trimmed,
                bands = gridBands(_state.value.currentGains()),
                preamp = _state.value.livePreamp,
                isCustom = true,
            )
            eqProfileRepository.saveProfile(profile)
            eqProfileRepository.setActiveProfile(id)
            _state.update { it.copy(lastPresetId = id, isCustomLive = false) }
        }
    }

    private fun gridBands(gains: List<Double>): List<ParametricEQBand> =
        BuiltinEQPresets.bandsFromGains(gains)

    /**
     * Clear error message
     */
    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    /**
     * Delete an EQ profile
     */
    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            eqProfileRepository.deleteProfile(profileId)
        }
    }

    /**
     * Import a custom EQ profile from a file
     */
    fun importCustomProfile(
        fileName: String,
        inputStream: InputStream,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        viewModelScope.launch {
            try {
                // Read the file content
                val content = inputStream.bufferedReader().use { it.readText() }
                inputStream.close()

                // Parse the ParametricEQ format
                val parametricEQ = ParametricEQParser.parseText(content)

                // Validate the parsed EQ
                val validationErrors = ParametricEQParser.validate(parametricEQ)
                if (validationErrors.isNotEmpty()) {
                    onError(Exception("Invalid EQ file: ${validationErrors.first()}"))
                    return@launch
                }

                // Extract profile name from file name (remove .txt extension)
                val profileName = fileName.removeSuffix(".txt")

                // Import the profile
                eqProfileRepository.importCustomProfile(profileName, parametricEQ)

                _state.update { it.copy(importStatus = "Successfully imported $profileName") }
                onSuccess()
            } catch (e: Exception) {
                onError(Exception("Failed to import EQ profile: ${e.message}"))
            }
        }
    }
}
