package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.roundToInt

data class TexturePackInfo(
    val sourceLabel: String,
    val tagName: String,
    val textureCount: Int,
    val enabled: Boolean,
    val updatedAtMs: Long,
)

/**
 * Downloads, imports, caches, and resolves official Minecraft Bedrock block textures
 * from Mojang's `bedrock-samples` GitHub releases or user-supplied `.zip` / `.mcpack` packs.
 */
object BedrockTexturePackManager {

    private const val PACK_DIR_NAME = "bedrock_pack"
    private const val TEMP_DIR_NAME = "bedrock_pack_tmp"
    private const val META_FILE = "pack_meta.json"
    private const val BLOCKS_JSON_FILE = "blocks.json"
    private const val TERRAIN_JSON_REL = "textures/terrain_texture.json"
    private const val TEXTURES_BLOCKS_REL = "textures/blocks"
    private const val TEXTURES_ITEMS_REL = "textures/items"

    private const val GITHUB_LATEST_API =
        "https://api.github.com/repos/Mojang/bedrock-samples/releases/latest"
    private const val GITHUB_MAIN_ZIP_FALLBACK =
        "https://github.com/Mojang/bedrock-samples/archive/refs/heads/main.zip"

    private const val TILE_SIZE = 16

    private class LoadedPack(
        val rootDir: File,
        val info: TexturePackInfo,
        val blocksMap: Map<String, BedrockPackJsonParser.BlockTextureSpec>,
        val terrainMap: Map<String, BedrockPackJsonParser.TerrainTextureEntry>,
        val pngPathMap: Map<String, File>,
        val itemPngPathMap: Map<String, File>,
    )

    @Volatile
    private var loadedPack: LoadedPack? = null

    private val decodedPngCache = ConcurrentHashMap<String, IntArray>()
    private val resolvedFaceCache = ConcurrentHashMap<String, IntArray>()
    private val missingFaceSentinel = IntArray(0)

    fun currentInfo(): TexturePackInfo? = loadedPack?.info

    fun isActive(): Boolean = loadedPack?.info?.enabled == true

    fun loadCachedPack(context: Context): TexturePackInfo? {
        return loadFromDirectory(File(context.filesDir, PACK_DIR_NAME))
    }

    internal fun loadFromDirectory(packDir: File): TexturePackInfo? {
        if (!packDir.exists() || !packDir.isDirectory) {
            loadedPack = null
            clearMemoryCaches()
            return null
        }

        val metaFile = File(packDir, META_FILE)
        val metaObj = if (metaFile.exists()) {
            runCatching { BedrockPackJsonParser.parseJsonObject(metaFile.readText()) }.getOrNull()
        } else {
            null
        }

        val blocksFile = File(packDir, BLOCKS_JSON_FILE)
        val blocksMap = if (blocksFile.exists()) {
            runCatching { BedrockPackJsonParser.parseBlocksJson(blocksFile.readText()) }
                .getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val terrainFile = File(packDir, TERRAIN_JSON_REL)
        val terrainMap = if (terrainFile.exists()) {
            runCatching { BedrockPackJsonParser.parseTerrainTextureJson(terrainFile.readText()) }
                .getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val blocksTexDir = File(packDir, TEXTURES_BLOCKS_REL)
        val pngMap = LinkedHashMap<String, File>()
        if (blocksTexDir.exists()) {
            blocksTexDir.walkTopDown()
                .filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                .forEach { file ->
                    val rel = file.relativeTo(blocksTexDir).path
                        .replace('\\', '/')
                        .removeSuffix(".png")
                        .removeSuffix(".PNG")
                        .lowercase()
                    if (rel.isNotBlank()) {
                        pngMap[rel] = file
                    }
                }
        }

        val itemsTexDir = File(packDir, TEXTURES_ITEMS_REL)
        val itemPngMap = LinkedHashMap<String, File>()
        if (itemsTexDir.exists()) {
            itemsTexDir.walkTopDown()
                .filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                .forEach { file ->
                    val rel = file.relativeTo(itemsTexDir).path
                        .replace('\\', '/')
                        .removeSuffix(".png")
                        .removeSuffix(".PNG")
                        .lowercase()
                    if (rel.isNotBlank()) {
                        itemPngMap[rel] = file
                    }
                }
        }

        if (pngMap.isEmpty()) {
            loadedPack = null
            clearMemoryCaches()
            return null
        }

        val info = TexturePackInfo(
            sourceLabel = (metaObj?.get("sourceLabel") as? String) ?: "Mojang bedrock-samples",
            tagName = (metaObj?.get("tagName") as? String) ?: "local",
            textureCount = pngMap.size + itemPngMap.size,
            enabled = (metaObj?.get("enabled") as? Boolean) ?: true,
            updatedAtMs = (metaObj?.get("updatedAtMs") as? Number)?.toLong()
                ?: System.currentTimeMillis(),
        )

        loadedPack = LoadedPack(
            rootDir = packDir,
            info = info,
            blocksMap = blocksMap,
            terrainMap = terrainMap,
            pngPathMap = pngMap,
            itemPngPathMap = itemPngMap,
        )
        clearMemoryCaches()
        return info
    }

    fun setEnabled(context: Context, enabled: Boolean): TexturePackInfo? {
        val current = loadedPack ?: loadFromDirectory(File(context.filesDir, PACK_DIR_NAME))?.let { loadedPack }
            ?: return null
        val updatedInfo = current.info.copy(enabled = enabled)
        writeMeta(current.rootDir, updatedInfo)
        loadedPack = LoadedPack(
            rootDir = current.rootDir,
            info = updatedInfo,
            blocksMap = current.blocksMap,
            terrainMap = current.terrainMap,
            pngPathMap = current.pngPathMap,
            itemPngPathMap = current.itemPngPathMap,
        )
        clearMemoryCaches()
        return updatedInfo
    }

    fun clearPack(context: Context) {
        loadedPack = null
        clearMemoryCaches()
        File(context.filesDir, PACK_DIR_NAME).deleteRecursively()
        File(context.filesDir, TEMP_DIR_NAME).deleteRecursively()
    }

    fun downloadFromMojangGitHub(
        context: Context,
        onProgress: (String) -> Unit = {},
    ): TexturePackInfo {
        onProgress("Consultando última versión en GitHub de Mojang…")
        val (tagName, zipUrl) = resolveLatestMojangZipUrl()

        onProgress("Descargando texturas ($tagName)…")
        val connection = openFollowingRedirects(zipUrl)
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub respondió HTTP $code al descargar las texturas.")
            }
            connection.inputStream.buffered().use { stream ->
                importFromZipStream(
                    packDir = File(context.filesDir, PACK_DIR_NAME),
                    tempDir = File(context.filesDir, TEMP_DIR_NAME),
                    zipInput = stream,
                    sourceLabel = "GitHub Mojang (bedrock-samples)",
                    tagName = tagName,
                    onProgress = onProgress,
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    fun importFromUri(
        context: Context,
        uri: Uri,
        onProgress: (String) -> Unit = {},
    ): TexturePackInfo {
        val displayName = queryDisplayName(context, uri)
        onProgress("Extrayendo texturas de $displayName…")
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo abrir el paquete de texturas seleccionado.")
        return stream.buffered().use { input ->
            importFromZipStream(
                packDir = File(context.filesDir, PACK_DIR_NAME),
                tempDir = File(context.filesDir, TEMP_DIR_NAME),
                zipInput = input,
                sourceLabel = displayName,
                tagName = displayName.substringBeforeLast('.').take(28),
                onProgress = onProgress,
            )
        }
    }

    internal fun importFromZipStream(
        packDir: File,
        tempDir: File,
        zipInput: InputStream,
        sourceLabel: String,
        tagName: String,
        onProgress: (String) -> Unit = {},
    ): TexturePackInfo {
        tempDir.deleteRecursively()
        tempDir.mkdirs()

        val tempBlocksTexDir = File(tempDir, TEXTURES_BLOCKS_REL).apply { mkdirs() }
        val tempItemsTexDir = File(tempDir, TEXTURES_ITEMS_REL).apply { mkdirs() }
        var blocksJsonBytes: ByteArray? = null
        var blocksJsonBestPriority = Int.MAX_VALUE
        var terrainJsonBytes: ByteArray? = null
        var terrainJsonBestPriority = Int.MAX_VALUE
        var extractedPngCount = 0

        val buffer = ByteArray(16 * 1024)
        ZipInputStream(zipInput).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val normPath = entry.name.replace('\\', '/').trimStart('/')
                val lowerPath = normPath.lowercase()

                if (".." in lowerPath || "/subpacks/" in lowerPath || lowerPath.startsWith("subpacks/")) {
                    zis.closeEntry()
                    continue
                }

                when {
                    lowerPath == "blocks.json" || lowerPath.endsWith("/blocks.json") -> {
                        val priority = pathPriority(lowerPath)
                        if (priority < blocksJsonBestPriority) {
                            blocksJsonBestPriority = priority
                            blocksJsonBytes = zis.readBytes()
                        }
                    }

                    lowerPath == TERRAIN_JSON_REL || lowerPath.endsWith("/$TERRAIN_JSON_REL") -> {
                        val priority = pathPriority(lowerPath)
                        if (priority < terrainJsonBestPriority) {
                            terrainJsonBestPriority = priority
                            terrainJsonBytes = zis.readBytes()
                        }
                    }

                    lowerPath.contains("textures/blocks/") && lowerPath.endsWith(".png") -> {
                        val rel = lowerPath.substringAfter("textures/blocks/")
                        if (rel.isNotBlank() && !rel.startsWith('/')) {
                            val outFile = File(tempBlocksTexDir, rel)
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { out ->
                                while (true) {
                                    val read = zis.read(buffer)
                                    if (read <= 0) break
                                    out.write(buffer, 0, read)
                                }
                            }
                            extractedPngCount++
                            if (extractedPngCount % 120 == 0) {
                                onProgress("Extrayendo texturas ($extractedPngCount bloques e ítems)…")
                            }
                        }
                    }

                    lowerPath.contains("textures/items/") && lowerPath.endsWith(".png") -> {
                        val rel = lowerPath.substringAfter("textures/items/")
                        if (rel.isNotBlank() && !rel.startsWith('/')) {
                            val outFile = File(tempItemsTexDir, rel)
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { out ->
                                while (true) {
                                    val read = zis.read(buffer)
                                    if (read <= 0) break
                                    out.write(buffer, 0, read)
                                }
                            }
                            extractedPngCount++
                            if (extractedPngCount % 120 == 0) {
                                onProgress("Extrayendo texturas ($extractedPngCount bloques e ítems)…")
                            }
                        }
                    }
                }
                zis.closeEntry()
            }
        }

        if (extractedPngCount == 0) {
            tempDir.deleteRecursively()
            throw IllegalStateException(
                "El archivo no contiene texturas de bloques válidas (textures/blocks/*.png).",
            )
        }

        blocksJsonBytes?.let { File(tempDir, BLOCKS_JSON_FILE).writeBytes(it) }
        terrainJsonBytes?.let {
            val out = File(tempDir, TERRAIN_JSON_REL)
            out.parentFile?.mkdirs()
            out.writeBytes(it)
        }

        val info = TexturePackInfo(
            sourceLabel = sourceLabel,
            tagName = tagName,
            textureCount = extractedPngCount,
            enabled = true,
            updatedAtMs = System.currentTimeMillis(),
        )
        writeMeta(tempDir, info)

        packDir.deleteRecursively()
        if (!tempDir.renameTo(packDir)) {
            tempDir.copyRecursively(packDir, overwrite = true)
            tempDir.deleteRecursively()
        }

        onProgress("Cargando mapa de bloques ($extractedPngCount texturas)…")
        return loadFromDirectory(packDir)
            ?: throw IllegalStateException("No se pudieron cargar las texturas extraídas.")
    }

    /**
     * Resolves a 16x16 ARGB pixel tile from the loaded official Mojang texture pack,
     * returning `null` if the pack is disabled/not installed or the block has no matching PNG.
     */
    internal fun resolveFacePixels(
        cleanBlockName: String,
        dir: Int,
        fallbackColorArgb: Int,
    ): IntArray? {
        val pack = loadedPack ?: return null
        if (!pack.info.enabled) return null

        val cacheKey = "$cleanBlockName#$dir#$fallbackColorArgb"
        resolvedFaceCache[cacheKey]?.let { cached ->
            return if (cached === missingFaceSentinel) null else cached.copyOf()
        }

        // Bedrock uses pre-tinted `grass_side_carried` / `grass_carried` when available,
        // or grayscale `grass_top` / `leaves_*` which we tint below.
        val effectiveClean = when {
            (cleanBlockName == "grass_block" || cleanBlockName == "grass") && dir in 2..5 ->
                "grass_block"
            else -> cleanBlockName
        }

        val (candidates, terrainTint) = BedrockPackJsonParser.buildCandidateTexturePaths(
            cleanBlockName = effectiveClean,
            dir = dir,
            blocksMap = pack.blocksMap,
            terrainMap = pack.terrainMap,
            availablePngPaths = pack.pngPathMap.keys,
        )

        val orderedCandidates = if ((cleanBlockName == "grass_block" || cleanBlockName == "grass") && dir in 2..5) {
            listOf("grass_side_carried", "grass_side") + candidates
        } else if ((cleanBlockName == "grass_block" || cleanBlockName == "grass") && dir == 0) {
            listOf("grass_top") + candidates
        } else {
            candidates
        }

        for (relPath in orderedCandidates) {
            val file = pack.pngPathMap[relPath] ?: continue
            val rawTile = decodeTile16(relPath, file) ?: continue
            val finalTile = applyBiomeTintIfGrayscale(
                pixels = rawTile,
                cleanName = cleanBlockName,
                terrainTint = terrainTint,
                fallbackColorArgb = fallbackColorArgb,
            )
            resolvedFaceCache[cacheKey] = finalTile
            return finalTile.copyOf()
        }

        resolvedFaceCache[cacheKey] = missingFaceSentinel
        return null
    }

    internal fun resolveNamedTexturePixels(
        candidateNames: List<String>,
        cleanBlockName: String,
        fallbackColorArgb: Int,
    ): IntArray? {
        val pack = loadedPack ?: return null
        if (!pack.info.enabled) return null

        for (rawCand in candidateNames) {
            val cand = rawCand.lowercase()
            val file = pack.pngPathMap[cand]
                ?: pack.pngPathMap.entries.firstOrNull { it.key.substringAfterLast('/') == cand }?.value
                ?: continue
            val rawTile = decodeTile16(cand, file) ?: continue
            return applyBiomeTintIfGrayscale(
                pixels = rawTile,
                cleanName = cleanBlockName,
                terrainTint = null,
                fallbackColorArgb = fallbackColorArgb,
            ).copyOf()
        }
        return null
    }

    /**
     * Resolves a 16x16 ARGB inventory item sprite from `textures/items/` if loaded and enabled.
     */
    internal fun resolveItemPixels(
        cleanBlockName: String,
        fallbackColorArgb: Int,
    ): IntArray? {
        val pack = loadedPack ?: return null
        if (!pack.info.enabled || pack.itemPngPathMap.isEmpty()) return null

        val clean = cleanBlockName.lowercase().removePrefix("minecraft:")
        val candidates = buildItemTextureCandidates(clean)
        for (cand in candidates) {
            val file = pack.itemPngPathMap[cand]
                ?: pack.itemPngPathMap.entries.firstOrNull { it.key.substringAfterLast('/') == cand }?.value
                ?: continue
            val raw = decodeTile16("item:$cand", file) ?: continue
            return applyBiomeTintIfGrayscale(
                pixels = raw,
                cleanName = clean,
                terrainTint = null,
                fallbackColorArgb = fallbackColorArgb,
            ).copyOf()
        }
        return null
    }

    private fun buildItemTextureCandidates(clean: String): List<String> {
        val list = ArrayList<String>(6)
        when {
            clean == "wooden_door" || clean == "oak_door" -> list.add("door_wood")
            clean.endsWith("_door") -> {
                val mat = clean.removeSuffix("_door")
                list.add("door_$mat")
                list.add(clean)
                if ("copper" in mat) list.add("copper_door")
            }
            clean == "standing_sign" || clean == "wall_sign" || clean == "oak_sign" ||
                clean == "oak_standing_sign" || clean == "oak_wall_sign" -> list.add("sign")
            clean.endsWith("_standing_sign") || clean.endsWith("_wall_sign") -> {
                val mat = clean.removeSuffix("_standing_sign").removeSuffix("_wall_sign")
                list.add("sign_$mat")
                list.add("${mat}_sign")
                list.add("sign")
            }
            clean.endsWith("_hanging_sign") -> {
                list.add(clean)
                list.add("sign_hanging")
            }
            clean == "soul_lantern" -> list.add("soul_lantern")
            clean == "lantern" -> list.add("lantern")
            clean == "flower_pot" -> list.add("flower_pot")
            clean == "hopper" -> list.add("hopper")
            clean == "cauldron" || clean == "lava_cauldron" -> list.add("cauldron")
            clean == "campfire" -> list.add("campfire")
            clean == "soul_campfire" -> list.add("soul_campfire")
            clean == "chain" || clean == "iron_chain" -> list.add("chain")
            clean == "brewing_stand" -> list.add("brewing_stand")
            clean == "repeater" || clean == "unpowered_repeater" || clean == "powered_repeater" -> list.add("repeater")
            clean == "comparator" || clean == "unpowered_comparator" || clean == "powered_comparator" -> list.add("comparator")
            clean == "frame" || clean == "item_frame" -> list.add("item_frame")
            clean == "glow_frame" || clean == "glow_item_frame" -> list.add("glow_item_frame")
            clean == "painting" -> list.add("painting")
            clean == "bell" -> list.add("villagebell")
            clean == "cake" -> list.add("cake")
            clean == "barrier" -> list.add("barrier")
            clean == "sugar_cane" || clean == "reeds" -> list.add("reeds")
            clean == "wheat" -> list.add("wheat")
            clean == "nether_wart" -> list.add("nether_wart")
            clean == "redstone_wire" -> list.add("redstone_dust")
            clean == "sweet_berry_bush" -> list.add("sweet_berries")
            clean == "kelp" -> list.add("kelp")
            clean == "bamboo" -> list.add("bamboo")
            clean == "candle" || clean.endsWith("_candle") -> list.add(clean)
            clean == "pink_petals" || clean == "wildflowers" || clean == "leaf_litter" -> list.add(clean)
            clean == "pointed_dripstone" -> list.add("pointed_dripstone")
            clean == "mangrove_propagule" -> list.add("mangrove_propagule")
            clean == "glow_lichen" -> list.add("glow_lichen")
        }
        list.add(clean)
        return list.distinct()
    }

    private fun decodeTile16(relPath: String, file: File): IntArray? {
        decodedPngCache[relPath]?.let { return it }

        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val w = bmp.width
            val h = bmp.height
            if (w <= 0 || h <= 0) return null

            cropped = if (h > w && h % w == 0) {
                // Animated vertical texture strip (e.g. water, lava, portal, fire): take frame 0
                Bitmap.createBitmap(bmp, 0, 0, w, w)
            } else {
                bmp
            }
            scaled = if (cropped.width != TILE_SIZE || cropped.height != TILE_SIZE) {
                Bitmap.createScaledBitmap(cropped, TILE_SIZE, TILE_SIZE, false)
            } else {
                cropped
            }

            val pixels = IntArray(TILE_SIZE * TILE_SIZE)
            scaled.getPixels(pixels, 0, TILE_SIZE, 0, 0, TILE_SIZE, TILE_SIZE)
            decodedPngCache[relPath] = pixels
            pixels
        } catch (_: Throwable) {
            null
        } finally {
            if (scaled != null && scaled !== cropped && scaled !== bmp && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (cropped != null && cropped !== bmp && !cropped.isRecycled) {
                cropped.recycle()
            }
            if (!bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    private fun applyBiomeTintIfGrayscale(
        pixels: IntArray,
        cleanName: String,
        terrainTint: Int?,
        fallbackColorArgb: Int,
    ): IntArray {
        val tintColor = terrainTint ?: resolveBiomeTintColor(cleanName, fallbackColorArgb) ?: return pixels
        val tintR = (tintColor ushr 16) and 0xFF
        val tintG = (tintColor ushr 8) and 0xFF
        val tintB = tintColor and 0xFF

        val out = pixels.copyOf()
        for (i in out.indices) {
            val c = out[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            // Only tint grayscale pixels so multi-colored textures (like brown dirt on grass_side)
            // preserve their earthy base while gray foliage/grass overlay gets tinted cleanly.
            val maxDiff = maxOf(abs(r - g), abs(g - b), abs(r - b))
            if (maxDiff <= 10) {
                val nr = ((r * tintR) / 255f).roundToInt().coerceIn(0, 255)
                val ng = ((g * tintG) / 255f).roundToInt().coerceIn(0, 255)
                val nb = ((b * tintB) / 255f).roundToInt().coerceIn(0, 255)
                out[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return out
    }

    private fun resolveBiomeTintColor(cleanName: String, fallbackColorArgb: Int): Int? {
        return when {
            cleanName == "grass_block" || cleanName == "grass" || cleanName == "short_grass" ||
                cleanName == "tall_grass" || cleanName == "tallgrass" || cleanName == "double_plant" ||
                cleanName == "fern" || cleanName == "large_fern" ||
                cleanName == "sugar_cane" || cleanName == "reeds" -> 0xFF6AB04C.toInt()
            "vine" in cleanName && "weeping" !in cleanName && "twisting" !in cleanName -> 0xFF4B8B3B.toInt()
            cleanName == "waterlily" || cleanName == "lily_pad" -> 0xFF3E8C38.toInt()
            "redstone_wire" in cleanName || "redstone_dust" in cleanName -> 0xFFD81B1B.toInt()
            "leaves" in cleanName -> {
                if ((fallbackColorArgb ushr 24) and 0xFF > 0) {
                    (0xFF shl 24) or (fallbackColorArgb and 0x00FFFFFF)
                } else {
                    0xFF529239.toInt()
                }
            }
            "water" in cleanName && "bucket" !in cleanName -> 0xFF3F76E4.toInt()
            else -> null
        }
    }

    private fun resolveLatestMojangZipUrl(): Pair<String, String> {
        return runCatching {
            val conn = openFollowingRedirects(
                urlStr = GITHUB_LATEST_API,
                accept = "application/vnd.github+json",
            )
            try {
                if (conn.responseCode !in 200..299) {
                    return@runCatching "main" to GITHUB_MAIN_ZIP_FALLBACK
                }
                val body = conn.inputStream.bufferedReader().readText()
                BedrockPackJsonParser.parseGitHubRelease(body)
                    ?: ("main" to GITHUB_MAIN_ZIP_FALLBACK)
            } finally {
                conn.disconnect()
            }
        }.getOrElse { "main" to GITHUB_MAIN_ZIP_FALLBACK }
    }

    private fun openFollowingRedirects(
        urlStr: String,
        accept: String = "*/*",
        maxRedirects: Int = 6,
    ): HttpURLConnection {
        var currentUrl = urlStr
        repeat(maxRedirects + 1) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "StructCraft-Android")
                setRequestProperty("Accept", accept)
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 || code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirección HTTP sin destino ($code).")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Demasiadas redirecciones al conectar con GitHub.")
    }

    private fun pathPriority(lowerPath: String): Int = when {
        "resource_pack/" in lowerPath && "experimental" !in lowerPath -> 0
        "resource_pack/" in lowerPath -> 1
        "behavior_pack/" in lowerPath -> 3
        else -> 2
    }

    private fun writeMeta(dir: File, info: TexturePackInfo) {
        val escapedSource = info.sourceLabel.replace("\\", "\\\\").replace("\"", "\\\"")
        val escapedTag = info.tagName.replace("\\", "\\\\").replace("\"", "\\\"")
        val json = """
            {
              "sourceLabel": "$escapedSource",
              "tagName": "$escapedTag",
              "textureCount": ${info.textureCount},
              "enabled": ${info.enabled},
              "updatedAtMs": ${info.updatedAtMs}
            }
        """.trimIndent()
        File(dir, META_FILE).writeText(json)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "pack.zip"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    private fun clearMemoryCaches() {
        decodedPngCache.clear()
        resolvedFaceCache.clear()
        MinecraftItemIconRenderer.clearCache()
    }
}
