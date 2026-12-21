package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.McStructureItem
import com.example.viewer3d.CameraPreset
import com.example.viewer3d.Structure3DViewer
import kotlin.math.roundToInt

@Composable
fun StructureViewerViewport(
    structure: McStructureItem,
    showGrid: Boolean,
    autoRotate: Boolean,
    isFullscreen: Boolean,
    showGestureHint: Boolean,
    cameraPresetTrigger: Pair<CameraPreset, Int>,
    zoomCommandTrigger: Pair<Boolean, Int>,
    maxYInclusive: Int?,
    texturePackVersion: Int,
    onToggleGrid: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onResetCamera: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onFirstInteract: () -> Unit,
    onUserCameraMove: () -> Unit,
    onDoubleTapReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.background(Color(0xFF101726))) {
        Structure3DViewer(
            structure = structure,
            showGrid = showGrid,
            autoRotate = autoRotate,
            cameraPresetTrigger = cameraPresetTrigger,
            zoomCommandTrigger = zoomCommandTrigger,
            maxYInclusive = maxYInclusive,
            texturePackVersion = texturePackVersion,
            onFirstInteract = onFirstInteract,
            onUserCameraMove = onUserCameraMove,
            onDoubleTapReset = onDoubleTapReset,
            modifier = Modifier
                .fillMaxSize()
                .testTag("webgl_3d_canvas"),
        )

        // Top-left OpenGL badge
        Surface(
            color = Color(0xAA0B0F17),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    text = "OpenGL 3D",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }

        // Top-right quick controls (Auto-rotate, Grid, Reset, Fullscreen)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ViewerOverlayIconButton(
                onClick = onToggleAutoRotate,
                contentDescription = stringResource(R.string.action_auto_rotate),
                tag = "auto_rotate_button",
                active = autoRotate,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = stringResource(R.string.action_auto_rotate),
                        tint = if (autoRotate) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
            ViewerOverlayIconButton(
                onClick = onToggleGrid,
                contentDescription = stringResource(R.string.action_toggle_grid),
                tag = "toggle_grid_button",
                active = showGrid,
                icon = {
                    Icon(
                        imageVector = if (showGrid) Icons.Filled.GridOn else Icons.Outlined.GridOff,
                        contentDescription = stringResource(R.string.action_toggle_grid),
                        tint = if (showGrid) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
            ViewerOverlayIconButton(
                onClick = onResetCamera,
                contentDescription = stringResource(R.string.action_reset_camera),
                tag = "reset_camera_button",
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.action_reset_camera),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
            ViewerOverlayIconButton(
                onClick = onToggleFullscreen,
                contentDescription = stringResource(
                    if (isFullscreen) R.string.action_fullscreen_close else R.string.action_fullscreen_open,
                ),
                tag = "fullscreen_viewer_button",
                icon = {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = stringResource(
                            if (isFullscreen) R.string.action_fullscreen_close else R.string.action_fullscreen_open,
                        ),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                },
            )
        }

        // Bottom-left discrete zoom +/- buttons for one-handed use
        Surface(
            color = Color(0xAA0B0F17),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onZoomIn,
                    modifier = Modifier.testTag("zoom_in_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.action_zoom_in),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                )
                IconButton(
                    onClick = onZoomOut,
                    modifier = Modifier.testTag("zoom_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.action_zoom_out),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Bottom-right gesture hint that fades away after first touch
        AnimatedVisibility(
            visible = showGestureHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(start = 68.dp, end = 10.dp, bottom = 10.dp),
        ) {
            Surface(
                color = Color(0x990B0F17),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.gesture_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1),
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ViewerOverlayIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    tag: String,
    active: Boolean = false,
    icon: @Composable () -> Unit,
) {
    Surface(
        color = if (active) Color(0xDD111D2D) else Color(0xAA0B0F17),
        shape = CircleShape,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(tag),
        ) {
            icon()
        }
    }
}

@Composable
fun CameraPresetsRow(
    activePreset: CameraPreset?,
    onSelectPreset: (CameraPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CameraPresetChipItem(
            label = stringResource(R.string.preset_iso),
            selected = activePreset == CameraPreset.ISO,
            tag = "preset_iso_button",
            onClick = { onSelectPreset(CameraPreset.ISO) },
        )
        CameraPresetChipItem(
            label = stringResource(R.string.preset_front),
            selected = activePreset == CameraPreset.FRONT,
            tag = "preset_front_button",
            onClick = { onSelectPreset(CameraPreset.FRONT) },
        )
        CameraPresetChipItem(
            label = stringResource(R.string.preset_back),
            selected = activePreset == CameraPreset.BACK,
            tag = "preset_back_button",
            onClick = { onSelectPreset(CameraPreset.BACK) },
        )
        CameraPresetChipItem(
            label = stringResource(R.string.preset_top),
            selected = activePreset == CameraPreset.TOP,
            tag = "preset_top_button",
            onClick = { onSelectPreset(CameraPreset.TOP) },
        )
        CameraPresetChipItem(
            label = stringResource(R.string.preset_side),
            selected = activePreset == CameraPreset.SIDE,
            tag = "preset_side_button",
            onClick = { onSelectPreset(CameraPreset.SIDE) },
        )
    }
}

@Composable
private fun CameraPresetChipItem(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier
            .height(48.dp)
            .testTag(tag),
    )
}

@Composable
fun LayerSliceControl(
    maxLayerY: Int,
    sizeY: Int,
    onLayerChange: (Int) -> Unit,
    onResetFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sizeY <= 1) return
    val isSliced = maxLayerY < sizeY - 1
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Layers,
                    contentDescription = null,
                    tint = if (isSliced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.layer_slice_label, maxLayerY + 1, sizeY),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (isSliced) {
                    TextButton(
                        onClick = onResetFull,
                        modifier = Modifier.testTag("layer_slice_reset_button"),
                    ) {
                        Text(stringResource(R.string.layer_slice_full))
                    }
                }
            }
            Slider(
                value = maxLayerY.toFloat(),
                onValueChange = { value ->
                    val next = value.roundToInt().coerceIn(0, sizeY - 1)
                    if (next != maxLayerY) {
                        onLayerChange(next)
                    }
                },
                valueRange = 0f..(sizeY - 1).toFloat(),
                steps = (sizeY - 2).coerceAtLeast(0),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("layer_slice_slider"),
            )
        }
    }
}

@Composable
fun FullscreenStructureViewerDialog(
    structure: McStructureItem,
    showGrid: Boolean,
    autoRotate: Boolean,
    showGestureHint: Boolean,
    activePreset: CameraPreset?,
    cameraPresetTrigger: Pair<CameraPreset, Int>,
    zoomCommandTrigger: Pair<Boolean, Int>,
    maxLayerY: Int,
    texturePackVersion: Int,
    onToggleGrid: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onResetCamera: () -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onLayerChange: (Int) -> Unit,
    onResetLayerFull: () -> Unit,
    onFirstInteract: () -> Unit,
    onUserCameraMove: () -> Unit,
    onDoubleTapReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0F17))
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = structure.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            StructureViewerViewport(
                structure = structure,
                showGrid = showGrid,
                autoRotate = autoRotate,
                isFullscreen = true,
                showGestureHint = showGestureHint,
                cameraPresetTrigger = cameraPresetTrigger,
                zoomCommandTrigger = zoomCommandTrigger,
                maxYInclusive = maxLayerY,
                texturePackVersion = texturePackVersion,
                onToggleGrid = onToggleGrid,
                onToggleAutoRotate = onToggleAutoRotate,
                onResetCamera = onResetCamera,
                onToggleFullscreen = onDismiss,
                onZoomIn = onZoomIn,
                onZoomOut = onZoomOut,
                onFirstInteract = onFirstInteract,
                onUserCameraMove = onUserCameraMove,
                onDoubleTapReset = onDoubleTapReset,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp)),
            )

            CameraPresetsRow(
                activePreset = activePreset,
                onSelectPreset = onSelectPreset,
            )

            LayerSliceControl(
                maxLayerY = maxLayerY,
                sizeY = structure.sizeY,
                onLayerChange = onLayerChange,
                onResetFull = onResetLayerFull,
            )
        }
    }
}
