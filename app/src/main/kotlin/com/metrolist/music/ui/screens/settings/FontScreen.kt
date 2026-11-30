/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Ruang font sendiri di dalam Pengaturan > Tampilan (kayak ruang Tema):
 * tiap font ditampilkan dengan tampangnya sendiri, jadi user langsung
 * lihat bedanya tanpa harus pencet satu-satu. Font yang belum terunduh
 * diunduh diam-diam di latar belakang begitu layar ini dibuka.
 */

package com.metrolist.music.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.constants.ActiveFontIdKey
import com.metrolist.music.constants.CustomFontFileKey
import com.metrolist.music.constants.CustomFontNameKey
import com.metrolist.music.ui.component.Material3SettingsGroup
import com.metrolist.music.ui.component.Material3SettingsItem
import com.metrolist.music.utils.AppFontManager
import com.metrolist.music.utils.QuickFontManager
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontScreen(
    navController: NavController,
    highlightItemId: String? = null,
    highlightGroupId: String? = null,
) {
    val scrollState = rememberScrollState()
    val itemOffsets = remember { SettingsItemOffsets() }
    val columnTop = remember { floatArrayOf(0f) }
    SettingsHighlightEffect(scrollState, highlightItemId, highlightGroupId, itemOffsets, null)

    val context = LocalContext.current
    val fontScope = rememberCoroutineScope()
    val (activeFontId, onActiveFontIdChange) =
        rememberPreference(ActiveFontIdKey, QuickFontManager.SYSTEM_ID)
    val (customFontFile, onCustomFontFileChange) =
        rememberPreference(CustomFontFileKey, "")
    val (customFontName, onCustomFontNameChange) =
        rememberPreference(CustomFontNameKey, "")
    val hasCustomFont = AppFontManager.hasImportedFont(context, customFontFile)
    var downloadingFontId by remember { mutableStateOf<String?>(null) }
    var installedFontIds by remember { mutableStateOf<Set<String>?>(null) }
    var previewDownloadingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var previewPrefetchStarted by remember { mutableStateOf(false) }
    LaunchedEffect(downloadingFontId) {
        installedFontIds = QuickFontManager.downloadedFontIds(context)
    }
    // Unduh diam-diam font yang belum ada begitu layar dibuka, supaya
    // tiap baris bisa tampil dengan tampang fontnya sendiri.
    LaunchedEffect(installedFontIds) {
        val installed = installedFontIds ?: return@LaunchedEffect
        if (previewPrefetchStarted) return@LaunchedEffect
        previewPrefetchStarted = true
        QuickFontManager.fonts.forEach { font ->
            if (font.id in installed) return@forEach
            previewDownloadingIds += font.id
            QuickFontManager.downloadFonts(context, font.id)
                .onSuccess { installedFontIds = QuickFontManager.downloadedFontIds(context) }
            previewDownloadingIds -= font.id
        }
    }
    val fontFamilies =
        remember(installedFontIds) {
            QuickFontManager.fonts.associate { font ->
                font.id to QuickFontManager.loadFontFamily(context, font.id)
            }
        }
    val customFontFamily =
        remember(customFontFile, hasCustomFont) {
            if (hasCustomFont) AppFontManager.loadFontFamily(context, customFontFile)
            else FontFamily.Default
        }
    val fontPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            fontScope.launch {
                withContext(Dispatchers.IO) { AppFontManager.importFont(context, uri) }
                    .onSuccess { font ->
                        onCustomFontFileChange(font.fileName)
                        onCustomFontNameChange(font.displayName)
                        onActiveFontIdChange(QuickFontManager.CUSTOM_ID)
                        Toast.makeText(
                            context,
                            context.getString(R.string.app_font_applied, font.displayName),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }.onFailure {
                        Toast.makeText(
                            context,
                            context.getString(R.string.app_font_invalid),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
            }
        }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(scrollState).onGloballyPositioned { columnTop[0] = it.boundsInWindow().top }
            .padding(horizontal = 16.dp),
    ) {
        Material3SettingsGroup(
            anchorId = "app_font",
            onItemPlaced = { anchorId, coords -> itemOffsets.record(anchorId, coords.boundsInWindow().top, columnTop[0], scrollState.value) },
            title = stringResource(R.string.app_font),
            items =
                buildList {
                    add(
                        Material3SettingsItem(
                            anchorId = "app_font_system",
                            isHighlighted = (highlightItemId == "app_font_system"),
                            icon = painterResource(R.drawable.edit),
                            title = { Text(stringResource(R.string.app_font_system)) },
                            description = {
                                Text(
                                    if (activeFontId == QuickFontManager.SYSTEM_ID) {
                                        stringResource(R.string.app_font_active)
                                    } else {
                                        stringResource(R.string.app_font_system_desc)
                                    },
                                )
                            },
                            onClick = { onActiveFontIdChange(QuickFontManager.SYSTEM_ID) },
                        ),
                    )
                    QuickFontManager.fonts.forEach { font ->
                        val isDownloaded = font.id in installedFontIds.orEmpty()
                        val isActive = activeFontId == font.id && isDownloaded
                        val isPreviewDownloading = font.id in previewDownloadingIds
                        add(
                            Material3SettingsItem(
                                anchorId = "app_font_${font.id}",
                                isHighlighted = (highlightItemId == "app_font_${font.id}"),
                                title = {
                                    Text(
                                        font.label,
                                        fontFamily = fontFamilies[font.id] ?: FontFamily.Default,
                                    )
                                },
                                description = {
                                    Text(
                                        when {
                                            isPreviewDownloading || downloadingFontId == font.id ->
                                                stringResource(R.string.app_font_downloading, font.label)

                                            installedFontIds == null ->
                                                stringResource(R.string.app_font_checking)

                                            isActive -> stringResource(R.string.app_font_active)
                                            isDownloaded -> stringResource(R.string.app_font_installed)
                                            else -> stringResource(R.string.app_font_download_and_use)
                                        },
                                    )
                                },
                                enabled =
                                    installedFontIds != null &&
                                        downloadingFontId == null && !isPreviewDownloading,
                                onClick = {
                                    if (isDownloaded) {
                                        onActiveFontIdChange(font.id)
                                    } else if (!isPreviewDownloading) {
                                        downloadingFontId = font.id
                                        fontScope.launch {
                                            QuickFontManager
                                                .downloadFonts(context, font.id)
                                                .onSuccess {
                                                    onActiveFontIdChange(font.id)
                                                }.onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.app_font_download_error, font.label),
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                }
                                            downloadingFontId = null
                                        }
                                    }
                                },
                            ),
                        )
                    }
                    add(
                        Material3SettingsItem(
                            anchorId = "app_font_import_custom",
                            isHighlighted = (highlightItemId == "app_font_import_custom"),
                            icon = painterResource(R.drawable.download),
                            title = {
                                Text(
                                    if (hasCustomFont) {
                                        customFontName.ifBlank { stringResource(R.string.app_font_custom_active) }
                                    } else {
                                        stringResource(R.string.app_font_import_custom)
                                    },
                                    fontFamily = customFontFamily,
                                )
                            },
                            description = {
                                Text(
                                    if (hasCustomFont) {
                                        customFontName.ifBlank { stringResource(R.string.app_font_custom_active) }
                                    } else {
                                        stringResource(R.string.app_font_choose)
                                    },
                                )
                            },
                            onClick = {
                                fontPicker.launch(
                                    arrayOf(
                                        "font/ttf",
                                        "font/otf",
                                        "application/x-font-ttf",
                                        "application/x-font-opentype",
                                        "application/octet-stream",
                                    ),
                                )
                            },
                        ),
                    )
                    if (hasCustomFont || activeFontId != QuickFontManager.SYSTEM_ID) {
                        add(
                            Material3SettingsItem(
                                anchorId = "app_font_reset",
                                isHighlighted = (highlightItemId == "app_font_reset"),
                                icon = painterResource(R.drawable.clear_all),
                                title = { Text(stringResource(R.string.app_font_reset)) },
                                description = { Text(stringResource(R.string.app_font_reset_description)) },
                                onClick = {
                                    onActiveFontIdChange(QuickFontManager.SYSTEM_ID)
                                    onCustomFontFileChange("")
                                    onCustomFontNameChange("")
                                    AppFontManager.removeImportedFont(context)
                                },
                            ),
                        )
                    }
                },
        )
    }

    TopAppBar(
        title = { Text(stringResource(R.string.app_font)) },
        navigationIcon = {
            IconButton(onClick = { navController.navigateUp() }) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}
