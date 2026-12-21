package com.example.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Generates crisp 16x16 pixel-art Minecraft-style block textures closely matching official
 * Texture Update (1.14–1.21+) aesthetics for the materials list, caching ImageBitmaps by name.
 */
object MinecraftBlockTextureGenerator {

    private const val SIZE = 16
    private val cache = LruCache<String, ImageBitmap>(384)

    fun getTextureBitmap(fullBlockName: String, fallbackColorArgb: Int): ImageBitmap {
        val key = "${fullBlockName.lowercase()}#$fallbackColorArgb"
        cache.get(key)?.let { return it }

        val pixels = generatePixels(fullBlockName, fallbackColorArgb)
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        val imageBitmap = bitmap.asImageBitmap()
        cache.put(key, imageBitmap)
        return imageBitmap
    }

    fun invalidateCache() {
        cache.evictAll()
    }

    internal fun generatePixels(fullBlockName: String, fallbackColorArgb: Int): IntArray {
        val resolved = com.example.parser.BlockColorMapper.resolveVisualName(fullBlockName)
        val clean = resolved.substringAfter(':').lowercase().removePrefix("waxed_")
        val px = IntArray(SIZE * SIZE)
        val base = ensureOpaque(fallbackColorArgb)
        val seed = canonicalMaterialSeed(clean)

        val officialPixels = BedrockTexturePackManager.resolveFacePixels(
            cleanBlockName = clean,
            dir = 4,
            fallbackColorArgb = base,
        )
        if (officialPixels != null) {
            if ("candle" in clean && "cake" !in clean) {
                val waxColor = extractWaxBaseColor(officialPixels, clean, base)
                MinecraftBlockSpritePainter.drawCandleSprite(px, waxColor)
                return px
            }
            System.arraycopy(officialPixels, 0, px, 0, px.size)
            val isDoorOrTrapdoor = "trapdoor" in clean || clean.endsWith("_door") ||
                "_door_" in clean || clean == "wooden_door"
            if ("glass_pane" in clean) {
                MinecraftBlockSpritePainter.applyShapeMask(clean, px, base)
            } else if (!isDoorOrTrapdoor) {
                val hasAlphaCutout = px.any { ((it ushr 24) and 0xFF) < 128 }
                if (!hasAlphaCutout) {
                    MinecraftBlockSpritePainter.applyShapeMask(clean, px, base)
                }
            }
            return px
        }

        // 1. Dedicated recognizable pixel-art sprites (workstations, redstone, flowers, portals, shelves, etc.)
        if (MinecraftBlockSpritePainter.tryDrawDedicatedSprite(clean, px, base, seed)) {
            return px
        }

        // 2. Modern 1.14–1.21+ material texture generation
        fillMaterialTexture(px, clean, base, fallbackColorArgb, seed)

        // 3. Non-cube silhouette masks (stairs, slabs, doors, trapdoors, fences, walls, signs, banners)
        MinecraftBlockSpritePainter.applyShapeMask(clean, px, base)

        return px
    }

    internal fun generateSurfacePixels3D(
        fullBlockName: String,
        fallbackColorArgb: Int,
        styleTag: Float,
        dir: Int,
        variant: String = "",
    ): IntArray {
        val resolved = com.example.parser.BlockColorMapper.resolveVisualName(fullBlockName)
        val clean = resolved.substringAfter(':').lowercase().removePrefix("waxed_")
        val px = IntArray(SIZE * SIZE)
        val base = ensureOpaque(fallbackColorArgb)
        val seed = canonicalMaterialSeed(clean)

        // Sub-part styles emitted by non-cube 3D models (lantern frames, glowing cores, log ends, etc.)
        when (styleTag) {
            13f -> { // STYLE_DARK_FRAME
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val rim = x == 0 || x == 15 || y == 0 || y == 15
                        px[y * SIZE + x] = shade(0xFF282E38.toInt(), if (rim) 0.72f else 0.90f + hash(x, y, seed) * 0.22f)
                    }
                }
                return px
            }
            15f -> { // STYLE_METAL_PART (lantern caps/chains, chest latches, bell hardware, etc.)
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val outer = x == 0 || x == 15 || y == 0 || y == 15
                        px[y * SIZE + x] = shade(base, if (outer) 0.76f else 0.94f + hash(x, y, seed) * 0.14f)
                    }
                }
                return px
            }
            9f -> { // STYLE_GLOW
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val inner = x in 3..12 && y in 3..12
                        val r = hash(x / 2, y / 2, seed)
                        px[y * SIZE + x] = shade(base, (if (inner) 1.18f else 0.92f) + r * 0.14f)
                    }
                }
                return px
            }
            4f -> { // STYLE_LOG_END
                val officialLogTop = BedrockTexturePackManager.resolveFacePixels(
                    cleanBlockName = clean,
                    dir = 0,
                    fallbackColorArgb = base,
                )
                if (officialLogTop != null) {
                    return officialLogTop
                }
                val bark = shade(base, 0.78f)
                val inner = if ("birch" in clean) 0xFFD9CBA0.toInt() else 0xFFB89460.toInt()
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val d = maxOf(abs(x - 7), abs(y - 7))
                        px[y * SIZE + x] = when {
                            d >= 7 -> bark
                            d % 2 == 0 -> shade(inner, 0.88f)
                            else -> shade(inner, 1.06f)
                        }
                    }
                }
                return px
            }
        }

        if (variant == "candle_wick") {
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    px[y * SIZE + x] = shade(0xFF1E1B18.toInt(), 0.90f + hash(x, y, seed) * 0.18f)
                }
            }
            return px
        }

        if (variant == "candle_wax" || ("candle" in clean && "cake" !in clean)) {
            val baseCandleName = clean.removeSuffix("_lit")
            val officialCandle = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = listOf(
                    "candles/$baseCandleName",
                    "candles/${baseCandleName}_lit",
                    baseCandleName,
                    "${baseCandleName}_lit",
                ),
                cleanBlockName = clean,
                fallbackColorArgb = base,
            ) ?: BedrockTexturePackManager.resolveFacePixels(
                cleanBlockName = clean,
                dir = dir,
                fallbackColorArgb = base,
            )
            synthesizeSolidCandleWaxTile(px, officialCandle, clean, base, seed)
            return px
        }

        when (variant) {
            "lantern_body" -> {
                MinecraftBlockSpritePainter.drawLanternBodyFace(px, isSoul = "soul" in clean)
                return px
            }
            "lantern_iron" -> {
                MinecraftBlockSpritePainter.drawLanternIronFace(px, seed)
                return px
            }
            "torch_stick" -> {
                MinecraftBlockSpritePainter.drawTorchStickFace(px, seed)
                return px
            }
            "torch_head" -> {
                MinecraftBlockSpritePainter.drawTorchHeadFace(
                    px,
                    isSoul = "soul" in clean,
                    isRedstone = "redstone" in clean,
                )
                return px
            }
            "fire_flame" -> {
                val isSoul = "soul" in clean
                val fireCandidates = if (isSoul) {
                    listOf("soul_fire_0", "soul_fire_1")
                } else {
                    listOf("fire_0", "fire_1")
                }
                val officialFire = BedrockTexturePackManager.resolveNamedTexturePixels(
                    candidateNames = fireCandidates,
                    cleanBlockName = clean,
                    fallbackColorArgb = base,
                )
                if (officialFire != null && officialFire.any { ((it ushr 24) and 0xFF) < 32 }) {
                    return officialFire
                }
                MinecraftBlockSpritePainter.drawFireFlameCutout(px, isSoul = isSoul, seed = seed)
                return px
            }
            "chest_front", "chest_side", "chest_top" -> {
                MinecraftBlockSpritePainter.drawChestFace3D(
                    px, base,
                    isEnder = "ender" in clean,
                    isTrapped = "trapped" in clean,
                    isTop = variant == "chest_top",
                )
                return px
            }
            "metal_latch" -> {
                MinecraftBlockSpritePainter.drawMetalLatchFace(
                    px,
                    isEnder = "ender" in clean,
                    isTrapped = "trapped" in clean,
                )
                return px
            }
            "frame_wood" -> {
                MinecraftBlockSpritePainter.drawFrameWoodFace(px, seed)
                return px
            }
            "frame_inner" -> {
                MinecraftBlockSpritePainter.drawFrameInnerFace(px, isGlow = "glow" in clean, seed = seed)
                return px
            }
            "bed_pillow" -> {
                MinecraftBlockSpritePainter.drawBedPillowFace(px, seed)
                return px
            }
            "bed_blanket" -> {
                MinecraftBlockSpritePainter.drawBedBlanketFace(px, base, seed)
                return px
            }
            "oak_planks" -> {
                val officialOak = BedrockTexturePackManager.resolveFacePixels(
                    cleanBlockName = "oak_planks",
                    dir = dir,
                    fallbackColorArgb = 0xFF9C7847.toInt(),
                )
                if (officialOak != null) return officialOak
                fillMaterialTexture(px, "oak_planks", 0xFF9C7847.toInt(), 0xFF9C7847.toInt(), canonicalMaterialSeed("oak_planks"))
                return px
            }
            "head_front", "head_side", "head_back", "head_top", "piglin_snout", "piglin_tusk" -> {
                MinecraftBlockSpritePainter.drawHeadFace3D(px, clean, base, variant, seed)
                return px
            }
            "copper_golem_head_front" -> {
                MinecraftBlockSpritePainter.drawCopperGolemHeadFront(px, base, seed)
                return px
            }
            "conduit" -> {
                val officialConduit = BedrockTexturePackManager.resolveNamedTexturePixels(
                    candidateNames = listOf("conduit_closed", "conduit_open", "conduit"),
                    cleanBlockName = clean,
                    fallbackColorArgb = base,
                )
                if (officialConduit != null) return officialConduit
                MinecraftBlockSpritePainter.drawConduitSprite(px)
                return px
            }
            "heavy_core" -> {
                val officialCore = BedrockTexturePackManager.resolveNamedTexturePixels(
                    candidateNames = listOf("heavy_core"),
                    cleanBlockName = clean,
                    fallbackColorArgb = base,
                )
                if (officialCore != null) return officialCore
                MinecraftBlockSpritePainter.drawHeavyCoreSprite(px)
                return px
            }
            "spire_icicle_fringe" -> {
                MinecraftBlockSpritePainter.drawIcicleFringeFace(px, seed)
                return px
            }
            "ghast_front", "ghast_back", "ghast_side", "ghast_top" -> {
                val faceSuffix = variant.removePrefix("ghast_")
                val ghastDir = when (faceSuffix) {
                    "front" -> 4
                    "top" -> 0
                    "back" -> 5
                    else -> 2
                }
                val candidates = listOf(
                    "dried_ghast_hydration_0_$faceSuffix",
                    "dried_ghast_$faceSuffix",
                )
                val officialGhast = BedrockTexturePackManager.resolveNamedTexturePixels(
                    candidateNames = candidates,
                    cleanBlockName = clean,
                    fallbackColorArgb = base,
                )
                if (officialGhast != null) return officialGhast
                MinecraftBlockSpritePainter.drawDriedGhastFace3D(px, base, ghastDir)
                return px
            }
        }

        if (variant == "cake_body") {
            val cakeCandidates = when (dir) {
                0 -> listOf("cake_top")
                1 -> listOf("cake_bottom")
                else -> listOf("cake_side")
            }
            val officialCake = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = cakeCandidates,
                cleanBlockName = "cake",
                fallbackColorArgb = 0xFFF7EEDB.toInt(),
            )
            if (officialCake != null) return officialCake
            drawProceduralCakeFace(px, dir, seed)
            return px
        }

        if (variant == "pane_edge") {
            val edgeCandidates = when {
                clean.endsWith("_stained_glass_pane") -> {
                    val c = clean.removeSuffix("_stained_glass_pane")
                    val legacy = if (c == "light_gray") "silver" else c
                    listOf("glass_pane_top_$c", "glass_pane_top_$legacy", "${c}_stained_glass_pane_top", "glass_pane_top")
                }
                else -> listOf("glass_pane_top")
            }
            val officialEdge = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = edgeCandidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialEdge != null) return expandPaneEdgePixels(officialEdge)
            val isStained = "stained" in clean
            val rimColor = if (isStained) {
                (0xE8 shl 24) or (shade(base, 1.15f) and 0x00FFFFFF)
            } else {
                0xFFD4ECF7.toInt()
            }
            val innerFill = if (isStained) {
                (0x88 shl 24) or (base and 0x00FFFFFF)
            } else {
                0x48B6E4F5.toInt()
            }
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    val isEdge = x <= 1 || x >= 14 || y == 0 || y == 15
                    px[y * SIZE + x] = if (isEdge) rimColor else innerFill
                }
            }
            return px
        }

        if ("glass_pane" in clean) {
            val glassCandidates = when {
                clean.endsWith("_stained_glass_pane") -> {
                    val c = clean.removeSuffix("_stained_glass_pane")
                    val legacy = if (c == "light_gray") "silver" else c
                    listOf("glass_$c", "glass_$legacy", "${c}_stained_glass", "stained_glass_$c")
                }
                clean == "tinted_glass_pane" -> listOf("tinted_glass")
                clean == "stained_glass_pane" -> listOf("glass_white", "glass")
                else -> listOf("glass")
            }
            val officialGlass = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = glassCandidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialGlass != null) return officialGlass
        }

        val isDoorBlock = clean.endsWith("_door") || "_door_" in clean || clean == "wooden_door"
        val isTrapdoorBlock = "trapdoor" in clean
        if (variant == "solid_material" || (styleTag != 14f && (isDoorBlock || isTrapdoorBlock))) {
            val parentMat = resolveParentMaterialName(clean)
            val officialParent = BedrockTexturePackManager.resolveFacePixels(
                cleanBlockName = parentMat,
                dir = dir,
                fallbackColorArgb = base,
            )
            if (officialParent != null) return officialParent
            fillMaterialTexture(px, clean, base, fallbackColorArgb, seed)
            return px
        }

        if (variant == "door_upper" || variant == "door_lower") {
            val isUpper = variant == "door_upper"
            val officialDoorHalf = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = doorCandidatesForHalf(clean, isUpper),
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialDoorHalf != null) return officialDoorHalf
            fillMaterialTexture(px, clean, base, fallbackColorArgb, seed)
            drawProceduralDoorFace3D(px, clean, isUpper = isUpper)
            return px
        }

        if (variant == "bars" || variant == "bars_half") {
            val officialBars = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = listOf("iron_bars"),
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialBars != null) return officialBars
            MinecraftBlockSpritePainter.drawIronBarsTexture(px, isHalf = variant == "bars_half")
            return px
        }

        if (variant.startsWith("spire_")) {
            val suffix = variant.removePrefix("spire_")
            val candidates = when {
                "amethyst" in clean || "amethyst" in variant -> listOf(
                    "amethyst_cluster",
                    "large_amethyst_bud",
                    "medium_amethyst_bud",
                    "small_amethyst_bud",
                )
                "icicle" in clean -> listOf("icicle_$suffix", "pointed_dripstone_$suffix")
                "sulfur" in clean -> listOf("sulfur_spike_$suffix", "sulfur_crystal_$suffix", clean)
                else -> listOf("pointed_dripstone_$suffix", "dripstone_$suffix")
            }
            val officialSpire = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = candidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialSpire != null) return officialSpire
            if (MinecraftBlockSpritePainter.tryDrawDedicatedSprite(clean, px, base, seed, variant, dir)) {
                return px
            }
        }

        if (variant == "dripleaf_top" || variant == "dripleaf_stem" || variant == "small_dripleaf") {
            val candidates = when (variant) {
                "dripleaf_top" -> listOf("big_dripleaf_top", "big_dripleaf_side1")
                "dripleaf_stem" -> listOf("big_dripleaf_stem", "big_dripleaf_stem_top")
                else -> listOf("small_dripleaf_top", "small_dripleaf_stem_top")
            }
            val officialLeaf = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = candidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialLeaf != null) return officialLeaf
            if (MinecraftBlockSpritePainter.tryDrawDedicatedSprite(clean, px, base, seed, variant, dir)) {
                return px
            }
        }

        if (variant.startsWith("ground_")) {
            val candidates = when {
                "pink" in clean -> listOf("pink_petals")
                "wildflowers" in clean -> listOf("wildflowers")
                "leaf_litter" in clean -> listOf("leaf_litter")
                else -> listOf(clean)
            }
            val officialGround = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = candidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialGround != null) return officialGround
            if (MinecraftBlockSpritePainter.tryDrawDedicatedSprite(clean, px, base, seed, variant, dir)) {
                return px
            }
        }

        if (variant == "plant_upper" || variant == "plant_lower") {
            val part = if (variant == "plant_upper") "top" else "bottom"
            val candidates = when {
                "lilac" in clean -> listOf("double_plant_syringa_$part", "lilac_$part")
                "rose_bush" in clean -> listOf("double_plant_rose_$part", "rose_bush_$part")
                "peony" in clean -> listOf("double_plant_paeonia_$part", "peony_$part")
                "sunflower" in clean -> listOf("double_plant_sunflower_$part", "sunflower_$part")
                "tall_grass" in clean -> listOf("double_plant_grass_$part", "tall_grass_$part")
                "large_fern" in clean -> listOf("double_plant_fern_$part", "large_fern_$part")
                "pitcher" in clean -> if (variant == "plant_upper") {
                    listOf("pitcher_crop_top_upper_4", "pitcher_plant_top")
                } else {
                    listOf("pitcher_crop_top_lower_4", "pitcher_plant_bottom")
                }
                else -> listOf("${clean}_$part")
            }
            val officialPlantPart = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = candidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            )
            if (officialPlantPart != null) return officialPlantPart
            if (MinecraftBlockSpritePainter.tryDrawDedicatedSprite(clean, px, base, seed, variant, dir)) {
                return px
            }
        }

        if ((clean == "dried_ghast" || clean == "dry_ghast") && styleTag == 14f) {
            val candidates = when (dir) {
                4 -> listOf("dried_ghast_hydration_0_front", "dried_ghast_front")
                0 -> listOf("dried_ghast_hydration_0_top", "dried_ghast_top")
                5 -> listOf("dried_ghast_hydration_0_back", "dried_ghast_back")
                else -> listOf("dried_ghast_hydration_0_side", "dried_ghast_side")
            }
            val officialGhast = BedrockTexturePackManager.resolveNamedTexturePixels(
                candidateNames = candidates,
                cleanBlockName = clean,
                fallbackColorArgb = base,
            ) ?: BedrockTexturePackManager.resolveFacePixels(
                cleanBlockName = clean,
                dir = dir,
                fallbackColorArgb = base,
            )
            if (officialGhast != null) return officialGhast
            MinecraftBlockSpritePainter.drawDriedGhastFace3D(px, base, dir)
            return px
        }

        val officialFace = BedrockTexturePackManager.resolveFacePixels(
            cleanBlockName = clean,
            dir = dir,
            fallbackColorArgb = base,
        )
        if (officialFace != null) {
            System.arraycopy(officialFace, 0, px, 0, px.size)
            val hasAlphaCutout = px.any { ((it ushr 24) and 0xFF) < 128 }
            if (styleTag == 14f && !hasAlphaCutout && isTrapdoorBlock) {
                MinecraftBlockSpritePainter.applyTrapdoorPattern(px, clean, base)
            }
            return px
        }

        // Top / bottom directional faces for grass, soils, workbenches, TNT, logs
        if (clean == "grass_block" || clean == "grass" || clean == "podzol" || clean == "mycelium" ||
            clean == "crimson_nylium" || clean == "warped_nylium" ||
            clean == "dirt_path" || clean == "grass_path" || clean == "farmland"
        ) {
            if (dir == 0) {
                val topColor = when (clean) {
                    "podzol" -> 0xFF6B4829.toInt()
                    "mycelium" -> 0xFF7B6B73.toInt()
                    "dirt_path", "grass_path" -> 0xFF9C8452.toInt()
                    "farmland" -> 0xFF4F3420.toInt()
                    "crimson_nylium" -> 0xFF8C1F24.toInt()
                    "warped_nylium" -> 0xFF287C71.toInt()
                    else -> 0xFF5D9C41.toInt()
                }
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        px[y * SIZE + x] = shade(topColor, 0.84f + hash(x, y, seed) * 0.30f)
                    }
                }
                return px
            }
            if (dir == 1) {
                val under = if ("nylium" in clean) 0xFF612626.toInt() else 0xFF866043.toInt()
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        px[y * SIZE + x] = shade(under, 0.84f + hash(x, y, seed + 5) * 0.30f)
                    }
                }
                return px
            }
        }

        if (clean == "bookshelf" && (dir == 0 || dir == 1)) {
            fillMaterialTexture(px, "oak_planks", 0xFFA2824E.toInt(), 0xFFA2824E.toInt(), 101)
            return px
        }
        if (clean == "crafting_table") {
            if (dir == 0) {
                val wood = 0xFFA2824E.toInt()
                val dark = 0xFF573B20.toInt()
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val border = x <= 1 || x >= 14 || y <= 1 || y >= 14
                        val grid = (x == 5 || x == 10 || y == 5 || y == 10)
                        px[y * SIZE + x] = if (border || grid) dark else shade(wood, 0.92f + hash(x, y, 7) * 0.14f)
                    }
                }
                return px
            } else if (dir == 1) {
                fillMaterialTexture(px, "oak_planks", 0xFFA2824E.toInt(), 0xFFA2824E.toInt(), 101)
                return px
            }
        }
        if (clean == "tnt" && (dir == 0 || dir == 1)) {
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    val hole = x in 6..9 && y in 6..9
                    px[y * SIZE + x] = if (hole) 0xFF332E2B.toInt() else shade(0xFFD93829.toInt(), if ((x + y) % 2 == 0) 0.98f else 0.84f)
                }
            }
            return px
        }
        val normalizedDevice = clean.removePrefix("lit_")
        if ((normalizedDevice == "furnace" || normalizedDevice == "blast_furnace" || normalizedDevice == "smoker" ||
                clean == "dispenser" || clean == "dropper" || clean == "observer" || clean == "crafter") &&
            dir != 4
        ) {
            fillMaterialTexture(px, "stone", base, fallbackColorArgb, seed + dir)
            if (clean == "observer" && dir == 5) {
                for (ry in 6..9) {
                    for (rx in 6..9) {
                        px[ry * SIZE + rx] = if (rx in 7..8 && ry in 7..8) 0xFFFF3B30.toInt() else 0xFF8C1414.toInt()
                    }
                }
            }
            return px
        }
        if ((clean == "piston" || clean == "sticky_piston") && (dir == 4 || dir == 5)) {
            if (dir == 4) {
                fillMaterialTexture(px, "oak_planks", 0xFFA2824E.toInt(), 0xFFA2824E.toInt(), 101)
                if ("sticky" in clean) {
                    for (ry in 2..13) {
                        for (rx in 2..13) {
                            if ((rx + ry) % 3 != 0 || rx in 4..11 && ry in 4..11) {
                                px[ry * SIZE + rx] = shade(0xFF73B947.toInt(), 0.90f + hash(rx, ry, 71) * 0.22f)
                            }
                        }
                    }
                }
            } else {
                fillMaterialTexture(px, "cobblestone", 0xFF5A5B60.toInt(), 0xFF5A5B60.toInt(), seed + 5)
            }
            return px
        }
        if (clean == "barrel" && (dir == 4 || dir == 5)) {
            fillMaterialTexture(px, "oak_planks", base, fallbackColorArgb, seed)
            for (ry in 0 until SIZE) {
                for (rx in 0 until SIZE) {
                    if (rx == 0 || rx == 15 || ry == 0 || ry == 15) {
                        px[ry * SIZE + rx] = 0xFF3E444A.toInt()
                    } else if (dir == 4 && rx in 6..9 && ry in 3..5) {
                        px[ry * SIZE + rx] = 0xFF282C30.toInt()
                    }
                }
            }
            return px
        }
        if (("beehive" in clean || "bee_nest" in clean) && dir != 4) {
            val wood = if ("nest" in clean) 0xFFC89B42.toInt() else 0xFFA8834F.toInt()
            for (ry in 0 until SIZE) {
                for (rx in 0 until SIZE) {
                    val seam = if ("nest" in clean) (ry % 3 == 0 && (rx + ry) % 2 == 0) else (ry == 4 || ry == 8 || ry == 12)
                    px[ry * SIZE + rx] = shade(wood, if (seam && dir !in 0..1) 0.75f else 0.92f + hash(rx, ry, 63) * 0.16f)
                }
            }
            return px
        }
        if (("pumpkin" in clean) && dir != 4) {
            MinecraftBlockSpritePainter.tryDrawDedicatedSprite("pumpkin", px, base, seed)
            return px
        }
        if ((clean == "loom" || clean == "chiseled_bookshelf") && dir != 4) {
            fillMaterialTexture(px, "oak_planks", 0xFFA2824E.toInt(), 0xFFA2824E.toInt(), 101)
            return px
        }

        // Full-face dedicated 3D cube textures & flat cutout sprites (flowers, cobwebs, fire, ladders, rails, paintings, corals)
        val useDedicatedIn3D = clean in setOf(
            "crafting_table", "cartography_table", "fletching_table", "smithing_table", "loom",
            "bookshelf", "chiseled_bookshelf", "jukebox", "noteblock", "note_block",
            "furnace", "lit_furnace", "blast_furnace", "lit_blast_furnace", "smoker", "lit_smoker",
            "dispenser", "dropper", "observer", "crafter",
            "piston", "sticky_piston", "tnt", "target", "barrel", "beehive", "bee_nest",
            "chest", "trapped_chest", "ender_chest", "pumpkin", "carved_pumpkin", "lit_pumpkin",
            "jack_o_lantern", "melon", "melon_block", "cactus", "beacon", "spawner", "mob_spawner",
            "trial_spawner", "vault", "portal", "nether_portal", "end_portal", "end_gateway",
            "fire", "soul_fire", "cobweb", "web", "ladder", "waterlily", "lily_pad",
            "vine", "glow_lichen", "sculk_vein", "bamboo", "bamboo_sapling", "sugar_cane", "reeds",
            "redstone_wire", "redstone_dust", "rail", "golden_rail", "powered_rail", "detector_rail",
            "activator_rail", "painting", "mangrove_roots", "tripwire", "trip_wire",
            "chorus_plant", "chorus_flower",
        ) || (MinecraftBlockSpritePainter.isFlowerOrPlantSprite(clean) && clean != "big_dripleaf") ||
            ("coral" in clean && "block" !in clean) ||
            "weeping_vines" in clean || "twisting_vines" in clean || "cave_vines" in clean

        if (useDedicatedIn3D && MinecraftBlockSpritePainter.tryDrawDedicatedSprite(clean, px, base, seed, variant, dir)) {
            return px
        }

        // Broad faces of trapdoors and doors use STYLE_DETAIL_FACE (14f), while thin 3/16 edges
        // use solid material texture without holes so the wood/metal matches planks identically.
        fillMaterialTexture(px, clean, base, fallbackColorArgb, seed)

        if (styleTag == 14f) {
            if (isTrapdoorBlock) {
                MinecraftBlockSpritePainter.applyTrapdoorPattern(px, clean, base)
            } else if (isDoorBlock) {
                drawProceduralDoorFace3D(px, clean, isUpper = true)
            }
        }

        return px
    }

    private fun extractWaxBaseColor(officialPixels: IntArray, clean: String, fallbackOpaque: Int): Int {
        val allowDark = "black" in clean || "gray" in clean
        var sumR = 0L; var sumG = 0L; var sumB = 0L; var count = 0
        for (c in officialPixels) {
            val a = (c ushr 24) and 0xFF
            if (a < 128) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            if (!allowDark && r < 45 && g < 45 && b < 45) continue
            sumR += r; sumG += g; sumB += b; count++
        }
        if (count == 0) {
            for (c in officialPixels) {
                val a = (c ushr 24) and 0xFF
                if (a < 128) continue
                sumR += (c ushr 16) and 0xFF
                sumG += (c ushr 8) and 0xFF
                sumB += c and 0xFF
                count++
            }
        }
        if (count == 0) return ensureOpaque(fallbackOpaque)
        val mr = (sumR / count).toInt().coerceIn(0, 255)
        val mg = (sumG / count).toInt().coerceIn(0, 255)
        val mb = (sumB / count).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
    }

    private fun synthesizeSolidCandleWaxTile(
        px: IntArray,
        officialCandle: IntArray?,
        clean: String,
        fallbackOpaque: Int,
        seed: Int,
    ) {
        val waxBase = if (officialCandle != null) {
            extractWaxBaseColor(officialCandle, clean, fallbackOpaque)
        } else {
            ensureOpaque(fallbackOpaque)
        }
        val waxLight = ensureOpaque(shade(waxBase, 1.10f))
        val waxDark = ensureOpaque(shade(waxBase, 0.86f))
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val r = hash(x, y / 2, seed)
                px[y * SIZE + x] = when {
                    y <= 1 -> waxLight
                    x == 0 || x == 15 || y == 15 -> waxDark
                    else -> ensureOpaque(shade(waxBase, 0.92f + r * 0.14f))
                }
            }
        }
    }

    private fun drawProceduralCakeFace(px: IntArray, dir: Int, seed: Int) {
        val frosting = 0xFFF7F5F2.toInt()
        val sponge = 0xFFD29362.toInt()
        val berry = 0xFFD92B2B.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val r = hash(x, y, seed)
                px[y * SIZE + x] = when (dir) {
                    0 -> {
                        val isBerry = (x in 3..5 && y in 4..6) || (x in 10..12 && y in 3..5) ||
                            (x in 5..7 && y in 10..12) || (x in 10..11 && y in 10..11)
                        if (isBerry) berry else shade(frosting, 0.94f + r * 0.06f)
                    }
                    1 -> shade(sponge, 0.86f + r * 0.14f)
                    else -> {
                        val drip = y <= 4 || (y == 5 && (x in 2..4 || x in 9..11))
                        if (drip) shade(frosting, 0.94f + r * 0.06f) else shade(sponge, 0.88f + r * 0.18f)
                    }
                }
            }
        }
    }

    private fun expandPaneEdgePixels(src: IntArray): IntArray {
        var minX = SIZE; var maxX = -1
        var minY = SIZE; var maxY = -1
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (((src[y * SIZE + x] ushr 24) and 0xFF) >= 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return src
        val spanW = maxX - minX + 1
        val spanH = maxY - minY + 1
        val out = IntArray(SIZE * SIZE)
        return when {
            spanW <= 6 && spanH >= 10 -> {
                for (y in 0 until SIZE) {
                    val sy = minY + (y * spanH) / SIZE
                    for (x in 0 until SIZE) {
                        val sx = minX + (x * spanW) / SIZE
                        out[y * SIZE + x] = src[sy * SIZE + sx]
                    }
                }
                out
            }
            spanH <= 6 && spanW >= 10 -> {
                for (y in 0 until SIZE) {
                    val sx = minX + (y * spanW) / SIZE
                    for (x in 0 until SIZE) {
                        val sy = minY + (x * spanH) / SIZE
                        out[y * SIZE + x] = src[sy * SIZE + sx]
                    }
                }
                out
            }
            else -> src
        }
    }

    private fun resolveParentMaterialName(clean: String): String {
        val stem = clean
            .removeSuffix("_trapdoor")
            .removeSuffix("_door")
        return when {
            stem == "wooden" || clean == "trapdoor" -> "oak_planks"
            stem in setOf(
                "oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
                "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped",
            ) -> "${stem}_planks"
            stem == "iron" -> "iron_block"
            stem == "copper" -> "copper_block"
            else -> stem
        }
    }

    private fun doorCandidatesForHalf(clean: String, isUpper: Boolean): List<String> {
        val woodOrMetal = clean.removeSuffix("_door")
        val part = if (isUpper) "upper" else "lower"
        val altPart = if (isUpper) "top" else "bottom"
        val out = ArrayList<String>(8)
        when {
            clean == "wooden_door" || woodOrMetal == "oak" -> {
                out.add("door_wood_$part")
                out.add("door_wood_$altPart")
                out.add("oak_door_$altPart")
                out.add("oak_door_$part")
                out.add("door_oak_$part")
                out.add("door_oak_$altPart")
            }
            "copper" in clean -> {
                out.add("${clean}_$altPart")
                out.add("copper/${clean}_$altPart")
                out.add("${clean}_$part")
                out.add("copper/${clean}_$part")
                out.add("door_${woodOrMetal}_$part")
            }
            else -> {
                out.add("door_${woodOrMetal}_$part")
                out.add("${woodOrMetal}_door_$altPart")
                out.add("${woodOrMetal}_door_$part")
                out.add("door_${woodOrMetal}_$altPart")
            }
        }
        return out
    }

    private fun drawProceduralDoorFace3D(px: IntArray, clean: String, isUpper: Boolean) {
        val isIron = "iron" in clean
        val isCopper = "copper" in clean
        val isWindowed = isUpper && !("spruce" in clean || "dark_oak" in clean || "acacia" in clean ||
            "mangrove" in clean || "cherry" in clean || "bamboo" in clean || "pale_oak" in clean)
        val handle = when {
            isIron -> 0xFF4A4A4A.toInt()
            isCopper -> 0xFF3E352B.toInt()
            else -> 0xFF5A4632.toInt()
        }
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val outerRim = x <= 2 || x >= 13 || (isUpper && y <= 2) || (!isUpper && y >= 13)
                if (isUpper) {
                    val isCrossbar = y in 7..8 || x in 7..8 || y >= 12
                    val isWindowHole = isWindowed && (x in 3..6 || x in 9..12) && (y in 3..6 || y in 9..11)
                    when {
                        isWindowHole -> px[y * SIZE + x] = 0
                        x in 11..12 && y in 13..14 -> px[y * SIZE + x] = handle
                        outerRim || isCrossbar -> px[y * SIZE + x] = shade(px[y * SIZE + x], 0.86f)
                    }
                } else {
                    val isPanelRecess = x in 4..11 && (y in 2..5 || y in 9..12)
                    val isMiddleRail = y in 7..8
                    when {
                        x in 11..12 && y in 0..1 -> px[y * SIZE + x] = handle
                        isPanelRecess -> px[y * SIZE + x] = shade(px[y * SIZE + x], 0.84f)
                        outerRim || isMiddleRail -> px[y * SIZE + x] = shade(px[y * SIZE + x], 0.90f)
                    }
                }
            }
        }
    }

    private fun fillMaterialTexture(
        px: IntArray,
        clean: String,
        base: Int,
        rawArgb: Int,
        seed: Int,
    ) {
        when {
            clean == "grass_block" || clean == "grass" || clean == "podzol" || clean == "mycelium" ||
                clean == "dirt_path" || clean == "grass_path" || clean == "farmland" ||
                clean == "crimson_nylium" || clean == "warped_nylium" -> {
                val topColor = when (clean) {
                    "podzol" -> 0xFF6B4829.toInt()
                    "mycelium" -> 0xFF7B6B73.toInt()
                    "dirt_path", "grass_path" -> 0xFF9C8452.toInt()
                    "farmland" -> 0xFF4F3420.toInt()
                    "crimson_nylium" -> 0xFF8C1F24.toInt()
                    "warped_nylium" -> 0xFF287C71.toInt()
                    else -> 0xFF5D9C41.toInt()
                }
                val under = if ("nylium" in clean) 0xFF612626.toInt() else 0xFF866043.toInt()
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        val overhang = 3 + ((hash(x, 0, seed + 17) * 3f).toInt())
                        px[y * SIZE + x] = when {
                            clean == "farmland" && y <= 1 -> if (x % 4 == 0) shade(topColor, 0.7f) else topColor
                            y < overhang -> shade(topColor, 0.86f + r * 0.28f)
                            y == overhang -> shade(under, 0.74f)
                            else -> shade(under, 0.82f + r * 0.34f)
                        }
                    }
                }
            }

            clean == "dirt" || clean == "coarse_dirt" || clean == "rooted_dirt" ||
                clean == "mud" || clean == "packed_mud" || clean == "muddy_mangrove_roots" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        var c = shade(base, 0.84f + r * 0.30f)
                        if (clean == "coarse_dirt" && hash(x, y, 303) > 0.84f) c = 0xFF5C5854.toInt()
                        if ((clean == "rooted_dirt" || clean == "muddy_mangrove_roots") && ((x + y * 2) % 7 == 0) && r > 0.40f) {
                            c = 0xFF6B4C30.toInt()
                        }
                        if (clean == "packed_mud" && hash(x / 2, y, 404) > 0.82f) c = 0xFFAA8A64.toInt()
                        px[y * SIZE + x] = c
                    }
                }
            }

            clean == "soul_sand" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        val face = (x in 3..5 && y in 3..5) || (x in 10..12 && y in 3..5) ||
                            (x in 6..9 && y in 8..11)
                        px[y * SIZE + x] = if (face) shade(base, 0.60f) else shade(base, 0.85f + r * 0.28f)
                    }
                }
            }

            "glass" in clean || clean == "ice" -> {
                val isStained = "stained" in clean
                val isTinted = "tinted" in clean
                val alpha = when {
                    isTinted -> 175
                    clean == "ice" -> 148
                    isStained -> 112
                    else -> 26 // Crystal-clear Minecraft glass / glass_pane interior
                }
                val rgb = base and 0x00FFFFFF
                val paneFill = (alpha shl 24) or rgb
                val rimColor = when {
                    isTinted -> 0xEE4A3F55.toInt()
                    isStained -> (0xEA shl 24) or (shade(base, 1.18f) and 0x00FFFFFF)
                    clean == "ice" -> (0xE0 shl 24) or (shade(base, 1.15f) and 0x00FFFFFF)
                    else -> 0xE6DDF4FF.toInt()
                }
                val shine = when {
                    isTinted -> 0x886A5C7A.toInt()
                    isStained -> (0x99 shl 24) or (shade(base, 1.35f) and 0x00FFFFFF)
                    else -> 0xCCFFFFFF.toInt()
                }
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val isBorder = x == 0 || x == 15 || y == 0 || y == 15
                        val isGlare = (x in 2..4 && y == 6 - x) || (x in 11..13 && y == 24 - x) || (x == 2 && y == 2)
                        px[y * SIZE + x] = when {
                            isBorder -> rimColor
                            isGlare -> shine
                            else -> paneFill
                        }
                    }
                }
            }

            clean == "slime" || clean == "honey_block" -> {
                val rimAlpha = 0x99
                val coreAlpha = 0xEE
                val rgb = base and 0x00FFFFFF
                val innerRgb = shade(base, 0.82f) and 0x00FFFFFF
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val inCore = x in 3..12 && y in 3..12
                        val r = hash(x, y, seed)
                        val c = if (inCore) (coreAlpha shl 24) or (shade(innerRgb, 0.90f + r * 0.20f) and 0x00FFFFFF)
                        else (rimAlpha shl 24) or rgb
                        px[y * SIZE + x] = c
                    }
                }
            }

            "ore" in clean || "ancient_debris" in clean -> {
                drawOreTexture(px, clean, base, seed)
            }

            "copper_grate" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val frame = x <= 1 || x >= 14 || y <= 1 || y >= 14 || x in 7..8 || y in 7..8
                        px[y * SIZE + x] = if (frame) shade(base, 0.86f + hash(x, y, seed) * 0.24f) else 0
                    }
                }
            }

            "copper_bulb" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val rim = x <= 2 || x >= 13 || y <= 2 || y >= 13
                        val rivet = x in 7..8 && y in 7..8
                        val lit = "lit" in clean
                        px[y * SIZE + x] = when {
                            rivet -> shade(base, 1.1f)
                            rim -> shade(base, 0.82f + hash(x, y, seed) * 0.24f)
                            lit -> 0xFFFFD87A.toInt()
                            else -> 0xFF282220.toInt()
                        }
                    }
                }
            }

            "chiseled" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val d = maxOf(abs(x - 7), abs(y - 7))
                        val outer = x == 0 || x == 15 || y == 0 || y == 15
                        val ring1 = d == 5
                        val ring2 = d == 3
                        val center = d <= 1
                        px[y * SIZE + x] = when {
                            outer || ring1 || ring2 -> shade(base, 0.65f)
                            center -> shade(base, 1.15f)
                            else -> shade(base, 0.90f + hash(x, y, seed) * 0.16f)
                        }
                    }
                }
            }

            "cut_" in clean || (clean.startsWith("purpur_") && "pillar" !in clean) -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val seam = x == 0 || x == 8 || y == 0 || y == 8
                        val hi = x == 1 || x == 9 || y == 1 || y == 9
                        px[y * SIZE + x] = when {
                            seam -> shade(base, 0.68f)
                            hi -> shade(base, 1.14f)
                            else -> shade(base, 0.92f + hash(x, y, seed) * 0.14f)
                        }
                    }
                }
            }

            "brick" in clean || "tiles" in clean || "dark_prismarine" in clean -> {
                val isMossy = "mossy" in clean
                val isCracked = "cracked" in clean
                val isClayBrick = clean == "bricks" || clean == "brick_block" || clean.startsWith("brick_")
                val rowH = 4
                val mortar = if (isClayBrick) 0xFFB0ACA6.toInt() else shade(base, 0.62f)
                for (y in 0 until SIZE) {
                    val row = y / rowH
                    val xShift = if (row % 2 == 1) 4 else 0
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        val isMortar = (y % rowH == 0) || ((x + xShift) % 8 == 0)
                        var c = if (isMortar) mortar else {
                            val topHighlight = (y % rowH == 1)
                            shade(base, (if (topHighlight) 1.08f else 0.94f) + (r - 0.5f) * 0.14f)
                        }
                        if (isMossy && hash(x, y, 913) > 0.76f) {
                            c = shade(0xFF4F7B38.toInt(), 0.88f + r * 0.22f)
                        } else if (isCracked && abs(x - y) <= 1 && x in 4..11) {
                            c = shade(base, 0.48f)
                        }
                        px[y * SIZE + x] = c
                    }
                }
            }

            "polished_" in clean || "smooth_quartz" in clean || "smooth_stone" in clean || clean == "stone_slab" || clean == "double_stone_slab" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val topLeft = x == 0 || y == 0
                        val botRight = x == 15 || y == 15
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = when {
                            topLeft -> shade(base, 1.12f)
                            botRight -> shade(base, 0.74f)
                            else -> shade(base, 0.95f + r * 0.10f)
                        }
                    }
                }
            }

            "cobblestone" in clean || "cobbled_deepslate" in clean || clean == "blackstone" || clean.startsWith("blackstone_") -> {
                drawCobbleTexture(px, base, isMossy = "mossy" in clean, seed = seed)
            }

            "sandstone" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = when {
                            y <= 3 -> shade(base, 1.06f + r * 0.08f)
                            y == 4 || y == 9 || y == 13 -> shade(base, 0.80f)
                            else -> shade(base, 0.90f + r * 0.16f)
                        }
                    }
                }
            }

            clean == "bedrock" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val patch = hash(x / 2, y / 2, seed)
                        px[y * SIZE + x] = when {
                            patch > 0.75f -> 0xFF8A8A8A.toInt()
                            patch > 0.42f -> 0xFF525252.toInt()
                            else -> 0xFF242424.toInt()
                        }
                    }
                }
            }

            clean == "obsidian" || clean == "crying_obsidian" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val streak = hash((x + y) / 2, y, seed)
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = when {
                            clean == "crying_obsidian" && r > 0.85f -> 0xFFA738FF.toInt()
                            streak > 0.78f -> 0xFF3A2454.toInt()
                            else -> shade(0xFF140D22.toInt(), 0.82f + r * 0.36f)
                        }
                    }
                }
            }

            clean == "magma" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val vein = hash(x / 2, y / 2, seed)
                        px[y * SIZE + x] = when {
                            vein > 0.78f -> 0xFFFFB22E.toInt()
                            vein > 0.62f -> 0xFFD94A14.toInt()
                            else -> shade(0xFF331B16.toInt(), 0.84f + hash(x, y, seed) * 0.28f)
                        }
                    }
                }
            }

            clean == "end_stone" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val crater = hash(x / 2, y / 2, seed)
                        px[y * SIZE + x] = if (crater > 0.78f) shade(base, 0.82f) else shade(base, 0.96f + hash(x, y, seed) * 0.12f)
                    }
                }
            }

            "prismarine" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val shard = hash(x / 3, y / 3, seed)
                        px[y * SIZE + x] = when {
                            shard > 0.80f -> 0xFF8CE6D2.toInt()
                            shard < 0.22f -> 0xFF3F7370.toInt()
                            else -> shade(base, 0.88f + hash(x, y, seed) * 0.22f)
                        }
                    }
                }
            }

            "pillar" in clean || clean == "basalt" || clean == "bone_block" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val flute = (x % 4 == 0)
                        val hi = (x % 4 == 1)
                        px[y * SIZE + x] = when {
                            flute -> shade(base, 0.74f)
                            hi -> shade(base, 1.12f)
                            else -> shade(base, 0.94f + hash(x, y, seed) * 0.10f)
                        }
                    }
                }
            }

            "bamboo_mosaic" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val tile = ((x / 4) + (y / 4)) % 2 == 0
                        val seam = x % 4 == 0 || y % 4 == 0
                        px[y * SIZE + x] = when {
                            seam -> shade(base, 0.76f)
                            tile -> shade(base, 1.06f)
                            else -> shade(base, 0.94f)
                        }
                    }
                }
            }

            clean == "bamboo_block" || clean == "stripped_bamboo_block" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val node = y == 4 || y == 12
                        val culm = x % 4 == 0
                        px[y * SIZE + x] = when {
                            node -> shade(base, 0.70f)
                            culm -> shade(base, 0.84f)
                            else -> shade(base, 0.95f + hash(x, y / 2, seed) * 0.14f)
                        }
                    }
                }
            }

            clean.endsWith("_shelf") || clean == "shelf" -> {
                // Stripped-wood vertical grain matching Minecraft Shelf wood material
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val groove = hash(x, y / 3, seed)
                        val rim = y == 0 || y == 15
                        px[y * SIZE + x] = shade(base, (if (rim) 0.84f else 0.90f) + groove * 0.16f)
                    }
                }
            }

            "plank" in clean || isWoodMaterial(clean) -> {
                for (y in 0 until SIZE) {
                    val row = y / 4
                    val jointX = (row * 6 + 3) % SIZE
                    for (x in 0 until SIZE) {
                        val grain = hash(x / 2, y, seed)
                        val isSeam = (y % 4 == 0) || (x == jointX)
                        val isTopEdge = (y % 4 == 1)
                        px[y * SIZE + x] = when {
                            isSeam -> shade(base, 0.78f)
                            isTopEdge -> shade(base, 1.06f + grain * 0.06f)
                            else -> shade(base, 0.93f + grain * 0.14f)
                        }
                    }
                }
            }

            clean.endsWith("_log") || clean.endsWith("_wood") || clean.endsWith("_stem") || clean.endsWith("_hyphae") -> {
                drawLogTexture(px, clean, base, seed)
            }

            "leaves" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = when {
                            r < 0.18f -> (0x66 shl 24) or (shade(base, 0.45f) and 0x00FFFFFF)
                            r < 0.42f -> shade(base, 0.74f)
                            r > 0.84f -> shade(base, 1.18f)
                            else -> shade(base, 0.96f)
                        }
                    }
                }
            }

            "water" in clean || "lava" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val wave = hash((x + y) / 2, y / 2, seed)
                        val c = shade(base, 0.82f + wave * 0.38f)
                        px[y * SIZE + x] = if ("water" in clean) ((0xCC shl 24) or (c and 0x00FFFFFF)) else c
                    }
                }
            }

            "glowstone" in clean || "sea_lantern" in clean || "shroomlight" in clean ||
                "redstone_lamp" in clean || "froglight" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val isFrame = x == 0 || x == 15 || y == 0 || y == 15 ||
                            (("lamp" in clean) && (x == y || x + y == 15))
                        val r = hash(x / 2, y / 2, seed)
                        px[y * SIZE + x] = when {
                            isFrame -> shade(base, 0.62f)
                            "sea_lantern" in clean && x in 4..11 && y in 4..11 -> 0xFFE3FFFF.toInt()
                            "froglight" in clean && x in 3..12 && y in 3..12 -> shade(base, 1.15f)
                            r > 0.55f -> shade(base, 1.24f)
                            else -> shade(base, 0.90f)
                        }
                    }
                }
            }

            "sculk" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val dot = hash(x, y, seed)
                        px[y * SIZE + x] = when {
                            "catalyst" in clean && y <= 3 -> 0xFFDFD8BF.toInt()
                            dot > 0.86f -> 0xFF15E2F5.toInt()
                            dot > 0.72f -> 0xFF0A6C7A.toInt()
                            else -> 0xFF061820.toInt()
                        }
                    }
                }
            }

            "amethyst" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val facet = ((x + y) % 6 == 0) || ((x - y + 16) % 6 == 0)
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = if (facet) shade(base, 1.22f) else shade(base, 0.82f + r * 0.24f)
                    }
                }
            }

            clean == "hay_block" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val band = y in 6..8
                        px[y * SIZE + x] = if (band) 0xFF9C2E28.toInt() else shade(base, 0.84f + hash(x, y / 2, seed) * 0.30f)
                    }
                }
            }

            clean == "honeycomb_block" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val edge = (x % 5 == 0) || (y % 4 == 0)
                        px[y * SIZE + x] = if (edge) shade(base, 0.75f) else shade(base, 1.04f + hash(x, y, seed) * 0.14f)
                    }
                }
            }

            "sponge" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val pore = hash(x / 2, y / 2, seed) > 0.74f
                        px[y * SIZE + x] = if (pore) shade(base, 0.66f) else shade(base, 0.94f + hash(x, y, seed) * 0.14f)
                    }
                }
            }

            "glazed_terracotta" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val dx = abs(x - 7); val dy = abs(y - 7)
                        val ring = (dx + dy) % 5
                        px[y * SIZE + x] = when {
                            ring == 0 -> shade(base, 1.28f)
                            ring == 2 -> 0xFFF3E4C2.toInt()
                            else -> shade(base, 0.78f)
                        }
                    }
                }
            }

            "shulker_box" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val seam = y == 8
                        val rim = x == 0 || x == 15 || y == 0 || y == 15
                        val swirl = x in 5..10 && y in 3..6 && (x == 5 || x == 10 || y == 3)
                        px[y * SIZE + x] = when {
                            seam || rim -> shade(base, 0.62f)
                            swirl -> shade(base, 1.18f)
                            else -> shade(base, 0.92f + hash(x, y, seed) * 0.12f)
                        }
                    }
                }
            }

            "iron_block" == clean || "gold_block" == clean || "diamond_block" == clean ||
                "emerald_block" == clean || "copper" in clean || "netherite" in clean ||
                "lapis_block" == clean || "redstone_block" == clean ||
                "heavy_weighted_pressure_plate" == clean || "light_weighted_pressure_plate" == clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val outer = x == 0 || x == 15 || y == 0 || y == 15
                        val inner = x == 1 || x == 14 || y == 1 || y == 14
                        val sheen = (x + y in 6..8) && x in 3..6
                        px[y * SIZE + x] = when {
                            outer -> shade(base, 0.78f)
                            inner -> shade(base, 1.12f)
                            sheen -> shade(base, 1.18f)
                            else -> shade(base, 0.95f + hash(x, y, seed) * 0.10f)
                        }
                    }
                }
            }

            "quartz" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val rim = x == 0 || y == 0
                        val dark = x == 15 || y == 15
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = when {
                            rim -> shade(base, 1.04f)
                            dark -> shade(base, 0.90f)
                            else -> shade(base, 0.96f + r * 0.08f)
                        }
                    }
                }
            }

            "wool" in clean || (clean.endsWith("_carpet") && "moss" !in clean) -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val weave = if ((x + y) % 2 == 0) 1.05f else 0.94f
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = shade(base, weave + (r - 0.5f) * 0.12f)
                    }
                }
            }

            "concrete_powder" in clean || clean == "sand" || clean == "red_sand" || clean == "gravel" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = shade(base, 0.78f + r * 0.42f)
                    }
                }
            }

            "concrete" in clean || "terracotta" in clean -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        px[y * SIZE + x] = shade(base, 0.93f + r * 0.12f)
                    }
                }
            }

            else -> {
                val alpha = if ((rawArgb ushr 24) < 0xEE) (rawArgb ushr 24) and 0xFF else 0xFF
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val r = hash(x, y, seed)
                        val shaded = shade(base, 0.88f + r * 0.24f)
                        px[y * SIZE + x] = (alpha shl 24) or (shaded and 0x00FFFFFF)
                    }
                }
            }
        }
    }

    private fun drawOreTexture(px: IntArray, clean: String, base: Int, seed: Int) {
        if ("ancient_debris" in clean) {
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    val ring = (abs(x - 7) + abs(y - 7)) % 4 == 0
                    px[y * SIZE + x] = if (ring) 0xFF7D6257.toInt() else shade(0xFF47332C.toInt(), 0.88f + hash(x, y, seed) * 0.22f)
                }
            }
            return
        }
        val rock = when {
            "deepslate" in clean -> 0xFF4A4A52.toInt()
            "nether" in clean -> 0xFF612626.toInt()
            else -> 0xFF7D7D7D.toInt()
        }
        val mineral = resolveOreMineralColor(clean, base)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = shade(rock, 0.85f + hash(x, y, seed) * 0.24f)
            }
        }
        val clusters = listOf(3 to 3, 4 to 4, 10 to 3, 11 to 4, 6 to 8, 7 to 9, 11 to 11, 12 to 12, 3 to 12)
        for ((cx, cy) in clusters) {
            px[cy * SIZE + cx] = shade(mineral, 1.18f)
            if (cx + 1 < SIZE) px[cy * SIZE + cx + 1] = mineral
            if (cy + 1 < SIZE) px[(cy + 1) * SIZE + cx] = if ("copper" in clean && (cx + cy) % 2 == 0) 0xFF4DA689.toInt() else shade(mineral, 0.80f)
        }
    }

    private fun drawCobbleTexture(px: IntArray, base: Int, isMossy: Boolean, seed: Int) {
        val stoneGrid = arrayOf(
            "0001112222333300",
            "0001112222333300",
            "4444555566667777",
            "4444555566667777",
            "4444555566667777",
            "888889999aaaabbb",
            "888889999aaaabbb",
            "888889999aaaabbb",
            "ccccddddeeeeffff",
            "ccccddddeeeeffff",
            "ccccddddeeeeffff",
            "gggggghhhhiiiijj",
            "gggggghhhhiiiijj",
            "kkkkllllmmmmnnnn",
            "kkkkllllmmmmnnnn",
            "kkkkllllmmmmnnnn",
        )
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val id = stoneGrid[y][x]
                val leftDiff = x == 0 || stoneGrid[y][x - 1] != id
                val topDiff = y == 0 || stoneGrid[y - 1][x] != id
                val rightDiff = x == 15 || stoneGrid[y][x + 1] != id
                val botDiff = y == 15 || stoneGrid[y + 1][x] != id
                var c = when {
                    rightDiff || botDiff -> shade(base, 0.62f)
                    leftDiff || topDiff -> shade(base, 1.12f)
                    else -> shade(base, 0.88f + hash(id.code, 1, seed) * 0.20f)
                }
                if (isMossy && hash(x, y, 505) > 0.72f) {
                    c = shade(0xFF4F7B38.toInt(), 0.85f + hash(x, y, 11) * 0.25f)
                }
                px[y * SIZE + x] = c
            }
        }
    }

    private fun drawLogTexture(px: IntArray, clean: String, base: Int, seed: Int) {
        val isStripped = clean.startsWith("stripped_")
        val isBirch = "birch" in clean && !isStripped
        val isCherry = "cherry" in clean && !isStripped
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (isBirch) {
                    val patch = hash(x / 3, y, seed)
                    px[y * SIZE + x] = if (patch > 0.82f && x in 1..14) {
                        0xFF333333.toInt()
                    } else {
                        shade(0xFFE6E4DE.toInt(), 0.92f + hash(x, y, seed) * 0.10f)
                    }
                } else if (isCherry) {
                    val lenticel = y % 4 == 2 && hash(x / 3, y, seed) > 0.6f
                    px[y * SIZE + x] = if (lenticel) 0xFF9C5E6B.toInt() else shade(base, 0.82f + hash(x, y / 2, seed) * 0.30f)
                } else if (isStripped) {
                    px[y * SIZE + x] = shade(base, 0.92f + hash(x, y / 3, seed) * 0.14f)
                } else {
                    val groove = hash(x, y / 3, seed)
                    px[y * SIZE + x] = shade(base, 0.72f + groove * 0.42f)
                }
            }
        }
    }

    private fun isWoodMaterial(clean: String): Boolean {
        return ("oak" in clean || "spruce" in clean || "birch" in clean || "jungle" in clean ||
            "acacia" in clean || "mangrove" in clean || "cherry" in clean || "pale_oak" in clean ||
            "crimson" in clean || "warped" in clean || "bamboo" in clean) &&
            "leaves" !in clean &&
            !clean.endsWith("_log") && !clean.endsWith("_wood") &&
            !clean.endsWith("_stem") && !clean.endsWith("_hyphae") &&
            !clean.endsWith("_shelf") && clean != "shelf"
    }

    /**
     * Maps derivative blocks (stairs, slabs, walls, fences, doors, trapdoors, buttons, signs)
     * to a single canonical parent material seed so identical materials share identical pixel noise & grain.
     */
    private fun canonicalMaterialSeed(clean: String): Int {
        var stem = clean.removePrefix("double_")
        val suffixes = listOf(
            "_stairs", "_slab", "_wall", "_fence_gate", "_fence",
            "_trapdoor", "_door", "_button", "_pressure_plate",
            "_wall_hanging_sign", "_hanging_sign", "_wall_sign", "_sign",
        )
        for (suffix in suffixes) {
            if (stem.endsWith(suffix)) {
                stem = stem.removeSuffix(suffix)
                val normalized = when {
                    stem in setOf(
                        "oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
                        "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped",
                    ) -> "${stem}_planks"
                    stem == "brick" || stem.endsWith("_brick") || stem == "deepslate_tile" -> "${stem}s"
                    stem == "quartz" || stem == "purpur" -> "${stem}_block"
                    else -> stem
                }
                return normalized.hashCode()
            }
        }
        return stem.hashCode()
    }

    private fun resolveOreMineralColor(clean: String, fallback: Int): Int = when {
        "diamond" in clean -> 0xFF4EE2EC.toInt()
        "emerald" in clean -> 0xFF17DD62.toInt()
        "gold" in clean -> 0xFFFCEE4B.toInt()
        "iron" in clean -> 0xFFD8AF93.toInt()
        "copper" in clean -> 0xFFE0734D.toInt()
        "redstone" in clean -> 0xFFFF1E1E.toInt()
        "lapis" in clean -> 0xFF2255D6.toInt()
        "coal" in clean -> 0xFF222224.toInt()
        "quartz" in clean -> 0xFFEDEAE2.toInt()
        else -> fallback
    }

    private fun ensureOpaque(argb: Int): Int {
        val alpha = (argb ushr 24) and 0xFF
        return if (alpha == 0) 0xFF7D7D7D.toInt() else (0xFF shl 24) or (argb and 0x00FFFFFF)
    }

    private fun shade(argb: Int, factor: Float): Int {
        val a = (argb ushr 24) and 0xFF
        val r = (((argb ushr 16) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var n = x * 374761393 + y * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (abs(n) and 0xFFFF) / 65535f
    }
}
