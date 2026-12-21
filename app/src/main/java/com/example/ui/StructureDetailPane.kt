package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BlockPaletteEntry
import com.example.model.DownloadState
import com.example.model.McStructureItem
import com.example.model.StructureSource
import com.example.viewer3d.CameraPreset

@Composable
fun StructureDetailPane(
    structure: McStructureItem,
    downloadState: DownloadState,
    autoOpenInMinecraft: Boolean,
    showBackButton: Boolean,
    texturePackVersion: Int = 0,
    onBack: () -> Unit,
    onToggleAutoOpen: (Boolean) -> Unit,
    onDownloadDirect: (McStructureItem) -> Unit,
    onSaveAsCustom: (McStructureItem) -> Unit,
    onShare: (McStructureItem) -> Unit,
    onOpenInMinecraft: (McStructureItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember(structure.id) { mutableIntStateOf(0) }
    var showGrid by remember { mutableStateOf(true) }
    var autoRotate by remember { mutableStateOf(false) }
    var showGestureHint by remember { mutableStateOf(true) }
    var isFullscreen by remember(structure.id) { mutableStateOf(false) }
    var activePreset by remember(structure.id) { mutableStateOf<CameraPreset?>(CameraPreset.ISO) }
    var presetTrigger by remember(structure.id) { mutableStateOf(CameraPreset.ISO to 0) }
    var zoomTrigger by remember(structure.id) { mutableStateOf(true to 0) }
    var maxLayerY by remember(structure.id) { mutableIntStateOf((structure.sizeY - 1).coerceAtLeast(0)) }

    val selectPreset: (CameraPreset) -> Unit = { preset ->
        activePreset = preset
        presetTrigger = preset to (presetTrigger.second + 1)
    }

    val isDownloadingThis = downloadState is DownloadState.Downloading && downloadState.structureId == structure.id
    val successForThis = (downloadState as? DownloadState.Success)?.takeIf { it.structureId == structure.id }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("back_to_list_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver a la lista",
                    )
                }
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(
                    text = structure.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${structure.sanitizedFileName} • ${formatSourceLabel(structure.source)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = "${structure.sizeX}×${structure.sizeY}×${structure.sizeZ}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Segmented Tabs: Vista 3D vs Bloques
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_viewer_button"),
                icon = {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            ) {
                Text(stringResource(R.string.tab_viewer))
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_palette_button"),
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            ) {
                Text("${stringResource(R.string.tab_palette)} (${structure.paletteEntries.size})")
            }
        }

        if (selectedTab == 0) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Interactive OpenGL 3D Viewport Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(22.dp),
                        )
                        .background(Color(0xFF101726)),
                ) {
                    if (!isFullscreen) {
                        StructureViewerViewport(
                            structure = structure,
                            showGrid = showGrid,
                            autoRotate = autoRotate,
                            isFullscreen = false,
                            showGestureHint = showGestureHint,
                            cameraPresetTrigger = presetTrigger,
                            zoomCommandTrigger = zoomTrigger,
                            maxYInclusive = maxLayerY,
                            texturePackVersion = texturePackVersion,
                            onToggleGrid = { showGrid = !showGrid },
                            onToggleAutoRotate = { autoRotate = !autoRotate },
                            onResetCamera = { selectPreset(CameraPreset.ISO) },
                            onToggleFullscreen = { isFullscreen = true },
                            onZoomIn = { zoomTrigger = true to (zoomTrigger.second + 1) },
                            onZoomOut = { zoomTrigger = false to (zoomTrigger.second + 1) },
                            onFirstInteract = { showGestureHint = false },
                            onUserCameraMove = { activePreset = null },
                            onDoubleTapReset = { activePreset = CameraPreset.ISO },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Camera Presets Row
                CameraPresetsRow(
                    activePreset = activePreset,
                    onSelectPreset = selectPreset,
                )

                // Layer-by-layer Y-slice control
                LayerSliceControl(
                    maxLayerY = maxLayerY,
                    sizeY = structure.sizeY,
                    onLayerChange = { maxLayerY = it },
                    onResetFull = { maxLayerY = (structure.sizeY - 1).coerceAtLeast(0) },
                )

                // Stats summary row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricPill(
                        label = stringResource(R.string.dimensions_label),
                        value = "${structure.sizeX}×${structure.sizeY}×${structure.sizeZ}",
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = stringResource(R.string.blocks_label),
                        value = "${structure.solidBlockCount}",
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = stringResource(R.string.size_label),
                        value = formatBytes(structure.rawBytes.size.toLong()),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Optimized Android Download & Minecraft Auto-Launch Card
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Abrir automáticamente en Minecraft",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Al completar la descarga directa, abre el .mcstructure en Minecraft Bedrock.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoOpenInMinecraft,
                                onCheckedChange = onToggleAutoOpen,
                                modifier = Modifier.testTag("auto_open_switch"),
                            )
                        }

                        Button(
                            onClick = { onDownloadDirect(structure) },
                            enabled = !isDownloadingThis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("download_direct_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (isDownloadingThis) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Guardando archivo…")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (autoOpenInMinecraft) {
                                        "Descargar y abrir en Minecraft"
                                    } else {
                                        stringResource(R.string.action_download_direct)
                                    },
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onSaveAsCustom(structure) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_as_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_save_as),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FilledTonalButton(
                                onClick = { onShare(structure) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_structure_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_share))
                            }
                        }

                        AnimatedVisibility(visible = successForThis != null) {
                            if (successForThis != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Listo para importar",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                            Text(
                                                text = successForThis.displayLocation,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { onOpenInMinecraft(structure) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("open_minecraft_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.Launch,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Abrir")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        } else {
            // Palette / Blocks Tab
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.palette_title, structure.paletteEntries.size),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(structure.paletteEntries, key = { it.name.lowercase() }) { entry ->
                    PaletteRow(
                        entry = entry,
                        totalSolid = structure.solidBlockCount,
                        texturePackVersion = texturePackVersion,
                    )
                }
            }
        }

        if (isFullscreen) {
            FullscreenStructureViewerDialog(
                structure = structure,
                showGrid = showGrid,
                autoRotate = autoRotate,
                showGestureHint = showGestureHint,
                activePreset = activePreset,
                cameraPresetTrigger = presetTrigger,
                zoomCommandTrigger = zoomTrigger,
                maxLayerY = maxLayerY,
                texturePackVersion = texturePackVersion,
                onToggleGrid = { showGrid = !showGrid },
                onToggleAutoRotate = { autoRotate = !autoRotate },
                onResetCamera = { selectPreset(CameraPreset.ISO) },
                onSelectPreset = selectPreset,
                onZoomIn = { zoomTrigger = true to (zoomTrigger.second + 1) },
                onZoomOut = { zoomTrigger = false to (zoomTrigger.second + 1) },
                onLayerChange = { maxLayerY = it },
                onResetLayerFull = { maxLayerY = (structure.sizeY - 1).coerceAtLeast(0) },
                onFirstInteract = { showGestureHint = false },
                onUserCameraMove = { activePreset = null },
                onDoubleTapReset = { activePreset = CameraPreset.ISO },
                onDismiss = { isFullscreen = false },
            )
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PaletteRow(
    entry: BlockPaletteEntry,
    totalSolid: Int,
    texturePackVersion: Int,
) {
    val percent = if (totalSolid > 0) (entry.count * 100f / totalSolid) else 0f
    val textureBitmap = remember(entry.name, entry.colorArgb, texturePackVersion) {
        MinecraftItemIconRenderer.getItemIconBitmap(entry.name, entry.colorArgb, texturePackVersion)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = textureBitmap,
                    contentDescription = entry.shortName,
                    filterQuality = FilterQuality.None,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.shortName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (entry.statesSummary.isNotBlank()) "${entry.name} (${entry.statesSummary})" else entry.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${entry.count}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = String.format("%.1f%%", percent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

fun formatSourceLabel(source: StructureSource): String = when (source) {
    StructureSource.LEVEL_DB -> "Base del mundo (DB)"
    StructureSource.ARCHIVE_FILE -> "Archivo en paquete"
    StructureSource.STANDALONE_FILE -> "Archivo directo"
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
    else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
}
