package com.example.parser

import com.example.model.BlockPaletteEntry
import com.example.model.McStructureItem
import com.example.model.McWorldReport
import com.example.model.StructureSource
import com.example.model.VoxelGrid
import com.example.model.WorldScanDiagnostics
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

object McWorldParser {

    private const val MAX_STRUCTURE_VOLUME = 4_000_000L

    fun parseFromStream(
        inputStream: InputStream,
        fileName: String,
        fileSizeBytes: Long,
    ): McWorldReport {
        val buffered = BufferedInputStream(inputStream, 64 * 1024)
        buffered.mark(16)
        val header = ByteArray(4)
        val headerRead = readUpTo(buffered, header)
        buffered.reset()

        val looksLikeZip = headerRead >= 4 && isZipArchive(header)

        // Allow direct .mcstructure file inspection as well
        if (fileName.endsWith(".mcstructure", ignoreCase = true) && !looksLikeZip) {
            val rawInput = buffered.readBytes()
            val effectiveSize = if (fileSizeBytes > 0) fileSizeBytes else rawInput.size.toLong()
            val single = parseMcStructureBytes(
                id = "standalone_0",
                rawName = fileName.substringBeforeLast('.'),
                archivePath = fileName,
                source = StructureSource.STANDALONE_FILE,
                bytes = rawInput,
            ) ?: throw IllegalArgumentException("El archivo .mcstructure no tiene un formato NBT válido.")

            return McWorldReport(
                worldName = single.displayName,
                fileName = fileName,
                fileSizeBytes = effectiveSize,
                structures = listOf(single),
                scannedEntriesCount = 1,
                levelDbRecordsCount = 0,
                diagnostics = WorldScanDiagnostics(
                    isZipArchive = false,
                    zipEntriesCount = 1,
                    hasLevelDat = false,
                    ldbFilesCount = 0,
                    logFilesCount = 0,
                    levelDbRecordsCount = 0,
                    structureTemplateKeysFound = 0,
                    archiveMcStructureFilesFound = 1,
                ),
            )
        }

        if (!looksLikeZip) {
            // Try standalone .mcstructure even if extension wasn't .mcstructure
            val rawInput = buffered.readBytes()
            val single = parseMcStructureBytes(
                id = "standalone_0",
                rawName = fileName.substringBeforeLast('.'),
                archivePath = fileName,
                source = StructureSource.STANDALONE_FILE,
                bytes = rawInput,
            )
            if (single != null) {
                val effectiveSize = if (fileSizeBytes > 0) fileSizeBytes else rawInput.size.toLong()
                return McWorldReport(
                    worldName = single.displayName,
                    fileName = fileName,
                    fileSizeBytes = effectiveSize,
                    structures = listOf(single),
                    scannedEntriesCount = 1,
                    levelDbRecordsCount = 0,
                    diagnostics = WorldScanDiagnostics(
                        isZipArchive = false,
                        zipEntriesCount = 1,
                        hasLevelDat = false,
                        ldbFilesCount = 0,
                        logFilesCount = 0,
                        levelDbRecordsCount = 0,
                        structureTemplateKeysFound = 0,
                        archiveMcStructureFilesFound = 1,
                    ),
                )
            }
            val hex = header.take(headerRead).joinToString(" ") { "%02X".format(it) }
            throw IllegalArgumentException(
                "El archivo '$fileName' no es un archivo ZIP/.mcworld válido (cabecera: $hex)."
            )
        }

        var worldNameFromTxt: String? = null
        var worldNameFromLevelDat: String? = null
        var hasLevelDat = false
        var ldbCount = 0
        var logCount = 0
        var archiveMcStructureCount = 0
        val warnings = ArrayList<String>()
        val parsedStructures = ArrayList<McStructureItem>()
        val dbExtractor = LevelDbReader.StreamingExtractor()
        var archiveIndex = 0
        var scannedEntries = 0

        fun scanZipStream(zis: ZipInputStream, prefix: String) {
            while (true) {
                val entry = try {
                    zis.nextEntry
                } catch (e: Exception) {
                    warnings.add("Error leyendo entrada ZIP: ${e.message}")
                    break
                } ?: break

                scannedEntries++
                if (!entry.isDirectory) {
                    val entryName = prefix + entry.name.replace('\\', '/')
                    val lower = entryName.lowercase()
                    when {
                        lower.endsWith("levelname.txt") && lower.count { it == '/' } <= 1 -> {
                            val txt = zis.readBytes().toString(Charsets.UTF_8).trim()
                            if (txt.isNotEmpty()) worldNameFromTxt = txt
                        }
                        lower.endsWith("level.dat") && lower.count { it == '/' } <= 1 -> {
                            hasLevelDat = true
                            val datBytes = zis.readBytes()
                            worldNameFromLevelDat = runCatching {
                                if (datBytes.size > 8) {
                                    val (_, root) = NbtReader.readRootCompound(datBytes, offset = 8, littleEndian = true)
                                    root.getString("LevelName")
                                } else null
                            }.getOrNull()
                        }
                        lower.endsWith(".mcstructure") -> {
                            archiveMcStructureCount++
                            val baseName = entryName.substringAfterLast('/').substringBeforeLast('.')
                            val bytes = zis.readBytes()
                            val item = parseMcStructureBytes(
                                id = "archive_${archiveIndex++}_${baseName}",
                                rawName = baseName,
                                archivePath = entryName,
                                source = StructureSource.ARCHIVE_FILE,
                                bytes = bytes,
                            )
                            if (item != null) {
                                parsedStructures.add(item)
                            } else {
                                warnings.add("No se pudo decodificar $entryName")
                            }
                        }
                        lower.endsWith(".mcpack") || lower.endsWith(".zip") -> {
                            // Scan nested packs inside behavior_packs/ or resource_packs/
                            val nestedBytes = zis.readBytes()
                            if (nestedBytes.size >= 4 && isZipArchive(nestedBytes)) {
                                runCatching {
                                    ZipInputStream(ByteArrayInputStream(nestedBytes)).use { nestedZis ->
                                        scanZipStream(nestedZis, "$entryName/")
                                    }
                                }
                            }
                        }
                        ("/db/" in "/$lower") && lower.endsWith(".ldb") -> {
                            ldbCount++
                            dbExtractor.feedLdb(zis.readBytes())
                        }
                        ("/db/" in "/$lower") && lower.endsWith(".log") -> {
                            logCount++
                            dbExtractor.feedLog(zis.readBytes())
                        }
                    }
                }
                runCatching { zis.closeEntry() }
            }
        }

        ZipInputStream(buffered).use { zis ->
            scanZipStream(zis, "")
        }

        val dbRecords = dbExtractor.buildActiveRecords()
        dbRecords.forEachIndexed { idx, record ->
            val cleanName = record.key.removePrefix("structuretemplate_")
            val item = parseMcStructureBytes(
                id = "db_${idx}_${cleanName}",
                rawName = cleanName,
                archivePath = "db/${record.key}",
                source = StructureSource.LEVEL_DB,
                bytes = record.value,
            )
            if (item != null) {
                parsedStructures.add(item)
            } else {
                warnings.add("Registro DB inválido: ${record.key} (${record.value.size} bytes)")
            }
        }

        val worldName = worldNameFromTxt
            ?: worldNameFromLevelDat?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')

        val effectiveSize = if (fileSizeBytes > 0) fileSizeBytes else 0L

        return McWorldReport(
            worldName = worldName,
            fileName = fileName,
            fileSizeBytes = effectiveSize,
            structures = parsedStructures.sortedWith(
                compareByDescending<McStructureItem> { it.solidBlockCount }
                    .thenBy { it.displayName.lowercase() }
            ),
            scannedEntriesCount = scannedEntries,
            levelDbRecordsCount = dbExtractor.totalRecordsScanned,
            diagnostics = WorldScanDiagnostics(
                isZipArchive = true,
                zipEntriesCount = scannedEntries,
                hasLevelDat = hasLevelDat,
                ldbFilesCount = ldbCount,
                logFilesCount = logCount,
                levelDbRecordsCount = dbExtractor.totalRecordsScanned,
                structureTemplateKeysFound = dbRecords.size,
                archiveMcStructureFilesFound = archiveMcStructureCount,
                parseWarnings = warnings,
                structureSummaries = parsedStructures.map {
                    "${it.displayName} (${it.sizeX}x${it.sizeY}x${it.sizeZ}, solid=${it.solidBlockCount}, ${it.debugNbtSummary})"
                },
            ),
        )
    }

    fun parseMcStructureBytes(
        id: String,
        rawName: String,
        archivePath: String,
        source: StructureSource,
        bytes: ByteArray,
    ): McStructureItem? {
        val uncompressedBytes = if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
            runCatching {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            }.getOrDefault(bytes)
        } else {
            bytes
        }

        val root = runCatching {
            NbtReader.readRootCompound(uncompressedBytes, offset = 0, littleEndian = true).second
        }.getOrNull() ?: return null

        val sizeList = root.getList("size")?.items ?: return null
        if (sizeList.size < 3) return null
        val sizeX = tagAsInt(sizeList[0]) ?: return null
        val sizeY = tagAsInt(sizeList[1]) ?: return null
        val sizeZ = tagAsInt(sizeList[2]) ?: return null
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) return null

        val totalVolumeLong = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
        if (totalVolumeLong <= 0 || totalVolumeLong > MAX_STRUCTURE_VOLUME) return null
        val totalVolume = totalVolumeLong.toInt()

        val structureTag = root.getCompound("structure") ?: return null
        val blockIndicesTag = structureTag.entries["block_indices"]
        val layerIndices: IntArray = extractPrimaryLayerIndices(blockIndicesTag) ?: return null

        // Resolve palette flexibly (Bedrock uses structure.palette.default.block_palette,
        // or sometimes another named palette entry, or direct block_palette).
        val paletteRoot = structureTag.getCompound("palette")
        val paletteCompound = paletteRoot?.getCompound("default")
            ?: paletteRoot?.entries?.values?.filterIsInstance<NbtTag.CompoundTag>()?.firstOrNull()
            ?: paletteRoot
        val paletteItems = paletteCompound?.getList("block_palette")?.items
            ?: paletteCompound?.getList("palette")?.items
            ?: structureTag.getList("block_palette")?.items
            ?: root.getList("block_palette")?.items
            ?: emptyList()

        val paletteNames = Array(paletteItems.size) { "minecraft:air" }
        val paletteStates = Array(paletteItems.size) { "" }
        val paletteStatesMaps = Array<Map<String, String>>(paletteItems.size) { emptyMap() }
        val paletteColors = IntArray(paletteItems.size)
        val paletteTranslucent = BooleanArray(paletteItems.size)
        val paletteInvisible = BooleanArray(paletteItems.size)
        val paletteCounts = IntArray(paletteItems.size)

        for (i in paletteItems.indices) {
            val entry = paletteItems[i] as? NbtTag.CompoundTag ?: continue
            val blockName = entry.getString("name")
                ?: entry.getString("Name")
                ?: entry.getString("id")
                ?: "minecraft:air"
            val rawStates = entry.getCompound("states")?.entries
            val stateMap = LinkedHashMap<String, String>()
            rawStates?.forEach { (k, v) ->
                val valStr = when (v) {
                    is NbtTag.StringTag -> v.value
                    is NbtTag.IntTag -> v.value.toString()
                    is NbtTag.ByteTag -> v.value.toString()
                    is NbtTag.ShortTag -> v.value.toString()
                    else -> ""
                }
                if (valStr.isNotEmpty()) stateMap[k] = valStr
            }
            val states = stateMap.entries.take(3).joinToString(", ") { "${it.key}=${it.value}" }
            val visualName = BlockColorMapper.resolveVisualName(blockName, stateMap)
            val visual = BlockColorMapper.resolve(visualName, stateMap)
            paletteNames[i] = visualName
            paletteStates[i] = states
            paletteStatesMaps[i] = stateMap
            paletteColors[i] = visual.colorArgb
            paletteTranslucent[i] = visual.isTranslucent
            paletteInvisible[i] = visual.isInvisible
        }

        val gridIndices = IntArray(totalVolume) { -1 }
        var solidCount = 0

        val copyCount = minOf(totalVolume, layerIndices.size)
        for (i in 0 until copyCount) {
            val pIdx = layerIndices[i]
            if (pIdx in paletteNames.indices && !paletteInvisible[pIdx]) {
                gridIndices[i] = pIdx
                paletteCounts[pIdx]++
                solidCount++
            } else {
                gridIndices[i] = -1
            }
        }

        data class AggregatedMaterial(
            val canonicalName: String,
            var count: Int,
            val colorArgb: Int,
            val isTranslucent: Boolean,
            var variantCount: Int,
        )

        val grouped = LinkedHashMap<String, AggregatedMaterial>()
        for (i in paletteNames.indices) {
            if (paletteInvisible[i] || paletteCounts[i] <= 0) continue
            val full = paletteNames[i]
            val key = full.lowercase()
            val existing = grouped[key]
            if (existing == null) {
                grouped[key] = AggregatedMaterial(
                    canonicalName = full,
                    count = paletteCounts[i],
                    colorArgb = paletteColors[i],
                    isTranslucent = paletteTranslucent[i],
                    variantCount = 1,
                )
            } else {
                existing.count += paletteCounts[i]
                existing.variantCount += 1
            }
        }

        val paletteSummary = grouped.values
            .map { agg ->
                val full = agg.canonicalName
                BlockPaletteEntry(
                    name = full,
                    shortName = full.substringAfter(':').replace('_', ' ')
                        .replaceFirstChar { c -> c.uppercaseChar() },
                    statesSummary = if (agg.variantCount > 1) "${agg.variantCount} orientaciones/variantes" else "",
                    count = agg.count,
                    colorArgb = agg.colorArgb,
                    isTranslucent = agg.isTranslucent,
                )
            }
            .sortedByDescending { it.count }

        val displayName = rawName.removePrefix("mystructure:")
            .substringAfter(':')
            .replace('_', ' ')
            .replaceFirstChar { it.uppercaseChar() }

        val debugSummary = buildString {
            append("idx=${layerIndices.size}")
            append(", pal=${paletteItems.size}")
            if (solidCount == 0) {
                val pKeys = paletteRoot?.entries?.keys?.joinToString(",") ?: "null"
                val sKeys = structureTag.entries.keys.joinToString(",")
                val firstEntryKeys = (paletteItems.firstOrNull() as? NbtTag.CompoundTag)
                    ?.entries?.keys?.joinToString(",") ?: "none"
                val nonNeg = layerIndices.count { it >= 0 }
                append(", nonNeg=$nonNeg, structKeys=[$sKeys], palKeys=[$pKeys], entry0=[$firstEntryKeys]")
            }
        }

        return McStructureItem(
            id = id,
            name = rawName,
            displayName = displayName,
            archivePath = archivePath,
            source = source,
            sizeX = sizeX,
            sizeY = sizeY,
            sizeZ = sizeZ,
            solidBlockCount = solidCount,
            totalVolume = totalVolume,
            rawBytes = uncompressedBytes,
            paletteEntries = paletteSummary,
            voxelGrid = VoxelGrid(
                sizeX = sizeX,
                sizeY = sizeY,
                sizeZ = sizeZ,
                blockPaletteIndices = gridIndices,
                paletteColors = paletteColors,
                paletteTranslucent = paletteTranslucent,
                paletteBlockNames = paletteNames,
                paletteStates = paletteStatesMaps,
            ),
            debugNbtSummary = debugSummary,
        )
    }

    private fun extractPrimaryLayerIndices(blockIndicesTag: NbtTag?): IntArray? {
        val outerList = (blockIndicesTag as? NbtTag.ListTag)?.items ?: return null
        for (layer in outerList) {
            val arr = when (layer) {
                is NbtTag.ListTag -> IntArray(layer.items.size) { idx -> tagAsInt(layer.items[idx]) ?: -1 }
                is NbtTag.IntArrayTag -> layer.value
                else -> null
            }
            if (arr != null && arr.any { it >= 0 }) {
                return arr
            }
        }
        // Fallback to first layer even if all -1
        return when (val first = outerList.firstOrNull()) {
            is NbtTag.ListTag -> IntArray(first.items.size) { idx -> tagAsInt(first.items[idx]) ?: -1 }
            is NbtTag.IntArrayTag -> first.value
            else -> IntArray(0)
        }
    }

    private fun tagAsInt(tag: NbtTag?): Int? = when (tag) {
        is NbtTag.IntTag -> tag.value
        is NbtTag.ShortTag -> tag.value.toInt()
        is NbtTag.ByteTag -> tag.value.toInt()
        is NbtTag.LongTag -> tag.value.toInt()
        else -> null
    }

    private fun readUpTo(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = stream.read(buffer, total, buffer.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun isZipArchive(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())
    }
}
