package com.playlite.player.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.playlite.player.data.RecentMediaEntry
import com.playlite.player.data.SavedDriveLink
import com.playlite.player.model.FormatUtils
import com.playlite.player.model.NotificationPersistenceMode
import com.playlite.player.model.TrackOption
import com.playlite.player.model.UserPlaylist
import com.playlite.player.player.EqUiState
import com.playlite.player.player.SleepTimerState
import kotlin.math.roundToInt

@Composable
fun EqualizerDialog(
    eqState: EqUiState,
    onSetEnabled: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onSetBandLevel: (Int, Int) -> Unit,
    onSetBassBoost: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ecualizador")
                if (eqState.isAvailable) {
                    Switch(
                        checked = eqState.enabled,
                        onCheckedChange = onSetEnabled
                    )
                }
            }
        },
        text = {
            if (!eqState.isAvailable) {
                Text(
                    text = "Reproduce una canción o video primero para activar el ecualizador nativo de tu dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (eqState.presetNames.isNotEmpty()) {
                        Text(
                            text = "Perfiles rápidos",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            eqState.presetNames.forEachIndexed { idx, presetName ->
                                FilterChip(
                                    selected = eqState.selectedPresetIndex == idx && eqState.enabled,
                                    onClick = { onSelectPreset(idx) },
                                    label = { Text(presetName, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text(
                        text = "Bandas de frecuencia",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val minMb = eqState.minLevelMb.toFloat()
                    val maxMb = eqState.maxLevelMb.toFloat().coerceAtLeast(minMb + 1f)

                    eqState.bandFreqHz.forEachIndexed { idx, freqHz ->
                        val levelMb = eqState.bandLevelsMb.getOrElse(idx) { 0 }
                        val dbVal = levelMb / 100f
                        val freqLabel = if (freqHz >= 1000) {
                            "${(freqHz / 100f).roundToInt() / 10f} kHz"
                        } else {
                            "$freqHz Hz"
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(freqLabel, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = String.format("%+.1f dB", dbVal),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Slider(
                                value = levelMb.toFloat().coerceIn(minMb, maxMb),
                                onValueChange = { onSetBandLevel(idx, it.roundToInt()) },
                                valueRange = minMb..maxMb,
                                enabled = eqState.enabled
                            )
                        }
                    }

                    if (eqState.bassBoostSupported) {
                        HorizontalDivider()
                        val pct = (eqState.bassBoostStrength / 10f).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Refuerzo de graves (Bass Boost)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = eqState.bassBoostStrength.toFloat(),
                            onValueChange = { onSetBassBoost(it.roundToInt()) },
                            valueRange = 0f..1000f,
                            enabled = eqState.enabled
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Listo")
            }
        }
    )
}

@Composable
fun SleepTimerDialog(
    timerState: SleepTimerState,
    defaultMinutes: Int,
    onStartMinutes: (Int) -> Unit,
    onStartEndOfTrack: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    var customMinutes by remember { mutableIntStateOf(defaultMinutes.coerceIn(1, 180)) }
    var customText by remember { mutableStateOf(customMinutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Temporizador de apagado") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (timerState.isActive) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (timerState.stopAtEndOfTrack) {
                                "Se detendrá al terminar esta pista"
                            } else {
                                "Tiempo restante: ${FormatUtils.formatDuration(timerState.remainingMs)}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            onCancel()
                            onDismiss()
                        }) {
                            Text("Cancelar temporizador")
                        }
                    }
                    HorizontalDivider()
                }

                Text(
                    text = "Opciones rápidas",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                val presets = listOf(10, 15, 30, 45, 60)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { mins ->
                        FilterChip(
                            selected = customMinutes == mins,
                            onClick = {
                                customMinutes = mins
                                customText = mins.toString()
                            },
                            label = { Text("$mins min") }
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        onStartEndOfTrack()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Detener al terminar esta pista")
                }

                HorizontalDivider()

                Text(
                    text = "Tiempo personalizado (minutos)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = customText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(3)
                        customText = digits
                        digits.toIntOrNull()?.let { value ->
                            customMinutes = value.coerceIn(1, 300)
                        }
                    },
                    label = { Text("Minutos (1 - 300)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Slider(
                    value = customMinutes.coerceIn(1, 180).toFloat(),
                    onValueChange = { value ->
                        val mins = value.roundToInt().coerceIn(1, 180)
                        customMinutes = mins
                        customText = mins.toString()
                    },
                    valueRange = 1f..180f
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = customText.toIntOrNull()?.coerceIn(1, 300) ?: customMinutes
                    onStartMinutes(mins)
                    onDismiss()
                }
            ) {
                Text("Activar (${customText.toIntOrNull()?.coerceIn(1, 300) ?: customMinutes} min)")
            }
        }
    )
}

@Composable
fun VideoTracksDialog(
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    subtitlesDisabled: Boolean,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio y Subtítulos") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Pistas de audio",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (audioTracks.isEmpty()) {
                    Text(
                        text = "Pista de audio predeterminada",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    audioTracks.forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectAudioTrack(track.groupIndex, track.trackIndex) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = track.isSelected,
                                onClick = { onSelectAudioTrack(track.groupIndex, track.trackIndex) }
                            )
                            Text(
                                text = track.label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Subtítulos",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDisableSubtitles() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = subtitlesDisabled || subtitleTracks.none { it.isSelected },
                        onClick = onDisableSubtitles
                    )
                    Text("Desactivados", style = MaterialTheme.typography.bodyMedium)
                }

                subtitleTracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSubtitleTrack(track.groupIndex, track.trackIndex) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = !subtitlesDisabled && track.isSelected,
                            onClick = { onSelectSubtitleTrack(track.groupIndex, track.trackIndex) }
                        )
                        Text(
                            text = track.label,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onPickExternalSubtitle()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(PlayLiteIcons.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cargar subtítulo (.srt / .ass / .vtt)")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Listo")
            }
        }
    )
}

@Composable
fun AddToPlaylistDialog(
    targetTitle: String,
    targetUri: String,
    playlists: List<UserPlaylist>,
    onToggleInPlaylist: (String, String) -> Unit,
    onCreatePlaylist: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar a lista") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (targetTitle.isNotBlank()) {
                    Text(
                        text = targetTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("Nueva lista...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val trimmed = newName.trim()
                            if (trimmed.isNotEmpty()) {
                                onCreatePlaylist(trimmed, targetUri.takeIf { it.isNotBlank() })
                                newName = ""
                            }
                        },
                        enabled = newName.isNotBlank()
                    ) {
                        Icon(PlayLiteIcons.Add, contentDescription = "Crear", modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider()

                if (playlists.isEmpty()) {
                    Text(
                        text = "Aún no tienes listas personalizadas. Escribe un nombre arriba y toca + para crear una.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            val isMember = targetUri.isNotBlank() && targetUri in pl.itemUris
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (targetUri.isNotBlank()) {
                                            onToggleInPlaylist(pl.id, targetUri)
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isMember,
                                    onCheckedChange = {
                                        if (targetUri.isNotBlank()) {
                                            onToggleInPlaylist(pl.id, targetUri)
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.itemUris.size} pista${if (pl.itemUris.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Listo") }
        }
    )
}

@Composable
fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva lista de reproducción") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nombre (ej. Gym, OST Juegos)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreate(trimmed)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text("Crear")
            }
        }
    )
}

@Composable
fun DriveLinkDialog(
    savedLinks: List<SavedDriveLink>,
    isLoading: Boolean,
    errorMessage: String?,
    onOpenLink: (String) -> Unit,
    onRemoveSavedLink: (String) -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) {
                onClearError()
                onDismiss()
            }
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(PlayLiteIcons.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Enlace de Google Drive")
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Pega un enlace público de archivo o carpeta de Google Drive. Si contiene varios archivos se abrirá como carpeta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        if (errorMessage != null) onClearError()
                    },
                    label = { Text("https://drive.google.com/...") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                            if (clip.isNotEmpty()) {
                                urlInput = clip
                                onClearError()
                            }
                        },
                        enabled = !isLoading
                    ) {
                        Text("Pegar del portapapeles")
                    }

                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (savedLinks.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Enlaces guardados",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        items(savedLinks, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isLoading) { onOpenLink(item.url) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (item.isFolder) PlayLiteIcons.Folder else PlayLiteIcons.Cloud,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (item.isFolder) "Carpeta de Drive" else "Archivo de Drive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveSavedLink(item.id) },
                                    enabled = !isLoading
                                ) {
                                    Icon(
                                        PlayLiteIcons.Delete,
                                        contentDescription = "Quitar enlace",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onClearError()
                    onDismiss()
                },
                enabled = !isLoading
            ) {
                Text("Cerrar")
            }
        },
        confirmButton = {
            Button(
                onClick = { onOpenLink(urlInput) },
                enabled = urlInput.isNotBlank() && !isLoading
            ) {
                Text(if (isLoading) "Abriendo..." else "Abrir")
            }
        }
    )
}

@Composable
fun SettingsMenuDialog(
    recentCount: Int,
    eqEnabled: Boolean,
    sleepTimerState: SleepTimerState,
    notificationMode: NotificationPersistenceMode,
    driveLinkCount: Int,
    onOpenRecents: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenDriveLinks: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onOpenPrivacyAbout: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(PlayLiteIcons.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Ajustes")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SettingsRowItem(
                    icon = PlayLiteIcons.History,
                    title = "Recientes",
                    subtitle = if (recentCount > 0) "$recentCount elementos reproducidos" else "Sin historial reciente",
                    onClick = {
                        onDismiss()
                        onOpenRecents()
                    }
                )
                SettingsRowItem(
                    icon = PlayLiteIcons.Equalizer,
                    title = "Ecualizador y Bass Boost",
                    subtitle = if (eqEnabled) "Activo" else "Desactivado",
                    highlight = eqEnabled,
                    onClick = {
                        onDismiss()
                        onOpenEqualizer()
                    }
                )
                SettingsRowItem(
                    icon = PlayLiteIcons.Timer,
                    title = "Temporizador de apagado",
                    subtitle = when {
                        !sleepTimerState.isActive -> "Apagado"
                        sleepTimerState.stopAtEndOfTrack -> "Al terminar esta pista"
                        else -> "Restante: ${FormatUtils.formatDuration(sleepTimerState.remainingMs)}"
                    },
                    highlight = sleepTimerState.isActive,
                    onClick = {
                        onDismiss()
                        onOpenSleepTimer()
                    }
                )
                SettingsRowItem(
                    icon = PlayLiteIcons.Notifications,
                    title = "Notificación del reproductor",
                    subtitle = notificationMode.shortLabel,
                    highlight = notificationMode != NotificationPersistenceMode.STANDARD,
                    onClick = {
                        onDismiss()
                        onOpenNotificationSettings()
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                SettingsRowItem(
                    icon = PlayLiteIcons.Cloud,
                    title = "Google Drive y enlaces en línea",
                    subtitle = if (driveLinkCount > 0) "$driveLinkCount enlace${if (driveLinkCount == 1) "" else "s"} guardado${if (driveLinkCount == 1) "" else "s"}" else "Agregar enlace de Drive o Dropbox",
                    onClick = {
                        onDismiss()
                        onOpenDriveLinks()
                    }
                )
                SettingsRowItem(
                    icon = PlayLiteIcons.FolderOpen,
                    title = "Abrir archivo manualmente",
                    subtitle = "Explorar almacenamiento interno, SD o USB",
                    onClick = {
                        onDismiss()
                        onOpenFilePicker()
                    }
                )
                SettingsRowItem(
                    icon = PlayLiteIcons.Refresh,
                    title = "Actualizar biblioteca",
                    subtitle = "Volver a escanear videos y música del celular",
                    onClick = {
                        onDismiss()
                        onRefreshLibrary()
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                SettingsRowItem(
                    icon = PlayLiteIcons.Shield,
                    title = "Privacidad, seguridad y licencias",
                    subtitle = "PlayLite v4.1.0 • Sin anuncios ni rastreadores",
                    onClick = {
                        onDismiss()
                        onOpenPrivacyAbout()
                    }
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun SettingsRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            PlayLiteIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun RecentsDialog(
    recents: List<RecentMediaEntry>,
    onPlayRecent: (RecentMediaEntry) -> Unit,
    onClearRecents: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reproducidos recientemente") },
        text = {
            if (recents.isEmpty()) {
                Text(
                    text = "Todavía no has reproducido videos ni canciones.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(recents, key = { "${it.uri}_${it.playedAtMs}" }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onPlayRecent(entry)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (entry.isVideo) PlayLiteIcons.VideoLibrary else PlayLiteIcons.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = listOfNotNull(
                                    entry.extension.takeIf { it.isNotBlank() },
                                    entry.artist.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (recents.isNotEmpty()) {
                TextButton(onClick = onClearRecents) { Text("Limpiar") }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
fun NotificationSettingsDialog(
    selectedMode: NotificationPersistenceMode,
    onSelectMode: (NotificationPersistenceMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(PlayLiteIcons.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Notificación del reproductor")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Elige cómo se comporta el panel de reproducción en tus notificaciones:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                NotificationPersistenceMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectMode(mode) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectMode(mode) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Listo") }
        }
    )
}

@Composable
fun PrivacyAndLicensesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacidad y Licencias") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PlayLite v4.1.0",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• Cero anuncios, cero analíticas y cero rastreadores.\n• Todos tus favoritos, listas, historial y posiciones se guardan únicamente en tu celular.\n• Conexiones cifradas HTTPS obligatorias y protección contra enlaces locales inseguros.\n• Sin permiso de micrófono ni cámara.\n• Desarrollada íntegramente con Inteligencia Artificial (IA).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                Text(
                    text = "Tecnologías Open-Source",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "• AndroidX Media3 / ExoPlayer (Apache License 2.0)\n• NextLib FFmpeg Media3 Extensions (GPL/LGPL)\n• Jetpack Compose & Material 3 (Apache License 2.0)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Entendido") }
        }
    )
}
