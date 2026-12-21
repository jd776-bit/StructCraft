package com.example.model

import android.net.Uri

enum class StructureSource {
    LEVEL_DB,
    ARCHIVE_FILE,
    STANDALONE_FILE,
}

data class BlockPaletteEntry(
    val name: String,
    val shortName: String,
    val statesSummary: String,
    val count: Int,
    val colorArgb: Int,
    val isTranslucent: Boolean,
)

class VoxelGrid(
    val sizeX: Int,
    val sizeY: Int,
    val sizeZ: Int,
    val blockPaletteIndices: IntArray,
    val paletteColors: IntArray,
    val paletteTranslucent: BooleanArray,
    val paletteBlockNames: Array<String> = Array(paletteColors.size) { "minecraft:stone" },
    val paletteStates: Array<Map<String, String>> = Array(paletteColors.size) { emptyMap() },
) {
    fun indexOf(x: Int, y: Int, z: Int): Int {
        return x * (sizeY * sizeZ) + y * sizeZ + z
    }

    fun getPaletteIndex(x: Int, y: Int, z: Int): Int {
        if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) return -1
        val idx = indexOf(x, y, z)
        return if (idx in blockPaletteIndices.indices) blockPaletteIndices[idx] else -1
    }
}

data class McStructureItem(
    val id: String,
    val name: String,
    val displayName: String,
    val archivePath: String,
    val source: StructureSource,
    val sizeX: Int,
    val sizeY: Int,
    val sizeZ: Int,
    val solidBlockCount: Int,
    val totalVolume: Int,
    val rawBytes: ByteArray,
    val paletteEntries: List<BlockPaletteEntry>,
    val voxelGrid: VoxelGrid,
    val debugNbtSummary: String = "",
) {
    val sanitizedFileName: String
        get() {
            val normalized = java.text.Normalizer.normalize(
                name.substringAfter(':').substringAfterLast('/'),
                java.text.Normalizer.Form.NFD,
            ).replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            val base = normalized
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .ifEmpty { "estructura" }
            return if (base.endsWith(".mcstructure", ignoreCase = true)) base else "$base.mcstructure"
        }
}

data class WorldScanDiagnostics(
    val isZipArchive: Boolean,
    val zipEntriesCount: Int,
    val hasLevelDat: Boolean,
    val ldbFilesCount: Int,
    val logFilesCount: Int,
    val levelDbRecordsCount: Int,
    val structureTemplateKeysFound: Int,
    val archiveMcStructureFilesFound: Int,
    val parseWarnings: List<String> = emptyList(),
    val structureSummaries: List<String> = emptyList(),
) {
    fun toCopyableText(worldName: String, fileName: String, fileSizeBytes: Long, detectedCount: Int): String {
        return buildString {
            appendLine("=== Diagnóstico StructCraft ===")
            appendLine("Archivo: $fileName ($fileSizeBytes bytes)")
            appendLine("Mundo: $worldName")
            appendLine("ZIP válido: $isZipArchive | Entradas ZIP: $zipEntriesCount | level.dat: $hasLevelDat")
            appendLine("LevelDB: $ldbFilesCount .ldb, $logFilesCount .log, $levelDbRecordsCount registros totales")
            appendLine("Claves structuretemplate_: $structureTemplateKeysFound")
            appendLine("Archivos .mcstructure en ZIP: $archiveMcStructureFilesFound")
            appendLine("Estructuras válidas detectadas: $detectedCount")
            if (structureSummaries.isNotEmpty()) {
                structureSummaries.forEach { appendLine(" - $it") }
            }
            if (parseWarnings.isNotEmpty()) {
                appendLine("Avisos: ${parseWarnings.joinToString("; ")}")
            }
        }.trim()
    }
}

data class McWorldReport(
    val worldName: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val structures: List<McStructureItem>,
    val scannedEntriesCount: Int,
    val levelDbRecordsCount: Int,
    val diagnostics: WorldScanDiagnostics,
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val structureId: String) : DownloadState
    data class Success(
        val structureId: String,
        val fileName: String,
        val displayLocation: String,
        val shareUri: Uri,
        val timestampMs: Long,
        val autoOpened: Boolean = false,
    ) : DownloadState
    data class Error(val message: String) : DownloadState
}

data class DownloadedFileRecord(
    val structureId: String,
    val fileName: String,
    val displayLocation: String,
    val shareUri: Uri,
    val sizeBytes: Int,
    val timestampMs: Long,
)
