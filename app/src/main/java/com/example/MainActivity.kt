package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.McStructureItem
import com.example.ui.MainScreen
import com.example.ui.theme.StructCraftTheme
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StructCraftTheme {
                val context = LocalContext.current
                val viewModel: MainViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var pendingCustomSaveStructure by remember { mutableStateOf<McStructureItem?>(null) }

                LaunchedEffect(Unit) {
                    viewModel.ensureTexturePackLoaded(context)
                }

                val openWorldLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.loadWorldFromUri(context, uri)
                    }
                }

                val openTexturePackLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.importTexturePackFromUri(context, uri)
                    }
                }

                val saveCustomLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
                ) { uri ->
                    val target = pendingCustomSaveStructure
                    pendingCustomSaveStructure = null
                    if (uri != null && target != null) {
                        viewModel.saveStructureToCustomUri(context, target, uri)
                    }
                }

                MainScreen(
                    uiState = uiState,
                    onPickWorldFile = {
                        openWorldLauncher.launch(arrayOf("*/*"))
                    },
                    onLoadSampleWorld = {
                        viewModel.loadSampleWorld(context)
                    },
                    onSelectStructure = viewModel::selectStructure,
                    onClearSelection = viewModel::clearSelection,
                    onCloseWorld = viewModel::closeWorld,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSourceFilterChange = viewModel::updateSourceFilter,
                    onToggleAutoOpen = viewModel::toggleAutoOpen,
                    onDownloadDirect = { item ->
                        viewModel.downloadStructureDirect(context, item)
                    },
                    onSaveAsCustom = { item ->
                        pendingCustomSaveStructure = item
                        saveCustomLauncher.launch(item.sanitizedFileName)
                    },
                    onShareStructure = { item ->
                        viewModel.shareStructure(context, item)
                    },
                    onOpenInMinecraft = { item ->
                        viewModel.openInMinecraft(context, item)
                    },
                    onConsumeSnackbar = viewModel::consumeSnackbar,
                    onDismissError = viewModel::dismissError,
                    onDownloadOfficialTextures = {
                        viewModel.downloadOfficialTextures(context)
                    },
                    onPickTexturePackZip = {
                        openTexturePackLauncher.launch(arrayOf("*/*"))
                    },
                    onToggleOfficialTextures = { enabled ->
                        viewModel.toggleOfficialTextures(context, enabled)
                    },
                    onClearOfficialTextures = {
                        viewModel.clearOfficialTextures(context)
                    },
                    onDismissTexturePackError = viewModel::dismissTexturePackError,
                )
            }
        }
    }
}
