package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.export.StructureDownloadManager
import com.example.model.DownloadState
import com.example.model.McStructureItem
import com.example.model.McWorldReport
import com.example.model.StructureSource
import com.example.parser.McWorldParser
import com.example.parser.SampleWorldGenerator
import com.example.ui.BedrockTexturePackManager
import com.example.ui.MinecraftBlockTextureGenerator
import com.example.ui.TexturePackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

enum class SourceFilter {
    ALL,
    LEVEL_DB,
    ARCHIVE_FILE,
}

data class TexturePackUiState(
    val isLoading: Boolean = false,
    val progressMessage: String? = null,
    val installedPack: TexturePackInfo? = null,
    val errorMessage: String? = null,
    val version: Int = 0,
)

data class MainUiState(
    val worldReport: McWorldReport? = null,
    val isScanning: Boolean = false,
    val errorMessage: String? = null,
    val selectedStructureId: String? = null,
    val searchQuery: String = "",
    val sourceFilter: SourceFilter = SourceFilter.ALL,
    val autoOpenInMinecraft: Boolean = true,
    val downloadState: DownloadState = DownloadState.Idle,
    val snackbarMessage: String? = null,
    val texturePack: TexturePackUiState = TexturePackUiState(),
) {
    val selectedStructure: McStructureItem?
        get() = worldReport?.structures?.firstOrNull { it.id == selectedStructureId }

    val filteredStructures: List<McStructureItem>
        get() {
            val all = worldReport?.structures ?: return emptyList()
            val query = searchQuery.trim().lowercase()
            return all.filter { item ->
                val matchesSource = when (sourceFilter) {
                    SourceFilter.ALL -> true
                    SourceFilter.LEVEL_DB -> item.source == StructureSource.LEVEL_DB
                    SourceFilter.ARCHIVE_FILE -> item.source != StructureSource.LEVEL_DB
                }
                val matchesQuery = query.isEmpty() ||
                    item.displayName.lowercase().contains(query) ||
                    item.name.lowercase().contains(query) ||
                    item.paletteEntries.any { it.shortName.lowercase().contains(query) || it.name.lowercase().contains(query) }
                matchesSource && matchesQuery
            }
        }
}

class MainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    private var texturePackChecked = false

    fun ensureTexturePackLoaded(context: Context) {
        if (texturePackChecked) return
        texturePackChecked = true
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                BedrockTexturePackManager.loadCachedPack(context)
            }
            if (info != null) {
                MinecraftBlockTextureGenerator.invalidateCache()
                _uiState.update { state ->
                    state.copy(
                        texturePack = state.texturePack.copy(
                            installedPack = info,
                            version = state.texturePack.version + 1,
                        ),
                    )
                }
            }
        }
    }

    fun downloadOfficialTextures(context: Context) {
        if (_uiState.value.texturePack.isLoading) return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    texturePack = state.texturePack.copy(
                        isLoading = true,
                        progressMessage = "Conectando con GitHub de Mojang…",
                        errorMessage = null,
                    ),
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    BedrockTexturePackManager.downloadFromMojangGitHub(context) { msg ->
                        _uiState.update { s ->
                            s.copy(texturePack = s.texturePack.copy(progressMessage = msg))
                        }
                    }
                }
            }
            result.fold(
                onSuccess = { info ->
                    MinecraftBlockTextureGenerator.invalidateCache()
                    _uiState.update { state ->
                        state.copy(
                            texturePack = state.texturePack.copy(
                                isLoading = false,
                                progressMessage = null,
                                installedPack = info,
                                errorMessage = null,
                                version = state.texturePack.version + 1,
                            ),
                            snackbarMessage = "Texturas oficiales (${info.tagName}) listas: ${info.textureCount} bloques",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            texturePack = state.texturePack.copy(
                                isLoading = false,
                                progressMessage = null,
                                errorMessage = err.message ?: "No se pudieron descargar las texturas desde GitHub.",
                            ),
                        )
                    }
                },
            )
        }
    }

    fun importTexturePackFromUri(context: Context, uri: Uri) {
        if (_uiState.value.texturePack.isLoading) return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    texturePack = state.texturePack.copy(
                        isLoading = true,
                        progressMessage = "Leyendo archivo de texturas…",
                        errorMessage = null,
                    ),
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    BedrockTexturePackManager.importFromUri(context, uri) { msg ->
                        _uiState.update { s ->
                            s.copy(texturePack = s.texturePack.copy(progressMessage = msg))
                        }
                    }
                }
            }
            result.fold(
                onSuccess = { info ->
                    MinecraftBlockTextureGenerator.invalidateCache()
                    _uiState.update { state ->
                        state.copy(
                            texturePack = state.texturePack.copy(
                                isLoading = false,
                                progressMessage = null,
                                installedPack = info,
                                errorMessage = null,
                                version = state.texturePack.version + 1,
                            ),
                            snackbarMessage = "Paquete importado: ${info.textureCount} texturas detectadas",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            texturePack = state.texturePack.copy(
                                isLoading = false,
                                progressMessage = null,
                                errorMessage = err.message ?: "No se pudo importar el paquete de texturas.",
                            ),
                        )
                    }
                },
            )
        }
    }

    fun toggleOfficialTextures(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                BedrockTexturePackManager.setEnabled(context, enabled)
            }
            if (updated != null) {
                MinecraftBlockTextureGenerator.invalidateCache()
                _uiState.update { state ->
                    state.copy(
                        texturePack = state.texturePack.copy(
                            installedPack = updated,
                            version = state.texturePack.version + 1,
                        ),
                        snackbarMessage = if (enabled) {
                            "Usando texturas oficiales de Minecraft"
                        } else {
                            "Usando texturas integradas de StructCraft"
                        },
                    )
                }
            }
        }
    }

    fun clearOfficialTextures(context: Context) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                BedrockTexturePackManager.clearPack(context)
            }
            MinecraftBlockTextureGenerator.invalidateCache()
            _uiState.update { state ->
                state.copy(
                    texturePack = TexturePackUiState(
                        version = state.texturePack.version + 1,
                    ),
                    snackbarMessage = "Caché de texturas oficiales eliminada",
                )
            }
        }
    }

    fun dismissTexturePackError() {
        _uiState.update { state ->
            state.copy(texturePack = state.texturePack.copy(errorMessage = null))
        }
    }

    fun loadWorldFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    errorMessage = null,
                    downloadState = DownloadState.Idle,
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val (fileName, fileSize) = queryFileMeta(context, uri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        McWorldParser.parseFromStream(stream, fileName, fileSize)
                    } ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado.")
                }
            }
            result.fold(
                onSuccess = { report ->
                    _uiState.update {
                        it.copy(
                            worldReport = report,
                            isScanning = false,
                            selectedStructureId = null,
                            searchQuery = "",
                            sourceFilter = SourceFilter.ALL,
                            errorMessage = null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            errorMessage = err.message ?: "Error al analizar el archivo.",
                        )
                    }
                },
            )
        }
    }

    fun loadSampleWorld(context: Context) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    errorMessage = null,
                    downloadState = DownloadState.Idle,
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = SampleWorldGenerator.createSampleMcWorldBytes()
                    McWorldParser.parseFromStream(
                        inputStream = ByteArrayInputStream(bytes),
                        fileName = "mundo_muestra.mcworld",
                        fileSizeBytes = bytes.size.toLong(),
                    )
                }
            }
            result.fold(
                onSuccess = { report ->
                    _uiState.update {
                        it.copy(
                            worldReport = report,
                            isScanning = false,
                            selectedStructureId = null,
                            searchQuery = "",
                            sourceFilter = SourceFilter.ALL,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            errorMessage = err.message ?: "Error al generar mundo de muestra.",
                        )
                    }
                },
            )
        }
    }

    fun selectStructure(id: String) {
        _uiState.update {
            it.copy(
                selectedStructureId = id,
                downloadState = DownloadState.Idle,
            )
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedStructureId = null) }
    }

    fun closeWorld() {
        _uiState.update {
            it.copy(
                worldReport = null,
                selectedStructureId = null,
                searchQuery = "",
                sourceFilter = SourceFilter.ALL,
                downloadState = DownloadState.Idle,
                errorMessage = null,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateSourceFilter(filter: SourceFilter) {
        _uiState.update { it.copy(sourceFilter = filter) }
    }

    fun toggleAutoOpen(enabled: Boolean) {
        _uiState.update { it.copy(autoOpenInMinecraft = enabled) }
    }

    fun downloadStructureDirect(context: Context, structure: McStructureItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(downloadState = DownloadState.Downloading(structure.id)) }
            val saveResult = withContext(Dispatchers.IO) {
                runCatching { StructureDownloadManager.saveToDownloads(context, structure) }
            }
            saveResult.fold(
                onSuccess = { record ->
                    val shouldAutoOpen = _uiState.value.autoOpenInMinecraft
                    var feedback = "Guardado en ${record.displayLocation}"
                    var openedDirectly = false

                    if (shouldAutoOpen) {
                        when (val openRes = StructureDownloadManager.openInMinecraft(context, record.shareUri, record.fileName)) {
                            StructureDownloadManager.OpenResult.OpenedInMinecraft -> {
                                openedDirectly = true
                                feedback = "Descargado y abierto en Minecraft: ${record.fileName}"
                            }
                            StructureDownloadManager.OpenResult.OpenedSystemChooser -> {
                                feedback = "Guardado en ${record.displayLocation}. Selecciona Minecraft para importar."
                            }
                            is StructureDownloadManager.OpenResult.Failed -> {
                                feedback = "Guardado en ${record.displayLocation}"
                            }
                        }
                    }

                    _uiState.update { state ->
                        state.copy(
                            downloadState = DownloadState.Success(
                                structureId = structure.id,
                                fileName = record.fileName,
                                displayLocation = record.displayLocation,
                                shareUri = record.shareUri,
                                timestampMs = record.timestampMs,
                                autoOpened = openedDirectly,
                            ),
                            snackbarMessage = feedback,
                        )
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Error al descargar el archivo."
                    _uiState.update {
                        it.copy(
                            downloadState = DownloadState.Error(msg),
                            snackbarMessage = msg,
                        )
                    }
                },
            )
        }
    }

    fun saveStructureToCustomUri(context: Context, structure: McStructureItem, targetUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(downloadState = DownloadState.Downloading(structure.id)) }
            val result = withContext(Dispatchers.IO) {
                runCatching { StructureDownloadManager.saveToCustomUri(context, targetUri, structure) }
            }
            result.fold(
                onSuccess = { record ->
                    _uiState.update { state ->
                        state.copy(
                            downloadState = DownloadState.Success(
                                structureId = structure.id,
                                fileName = record.fileName,
                                displayLocation = record.displayLocation,
                                shareUri = record.shareUri,
                                timestampMs = record.timestampMs,
                            ),
                            snackbarMessage = "Archivo ${record.fileName} guardado correctamente",
                        )
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "No se pudo guardar el archivo."
                    _uiState.update {
                        it.copy(
                            downloadState = DownloadState.Error(msg),
                            snackbarMessage = msg,
                        )
                    }
                },
            )
        }
    }

    fun openInMinecraft(context: Context, structure: McStructureItem) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                StructureDownloadManager.prepareShareUri(context, structure)
            }
            when (val res = StructureDownloadManager.openInMinecraft(context, uri, structure.sanitizedFileName)) {
                StructureDownloadManager.OpenResult.OpenedInMinecraft -> Unit
                StructureDownloadManager.OpenResult.OpenedSystemChooser -> {
                    _uiState.update {
                        it.copy(snackbarMessage = "No se detectó Minecraft instalado; elige una app compatible.")
                    }
                }
                is StructureDownloadManager.OpenResult.Failed -> {
                    _uiState.update { it.copy(snackbarMessage = res.reason) }
                }
            }
        }
    }

    fun shareStructure(context: Context, structure: McStructureItem) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                StructureDownloadManager.prepareShareUri(context, structure)
            }
            StructureDownloadManager.shareStructure(context, uri, structure.sanitizedFileName)
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "mundo.mcworld"
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }
}
