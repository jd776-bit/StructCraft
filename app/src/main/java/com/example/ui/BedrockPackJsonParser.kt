package com.example.ui

/**
 * Comment-tolerant pure-Kotlin JSON parser and Mojang Bedrock resource-pack resolver
 * for `blocks.json` and `textures/terrain_texture.json`.
 */
internal object BedrockPackJsonParser {

    data class BlockTextureSpec(
        val uniformKey: String? = null,
        val up: String? = null,
        val down: String? = null,
        val side: String? = null,
        val north: String? = null,
        val south: String? = null,
        val east: String? = null,
        val west: String? = null,
    ) {
        fun keyForDir(dir: Int): String? {
            // VoxelMeshBuilder assigns local dir:
            // 0 = +Y top, 1 = -Y bottom, 2 = +X east, 3 = -X west, 4 = +Z front, 5 = -Z back
            // Bedrock blocks.json commonly puts machine/facing front faces under "south".
            val frontKey = south?.takeIf { it != side } ?: north
            val backKey = if (frontKey == south) north else south
            return when (dir) {
                0 -> up ?: uniformKey ?: side ?: south ?: north
                1 -> down ?: uniformKey ?: up ?: side
                4 -> frontKey ?: east ?: west ?: side ?: uniformKey
                5 -> backKey ?: side ?: uniformKey
                2 -> east ?: side ?: uniformKey ?: south
                else -> west ?: side ?: uniformKey ?: south
            }
        }
    }

    data class TerrainTextureEntry(
        val paths: List<String>,
        val tintColorArgb: Int? = null,
    )

    fun parseJsonObject(raw: String): Map<String, Any?>? {
        return SimpleJsonReader(raw).parseRoot() as? Map<String, Any?>
    }

    fun parseGitHubRelease(raw: String): Pair<String, String>? {
        val obj = parseJsonObject(raw) ?: return null
        val tagName = (obj["tag_name"] as? String)?.takeIf { it.isNotBlank() } ?: "latest"
        val zipballUrl = (obj["zipball_url"] as? String)?.takeIf { it.startsWith("http") } ?: return null
        return tagName to zipballUrl
    }

    fun parseBlocksJson(raw: String): Map<String, BlockTextureSpec> {
        val root = parseJsonObject(raw) ?: return emptyMap()
        val result = HashMap<String, BlockTextureSpec>(root.size)
        for ((rawKey, value) in root) {
            if (rawKey == "format_version") continue
            val blockMap = value as? Map<*, *> ?: continue
            val textures = blockMap["textures"] ?: continue
            val spec = when (textures) {
                is String -> BlockTextureSpec(uniformKey = textures)
                is Map<*, *> -> BlockTextureSpec(
                    up = textures["up"] as? String,
                    down = textures["down"] as? String,
                    side = textures["side"] as? String,
                    north = textures["north"] as? String,
                    south = textures["south"] as? String,
                    east = textures["east"] as? String,
                    west = textures["west"] as? String,
                )
                else -> null
            } ?: continue
            val cleanKey = rawKey.substringAfter(':').lowercase()
            result[cleanKey] = spec
        }
        return result
    }

    fun parseTerrainTextureJson(raw: String): Map<String, TerrainTextureEntry> {
        val root = parseJsonObject(raw) ?: return emptyMap()
        val textureData = root["texture_data"] as? Map<*, *> ?: root
        val result = HashMap<String, TerrainTextureEntry>(textureData.size)

        for ((rawKey, value) in textureData) {
            val key = (rawKey as? String)?.lowercase() ?: continue
            val entryObj = value as? Map<*, *> ?: continue
            val texturesNode = entryObj["textures"] ?: continue
            val paths = ArrayList<String>(4)
            var tintColor: Int? = null

            fun addPathCandidate(pathStr: String?, tintStr: String?) {
                if (!pathStr.isNullOrBlank()) {
                    val norm = normalizeBlockTexturePath(pathStr)
                    if (norm != null) paths.add(norm)
                }
                if (tintColor == null && !tintStr.isNullOrBlank()) {
                    tintColor = parseHexColor(tintStr)
                }
            }

            when (texturesNode) {
                is String -> addPathCandidate(texturesNode, null)
                is Map<*, *> -> addPathCandidate(
                    texturesNode["path"] as? String,
                    texturesNode["tint_color"] as? String,
                )
                is List<*> -> {
                    for (item in texturesNode) {
                        when (item) {
                            is String -> addPathCandidate(item, null)
                            is Map<*, *> -> addPathCandidate(
                                item["path"] as? String,
                                item["tint_color"] as? String,
                            )
                        }
                    }
                }
            }

            if (paths.isNotEmpty()) {
                result[key] = TerrainTextureEntry(paths = paths, tintColorArgb = tintColor)
            }
        }
        return result
    }

    fun normalizeBlockTexturePath(rawPath: String): String? {
        val slash = rawPath.replace('\\', '/').trim().trimStart('/').lowercase()
        val stripped = when {
            "textures/blocks/" in slash -> slash.substringAfter("textures/blocks/")
            slash.startsWith("blocks/") -> slash.removePrefix("blocks/")
            else -> slash
        }
        val withoutExt = stripped.removeSuffix(".png").removeSuffix(".tga")
        if (withoutExt.isBlank() || ".." in withoutExt) return null
        return withoutExt
    }

    fun buildCandidateTexturePaths(
        cleanBlockName: String,
        dir: Int,
        blocksMap: Map<String, BlockTextureSpec>,
        terrainMap: Map<String, TerrainTextureEntry>,
        availablePngPaths: Set<String>,
    ): Pair<List<String>, Int?> {
        val candidates = LinkedHashSet<String>()
        var tintColor: Int? = null

        fun addTerrainKey(key: String?) {
            if (key.isNullOrBlank()) return
            val lower = key.lowercase()
            val entry = terrainMap[lower]
            if (entry != null) {
                if (tintColor == null && entry.tintColorArgb != null) {
                    tintColor = entry.tintColorArgb
                }
                candidates.addAll(entry.paths)
            }
            val norm = normalizeBlockTexturePath(lower)
            if (norm != null) {
                candidates.add(norm)
            }
        }

        // Glass panes use the full glass block texture on broad faces (never glass_pane_top which is a 2px rim strip)
        when {
            cleanBlockName == "glass_pane" -> candidates.add("glass")
            cleanBlockName == "tinted_glass_pane" -> candidates.add("tinted_glass")
            cleanBlockName == "stained_glass_pane" -> {
                candidates.add("glass_white")
                candidates.add("glass")
            }
            cleanBlockName.endsWith("_stained_glass_pane") -> {
                val color = cleanBlockName.removeSuffix("_stained_glass_pane")
                val legacy = if (color == "light_gray") "silver" else color
                candidates.add("glass_$color")
                candidates.add("glass_$legacy")
                candidates.add("${color}_stained_glass")
                candidates.add("stained_glass_$color")
                candidates.add("stained_glass_$legacy")
            }
            cleanBlockName.endsWith("_stained_glass") -> {
                val color = cleanBlockName.removeSuffix("_stained_glass")
                val legacy = if (color == "light_gray") "silver" else color
                candidates.add("glass_$color")
                candidates.add("glass_$legacy")
                candidates.add("${color}_stained_glass")
            }
        }

        val blockCandidates = expandBlockAliases(cleanBlockName)
        val isPane = cleanBlockName == "glass_pane" ||
            cleanBlockName == "stained_glass_pane" ||
            cleanBlockName == "tinted_glass_pane" ||
            cleanBlockName.endsWith("_stained_glass_pane")
        for (blockId in blockCandidates) {
            if (!isPane) {
                val spec = blocksMap[blockId]
                if (spec != null) {
                    addTerrainKey(spec.keyForDir(dir))
                    // Secondary fallback within same block spec if preferred face wasn't found as PNG
                    addTerrainKey(spec.uniformKey)
                    addTerrainKey(spec.side)
                    if (dir == 0) addTerrainKey(spec.up)
                    if (dir == 1) addTerrainKey(spec.down)
                }
                addTerrainKey(blockId)
            }
        }

        // Direct PNG filename heuristics for legacy/flattened Bedrock texture naming
        for (blockId in blockCandidates) {
            if (blockId == "candle" || (blockId.endsWith("_candle") && "cake" !in blockId)) {
                val baseCandle = blockId.removeSuffix("_lit")
                candidates.add("candles/$baseCandle")
                candidates.add("candles/${baseCandle}_lit")
                candidates.add(baseCandle)
                candidates.add("${baseCandle}_lit")
            }
            if (blockId.endsWith("_door") || blockId == "wooden_door") {
                val wood = if (blockId == "wooden_door" || blockId == "oak_door") "wood" else blockId.removeSuffix("_door")
                val rawStem = blockId.removeSuffix("_door")
                candidates.add("door_${wood}_upper")
                candidates.add("${rawStem}_door_upper")
                candidates.add("${rawStem}_door_top")
                candidates.add("door_${rawStem}_upper")
                candidates.add("door_${wood}_lower")
                candidates.add("${rawStem}_door_lower")
                candidates.add("${rawStem}_door_bottom")
                if ("copper" in blockId) {
                    candidates.add("copper/${blockId}_top")
                    candidates.add("copper/${blockId}_bottom")
                    candidates.add("copper/${blockId}_upper")
                    candidates.add("copper/${blockId}_lower")
                }
            }
            if (blockId.endsWith("_log") || blockId.endsWith("_stem")) {
                val stem = blockId.removeSuffix("_log").removeSuffix("_stem")
                if (dir == 0 || dir == 1) {
                    candidates.add("${stem}_log_top")
                    candidates.add("log_${stem}_top")
                    candidates.add("stripped_${stem}_log_top")
                } else {
                    candidates.add("${stem}_log")
                    candidates.add("log_$stem")
                }
            }
            if (blockId.endsWith("_planks")) {
                val wood = blockId.removeSuffix("_planks")
                candidates.add("${wood}_planks")
                candidates.add("planks_$wood")
            }
            if (blockId.endsWith("_wool")) {
                val color = blockId.removeSuffix("_wool")
                val legacy = if (color == "light_gray") "silver" else color
                candidates.add("wool_colored_$color")
                candidates.add("wool_colored_$legacy")
            }
            if (blockId.endsWith("_concrete")) {
                val color = blockId.removeSuffix("_concrete")
                val legacy = if (color == "light_gray") "silver" else color
                candidates.add("concrete_$color")
                candidates.add("concrete_$legacy")
            }
            if (blockId.endsWith("_leaves")) {
                val wood = blockId.removeSuffix("_leaves")
                candidates.add("leaves_$wood")
                candidates.add("leaves_${wood}_opaque")
            }
        }

        if (availablePngPaths.isEmpty()) {
            return candidates.toList() to tintColor
        }
        val filtered = candidates.filter { it in availablePngPaths }
        if (filtered.isNotEmpty()) {
            return filtered to tintColor
        }
        // Try matching by simple filename (handles subfolder placement e.g. copper/copper_block)
        val byFileName = candidates.mapNotNull { cand ->
            val short = cand.substringAfterLast('/')
            availablePngPaths.firstOrNull { it == cand || it.substringAfterLast('/') == short }
        }
        return byFileName.distinct() to tintColor
    }

    internal fun expandBlockAliases(cleanName: String): List<String> {
        val list = LinkedHashSet<String>()
        val base = cleanName.removePrefix("double_")
        list.add(base)

        when (base) {
            "grass_block" -> list.add("grass")
            "grass" -> list.add("grass_block")
            "short_grass" -> {
                list.add("tallgrass")
                list.add("short_grass")
            }
            "tallgrass" -> list.add("short_grass")
            "lily_pad" -> list.add("waterlily")
            "waterlily" -> list.add("lily_pad")
            "sugar_cane" -> list.add("reeds")
            "reeds" -> list.add("sugar_cane")
            "cobweb" -> list.add("web")
            "web" -> list.add("cobweb")
            "nether_bricks" -> list.add("nether_brick")
            "nether_brick" -> list.add("nether_bricks")
            "bricks" -> list.add("brick_block")
            "brick_block" -> list.add("bricks")
            "stone_bricks" -> list.add("stonebrick")
            "stonebrick" -> list.add("stone_bricks")
            "mossy_stone_bricks" -> list.add("stonebrick_mossy")
            "cracked_stone_bricks" -> list.add("stonebrick_cracked")
            "chiseled_stone_bricks" -> list.add("stonebrick_carved")
            "note_block" -> list.add("noteblock")
            "terracotta" -> list.add("hardened_clay")
            "jack_o_lantern" -> list.add("lit_pumpkin")
            "melon" -> list.add("melon_block")
            "dirt_path", "grass_path" -> {
                list.add("grass_path")
                list.add("dirt_path")
            }
            "snow_block" -> list.add("snow")
            "slime_block" -> list.add("slime")
            "honey_block" -> list.add("honey_side")
            "magma_block" -> list.add("magma")
            "copper_block" -> list.add("copper/copper_block")
            "oak_door" -> list.add("wooden_door")
            "wooden_door" -> list.add("oak_door")
            "oak_trapdoor" -> list.add("trapdoor")
            "trapdoor" -> list.add("oak_trapdoor")
        }

        // Parent material fallback for derived blocks (stairs, slabs, fences, walls, doors, trapdoors, shelves, signs)
        val suffixes = listOf(
            "_stairs", "_slab", "_wall", "_fence_gate", "_fence",
            "_button", "_pressure_plate", "_wall_hanging_sign", "_hanging_sign",
            "_wall_sign", "_sign", "_shelf",
        )
        for (suffix in suffixes) {
            if (base.endsWith(suffix)) {
                val stem = base.removeSuffix(suffix)
                if (stem in WOOD_NAMES) {
                    list.add("${stem}_planks")
                    list.add("planks_$stem")
                } else {
                    list.add(stem)
                    if (stem == "brick" || stem.endsWith("_brick") || stem == "deepslate_tile") {
                        list.add("${stem}s")
                    }
                    if (stem == "stone_brick") list.add("stonebrick")
                    if (stem == "nether_brick") list.add("nether_brick")
                    if (stem == "quartz" || stem == "purpur") list.add("${stem}_block")
                    if (stem == "copper" || stem == "cut_copper" || stem.endsWith("_copper")) {
                        list.add(stem)
                    }
                }
                break
            }
        }
        return list.toList()
    }

    private fun parseHexColor(hex: String): Int? {
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            6 -> (0xFF000000L or clean.toLong(16)).toInt()
            8 -> clean.toLongOrNull(16)?.toInt()
            else -> null
        }
    }

    private val WOOD_NAMES = setOf(
        "oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
        "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped",
    )

    private class SimpleJsonReader(private val text: String) {
        private var pos = 0

        fun parseRoot(): Any? {
            skipWhitespaceAndComments()
            if (pos >= text.length) return null
            return parseValue()
        }

        private fun parseValue(): Any? {
            skipWhitespaceAndComments()
            if (pos >= text.length) return null
            return when (text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            while (true) {
                skipWhitespaceAndComments()
                if (pos >= text.length) break
                if (text[pos] == '}') {
                    pos++
                    break
                }
                if (text[pos] != '"') {
                    pos++
                    continue
                }
                val key = parseString()
                skipWhitespaceAndComments()
                if (pos < text.length && text[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWhitespaceAndComments()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            while (true) {
                skipWhitespaceAndComments()
                if (pos >= text.length) break
                if (text[pos] == ']') {
                    pos++
                    break
                }
                list.add(parseValue())
                skipWhitespaceAndComments()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                }
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                if (ch == '"') break
                if (ch == '\\' && pos < text.length) {
                    when (val esc = text[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= text.length) {
                                val code = text.substring(pos, pos + 4).toIntOrNull(16)
                                if (code != null) sb.append(code.toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (text.startsWith(expected, pos)) {
                pos += expected.length
                return result
            }
            pos++
            return null
        }

        private fun parseNumber(): Number? {
            val start = pos
            while (pos < text.length) {
                val c = text[pos]
                if (c in '0'..'9' || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++
                } else {
                    break
                }
            }
            val rawNum = text.substring(start, pos)
            if (rawNum.isEmpty()) {
                pos++
                return null
            }
            return if ('.' in rawNum || 'e' in rawNum || 'E' in rawNum) {
                rawNum.toDoubleOrNull()
            } else {
                rawNum.toLongOrNull()
            }
        }

        private fun skipWhitespaceAndComments() {
            while (pos < text.length) {
                val c = text[pos]
                when {
                    c.isWhitespace() -> pos++
                    c == '/' && pos + 1 < text.length && text[pos + 1] == '/' -> {
                        pos += 2
                        while (pos < text.length && text[pos] != '\n') pos++
                    }
                    c == '/' && pos + 1 < text.length && text[pos + 1] == '*' -> {
                        pos += 2
                        while (pos + 1 < text.length && !(text[pos] == '*' && text[pos + 1] == '/')) pos++
                        if (pos + 1 < text.length) pos += 2
                    }
                    else -> return
                }
            }
        }
    }
}
