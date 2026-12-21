package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.McStructureItem
import com.example.model.McWorldReport
import com.example.model.StructureSource
import com.example.viewmodel.MainUiState
import com.example.viewmodel.SourceFilter
import com.example.viewmodel.TexturePackUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: MainUiState,
    onPickWorldFile: () -> Unit,
    onLoadSampleWorld: () -> Unit,
    onSelectStructure: (String) -> Unit,
    onClearSelection: () -> Unit,
    onCloseWorld: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSourceFilterChange: (SourceFilter) -> Unit,
    onToggleAutoOpen: (Boolean) -> Unit,
    onDownloadDirect: (McStructureItem) -> Unit,
    onSaveAsCustom: (McStructureItem) -> Unit,
    onShareStructure: (McStructureItem) -> Unit,
    onOpenInMinecraft: (McStructureItem) -> Unit,
    onConsumeSnackbar: () -> Unit,
    onDismissError: () -> Unit,
    onDownloadOfficialTextures: () -> Unit,
    onPickTexturePackZip: () -> Unit,
    onToggleOfficialTextures: (Boolean) -> Unit,
    onClearOfficialTextures: () -> Unit,
    onDismissTexturePackError: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showTexturesDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeSnackbar()
    }

    if (showTexturesDialog) {
        TexturePackDialog(
            state = uiState.texturePack,
            onDownloadFromGitHub = onDownloadOfficialTextures,
            onPickZipPack = onPickTexturePackZip,
            onToggleEnabled = onToggleOfficialTextures,
            onClearPack = onClearOfficialTextures,
            onDismissError = onDismissTexturePackError,
            onDismiss = { showTexturesDialog = false },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (uiState.worldReport != null && uiState.selectedStructure == null) {
                        IconButton(
                            onClick = onCloseWorld,
                            modifier = Modifier.testTag("back_to_home_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver a la primera pantalla",
                            )
                        }
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ViewInAr,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            if (uiState.worldReport != null) {
                                Text(
                                    text = uiState.worldReport.worldName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (uiState.worldReport != null) {
                        IconButton(
                            onClick = onPickWorldFile,
                            modifier = Modifier.testTag("change_world_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderZip,
                                contentDescription = stringResource(R.string.action_change_world),
                            )
                        }
                    }
                    IconButton(
                        onClick = { showTexturesDialog = true },
                        modifier = Modifier.testTag("textures_pack_button"),
                    ) {
                        val activePack = uiState.texturePack.installedPack?.enabled == true
                        BadgedBox(
                            badge = {
                                if (activePack || uiState.texturePack.isLoading) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = stringResource(R.string.textures_title),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isExpanded = maxWidth >= 840.dp

            when {
                uiState.isScanning -> {
                    ScanningOverlay()
                }

                uiState.worldReport == null -> {
                    WelcomeImportView(
                        errorMessage = uiState.errorMessage,
                        texturePackState = uiState.texturePack,
                        onPickWorldFile = onPickWorldFile,
                        onLoadSampleWorld = onLoadSampleWorld,
                        onOpenTexturesDialog = { showTexturesDialog = true },
                        onDismissError = onDismissError,
                    )
                }

                isExpanded -> {
                    BackHandler(onBack = onCloseWorld)
                    Row(modifier = Modifier.fillMaxSize()) {
                        WorldBrowserPane(
                            report = uiState.worldReport,
                            structures = uiState.filteredStructures,
                            selectedStructureId = uiState.selectedStructureId,
                            searchQuery = uiState.searchQuery,
                            sourceFilter = uiState.sourceFilter,
                            onSearchQueryChange = onSearchQueryChange,
                            onSourceFilterChange = onSourceFilterChange,
                            onSelectStructure = onSelectStructure,
                            onDownloadDirect = onDownloadDirect,
                            onPickWorldFile = onPickWorldFile,
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight(),
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                        val selected = uiState.selectedStructure ?: uiState.filteredStructures.firstOrNull()
                        if (selected != null) {
                            StructureDetailPane(
                                structure = selected,
                                downloadState = uiState.downloadState,
                                autoOpenInMinecraft = uiState.autoOpenInMinecraft,
                                showBackButton = false,
                                texturePackVersion = uiState.texturePack.version,
                                onBack = onClearSelection,
                                onToggleAutoOpen = onToggleAutoOpen,
                                onDownloadDirect = onDownloadDirect,
                                onSaveAsCustom = onSaveAsCustom,
                                onShare = onShareStructure,
                                onOpenInMinecraft = onOpenInMinecraft,
                                modifier = Modifier
                                    .weight(0.58f)
                                    .fillMaxHeight(),
                            )
                        } else {
                            EmptyDetailPrompt(
                                modifier = Modifier
                                    .weight(0.58f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }

                else -> {
                    val selected = uiState.selectedStructure
                    if (selected != null) {
                        BackHandler(onBack = onClearSelection)
                    } else {
                        BackHandler(onBack = onCloseWorld)
                    }

                    AnimatedContent(
                        targetState = selected,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "world_to_3d_detail",
                    ) { targetStructure ->
                        if (targetStructure == null) {
                            WorldBrowserPane(
                                report = uiState.worldReport,
                                structures = uiState.filteredStructures,
                                selectedStructureId = null,
                                searchQuery = uiState.searchQuery,
                                sourceFilter = uiState.sourceFilter,
                                onSearchQueryChange = onSearchQueryChange,
                                onSourceFilterChange = onSourceFilterChange,
                                onSelectStructure = onSelectStructure,
                                onDownloadDirect = onDownloadDirect,
                                onPickWorldFile = onPickWorldFile,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            StructureDetailPane(
                                structure = targetStructure,
                                downloadState = uiState.downloadState,
                                autoOpenInMinecraft = uiState.autoOpenInMinecraft,
                                showBackButton = true,
                                texturePackVersion = uiState.texturePack.version,
                                onBack = onClearSelection,
                                onToggleAutoOpen = onToggleAutoOpen,
                                onDownloadDirect = onDownloadDirect,
                                onSaveAsCustom = onSaveAsCustom,
                                onShare = onShareStructure,
                                onOpenInMinecraft = onOpenInMinecraft,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanningOverlay() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(R.string.scanning_world),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Leyendo archivos .mcstructure y registros structuretemplate_ de LevelDB…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WelcomeImportView(
    errorMessage: String?,
    texturePackState: TexturePackUiState,
    onPickWorldFile: () -> Unit,
    onLoadSampleWorld: () -> Unit,
    onOpenTexturesDialog: () -> Unit,
    onDismissError: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissError) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Cerrar error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            // Hero Card with clear explanation of what the app does
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "BEDROCK .MCWORLD → .MCSTRUCTURE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }

                        Text(
                            text = stringResource(R.string.hero_title),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = stringResource(R.string.hero_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.hero_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onPickWorldFile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("select_mcworld_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderZip,
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.action_select_mcworld),
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        OutlinedButton(
                            onClick = onLoadSampleWorld,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("load_sample_world_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_load_sample))
                        }
                    }
                }
            }

            // Official Mojang texture pack quick access card
            Card(
                onClick = onOpenTexturesDialog,
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("welcome_textures_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(10.dp).size(22.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.textures_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val pack = texturePackState.installedPack
                        val subtitle = when {
                            texturePackState.isLoading ->
                                texturePackState.progressMessage ?: "Descargando texturas…"
                            pack != null && pack.enabled ->
                                "Activas (${pack.tagName} • ${pack.textureCount} bloques)"
                            pack != null ->
                                "Pausadas (${pack.textureCount} disponibles)"
                            else ->
                                "Descargar de GitHub (Mojang/bedrock-samples) o .zip"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pack?.enabled == true) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 3-step feature overview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StepMiniCard(
                    number = "01",
                    title = "Detecta todo",
                    desc = "Escanea paquetes y LevelDB del mundo.",
                    modifier = Modifier.weight(1f),
                )
                StepMiniCard(
                    number = "02",
                    title = "Vista 3D",
                    desc = "Rota, haz zoom y explora bloques en 3D.",
                    modifier = Modifier.weight(1f),
                )
                StepMiniCard(
                    number = "03",
                    title = "Abre directo",
                    desc = "Descarga y lanza en Minecraft Android.",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StepMiniCard(
    number: String,
    title: String,
    desc: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WorldBrowserPane(
    report: McWorldReport,
    structures: List<McStructureItem>,
    selectedStructureId: String?,
    searchQuery: String,
    sourceFilter: SourceFilter,
    onSearchQueryChange: (String) -> Unit,
    onSourceFilterChange: (SourceFilter) -> Unit,
    onSelectStructure: (String) -> Unit,
    onDownloadDirect: (McStructureItem) -> Unit,
    onPickWorldFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        // World Summary Header
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = report.worldName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.world_summary_format,
                        report.structures.size,
                        formatBytes(report.fileSizeBytes),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Search & Source Filter
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = {
                Icon(imageVector = Icons.Filled.Search, contentDescription = null)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("search_structures_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = sourceFilter == SourceFilter.ALL,
                onClick = { onSourceFilterChange(SourceFilter.ALL) },
                label = { Text(stringResource(R.string.filter_all)) },
                modifier = Modifier.height(48.dp).testTag("filter_all_chip"),
            )
            FilterChip(
                selected = sourceFilter == SourceFilter.LEVEL_DB,
                onClick = { onSourceFilterChange(SourceFilter.LEVEL_DB) },
                label = { Text(stringResource(R.string.filter_db)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Storage,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                modifier = Modifier.height(48.dp).testTag("filter_db_chip"),
            )
            FilterChip(
                selected = sourceFilter == SourceFilter.ARCHIVE_FILE,
                onClick = { onSourceFilterChange(SourceFilter.ARCHIVE_FILE) },
                label = { Text(stringResource(R.string.filter_pack)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                modifier = Modifier.height(48.dp).testTag("filter_pack_chip"),
            )
        }

        if (structures.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewInAr,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = stringResource(R.string.empty_structures_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.empty_structures_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onPickWorldFile,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(stringResource(R.string.action_select_mcworld))
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(structures, key = { it.id }) { item ->
                    StructureListCard(
                        item = item,
                        isSelected = item.id == selectedStructureId,
                        onSelect = { onSelectStructure(item.id) },
                        onQuickDownload = { onDownloadDirect(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StructureListCard(
    item: McStructureItem,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onQuickDownload: () -> Unit,
) {
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(width = if (isSelected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .testTag("structure_card_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Color palette preview mosaic
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(6.dp),
            ) {
                val topColors = item.paletteEntries.take(4)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(topColors.getOrNull(0)?.colorArgb ?: 0xFF10B981.toInt())),
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(topColors.getOrNull(1)?.colorArgb ?: 0xFF64748B.toInt())),
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(topColors.getOrNull(2)?.colorArgb ?: 0xFF334155.toInt())),
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(topColors.getOrNull(3)?.colorArgb ?: 0xFF475569.toInt())),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = if (item.source == StructureSource.LEVEL_DB) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = if (item.source == StructureSource.LEVEL_DB) "DB" else "Pack",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.source == StructureSource.LEVEL_DB) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = "${item.sizeX}×${item.sizeY}×${item.sizeZ} • ${item.solidBlockCount} blq",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "${item.sanitizedFileName} (${formatBytes(item.rawBytes.size.toLong())})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FilledTonalIconButton(
                onClick = onQuickDownload,
                modifier = Modifier.testTag("quick_download_${item.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Descargar ${item.sanitizedFileName}",
                )
            }
        }
    }
}

@Composable
private fun EmptyDetailPrompt(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Filled.ViewInAr,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(20.dp).size(36.dp),
                )
            }
            Text(
                text = stringResource(R.string.select_structure_prompt),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

