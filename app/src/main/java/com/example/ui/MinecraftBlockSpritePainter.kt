package com.example.ui

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Draws crisp 16x16 Minecraft-faithful pixel-art sprites for special blocks, workstations,
 * redstone components, flowers, portals, and silhouette masks for non-cube shapes.
 */
internal object MinecraftBlockSpritePainter {

    private const val SIZE = 16

    fun tryDrawDedicatedSprite(
        clean: String,
        px: IntArray,
        base: Int,
        seed: Int,
        variant: String = "",
        dir: Int = 4,
    ): Boolean {
        when {
            "lantern" in clean && "sea_lantern" !in clean && "jack_o_lantern" !in clean ->
                drawLanternSprite(px, isSoul = "soul" in clean)
            "torch" in clean ->
                drawTorchSprite(px, isSoul = "soul" in clean, isRedstone = "redstone" in clean)
            "end_rod" in clean || "lightning_rod" in clean ->
                drawRodSprite(px, isLightning = "lightning" in clean, base = base)
            "copper_golem" in clean ->
                drawCopperGolemSprite(px, base)
            clean == "dried_ghast" || clean == "dry_ghast" ->
                if (variant.isNotEmpty() || dir != 4) drawDriedGhastFace3D(px, base, dir) else drawDriedGhastSprite(px, base)
            clean == "painting" ->
                drawPaintingSprite(px)
            "chest" in clean ->
                drawChestTexture(px, base, isEnder = "ender" in clean, isTrapped = "trapped" in clean)
            clean == "crafting_table" ->
                drawCraftingTableTexture(px)
            clean == "cartography_table" ->
                drawCartographyTableTexture(px)
            clean == "fletching_table" ->
                drawFletchingTableTexture(px)
            clean == "smithing_table" ->
                drawSmithingTableTexture(px)
            clean == "loom" ->
                drawLoomTexture(px)
            clean == "bookshelf" || clean == "chiseled_bookshelf" ->
                drawBookshelfTexture(px, isChiseled = "chiseled" in clean)
            clean.endsWith("_shelf") || clean == "shelf" ->
                drawShelfSprite(px, base, seed)
            clean == "jukebox" || "noteblock" in clean || "note_block" in clean ->
                drawJukeboxTexture(px, isJukebox = clean == "jukebox")
            "furnace" in clean || clean == "smoker" || clean == "dispenser" || clean == "dropper" ->
                drawFurnaceOrRedstoneDevice(px, clean)
            clean == "observer" ->
                drawObserverTexture(px)
            clean == "crafter" ->
                drawCrafterTexture(px)
            "piston" in clean && "arm" !in clean && "head" !in clean ->
                drawPistonTexture(px, isSticky = "sticky" in clean)
            "piston_arm" in clean || "piston_head" in clean ->
                drawPistonArmSprite(px)
            clean == "tnt" ->
                drawTntTexture(px)
            clean == "target" ->
                drawTargetTexture(px)
            clean == "barrel" ->
                drawBarrelTexture(px, base)
            "beehive" in clean || "bee_nest" in clean ->
                drawBeehiveTexture(px, isNest = "nest" in clean)
            clean == "anvil" || "anvil" in clean ->
                drawAnvilSprite(px)
            "cauldron" in clean ->
                drawCauldronSprite(px)
            "hopper" in clean ->
                drawHopperSprite(px)
            "grindstone" in clean ->
                drawGrindstoneSprite(px)
            "stonecutter" in clean ->
                drawStonecutterSprite(px)
            "lectern" in clean ->
                drawLecternSprite(px)
            "composter" in clean ->
                drawComposterSprite(px)
            "enchanting_table" in clean ->
                drawEnchantingTableSprite(px)
            "end_portal_frame" in clean ->
                drawEndPortalFrameSprite(px)
            clean == "end_portal" || clean == "end_gateway" ->
                drawEndPortalSprite(px, seed)
            clean == "portal" || clean == "nether_portal" ->
                drawNetherPortalSprite(px, seed)
            clean == "beacon" ->
                drawBeaconSprite(px)
            "trial_spawner" in clean ->
                drawSpawnerSprite(px, isTrial = true, isVault = false)
            clean == "vault" ->
                drawSpawnerSprite(px, isTrial = false, isVault = true)
            "spawner" in clean ->
                drawSpawnerSprite(px, isTrial = false, isVault = false)
            clean == "conduit" ->
                drawConduitSprite(px)
            clean == "heavy_core" ->
                drawHeavyCoreSprite(px)
            clean == "decorated_pot" || clean == "vase" ->
                drawDecoratedPotSprite(px)
            clean == "candle_cake" || clean.endsWith("_candle_cake") ->
                drawCandleCakeSprite(px, clean, base)
            clean == "cake" ->
                drawCakeSprite(px)
            "pumpkin" in clean ->
                drawPumpkinTexture(px, isCarved = "carved" in clean || "lit" in clean || "jack" in clean, isLit = "lit" in clean || "jack" in clean)
            clean == "melon" || clean == "melon_block" ->
                drawMelonTexture(px)
            clean == "cactus" ->
                drawCactusSprite(px)
            clean == "bed" || clean.endsWith("_bed") ->
                drawBedSprite(px, base)
            clean == "ladder" ->
                drawLadderSprite(px)
            clean == "chain" ->
                drawChainSprite(px)
            clean == "scaffolding" ->
                drawScaffoldingSprite(px)
            "campfire" in clean ->
                drawCampfireSprite(px, isSoul = "soul" in clean)
            clean == "bell" ->
                drawBellSprite(px)
            "flower_pot" in clean || clean.startsWith("potted_") ->
                drawFlowerPotSprite(px, hasPlant = clean.startsWith("potted_"))
            "candle" in clean && "cake" !in clean ->
                drawCandleSprite(px, base)
            clean == "rail" || "rail" in clean ->
                drawRailSprite(px, isPowered = "powered" in clean || "golden" in clean || "detector" in clean)
            "redstone_wire" in clean || clean == "redstone_dust" ->
                drawRedstoneDustSprite(px)
            "repeater" in clean || "comparator" in clean ->
                drawRepeaterSprite(px, isComparator = "comparator" in clean)
            "daylight_detector" in clean ->
                drawDaylightDetectorSprite(px)
            clean == "lever" ->
                drawLeverSprite(px)
            "tripwire_hook" in clean ->
                drawTripwireHookSprite(px)
            clean == "tripwire" || clean == "trip_wire" ->
                drawTripwireSprite(px)
            "brewing_stand" in clean ->
                drawBrewingStandSprite(px)
            "sculk_sensor" in clean ->
                drawSculkSensorSprite(px, isCalibrated = "calibrated" in clean)
            "sculk_shrieker" in clean ->
                drawSculkShriekerSprite(px)
            clean == "dragon_egg" ->
                drawEggSprite(px, shell = 0xFF1B1222.toInt(), spot = 0xFF432959.toInt())
            clean == "turtle_egg" ->
                drawEggSprite(px, shell = 0xFFEAE3C8.toInt(), spot = 0xFF6DA865.toInt())
            clean == "sniffer_egg" ->
                drawEggSprite(px, shell = 0xFF9C4D3A.toInt(), spot = 0xFF568D73.toInt())
            clean == "chorus_plant" || clean == "chorus_flower" ->
                drawChorusSprite(px, isFlower = clean == "chorus_flower")
            clean == "mangrove_roots" ->
                drawMangroveRootsSprite(px, base)
            "skull" in clean || clean.endsWith("_head") ->
                drawHeadSprite(px, clean)
            "amethyst_cluster" in clean || "amethyst_bud" in clean || "pointed_dripstone" in clean ||
                clean == "ice_spike" || clean == "ice_spikes" || "icicle" in clean ||
                "sulfur_spike" in clean || "sulfur_crystal" in clean ->
                drawSpireSprite(px, clean, base, variant)
            clean == "fire" || clean == "soul_fire" ->
                drawFireSprite(px, isSoul = "soul" in clean)
            clean == "frame" || clean == "glow_frame" || "item_frame" in clean ->
                drawItemFrameSprite(px, isGlow = "glow" in clean)
            clean == "cobweb" || clean == "web" ->
                drawCobwebSprite(px)
            clean == "bamboo" || clean == "bamboo_sapling" ->
                drawBambooSprite(px)
            clean == "sugar_cane" || clean == "reeds" ->
                drawSugarCaneSprite(px)
            clean == "waterlily" || clean == "lily_pad" ->
                drawLilyPadSprite(px)
            clean == "vine" || "weeping_vines" in clean || "twisting_vines" in clean ||
                "cave_vines" in clean || "glow_lichen" in clean || "sculk_vein" in clean ->
                drawVineSprite(px, clean)
            ("coral" in clean && "block" !in clean) ->
                drawCoralSprite(px, base)
            "sea_pickle" in clean ->
                drawSeaPickleSprite(px)
            clean == "cocoa" ->
                drawCocoaSprite(px)
            isFlowerOrPlantSprite(clean) ->
                drawFlowerOrPlantSprite(px, clean, base, variant)
            else -> return false
        }
        return true
    }

    fun applyShapeMask(clean: String, px: IntArray, base: Int) {
        when {
            "double" in clean && "slab" in clean -> {
                for (x in 0 until SIZE) {
                    px[7 * SIZE + x] = shade(px[7 * SIZE + x], 0.62f)
                    px[8 * SIZE + x] = shade(px[8 * SIZE + x], 1.12f)
                }
            }
            clean.endsWith("_stairs") || "stairs" in clean -> applyStairMask(px)
            clean.endsWith("_slab") || "slab" in clean -> applySlabMask(px)
            "trapdoor" in clean -> applyTrapdoorPattern(px, clean, base)
            clean.endsWith("_door") || "_door_" in clean -> applyDoorPattern(px, clean, base)
            "fence_gate" in clean -> applyFenceGateMask(px)
            clean.endsWith("_fence") || clean == "fence" || clean == "nether_brick_fence" -> applyFenceMask(px)
            clean.endsWith("_wall") || "cobblestone_wall" in clean -> applyWallMask(px)
            "glass_pane" in clean || "iron_bars" in clean -> applyPaneMask(px, isBars = "iron_bars" in clean)
            "carpet" in clean || "pressure_plate" in clean || clean == "snow_layer" || clean == "top_snow" -> applyCarpetMask(px)
            "button" in clean -> applyButtonMask(px)
            "sign" in clean -> applySignMask(px, base)
            "banner" in clean -> applyBannerMask(px, base)
        }
    }

    internal fun isFlowerOrPlantSprite(clean: String): Boolean {
        return clean in setOf(
            "dandelion", "yellow_flower", "poppy", "red_flower", "blue_orchid", "allium",
            "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose",
            "torchflower", "pitcher_plant", "sunflower", "lilac", "rose_bush", "peony",
            "short_grass", "tall_grass", "tallgrass", "double_plant", "fern", "large_fern",
            "short_dry_grass", "tall_dry_grass", "bush", "firefly_bush", "fireflies_bush",
            "dead_bush", "deadbush", "seagrass", "kelp", "sweet_berry_bush", "nether_sprouts",
            "crimson_roots", "warped_roots", "red_mushroom", "brown_mushroom",
            "crimson_fungus", "warped_fungus", "wheat", "carrots", "potatoes",
            "beetroots", "beetroot", "nether_wart", "sapling", "mangrove_propagule",
            "pink_petals", "wildflowers", "cactus_flower", "open_eyeblossom", "closed_eyeblossom",
            "spore_blossom", "hanging_roots", "dripleaf", "big_dripleaf", "small_dripleaf",
            "azalea", "flowering_azalea", "melon_stem", "pumpkin_stem",
            "torchflower_crop", "pitcher_crop",
        ) || clean.endsWith("_sapling") || clean.endsWith("_tulip") || "dripleaf" in clean
    }

    private fun drawLanternSprite(px: IntArray, isSoul: Boolean) {
        val iron = 0xFF333B48.toInt()
        val darkIron = 0xFF1F242D.toInt()
        val glow = if (isSoul) 0xFF47E5F5.toInt() else 0xFFFFB242.toInt()
        val core = if (isSoul) 0xFFC5FFFF.toInt() else 0xFFFFF5B8.toInt()
        fillRect(px, 7, 1, 9, 3, iron)
        fillRect(px, 5, 3, 11, 5, darkIron)
        fillRect(px, 4, 5, 12, 13, iron)
        fillRect(px, 5, 6, 11, 12, glow)
        fillRect(px, 7, 7, 9, 10, core)
        fillRect(px, 4, 12, 12, 14, darkIron)
    }

    internal fun drawLanternBodyFace(px: IntArray, isSoul: Boolean) {
        val iron = 0xFF3D434D.toInt()
        val darkIron = 0xFF23272E.toInt()
        val outerGlow = if (isSoul) 0xFF2497B8.toInt() else 0xFFD96D1F.toInt()
        val midGlow = if (isSoul) 0xFF47E5F5.toInt() else 0xFFFFA830.toInt()
        val core = if (isSoul) 0xFFD1FFFF.toInt() else 0xFFFFF09C.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val isCorner = x <= 2 || x >= 13
                val isRim = y <= 1 || y >= 14
                px[y * SIZE + x] = when {
                    isCorner || isRim -> if (y <= 1 || y >= 14 || x == 0 || x == 15) darkIron else iron
                    x in 5..10 && y in 4..11 -> core
                    x in 4..11 && y in 3..12 -> midGlow
                    else -> outerGlow
                }
            }
        }
    }

    internal fun drawLanternIronFace(px: IntArray, seed: Int) {
        val iron = 0xFF454B57.toInt()
        val darkIron = 0xFF282D35.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x <= 1 || x >= 14 || y <= 1 || y >= 14
                px[y * SIZE + x] = shade(if (rim) darkIron else iron, 0.90f + hash(x, y, seed) * 0.20f)
            }
        }
    }

    internal fun drawTorchStickFace(px: IntArray, seed: Int) {
        val wood = 0xFF7D5933.toInt()
        val darkWood = 0xFF5A3E20.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val grain = hash(x / 2, y, seed)
                px[y * SIZE + x] = shade(if (x < 6) darkWood else wood, 0.88f + grain * 0.24f)
            }
        }
    }

    internal fun drawTorchHeadFace(px: IntArray, isSoul: Boolean, isRedstone: Boolean) {
        val ember = when {
            isSoul -> 0xFF2DD4E8.toInt()
            isRedstone -> 0xFFFF3B30.toInt()
            else -> 0xFFFFA01E.toInt()
        }
        val tip = when {
            isSoul -> 0xFFC5FFFF.toInt()
            isRedstone -> 0xFFFFA89A.toInt()
            else -> 0xFFFFF49C.toInt()
        }
        val char = 0xFF2A2420.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = when {
                    y >= 11 -> char
                    y in 3..9 && x in 4..11 -> tip
                    else -> ember
                }
            }
        }
    }

    internal fun drawFireFlameCutout(px: IntArray, isSoul: Boolean, seed: Int) {
        java.util.Arrays.fill(px, 0)
        val deep = if (isSoul) 0xFF1A8EA8.toInt() else 0xFFE3420D.toInt()
        val mid = if (isSoul) 0xFF39E0F2.toInt() else 0xFFFF8C1A.toInt()
        val hot = if (isSoul) 0xFFC2FFFF.toInt() else 0xFFFFF08A.toInt()
        // Multi-tongue spiky flame silhouette with transparent background matching Screenshot 150017
        val tongueHeights = intArrayOf(7, 10, 12, 8, 13, 15, 11, 14, 16, 12, 9, 13, 11, 8, 6, 4)
        for (x in 0 until SIZE) {
            val h = tongueHeights[x]
            val startY = (SIZE - h).coerceIn(0, SIZE - 1)
            for (y in startY until SIZE) {
                val rel = (y - startY).toFloat() / h.coerceAtLeast(1)
                val jitter = hash(x, y, seed)
                // Small floating sparks near very top
                if (y <= startY + 1 && x % 2 == 1 && jitter > 0.65f) continue
                px[y * SIZE + x] = when {
                    rel > 0.62f && x in 3..12 -> hot
                    rel > 0.28f || jitter > 0.55f -> mid
                    else -> deep
                }
            }
        }
    }

    internal fun drawFrameWoodFace(px: IntArray, seed: Int) {
        val birch = 0xFFD4C290.toInt()
        val edge = 0xFFA28F62.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val isEdge = x == 0 || x == 15 || y == 0 || y == 15
                px[y * SIZE + x] = shade(if (isEdge) edge else birch, 0.92f + hash(x, y / 2, seed) * 0.14f)
            }
        }
    }

    internal fun drawFrameInnerFace(px: IntArray, isGlow: Boolean, seed: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val d = kotlin.math.max(abs(x - 7.5f), abs(y - 7.5f))
                if (isGlow) {
                    // Warm glowing amber-gold radial gradient matching Screenshot 150652
                    px[y * SIZE + x] = when {
                        d < 2.2f -> 0xFFFFEAB0.toInt()
                        d < 4.2f -> 0xFFF2BE6B.toInt()
                        d < 6.0f -> 0xFFD48D42.toInt()
                        else -> 0xFF9C5D2A.toInt()
                    }
                } else {
                    // Warm reddish-brown leather grain matching Screenshot 150702
                    val leather = 0xFFA44D2E.toInt()
                    val edge = x == 0 || x == 15 || y == 0 || y == 15
                    px[y * SIZE + x] = shade(leather, (if (edge) 0.78f else 0.94f) + hash(x, y, seed) * 0.12f)
                }
            }
        }
    }

    internal fun drawBedPillowFace(px: IntArray, seed: Int) {
        val white = 0xFFF4F5F7.toInt()
        val crease = 0xFFD9DFE6.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val border = x == 0 || x == 15 || y == 0 || y == 15
                val fold = y == 8 && x in 2..13
                px[y * SIZE + x] = shade(if (border || fold) crease else white, 0.96f + hash(x, y, seed) * 0.06f)
            }
        }
    }

    internal fun drawBedBlanketFace(px: IntArray, base: Int, seed: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x == 0 || x == 15 || y == 0 || y == 15
                val weave = if ((x + y) % 2 == 0) 1.03f else 0.95f
                px[y * SIZE + x] = shade(base, (if (rim) 0.86f else weave) + (hash(x, y, seed) - 0.5f) * 0.08f)
            }
        }
    }

    internal fun drawCopperGolemHeadFront(px: IntArray, base: Int, seed: Int) {
        val hi = shade(base, 1.12f)
        val dark = shade(base, 0.72f)
        val socket = shade(base, 0.32f)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val r = hash(x, y, seed)
                val border = x == 0 || x == 15 || y == 0 || y == 15
                val brow = y == 4
                val rivet = (x == 1 || x == 14) && (y == 2 || y == 13)
                px[y * SIZE + x] = when {
                    rivet -> hi
                    border || brow -> dark
                    else -> shade(base, 0.92f + r * 0.16f)
                }
            }
        }
        // Sunken dark rectangular eye sockets matching Screenshot 150352
        fillRect(px, 2, 6, 5, 10, socket)
        fillRect(px, 11, 6, 14, 10, socket)
        fillRect(px, 2, 10, 5, 11, dark)
        fillRect(px, 11, 10, 14, 11, dark)
    }

    internal fun drawIcicleFringeFace(px: IntArray, seed: Int) {
        java.util.Arrays.fill(px, 0)
        val dark = 0xFF6B8FB8.toInt()
        val mid = 0xFF9AC5FF.toInt()
        val light = 0xFFEBF7FF.toInt()
        for (x in 0 until SIZE) {
            val len = 4 + ((hash(x, 3, seed + 19) * 11f).toInt())
            for (y in 0 until len.coerceAtMost(SIZE)) {
                val isTip = y == len - 1
                val col = when {
                    isTip || (x % 3 == 1 && y > len / 2) -> light
                    x % 3 == 0 -> dark
                    else -> mid
                }
                px[y * SIZE + x] = col
            }
        }
    }

    private fun drawTorchSprite(px: IntArray, isSoul: Boolean, isRedstone: Boolean) {
        val wood = 0xFF7D5933.toInt()
        val darkWood = 0xFF5A3E20.toInt()
        val flameOuter = when {
            isSoul -> 0xFF3CE8F5.toInt()
            isRedstone -> 0xFFFF3B30.toInt()
            else -> 0xFFFF9800.toInt()
        }
        val flameInner = when {
            isSoul -> 0xFFBDFBFF.toInt()
            isRedstone -> 0xFFFFA89A.toInt()
            else -> 0xFFFFF176.toInt()
        }
        fillRect(px, 7, 6, 9, 15, wood)
        fillRect(px, 7, 9, 8, 15, darkWood)
        fillRect(px, 6, 2, 10, 6, flameOuter)
        fillRect(px, 7, 3, 9, 5, flameInner)
    }

    private fun drawRodSprite(px: IntArray, isLightning: Boolean, base: Int) {
        if (isLightning) {
            fillRect(px, 6, 2, 10, 5, shade(base, 1.15f))
            fillRect(px, 7, 5, 9, 15, base)
        } else {
            fillRect(px, 6, 12, 10, 15, 0xFF8C6B8E.toInt())
            fillRect(px, 7, 2, 9, 12, 0xFFF3F0E8.toInt())
        }
    }

    private fun drawCopperGolemSprite(px: IntArray, base: Int) {
        val hi = shade(base, 1.16f)
        val dark = shade(base, 0.72f)
        // Lightning rod antenna
        fillRect(px, 7, 0, 9, 2, hi)
        fillRect(px, 7, 2, 9, 4, base)
        // Head + copper nose + eyes
        fillRect(px, 4, 4, 12, 9, base)
        fillRect(px, 5, 6, 7, 7, 0xFF3FE0D0.toInt())
        fillRect(px, 9, 6, 11, 7, 0xFF3FE0D0.toInt())
        fillRect(px, 7, 7, 9, 10, hi)
        // Torso + arms + legs
        fillRect(px, 5, 9, 11, 13, dark)
        fillRect(px, 3, 9, 5, 14, base)
        fillRect(px, 11, 9, 13, 14, base)
        fillRect(px, 5, 13, 7, 16, dark)
        fillRect(px, 9, 13, 11, 16, dark)
    }

    private fun drawDriedGhastSprite(px: IntArray, base: Int) {
        val hi = shade(base, 1.06f)
        val mid = shade(base, 0.96f)
        val seam = shade(base, 0.76f)
        val eye = 0xFF3E3834.toInt()
        val mouth = 0xFF564946.toInt()
        // Main 10x10 dried cube body + low horizontal side tentacles
        fillRect(px, 3, 4, 13, 14, hi)
        fillRect(px, 3, 13, 13, 14, mid)
        fillRect(px, 4, 4, 12, 5, seam)
        // Small low tentacles sticking out left & right sides (Screenshot 3)
        fillRect(px, 1, 12, 3, 14, seam)
        fillRect(px, 13, 12, 15, 14, seam)
        // Sad furrowed brows, closed eyes & small frown mouth
        fillRect(px, 4, 7, 7, 8, seam)
        fillRect(px, 9, 7, 12, 8, seam)
        fillRect(px, 4, 8, 7, 10, eye)
        fillRect(px, 9, 8, 12, 10, eye)
        fillRect(px, 7, 11, 9, 13, mouth)
    }

    internal fun drawDriedGhastFace3D(px: IntArray, base: Int, dir: Int) {
        val mid = base
        val seam = shade(base, 0.78f)
        val deep = shade(base, 0.48f)
        val ink = 0xFF2D2724.toInt()
        val mouth = 0xFF3D3430.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = shade(mid, 0.94f + hash(x, y, 421) * 0.12f)
            }
        }
        when (dir) {
            4 -> { // Front sad dried ghast face (no bright top band — matches Screenshot 150231)
                fillRect(px, 2, 4, 6, 5, seam)
                fillRect(px, 10, 4, 14, 5, seam)
                fillRect(px, 2, 7, 6, 9, ink)
                fillRect(px, 10, 7, 14, 9, ink)
                fillRect(px, 6, 10, 10, 12, mouth)
                fillRect(px, 4, 11, 6, 13, ink)
                fillRect(px, 10, 11, 12, 13, ink)
            }
            0 -> { // Top vertical gill slits
                for (gx in listOf(3, 6, 9, 12)) {
                    fillRect(px, gx, 2, gx + 1, 14, deep)
                }
            }
            else -> { // Wrinkled dried side/back folds
                for (gy in listOf(4, 8, 12)) {
                    fillRect(px, 2, gy, 14, gy + 1, seam)
                }
                fillRect(px, 4, 2, 5, 5, deep)
                fillRect(px, 11, 6, 12, 9, deep)
            }
        }
    }

    private fun drawPaintingSprite(px: IntArray) {
        val wood = 0xFF8C6239.toInt()
        fillRect(px, 1, 2, 15, 14, wood)
        fillRect(px, 2, 3, 14, 13, shade(wood, 0.78f))
        // Miniature landscape artwork
        fillRect(px, 3, 4, 13, 9, 0xFF5B9CE6.toInt())
        fillRect(px, 10, 4, 12, 6, 0xFFF7D52E.toInt())
        fillRect(px, 3, 9, 13, 12, 0xFF4E8C38.toInt())
        fillRect(px, 5, 7, 9, 10, 0xFF6B5A4C.toInt())
    }

    private fun drawChestTexture(px: IntArray, base: Int, isEnder: Boolean, isTrapped: Boolean) {
        drawChestFace3D(px, base, isEnder, isTrapped, isTop = false)
        val latchColor = when {
            isEnder -> 0xFF66E2D5.toInt()
            isTrapped -> 0xFFD93829.toInt()
            else -> 0xFFDDE2E8.toInt()
        }
        fillRect(px, 7, 5, 9, 9, latchColor)
    }

    internal fun drawChestFace3D(
        px: IntArray,
        base: Int,
        isEnder: Boolean,
        isTrapped: Boolean,
        isTop: Boolean,
    ) {
        val c = if (isEnder) 0xFF1A2929.toInt() else base
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val outer = x == 0 || x == 15 || y == 0 || y == 15
                val lid = !isTop && y == 6
                val innerBevel = x == 1 || x == 14 || y == 1 || y == 14
                px[y * SIZE + x] = when {
                    outer -> shade(c, 0.36f)
                    lid -> shade(c, 0.28f)
                    innerBevel -> shade(c, if (isTrapped) 0.72f else 0.78f)
                    else -> shade(c, 0.94f + hash(x, y, 77) * 0.14f)
                }
            }
        }
    }

    internal fun drawMetalLatchFace(px: IntArray, isEnder: Boolean, isTrapped: Boolean) {
        val metal = when {
            isEnder -> 0xFF66E2D5.toInt()
            isTrapped -> 0xFFD93829.toInt()
            else -> 0xFFDDE2E8.toInt()
        }
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x == 0 || x == 15 || y == 0 || y == 15
                val hi = y in 2..6 && x in 2..10
                px[y * SIZE + x] = when {
                    rim -> shade(metal, 0.62f)
                    hi -> shade(metal, 1.12f)
                    else -> shade(metal, 0.94f)
                }
            }
        }
    }

    private fun drawCraftingTableTexture(px: IntArray) {
        val wood = 0xFFA2824E.toInt()
        val dark = 0xFF573B20.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x <= 1 || x >= 14 || y <= 1 || y >= 14
                val grid = (x == 5 || x == 10 || y == 5 || y == 10) && x in 2..13 && y in 2..13
                px[y * SIZE + x] = when {
                    rim || grid -> dark
                    else -> shade(wood, 0.92f + hash(x, y, 12) * 0.16f)
                }
            }
        }
        fillRect(px, 3, 4, 5, 11, 0xFFC5CBD3.toInt())
        fillRect(px, 11, 5, 13, 12, 0xFF7D5836.toInt())
    }

    private fun drawCartographyTableTexture(px: IntArray) {
        val darkWood = 0xFF4B3220.toInt()
        val paper = 0xFFE6DFCC.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = shade(darkWood, 0.88f + hash(x, y, 19) * 0.22f)
            }
        }
        fillRect(px, 2, 2, 14, 10, paper)
        fillRect(px, 5, 4, 10, 7, 0xFF5B9949.toInt())
        fillRect(px, 9, 6, 12, 9, 0xFF4678C4.toInt())
    }

    private fun drawFletchingTableTexture(px: IntArray) {
        val birch = 0xFFC4B37A.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val seam = y == 4 || y == 14
                px[y * SIZE + x] = shade(birch, if (seam) 0.72f else 0.92f + hash(x, y, 21) * 0.14f)
            }
        }
        fillRect(px, 4, 6, 12, 12, 0xFF9C543A.toInt())
        fillRect(px, 6, 7, 10, 11, 0xFFECEAE2.toInt())
        fillRect(px, 7, 8, 9, 10, 0xFFD93829.toInt())
    }

    private fun drawSmithingTableTexture(px: IntArray) {
        val iron = 0xFF393A44.toInt()
        val darkWood = 0xFF4F2B28.toInt()
        fillRect(px, 0, 0, 16, 4, iron)
        fillRect(px, 2, 1, 14, 3, 0xFF585A68.toInt())
        for (y in 4 until SIZE) {
            for (x in 0 until SIZE) {
                val trim = x == 0 || x == 15 || y == 15
                px[y * SIZE + x] = shade(darkWood, if (trim) 0.72f else 0.88f + hash(x, y, 29) * 0.18f)
            }
        }
        fillRect(px, 4, 6, 6, 12, 0xFF9EA4B0.toInt())
        fillRect(px, 9, 6, 12, 9, 0xFF9EA4B0.toInt())
    }

    private fun drawLoomTexture(px: IntArray) {
        val oak = 0xFFA2824E.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val border = x <= 1 || x >= 14 || y <= 1 || y >= 14
                px[y * SIZE + x] = if (border) shade(oak, 0.80f) else {
                    if (y % 2 == 0) 0xFFD9CBB8.toInt() else 0xFF8C7362.toInt()
                }
            }
        }
        fillRect(px, 4, 4, 12, 6, 0xFF8A4C43.toInt())
        fillRect(px, 4, 10, 12, 12, 0xFF3B668E.toInt())
    }

    private fun drawBookshelfTexture(px: IntArray, isChiseled: Boolean) {
        val oak = 0xFFA2824E.toInt()
        val dark = 0xFF2B1D12.toInt()
        val books = intArrayOf(0xFFB7332A.toInt(), 0xFF2F6DB4.toInt(), 0xFF3E8E41.toInt(), 0xFFD9A738.toInt(), 0xFFDDD5C4.toInt())
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = when {
                    y < 2 || y >= 14 || y in 7..8 -> shade(oak, 0.88f + hash(x, y, 31) * 0.18f)
                    x == 0 || x == 15 -> shade(oak, 0.72f)
                    isChiseled && (x == 5 || x == 10) -> shade(oak, 0.65f)
                    isChiseled && ((x + y) % 5 == 0) -> dark
                    else -> {
                        val bookIdx = (x / 3 + (if (y > 8) 2 else 0)) % books.size
                        val isGap = x % 3 == 0 && (y == 2 || y == 9)
                        if (isGap) dark else shade(books[bookIdx], if (y == 4 || y == 11) 1.24f else 0.94f)
                    }
                }
            }
        }
    }

    private fun drawShelfSprite(px: IntArray, base: Int, seed: Int) {
        val recess = shade(base, 0.56f)
        val shadow = shade(base, 0.42f)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val grain = hash(x, y / 3, seed)
                val isTopRim = y in 0..2
                val isBotRim = y in 13..15
                val isSideRim = x <= 1 || x >= 14
                val isDivider = x == 5 || x == 10
                px[y * SIZE + x] = when {
                    isTopRim || isBotRim || isSideRim || isDivider -> {
                        val hi = (y == 0 || y == 13)
                        shade(base, (if (hi) 1.08f else 0.92f) + grain * 0.14f)
                    }
                    y == 3 -> shadow
                    else -> shade(recess, 0.90f + grain * 0.14f)
                }
            }
        }
    }

    private fun drawJukeboxTexture(px: IntArray, isJukebox: Boolean) {
        val darkOak = 0xFF6B442E.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x <= 1 || x >= 14 || y <= 1 || y >= 14
                px[y * SIZE + x] = shade(darkOak, if (rim) 0.74f else 0.90f + hash(x, y, 47) * 0.20f)
            }
        }
        if (isJukebox) {
            fillRect(px, 4, 7, 12, 9, 0xFF1F1612.toInt())
            fillRect(px, 5, 7, 11, 8, 0xFF5CE0D8.toInt())
        } else {
            fillRect(px, 4, 4, 12, 12, 0xFF543422.toInt())
            fillRect(px, 6, 6, 10, 10, 0xFF8C5A3B.toInt())
        }
    }

    private fun drawFurnaceOrRedstoneDevice(px: IntArray, clean: String) {
        val isBlast = "blast" in clean
        val isSmoker = clean == "smoker"
        val stone = when {
            isBlast -> 0xFF54575D.toInt()
            isSmoker -> 0xFF635B53.toInt()
            else -> 0xFF7B7B7B.toInt()
        }
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val r = hash(x, y, 42)
                val border = x == 0 || x == 15 || y == 0 || y == 15
                px[y * SIZE + x] = shade(stone, (if (border) 0.72f else 0.86f) + r * 0.22f)
            }
        }
        when {
            clean == "dispenser" -> {
                fillRect(px, 5, 4, 11, 10, 0xFF222224.toInt())
                fillRect(px, 6, 5, 10, 9, 0xFF141416.toInt())
                fillRect(px, 4, 5, 5, 9, 0xFF3E3E42.toInt())
                fillRect(px, 11, 5, 12, 9, 0xFF3E3E42.toInt())
            }
            clean == "dropper" -> {
                fillRect(px, 5, 5, 11, 8, 0xFF222224.toInt())
                fillRect(px, 6, 8, 10, 10, 0xFF222224.toInt())
                fillRect(px, 7, 10, 9, 12, 0xFF141416.toInt())
            }
            isBlast -> {
                fillRect(px, 2, 1, 14, 7, 0xFF3B3D42.toInt())
                fillRect(px, 4, 9, 12, 14, 0xFF222224.toInt())
                fillRect(px, 5, 12, 11, 14, 0xFFFF8C24.toInt())
            }
            isSmoker -> {
                fillRect(px, 0, 0, 16, 4, 0xFF6B4E2E.toInt())
                fillRect(px, 4, 8, 12, 14, 0xFF242220.toInt())
                fillRect(px, 5, 11, 11, 13, 0xFFFF9526.toInt())
            }
            else -> {
                fillRect(px, 3, 3, 13, 6, 0xFF222224.toInt())
                fillRect(px, 4, 9, 12, 14, 0xFF222224.toInt())
                fillRect(px, 5, 12, 11, 13, 0xFFFF8C24.toInt())
            }
        }
    }

    private fun drawObserverTexture(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = shade(0xFF636468.toInt(), 0.84f + hash(x, y, 81) * 0.28f)
            }
        }
        // Angry eyes + mouth
        fillRect(px, 2, 5, 6, 8, 0xFF222224.toInt())
        fillRect(px, 3, 6, 5, 7, 0xFFD9D9DE.toInt())
        fillRect(px, 10, 5, 14, 8, 0xFF222224.toInt())
        fillRect(px, 11, 6, 13, 7, 0xFFD9D9DE.toInt())
        fillRect(px, 5, 11, 11, 13, 0xFF1D1D20.toInt())
    }

    private fun drawCrafterTexture(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x <= 1 || x >= 14 || y <= 1 || y >= 14
                px[y * SIZE + x] = shade(if (rim) 0xFF4F5359.toInt() else 0xFF7D7975.toInt(), 0.86f + hash(x, y, 55) * 0.22f)
            }
        }
        fillRect(px, 3, 5, 5, 8, 0xFF23252A.toInt())
        fillRect(px, 11, 5, 13, 8, 0xFF23252A.toInt())
        fillRect(px, 5, 10, 11, 13, 0xFFAD3A2E.toInt())
    }

    private fun drawPistonTexture(px: IntArray, isSticky: Boolean) {
        fillRect(px, 0, 0, 16, 4, if (isSticky) 0xFF73B947.toInt() else 0xFFA2824E.toInt())
        fillRect(px, 0, 4, 16, 7, 0xFF6B6D72.toInt())
        for (y in 7 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = shade(0xFF4E4F54.toInt(), 0.86f + hash(x, y, 91) * 0.26f)
            }
        }
        fillRect(px, 5, 9, 11, 13, 0xFF343538.toInt())
    }

    private fun drawPistonArmSprite(px: IntArray) {
        fillRect(px, 1, 2, 15, 6, 0xFFA2824E.toInt())
        fillRect(px, 6, 6, 10, 15, 0xFF8C724A.toInt())
    }

    private fun drawTntTexture(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                px[y * SIZE + x] = when {
                    y <= 4 || y >= 11 -> shade(0xFFD93829.toInt(), if (x % 2 == 0) 0.96f else 0.82f)
                    else -> 0xFFECECEC.toInt()
                }
            }
        }
        val ink = 0xFF1A1A1A.toInt()
        fillRect(px, 2, 6, 5, 7, ink); fillRect(px, 3, 7, 4, 10, ink)
        fillRect(px, 6, 6, 7, 10, ink); fillRect(px, 7, 7, 8, 9, ink); fillRect(px, 8, 6, 9, 10, ink)
        fillRect(px, 10, 6, 13, 7, ink); fillRect(px, 11, 7, 12, 10, ink)
    }

    private fun drawTargetTexture(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val dist = maxOf(abs(x - 7), abs(y - 7))
                val ring = dist % 4 < 2
                px[y * SIZE + x] = if (ring) 0xFFCE3027.toInt() else 0xFFEAE3D2.toInt()
            }
        }
    }

    private fun drawBarrelTexture(px: IntArray, base: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val band = y == 3 || y == 12
                val stave = x % 3 == 0
                px[y * SIZE + x] = when {
                    band -> 0xFF3E444A.toInt()
                    stave -> shade(base, 0.72f)
                    else -> shade(base, 0.90f + hash(x, y, 9) * 0.18f)
                }
            }
        }
    }

    private fun drawBeehiveTexture(px: IntArray, isNest: Boolean) {
        val wood = if (isNest) 0xFFC89B42.toInt() else 0xFFA8834F.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val seam = if (isNest) (y % 3 == 0 && (x + y) % 2 == 0) else (y == 4 || y == 8 || y == 12)
                px[y * SIZE + x] = shade(wood, if (seam) 0.75f else 0.92f + hash(x, y, 63) * 0.16f)
            }
        }
        fillRect(px, 4, 5, 12, 7, 0xFF2B2014.toInt())
        fillRect(px, 5, 9, 11, 11, 0xFF2B2014.toInt())
    }

    private fun drawAnvilSprite(px: IntArray) {
        val iron = 0xFF42464E.toInt()
        val hi = 0xFF6B707C.toInt()
        fillRect(px, 1, 3, 15, 6, hi)
        fillRect(px, 4, 6, 12, 10, iron)
        fillRect(px, 2, 10, 14, 14, iron)
    }

    private fun drawCauldronSprite(px: IntArray) {
        val iron = 0xFF3D4048.toInt()
        fillRect(px, 2, 3, 14, 12, iron)
        fillRect(px, 4, 3, 12, 5, 0xFF28559E.toInt())
        fillRect(px, 2, 12, 5, 15, iron)
        fillRect(px, 11, 12, 14, 15, iron)
    }

    private fun drawHopperSprite(px: IntArray) {
        val iron = 0xFF4D515A.toInt()
        fillRect(px, 1, 3, 15, 7, iron)
        fillRect(px, 4, 7, 12, 11, shade(iron, 0.85f))
        fillRect(px, 6, 11, 10, 15, shade(iron, 0.72f))
    }

    private fun drawGrindstoneSprite(px: IntArray) {
        fillRect(px, 3, 10, 5, 15, 0xFF7D5933.toInt())
        fillRect(px, 11, 10, 13, 15, 0xFF7D5933.toInt())
        fillRect(px, 4, 3, 12, 11, 0xFF9E9E9E.toInt())
        fillRect(px, 5, 4, 11, 10, 0xFFB8B8BA.toInt())
    }

    private fun drawStonecutterSprite(px: IntArray) {
        fillRect(px, 1, 8, 15, 15, 0xFF7E7E7E.toInt())
        fillRect(px, 3, 9, 13, 14, 0xFF606060.toInt())
        fillRect(px, 5, 3, 11, 8, 0xFFC5CBD3.toInt())
        fillRect(px, 7, 5, 9, 7, 0xFF454950.toInt())
    }

    private fun drawLecternSprite(px: IntArray) {
        val oak = 0xFFA2824E.toInt()
        fillRect(px, 3, 13, 13, 15, shade(oak, 0.82f))
        fillRect(px, 6, 6, 10, 13, oak)
        fillRect(px, 2, 3, 14, 6, shade(oak, 1.08f))
        fillRect(px, 4, 2, 12, 4, 0xFFF3EFE2.toInt())
    }

    private fun drawComposterSprite(px: IntArray) {
        val spruce = 0xFF725430.toInt()
        fillRect(px, 2, 3, 14, 15, spruce)
        fillRect(px, 2, 5, 14, 6, shade(spruce, 0.72f))
        fillRect(px, 2, 11, 14, 12, shade(spruce, 0.72f))
        fillRect(px, 4, 3, 12, 5, 0xFF5D8A38.toInt())
    }

    private fun drawEnchantingTableSprite(px: IntArray) {
        fillRect(px, 1, 6, 15, 15, 0xFF231836.toInt())
        fillRect(px, 1, 6, 15, 8, 0xFFB82D35.toInt())
        fillRect(px, 1, 6, 3, 9, 0xFF5EE2EA.toInt())
        fillRect(px, 13, 6, 15, 9, 0xFF5EE2EA.toInt())
        fillRect(px, 5, 3, 11, 6, 0xFF8C2525.toInt())
        fillRect(px, 6, 4, 10, 5, 0xFFF3E9D2.toInt())
    }

    private fun drawEndPortalFrameSprite(px: IntArray) {
        fillRect(px, 1, 4, 15, 14, 0xFF5B8A72.toInt())
        fillRect(px, 1, 4, 15, 7, 0xFFD9DF9E.toInt())
        fillRect(px, 5, 2, 11, 4, 0xFF244D40.toInt())
        fillRect(px, 7, 2, 9, 4, 0xFF7AEF9B.toInt())
    }

    private fun drawEndPortalSprite(px: IntArray, seed: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val star = hash(x, y, seed)
                px[y * SIZE + x] = when {
                    star > 0.92f -> 0xFF66FFE0.toInt()
                    star > 0.85f -> 0xFF8B6BFF.toInt()
                    else -> 0xFF060912.toInt()
                }
            }
        }
    }

    private fun drawNetherPortalSprite(px: IntArray, seed: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val swirl = hash((x + y) / 2, (y - x + 16) / 2, seed)
                px[y * SIZE + x] = when {
                    swirl > 0.65f -> 0xCCBF66FF.toInt()
                    swirl > 0.35f -> 0xCC8A2BE2.toInt()
                    else -> 0xCC5A189A.toInt()
                }
            }
        }
    }

    private fun drawBeaconSprite(px: IntArray) {
        fillRect(px, 1, 1, 15, 15, 0xBB9CEAF2.toInt())
        fillRect(px, 3, 12, 13, 14, 0xFF1A1228.toInt())
        fillRect(px, 5, 4, 11, 10, 0xFF39D9CF.toInt())
        fillRect(px, 6, 5, 10, 9, 0xFFD9FFFF.toInt())
    }

    private fun drawSpawnerSprite(px: IntArray, isTrial: Boolean, isVault: Boolean) {
        val frame = if (isTrial || isVault) 0xFF3B5A63.toInt() else 0xFF283542.toInt()
        val accent = when {
            isVault -> 0xFFF2AA38.toInt()
            isTrial -> 0xFF3CE3F2.toInt()
            else -> 0xFFFF8C24.toInt()
        }
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rim = x <= 1 || x >= 14 || y <= 1 || y >= 14
                val bar = x == 5 || x == 10 || y == 5 || y == 10
                px[y * SIZE + x] = when {
                    rim || bar -> frame
                    x in 6..9 && y in 6..9 -> accent
                    else -> 0xAA0C131C.toInt()
                }
            }
        }
    }

    internal fun drawConduitSprite(px: IntArray) {
        // Nautilus shell swirl + dark olive-teal center matching Screenshot 150810
        val shellOuter = 0xFFD8B8A2.toInt()
        val shellCream = 0xFFEDE0CC.toInt()
        val shellTan = 0xFFC29E86.toInt()
        val deepEye = 0xFF3E3B28.toInt()
        val darkPupil = 0xFF1C2624.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val dx = x - 7.5f
                val dy = y - 7.5f
                val r = kotlin.math.max(abs(dx), abs(dy))
                px[y * SIZE + x] = when {
                    r < 2.1f -> darkPupil
                    r < 3.6f -> deepEye
                    (x + y) % 5 == 0 -> shellTan
                    r < 5.8f -> shellCream
                    else -> shade(shellOuter, 0.92f + hash(x, y, 311) * 0.14f)
                }
            }
        }
        fillRect(px, 6, 6, 10, 10, deepEye)
        fillRect(px, 7, 7, 9, 9, darkPupil)
    }

    internal fun drawHeavyCoreSprite(px: IntArray) {
        // Dark slate bevelled stone cube + black recessed slot (no cyan dots) matching Screenshot 150810
        val bevelHi = 0xFF7B828E.toInt()
        val mid = 0xFF535862.toInt()
        val bevelLo = 0xFF3A3E46.toInt()
        val recess = 0xFF181A1F.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val border = x <= 1 || x >= 14 || y <= 1 || y >= 14
                val hi = (x <= 2 || y <= 2) && (x < 14 && y < 14)
                val slot = x in 5..10 && y in 5..10
                px[y * SIZE + x] = when {
                    slot -> recess
                    border -> shade(bevelLo, 0.90f + hash(x, y, 811) * 0.16f)
                    hi -> shade(bevelHi, 0.94f + hash(x, y, 811) * 0.12f)
                    else -> shade(mid, 0.92f + hash(x, y, 811) * 0.14f)
                }
            }
        }
    }

    private fun drawDecoratedPotSprite(px: IntArray) {
        fillRect(px, 4, 1, 12, 3, 0xFFA25E48.toInt())
        fillRect(px, 6, 3, 10, 4, 0xFF6E3C2D.toInt())
        fillRect(px, 3, 4, 13, 15, 0xFF8A4E3B.toInt())
        fillRect(px, 5, 6, 11, 12, 0xFF6A3A2B.toInt())
        fillRect(px, 7, 7, 9, 11, 0xFFB06A52.toInt())
    }

    private fun drawCakeSprite(px: IntArray) {
        fillRect(px, 2, 7, 14, 14, 0xFFD29362.toInt())
        fillRect(px, 2, 6, 14, 9, 0xFFF7F5F2.toInt())
        fillRect(px, 4, 9, 6, 10, 0xFFF7F5F2.toInt())
        fillRect(px, 10, 9, 12, 10, 0xFFF7F5F2.toInt())
        fillRect(px, 5, 5, 7, 6, 0xFFD92B2B.toInt())
        fillRect(px, 10, 5, 12, 6, 0xFFD92B2B.toInt())
    }

    private fun drawCandleCakeSprite(px: IntArray, clean: String, base: Int) {
        drawCakeSprite(px)
        val candleColor = when {
            "red" in clean -> 0xFFA12722.toInt()
            "blue" in clean -> 0xFF35399D.toInt()
            "green" in clean -> 0xFF546D1B.toInt()
            "yellow" in clean -> 0xFFF8C627.toInt()
            "purple" in clean -> 0xFF792AAC.toInt()
            "black" in clean -> 0xFF282830.toInt()
            else -> if (base == 0xFFF7F5F2.toInt()) 0xFFE5C48D.toInt() else base
        }
        fillRect(px, 7, 3, 9, 7, candleColor)
        fillRect(px, 7, 1, 9, 3, 0xFFFFC145.toInt())
    }

    private fun drawPumpkinTexture(px: IntArray, isCarved: Boolean, isLit: Boolean) {
        val orange = 0xFFC7731D.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val rib = x % 4 == 0
                px[y * SIZE + x] = shade(orange, if (rib) 0.78f else 0.96f + hash(x, y, 71) * 0.14f)
            }
        }
        if (isCarved) {
            val face = if (isLit) 0xFFFFEB70.toInt() else 0xFF2B1606.toInt()
            fillRect(px, 3, 5, 6, 8, face)
            fillRect(px, 10, 5, 13, 8, face)
            fillRect(px, 7, 8, 9, 10, face)
            fillRect(px, 3, 11, 13, 13, face)
        }
    }

    private fun drawMelonTexture(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val stripe = x % 4 == 0
                px[y * SIZE + x] = if (stripe) 0xFF426A1A.toInt() else shade(0xFF7CA82E.toInt(), 0.90f + hash(x, y, 52) * 0.20f)
            }
        }
    }

    private fun drawCactusSprite(px: IntArray) {
        for (y in 1 until 15) {
            for (x in 2 until 14) {
                val rib = x == 2 || x == 6 || x == 10 || x == 13
                val spike = (x == 1 || x == 14) && y % 3 == 0
                px[y * SIZE + x] = if (rib) 0xFF3E631F.toInt() else shade(0xFF59882C.toInt(), 0.90f + hash(x, y, 17) * 0.18f)
                if (spike) px[y * SIZE + x] = 0xFF263B14.toInt()
            }
        }
        for (y in 2 until 15 step 4) {
            px[y * SIZE + 1] = 0xFF263B14.toInt()
            px[y * SIZE + 14] = 0xFF263B14.toInt()
        }
    }

    private fun drawBedSprite(px: IntArray, base: Int) {
        fillRect(px, 1, 11, 3, 14, 0xFF6B4E2E.toInt())
        fillRect(px, 13, 11, 15, 14, 0xFF6B4E2E.toInt())
        fillRect(px, 1, 9, 15, 11, 0xFF85623B.toInt())
        fillRect(px, 1, 6, 5, 9, 0xFFF5F5F5.toInt())
        fillRect(px, 5, 6, 15, 9, base)
    }

    private fun drawLadderSprite(px: IntArray) {
        val wood = 0xFF9C7847.toInt()
        fillRect(px, 3, 1, 5, 15, wood)
        fillRect(px, 11, 1, 13, 15, wood)
        for (ry in listOf(3, 7, 11, 14)) {
            fillRect(px, 5, ry, 11, ry + 1, shade(wood, 1.12f))
        }
    }

    private fun drawChainSprite(px: IntArray) {
        val iron = 0xFF47505E.toInt()
        fillRect(px, 6, 1, 10, 5, iron)
        fillRect(px, 7, 2, 9, 4, 0)
        fillRect(px, 7, 5, 9, 11, shade(iron, 1.2f))
        fillRect(px, 6, 11, 10, 15, iron)
        fillRect(px, 7, 12, 9, 14, 0)
    }

    private fun drawScaffoldingSprite(px: IntArray) {
        val bam = 0xFFC7A94E.toInt()
        fillRect(px, 1, 2, 15, 4, bam)
        fillRect(px, 2, 4, 4, 15, shade(bam, 0.85f))
        fillRect(px, 12, 4, 14, 15, shade(bam, 0.85f))
        fillRect(px, 4, 8, 12, 9, 0xFF9E4432.toInt())
    }

    private fun drawCampfireSprite(px: IntArray, isSoul: Boolean) {
        val wood = 0xFF6B4C2E.toInt()
        val flame = if (isSoul) 0xFF47E5F5.toInt() else 0xFFFF9526.toInt()
        fillRect(px, 2, 11, 14, 14, wood)
        fillRect(px, 5, 4, 11, 11, flame)
        fillRect(px, 7, 6, 9, 10, 0xFFFFF3B0.toInt())
    }

    private fun drawBellSprite(px: IntArray) {
        val gold = 0xFFF6D03E.toInt()
        fillRect(px, 2, 2, 14, 4, 0xFF7A5634.toInt())
        fillRect(px, 4, 4, 12, 12, gold)
        fillRect(px, 3, 11, 13, 13, shade(gold, 0.85f))
    }

    private fun drawFlowerPotSprite(px: IntArray, hasPlant: Boolean = false) {
        val clay = 0xFF9E5A44.toInt()
        val hiClay = 0xFFB56B52.toInt()
        val darkClay = 0xFF7D4331.toInt()
        val dirt = 0xFF4F3422.toInt()
        if (hasPlant) {
            fillRect(px, 7, 3, 9, 8, 0xFF4A8C32.toInt())
            fillRect(px, 5, 1, 11, 5, 0xFFD93B32.toInt())
        }
        // Top rim + soil cavity
        fillRect(px, 4, 7, 12, 9, hiClay)
        fillRect(px, 5, 7, 11, 8, dirt)
        // Pot body
        fillRect(px, 5, 9, 11, 14, clay)
        fillRect(px, 10, 9, 11, 14, darkClay)
        fillRect(px, 5, 13, 11, 14, darkClay)
    }

    internal fun drawCandleSprite(px: IntArray, base: Int) {
        fillRect(px, 6, 6, 10, 15, base)
        fillRect(px, 7, 3, 9, 6, 0xFFFFC145.toInt())
    }

    private fun drawRailSprite(px: IntArray, isPowered: Boolean) {
        val rail = if (isPowered) 0xFFF6C43E.toInt() else 0xFFA4ACB8.toInt()
        for (ry in listOf(3, 7, 11, 14)) {
            fillRect(px, 2, ry, 14, ry + 1, 0xFF7D5933.toInt())
        }
        fillRect(px, 3, 0, 5, 16, rail)
        fillRect(px, 11, 0, 13, 16, rail)
    }

    private fun drawRedstoneDustSprite(px: IntArray) {
        val red = 0xFFE5221A.toInt()
        fillRect(px, 7, 2, 9, 14, red)
        fillRect(px, 2, 7, 14, 9, red)
        fillRect(px, 6, 6, 10, 10, 0xFFFF5E4D.toInt())
    }

    private fun drawRepeaterSprite(px: IntArray, isComparator: Boolean) {
        fillRect(px, 1, 9, 15, 14, 0xFF9E9E9E.toInt())
        fillRect(px, 3, 5, 5, 9, 0xFFFF3B30.toInt())
        fillRect(px, 11, 5, 13, 9, 0xFFFF3B30.toInt())
        if (isComparator) {
            fillRect(px, 7, 4, 9, 9, 0xFFFF8C80.toInt())
        } else {
            fillRect(px, 5, 9, 11, 11, 0xFFB0221C.toInt())
        }
    }

    private fun drawDaylightDetectorSprite(px: IntArray) {
        fillRect(px, 1, 10, 15, 14, 0xFF725430.toInt())
        fillRect(px, 2, 7, 14, 10, 0xFF3E4B64.toInt())
        fillRect(px, 4, 8, 12, 9, 0xFF7BA4D9.toInt())
    }

    private fun drawLeverSprite(px: IntArray) {
        fillRect(px, 4, 11, 12, 15, 0xFF757575.toInt())
        fillRect(px, 7, 4, 9, 11, 0xFF7D5933.toInt())
        fillRect(px, 6, 3, 10, 5, 0xFF9A7248.toInt())
    }

    private fun drawTripwireHookSprite(px: IntArray) {
        fillRect(px, 5, 5, 11, 13, 0xFF7D5933.toInt())
        fillRect(px, 7, 3, 9, 9, 0xFFA4ACB8.toInt())
    }

    private fun drawTripwireSprite(px: IntArray) {
        fillRect(px, 0, 7, 16, 9, 0xFFE4EAEF.toInt())
        fillRect(px, 7, 6, 9, 10, 0xFFFFFFFF.toInt())
    }

    private fun drawBrewingStandSprite(px: IntArray) {
        fillRect(px, 2, 13, 14, 15, 0xFF6B6B6B.toInt())
        fillRect(px, 7, 3, 9, 13, 0xFFF2B63D.toInt())
        fillRect(px, 3, 6, 13, 8, 0xFF7D7D7D.toInt())
    }

    private fun drawSculkSensorSprite(px: IntArray, isCalibrated: Boolean) {
        fillRect(px, 1, 8, 15, 15, 0xFF0A3945.toInt())
        fillRect(px, 2, 7, 14, 9, 0xFF15C2D4.toInt())
        fillRect(px, 3, 3, 5, 7, 0xFF0F8D9C.toInt())
        fillRect(px, 11, 3, 13, 7, 0xFF0F8D9C.toInt())
        if (isCalibrated) fillRect(px, 6, 2, 10, 7, 0xFFA87CE5.toInt())
    }

    private fun drawSculkShriekerSprite(px: IntArray) {
        fillRect(px, 1, 9, 15, 15, 0xFF0B242C.toInt())
        fillRect(px, 2, 5, 14, 9, 0xFFDFD8BF.toInt())
        fillRect(px, 4, 6, 12, 8, 0xFF04141A.toInt())
        fillRect(px, 5, 2, 11, 5, 0xFF17D4E6.toInt())
    }

    private fun drawEggSprite(px: IntArray, shell: Int, spot: Int) {
        fillRect(px, 5, 3, 11, 5, shell)
        fillRect(px, 4, 5, 12, 12, shell)
        fillRect(px, 5, 12, 11, 14, shade(shell, 0.85f))
        fillRect(px, 6, 6, 8, 8, spot)
        fillRect(px, 9, 9, 11, 11, spot)
    }

    private fun drawChorusSprite(px: IntArray, isFlower: Boolean) {
        if (isFlower) {
            fillRect(px, 3, 3, 13, 13, 0xFF684168.toInt())
            fillRect(px, 5, 2, 11, 14, 0xFF9D72A1.toInt())
            fillRect(px, 2, 5, 14, 11, 0xFF9D72A1.toInt())
            fillRect(px, 6, 6, 10, 10, 0xFFE8DCEB.toInt())
        } else {
            fillRect(px, 4, 0, 12, 16, 0xFF5D365D.toInt())
            fillRect(px, 2, 5, 14, 11, 0xFF5D365D.toInt())
            fillRect(px, 6, 4, 10, 12, 0xFF7B4D7B.toInt())
        }
    }

    private fun drawMangroveRootsSprite(px: IntArray, base: Int) {
        val dark = shade(base, 0.78f)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val bar = x in 1..2 || x in 7..8 || x in 13..14 ||
                    y in 2..3 || y in 8..9 || y in 13..14 ||
                    ((x + y) % 5 == 0 && (x % 2 == 0))
                if (bar) {
                    px[y * SIZE + x] = shade(if ((x + y) % 3 == 0) dark else base, 0.90f + hash(x, y, 712) * 0.20f)
                }
            }
        }
    }

    private fun drawHeadSprite(px: IntArray, clean: String) {
        if ("dragon" in clean) {
            fillRect(px, 3, 2, 13, 13, 0xFF1D1A22.toInt())
            fillRect(px, 4, 0, 6, 3, 0xFF342E3D.toInt())
            fillRect(px, 10, 0, 12, 3, 0xFF342E3D.toInt())
            fillRect(px, 4, 6, 6, 8, 0xFFCC4CFF.toInt())
            fillRect(px, 10, 6, 12, 8, 0xFFCC4CFF.toInt())
            fillRect(px, 5, 9, 11, 14, 0xFF28242F.toInt())
            return
        }
        val skin = when {
            "creeper" in clean -> 0xFF4BA83E.toInt()
            "wither" in clean -> 0xFF28282C.toInt()
            "skeleton" in clean -> 0xFFD9D9D4.toInt()
            "zombie" in clean -> 0xFF567D46.toInt()
            "piglin" in clean -> 0xFFD89A82.toInt()
            else -> 0xFFC89B7B.toInt()
        }
        val eye = if ("creeper" in clean || "wither" in clean) 0xFF141416.toInt() else 0xFF26262A.toInt()
        fillRect(px, 3, 3, 13, 13, skin)
        if ("piglin" in clean) {
            fillRect(px, 2, 5, 3, 10, shade(skin, 0.85f))
            fillRect(px, 13, 5, 14, 10, shade(skin, 0.85f))
            fillRect(px, 6, 9, 10, 12, 0xFFEDAA96.toInt())
            fillRect(px, 5, 10, 6, 12, 0xFFF4F4EE.toInt())
            fillRect(px, 10, 10, 11, 12, 0xFFF4F4EE.toInt())
        } else {
            fillRect(px, 6, 10, 10, 12, eye)
        }
        fillRect(px, 5, 6, 7, 8, eye)
        fillRect(px, 9, 6, 11, 8, eye)
    }

    internal fun drawHeadFace3D(px: IntArray, clean: String, base: Int, variant: String, seed: Int) {
        if (variant == "piglin_tusk") {
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    px[y * SIZE + x] = shade(0xFFF4EFE2.toInt(), if (y >= 12) 0.88f else 0.98f)
                }
            }
            return
        }
        if (variant == "piglin_snout") {
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    val isNostril = (x in 2..4 || x in 11..13) && y in 5..9
                    px[y * SIZE + x] = if (isNostril) 0xFF4E221E.toInt() else shade(0xFFEDAA96.toInt(), 0.94f + hash(x, y, seed) * 0.10f)
                }
            }
            return
        }
        val skin = when {
            "dragon" in clean -> 0xFF1D1A22.toInt()
            "creeper" in clean -> 0xFF53B842.toInt()
            "wither" in clean -> 0xFF28282C.toInt()
            "skeleton" in clean -> 0xFFD9D9D4.toInt()
            "zombie" in clean -> 0xFF567D46.toInt()
            "piglin" in clean -> 0xFFD89A82.toInt()
            else -> base
        }
        // Fill mottled pixel-art skin base for all faces
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val r = hash(x / 2, y / 2, seed)
                val col = when {
                    "creeper" in clean -> when {
                        r > 0.72f -> 0xFF8BE272.toInt()
                        r < 0.25f -> 0xFF337829.toInt()
                        else -> shade(skin, 0.90f + hash(x, y, seed) * 0.20f)
                    }
                    "dragon" in clean -> shade(skin, 0.86f + hash(x, y, seed) * 0.28f)
                    else -> shade(skin, 0.88f + hash(x, y, seed) * 0.22f)
                }
                px[y * SIZE + x] = col
            }
        }
        if (variant != "head_front") {
            if ("zombie" in clean && variant == "head_top") {
                fillRect(px, 0, 0, 16, 16, shade(skin, 0.82f))
            }
            return
        }
        // Front facial features matching Screenshots 150548, 150613, 150628
        when {
            "dragon" in clean -> {
                fillRect(px, 2, 7, 6, 10, 0xFFCC4CFF.toInt())
                fillRect(px, 3, 8, 5, 9, 0xFFF5AAFF.toInt())
                fillRect(px, 10, 7, 14, 10, 0xFFCC4CFF.toInt())
                fillRect(px, 11, 8, 13, 9, 0xFFF5AAFF.toInt())
                fillRect(px, 1, 6, 6, 7, 0xFF100E14.toInt())
                fillRect(px, 10, 6, 15, 7, 0xFF100E14.toInt())
            }
            "creeper" in clean -> {
                val black = 0xFF0E0E10.toInt()
                fillRect(px, 2, 4, 6, 8, black)
                fillRect(px, 10, 4, 14, 8, black)
                fillRect(px, 6, 8, 10, 12, black)
                fillRect(px, 4, 10, 6, 16, black)
                fillRect(px, 10, 10, 12, 16, black)
            }
            "zombie" in clean -> {
                val dark = 0xFF283A22.toInt()
                val nose = 0xFF3E5E32.toInt()
                fillRect(px, 2, 7, 6, 9, dark)
                fillRect(px, 10, 7, 14, 9, dark)
                fillRect(px, 6, 9, 10, 11, nose)
                fillRect(px, 5, 12, 11, 13, dark)
            }
            "wither" in clean -> {
                val eye = 0xFF0E0E10.toInt()
                fillRect(px, 2, 7, 6, 9, eye)
                fillRect(px, 10, 7, 14, 9, eye)
                fillRect(px, 6, 9, 10, 11, eye)
                fillRect(px, 4, 12, 12, 14, eye)
            }
            "skeleton" in clean -> {
                val eye = 0xFF3A3A3A.toInt()
                val mouth = 0xFF5A5A5A.toInt()
                fillRect(px, 2, 7, 6, 9, eye)
                fillRect(px, 10, 7, 14, 9, eye)
                fillRect(px, 6, 9, 10, 11, eye)
                fillRect(px, 2, 12, 14, 13, mouth)
            }
            "piglin" in clean -> {
                val eyeDark = 0xFF3D221D.toInt()
                fillRect(px, 2, 7, 5, 9, eyeDark)
                fillRect(px, 11, 7, 14, 9, eyeDark)
                fillRect(px, 4, 7, 6, 9, 0xFFF4F4EE.toInt())
                fillRect(px, 10, 7, 12, 9, 0xFFF4F4EE.toInt())
                fillRect(px, 2, 5, 6, 6, 0xFFB87862.toInt())
                fillRect(px, 10, 5, 14, 6, 0xFFB87862.toInt())
            }
            else -> {
                val eye = 0xFF26262A.toInt()
                fillRect(px, 3, 7, 6, 9, eye)
                fillRect(px, 10, 7, 13, 9, eye)
                fillRect(px, 6, 11, 10, 13, 0xFF6B4232.toInt())
            }
        }
    }

    private fun drawSpireSprite(px: IntArray, clean: String, base: Int, variant: String = "") {
        val (dark, mid, light) = when {
            "icicle" in clean || "ice_spike" in clean -> Triple(0xFF6B96E8.toInt(), 0xFF9AC5FF.toInt(), 0xFFEBF7FF.toInt())
            "dripstone" in clean -> Triple(0xFF6D5446.toInt(), 0xFF8C6E5D.toInt(), 0xFFB08E7B.toInt())
            "sulfur" in clean -> Triple(0xFFBFA126.toInt(), 0xFFE4CC4B.toInt(), 0xFFFFF496.toInt())
            else -> Triple(0xFF7B4AC2.toInt(), 0xFFA672EB.toInt(), 0xFFE4C9FF.toInt())
        }
        val isDown = "down" in variant
        val isWall = "wall" in variant
        val stage = when {
            "base" in variant || "merge" in variant -> "base"
            "middle" in variant -> "middle"
            "frustum" in variant -> "frustum"
            else -> "tip"
        }
        // Build vertical profile pointing UP first (y=0 tip .. y=15 base), then flip if hanging down
        val tmp = IntArray(SIZE * SIZE)
        if ("ice_spike" in clean) {
            // Dense multi-pronged jagged cluster of ice needles matching Screenshot 150052
            val needleHeights = intArrayOf(4, 7, 5, 10, 12, 8, 14, 16, 15, 11, 13, 9, 6, 8, 5, 3)
            for (x in 0 until SIZE) {
                val h = needleHeights[x]
                val startY = (SIZE - h).coerceIn(0, SIZE - 1)
                for (y in startY until SIZE) {
                    val isTip = y <= startY + 1
                    val col = when {
                        isTip -> light
                        x % 3 == 0 && y > startY + 2 -> dark
                        else -> shade(mid, 0.90f + hash(x, y, 731) * 0.22f)
                    }
                    tmp[y * SIZE + x] = col
                }
            }
        } else if ("icicle" in clean || "dripstone" in clean || "sulfur" in clean) {
            for (y in 0 until SIZE) {
                val t = y / 15f
                val halfW = when (stage) {
                    "base" -> (2.5f + t * 4.5f)
                    "middle" -> (1.8f + t * 3.2f)
                    "frustum" -> (1.2f + t * 3.6f)
                    else -> (0.4f + t * 3.6f)
                }
                val xMin = (8f - halfW).roundToInt().coerceIn(1, 7)
                val xMax = (8f + halfW).roundToInt().coerceIn(8, 14)
                for (x in xMin..xMax) {
                    val edge = x == xMin || x == xMax
                    val ridge = abs(x - 8) <= 1
                    val notch = edge && (y % 3 == 1) && stage == "tip"
                    if (notch) continue
                    val col = when {
                        ridge && (y + x) % 2 == 0 -> light
                        edge -> dark
                        else -> shade(mid, 0.88f + hash(x, y, 731) * 0.24f)
                    }
                    tmp[y * SIZE + x] = col
                }
            }
            // Top jagged icy fringe for hanging icicles (Screenshots 150211, 150856)
            if ("icicle" in clean && (stage == "tip" || stage == "base")) {
                for (fx in listOf(1, 3, 5, 10, 12, 14)) {
                    val len = if (fx % 2 == 0) 5 else 4
                    for (fy in (15 - len)..15) {
                        tmp[fy * SIZE + fx] = if (fy == 15 - len) light else mid
                    }
                }
            }
        } else {
            // Amethyst cluster / bud starburst crystal
            fillRect(tmp, 7, 2, 9, 15, light)
            fillRect(tmp, 5, 6, 11, 15, mid)
            fillRect(tmp, 3, 9, 5, 14, dark)
            fillRect(tmp, 11, 8, 13, 14, dark)
            fillRect(tmp, 4, 13, 12, 16, dark)
        }
        when {
            isDown -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        px[y * SIZE + x] = tmp[(15 - y) * SIZE + x]
                    }
                }
            }
            isWall -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        px[y * SIZE + x] = tmp[x * SIZE + y]
                    }
                }
            }
            else -> System.arraycopy(tmp, 0, px, 0, px.size)
        }
    }

    private fun drawFireSprite(px: IntArray, isSoul: Boolean) {
        val outer = if (isSoul) 0xFF2ED8E8.toInt() else 0xFFFF6A00.toInt()
        val inner = if (isSoul) 0xFFB8FFFF.toInt() else 0xFFFFEA66.toInt()
        fillRect(px, 3, 8, 13, 15, outer)
        fillRect(px, 5, 3, 8, 11, outer)
        fillRect(px, 9, 5, 12, 12, outer)
        fillRect(px, 6, 9, 10, 14, inner)
    }

    private fun drawItemFrameSprite(px: IntArray, isGlow: Boolean) {
        val border = if (isGlow) 0xFF39C2B6.toInt() else 0xFF7D5933.toInt()
        fillRect(px, 2, 2, 14, 14, border)
        fillRect(px, 4, 4, 12, 12, 0xFFB46542.toInt())
    }

    private fun drawCobwebSprite(px: IntArray) {
        val web = 0xFFE6ECEE.toInt()
        for (i in 1..14) {
            px[i * SIZE + i] = web
            px[i * SIZE + (15 - i)] = web
            if (i % 4 == 0) {
                fillRect(px, 2, i, 14, i + 1, 0xAAFFFFFF.toInt())
            }
        }
    }

    private fun drawBambooSprite(px: IntArray) {
        fillRect(px, 7, 1, 9, 15, 0xFF6B942A.toInt())
        fillRect(px, 6, 5, 10, 6, 0xFF47691B.toInt())
        fillRect(px, 6, 11, 10, 12, 0xFF47691B.toInt())
        fillRect(px, 9, 3, 12, 5, 0xFF7EB336.toInt())
        fillRect(px, 4, 8, 7, 10, 0xFF7EB336.toInt())
    }

    private fun drawSugarCaneSprite(px: IntArray) {
        fillRect(px, 4, 2, 6, 15, 0xFF7AA84B.toInt())
        fillRect(px, 7, 1, 9, 15, 0xFF6E9C41.toInt())
        fillRect(px, 10, 3, 12, 15, 0xFF88B856.toInt())
    }

    private fun drawLilyPadSprite(px: IntArray) {
        fillRect(px, 2, 3, 14, 13, 0xFF428430.toInt())
        fillRect(px, 4, 5, 12, 11, 0xFF56A03E.toInt())
        fillRect(px, 8, 7, 14, 9, 0)
    }

    private fun drawVineSprite(px: IntArray, clean: String) {
        val c = when {
            "glow_lichen" in clean -> 0xFF729E88.toInt()
            "sculk_vein" in clean -> 0xFF0A4957.toInt()
            "weeping_vines" in clean -> 0xFF8A1818.toInt()
            "twisting_vines" in clean -> 0xFF1A8E88.toInt()
            "cave_vines" in clean -> 0xFF518C32.toInt()
            else -> 0xFF498532.toInt()
        }
        fillRect(px, 3, 1, 5, 13, c)
        fillRect(px, 7, 2, 9, 15, shade(c, 1.15f))
        fillRect(px, 11, 1, 13, 11, c)
        if ("cave_vines" in clean) {
            fillRect(px, 6, 7, 10, 10, 0xFFFFB838.toInt())
            fillRect(px, 7, 8, 9, 9, 0xFFFFF2A8.toInt())
        }
    }

    private fun drawCoralSprite(px: IntArray, base: Int) {
        fillRect(px, 6, 9, 10, 15, base)
        fillRect(px, 3, 4, 6, 10, shade(base, 1.15f))
        fillRect(px, 10, 3, 13, 10, shade(base, 1.15f))
        fillRect(px, 7, 2, 9, 9, base)
    }

    private fun drawSeaPickleSprite(px: IntArray) {
        fillRect(px, 6, 6, 10, 15, 0xFF567336.toInt())
        fillRect(px, 7, 4, 9, 6, 0xFF9DF2A6.toInt())
    }

    private fun drawCocoaSprite(px: IntArray) {
        fillRect(px, 5, 5, 11, 13, 0xFFAE5F22.toInt())
        fillRect(px, 7, 3, 9, 5, 0xFF587D29.toInt())
    }

    private fun drawFlowerOrPlantSprite(px: IntArray, clean: String, base: Int, variant: String = "") {
        val stem = 0xFF498B32.toInt()
        val darkStem = 0xFF346821.toInt()
        val isUpper = variant == "plant_upper"
        val isLower = variant == "plant_lower"
        when {
            variant == "dripleaf_top" -> {
                for (y in 0 until SIZE) {
                    for (x in 0 until SIZE) {
                        val border = x == 0 || x == 15 || y == 0 || y == 15
                        val vein = (x in 7..8 && y >= 2) || (y in 6..7 && x in 4..11) || (y in 11..12 && x in 3..12)
                        px[y * SIZE + x] = when {
                            border -> 0xFF3A6A22.toInt()
                            vein -> 0xFF7EC246.toInt()
                            else -> shade(0xFF5A9A32.toInt(), 0.90f + hash(x, y, 612) * 0.18f)
                        }
                    }
                }
            }
            variant == "dripleaf_stem" -> {
                fillRect(px, 7, 0, 9, 16, 0xFF538629.toInt())
                fillRect(px, 8, 2, 10, 8, 0xFF6BA63B.toInt())
                fillRect(px, 6, 9, 8, 15, 0xFF457222.toInt())
            }
            variant == "small_dripleaf" || "small_dripleaf" in clean -> {
                fillRect(px, 7, 5, 9, 16, 0xFF51882C.toInt())
                fillRect(px, 4, 9, 7, 15, 0xFF5A9432.toInt())
                fillRect(px, 9, 7, 12, 15, 0xFF4A7E28.toInt())
                fillRect(px, 2, 4, 8, 6, 0xFF6BB03E.toInt())
                fillRect(px, 8, 2, 14, 4, 0xFF6BB03E.toInt())
                fillRect(px, 5, 7, 11, 9, 0xFF5FA036.toInt())
            }
            "wildflowers" in clean || "pink_petals" in clean || variant.startsWith("ground_") -> {
                val isPink = "pink" in clean
                val count = variant.removePrefix("ground_").toIntOrNull() ?: 4
                val leaf = 0xFF4A852D.toInt()
                val mainPetal = if (isPink) 0xFFF49AC1.toInt() else 0xFFF7C927.toInt()
                val altPetal = if (isPink) 0xFFF9C8DE.toInt() else 0xFFD9EEFF.toInt()
                val center = if (isPink) 0xFFF7D52E.toInt() else 0xFFFFB22E.toInt()
                fun drawGroundCluster(cx: Int, cy: Int, petalColor: Int) {
                    fillRect(px, cx - 2, cy - 1, cx + 3, cy + 2, petalColor)
                    fillRect(px, cx - 1, cy - 2, cx + 2, cy + 3, petalColor)
                    px[cy.coerceIn(0, 15) * SIZE + cx.coerceIn(0, 15)] = center
                    fillRect(px, cx - 2, cy + 2, cx, cy + 3, leaf)
                }
                if (variant.startsWith("ground_")) {
                    if (count >= 1) drawGroundCluster(4, 4, mainPetal)
                    if (count >= 2) drawGroundCluster(11, 5, altPetal)
                    if (count >= 3) drawGroundCluster(5, 11, altPetal)
                    if (count >= 4) drawGroundCluster(11, 11, mainPetal)
                } else {
                    fillRect(px, 2, 10, 14, 15, leaf)
                    fillRect(px, 3, 7, 6, 10, mainPetal)
                    fillRect(px, 10, 8, 13, 11, altPetal)
                    fillRect(px, 6, 11, 9, 14, mainPetal)
                }
            }
            "cactus_flower" in clean -> {
                // Screenshot 2 #3: Wide pink blossom with yellow/green calyx & orange stamen center
                fillRect(px, 5, 12, 11, 16, 0xFF7CA82E.toInt())
                fillRect(px, 2, 6, 14, 12, 0xFFF27EA8.toInt())
                fillRect(px, 3, 5, 13, 10, 0xFFF9B0CA.toInt())
                fillRect(px, 1, 7, 4, 10, 0xFFF27EA8.toInt())
                fillRect(px, 12, 7, 15, 10, 0xFFF27EA8.toInt())
                fillRect(px, 6, 6, 10, 11, 0xFFF5A22E.toInt())
                fillRect(px, 7, 5, 9, 9, 0xFFFFE56B.toInt())
            }
            "pitcher_plant" in clean -> {
                // Screenshot 4 #5: Turquoise pitcher cup + maroon collar + periwinkle top hood
                if (isLower) {
                    fillRect(px, 7, 0, 9, 16, stem)
                    fillRect(px, 3, 8, 13, 13, 0xFF75A842.toInt())
                    fillRect(px, 5, 2, 11, 8, 0xFF4EC2C7.toInt())
                } else {
                    fillRect(px, 7, 11, 9, 16, stem)
                    fillRect(px, 4, 10, 12, 13, 0xFF7AA846.toInt())
                    fillRect(px, 4, 5, 12, 11, 0xFF46BDC4.toInt())
                    fillRect(px, 6, 6, 10, 10, 0xFF8EEAF0.toInt())
                    fillRect(px, 5, 3, 11, 6, 0xFF5D2646.toInt())
                    fillRect(px, 4, 1, 12, 4, 0xFF9C8CE8.toInt())
                    fillRect(px, 6, 0, 10, 2, 0xFFC5BAFA.toInt())
                }
            }
            "torchflower" in clean -> {
                // Screenshot 4 right: Dark splayed leaves with purple tips + bright orange-gold center bud
                fillRect(px, 7, 8, 9, 16, 0xFF1F6B5C.toInt())
                fillRect(px, 2, 10, 14, 13, 0xFF1F6B5C.toInt())
                fillRect(px, 1, 9, 4, 11, 0xFF8E3B7D.toInt())
                fillRect(px, 12, 9, 15, 11, 0xFF8E3B7D.toInt())
                fillRect(px, 5, 4, 11, 10, 0xFFE64B19.toInt())
                fillRect(px, 6, 2, 10, 8, 0xFFFF9C24.toInt())
                fillRect(px, 7, 1, 9, 5, 0xFFFFEA54.toInt())
            }
            "lilac" in clean -> {
                val p1 = 0xFFC970DF.toInt()
                val p2 = 0xFFECAFFA.toInt()
                fillRect(px, 7, if (isUpper) 2 else 0, 9, 16, stem)
                for (ly in listOf(3, 7, 11)) {
                    if (isLower && ly < 5) continue
                    fillRect(px, 4, ly, 7, ly + 2, p1)
                    fillRect(px, 9, ly + 1, 12, ly + 3, p2)
                }
                if (!isLower) fillRect(px, 6, 1, 10, 4, p2)
            }
            "rose_bush" in clean -> {
                val red = 0xFFD9201A.toInt()
                val hiRed = 0xFFFF4A3E.toInt()
                fillRect(px, 4, 2, 12, 16, darkStem)
                fillRect(px, 2, 5, 14, 14, stem)
                for ((rx, ry) in listOf(3 to 4, 10 to 3, 5 to 9, 11 to 10, 3 to 12)) {
                    if (isLower && ry < 6) continue
                    fillRect(px, rx, ry, rx + 3, ry + 3, red)
                    px[ry * SIZE + rx] = hiRed
                }
            }
            "peony" in clean -> {
                val pink = 0xFFF2C8EC.toInt()
                val light = 0xFFFFF0FC.toInt()
                fillRect(px, 4, 2, 12, 16, darkStem)
                fillRect(px, 3, 4, 13, 15, stem)
                for ((pxx, pyy) in listOf(3 to 3, 9 to 2, 5 to 7, 10 to 8, 4 to 11)) {
                    if (isLower && pyy < 6) continue
                    fillRect(px, pxx, pyy, pxx + 4, pyy + 3, pink)
                    fillRect(px, pxx + 1, pyy, pxx + 3, pyy + 2, light)
                }
            }
            "firefly" in clean -> {
                fillRect(px, 2, 5, 14, 15, 0xFF3E6E28.toInt())
                fillRect(px, 4, 3, 12, 12, 0xFF548E34.toInt())
                fillRect(px, 4, 6, 6, 8, 0xFFFFF066.toInt())
                fillRect(px, 10, 4, 12, 6, 0xFFFFE042.toInt())
                fillRect(px, 8, 10, 10, 12, 0xFFFFF066.toInt())
            }
            clean == "bush" -> {
                fillRect(px, 2, 6, 14, 15, 0xFF3E6E28.toInt())
                fillRect(px, 4, 4, 12, 12, 0xFF548E34.toInt())
            }
            "dry_grass" in clean -> {
                val dry = 0xFFAB8B4A.toInt()
                fillRect(px, 3, 6, 5, 15, dry)
                fillRect(px, 7, 3, 9, 15, shade(dry, 1.15f))
                fillRect(px, 11, 7, 13, 15, dry)
            }
            "mangrove_propagule" in clean -> {
                fillRect(px, 4, 2, 12, 7, 0xFF4E8232.toInt())
                fillRect(px, 7, 7, 9, 15, 0xFF6B8F36.toInt())
            }
            "eyeblossom" in clean -> {
                fillRect(px, 7, 8, 9, 15, 0xFF4C5546.toInt())
                fillRect(px, 4, 3, 12, 9, if ("open" in clean) 0xFF4B4E56.toInt() else 0xFF5C6066.toInt())
                if ("open" in clean) {
                    fillRect(px, 6, 5, 10, 7, 0xFFFF9824.toInt())
                }
            }
            "mushroom" in clean || "fungus" in clean -> {
                val cap = when {
                    "red" in clean || "crimson" in clean -> 0xFFD42C24.toInt()
                    "warped" in clean -> 0xFF1A8E8C.toInt()
                    else -> 0xFF9C724E.toInt()
                }
                fillRect(px, 7, 9, 9, 15, 0xFFE6DEC8.toInt())
                fillRect(px, 4, 4, 12, 9, cap)
                if ("red" in clean) {
                    px[5 * SIZE + 6] = 0xFFF5F5F5.toInt()
                    px[7 * SIZE + 10] = 0xFFF5F5F5.toInt()
                }
            }
            "wheat" in clean -> {
                for (x in listOf(3, 6, 9, 12)) {
                    fillRect(px, x, 5, x + 2, 15, 0xFFD6AE38.toInt())
                    fillRect(px, x, 4, x + 2, 6, 0xFFF5D86E.toInt())
                }
            }
            "azalea" in clean -> {
                fillRect(px, 6, 11, 10, 15, 0xFF6B4E2E.toInt())
                fillRect(px, 2, 3, 14, 11, 0xFF5A8A34.toInt())
                if ("flowering" in clean) {
                    fillRect(px, 4, 5, 6, 7, 0xFFF28EC4.toInt())
                    fillRect(px, 10, 4, 12, 6, 0xFFF28EC4.toInt())
                    fillRect(px, 7, 8, 9, 10, 0xFFF28EC4.toInt())
                }
            }
            "sapling" in clean -> {
                val leaf = if ("cherry" in clean) 0xFFF2A6C4.toInt() else 0xFF519236.toInt()
                fillRect(px, 7, 9, 9, 15, 0xFF6B4E2E.toInt())
                fillRect(px, 4, 3, 12, 10, leaf)
            }
            "fern" in clean -> {
                val startY = if (isUpper) 2 else 0
                fillRect(px, 7, startY, 9, 16, darkStem)
                for (fy in listOf(3, 6, 9, 12)) {
                    val spread = (fy / 2).coerceIn(2, 6)
                    fillRect(px, 8 - spread, fy, 8 + spread, fy + 2, shade(stem, 1.05f))
                }
            }
            "grass" in clean -> {
                val blades = if (isUpper) listOf(4 to 3, 7 to 1, 10 to 2, 12 to 5) else listOf(2 to 1, 5 to 0, 8 to 0, 11 to 1, 13 to 3)
                for ((bx, topY) in blades) {
                    fillRect(px, bx, topY, bx + 2, 16, if (bx % 2 == 0) stem else shade(stem, 1.16f))
                }
            }
            "roots" in clean -> {
                fillRect(px, 3, 6, 5, 15, base)
                fillRect(px, 7, 4, 9, 15, shade(base, 1.18f))
                fillRect(px, 11, 7, 13, 15, base)
            }
            else -> {
                val petal = when {
                    "dandelion" in clean || "yellow" in clean || "sunflower" in clean -> 0xFFF7D52E.toInt()
                    "poppy" in clean || "red" in clean || "rose" in clean -> 0xFFD62B24.toInt()
                    "blue_orchid" in clean -> 0xFF2EB5E5.toInt()
                    "cornflower" in clean -> 0xFF4772E5.toInt()
                    "allium" in clean -> 0xFFB36BE2.toInt()
                    "pink" in clean -> 0xFFF28EC4.toInt()
                    "orange" in clean -> 0xFFF07613.toInt()
                    "wither_rose" in clean -> 0xFF2E2624.toInt()
                    "oxeye" in clean || "azure" in clean || "lily" in clean || "white" in clean -> 0xFFF5F5F5.toInt()
                    else -> base
                }
                fillRect(px, 7, 8, 9, 15, stem)
                fillRect(px, 5, 10, 7, 12, stem)
                fillRect(px, 5, 3, 11, 8, petal)
                fillRect(px, 7, 5, 9, 7, if ("oxeye" in clean) 0xFFF7D52E.toInt() else shade(petal, 1.2f))
            }
        }
    }

    private fun applyStairMask(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (x < 8 && y < 8) {
                    px[y * SIZE + x] = 0
                } else if ((x == 8 && y < 8) || (y == 8 && x < 8)) {
                    px[y * SIZE + x] = shade(px[y * SIZE + x], 0.72f)
                }
            }
        }
    }

    private fun applySlabMask(px: IntArray) {
        for (y in 0 until 8) {
            for (x in 0 until SIZE) px[y * SIZE + x] = 0
        }
        for (x in 0 until SIZE) {
            px[8 * SIZE + x] = shade(px[8 * SIZE + x], 1.15f)
        }
    }

    internal fun applyTrapdoorPattern(px: IntArray, clean: String, base: Int) {
        val isSolidPanel = "spruce" in clean || "dark_oak" in clean ||
            "mangrove" in clean || "pale_oak" in clean
        val isBirch = "birch" in clean
        val isMetal = "iron" in clean || "copper" in clean
        val hinge = if (isMetal) shade(base, 0.62f) else 0xFF3E434C.toInt()

        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val border = x <= 2 || x >= 13 || y <= 2 || y >= 13
                val cross = x in 7..8 || y in 7..8
                when {
                    isBirch -> {
                        if (!border) {
                            val screen = 0xFFEDE4C8.toInt()
                            px[y * SIZE + x] = shade(screen, if (x in 7..8 || y in 7..8) 0.90f else 0.98f)
                        } else if (x == 0 || y == 0 || x == 15 || y == 15) {
                            px[y * SIZE + x] = shade(px[y * SIZE + x], 0.84f)
                        }
                    }
                    isSolidPanel -> {
                        if ("dark_oak" in clean && (x == 7 || x == 8 || y == 7 || y == 8)) {
                            px[y * SIZE + x] = shade(px[y * SIZE + x], 0.78f)
                        } else if (x == 2 || x == 13 || y == 2 || y == 13) {
                            px[y * SIZE + x] = shade(px[y * SIZE + x], 0.80f)
                        }
                    }
                    else -> {
                        if (!border && !cross) {
                            px[y * SIZE + x] = 0
                        } else if (x == 2 || x == 13 || y == 2 || y == 13) {
                            px[y * SIZE + x] = shade(px[y * SIZE + x], 0.84f)
                        }
                    }
                }
                if ((y == 1 && (x in 3..4 || x in 11..12)) ||
                    (isSolidPanel && "spruce" in clean && (y == 3 || y == 12) && x in 2..13)
                ) {
                    px[y * SIZE + x] = hinge
                }
            }
        }
    }

    internal fun applyDoorPattern(px: IntArray, clean: String, base: Int) {
        val isIron = "iron" in clean
        val isWindowed = !("spruce" in clean || "dark_oak" in clean || "acacia" in clean ||
            "mangrove" in clean || "cherry" in clean || "bamboo" in clean || "pale_oak" in clean)
        val handle = if (isIron) 0xFF4A4A4A.toInt() else 0xFFE5C158.toInt()
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (x !in 3..12) {
                    px[y * SIZE + x] = 0
                } else if (isWindowed && (x in 5..6 || x in 9..10) && y in 2..6) {
                    px[y * SIZE + x] = 0
                } else if (!isWindowed && x in 5..10 && (y in 2..6 || y in 9..13)) {
                    px[y * SIZE + x] = shade(px[y * SIZE + x], 0.84f)
                } else if (x == 11 && y == 9) {
                    px[y * SIZE + x] = handle
                } else if (x == 3 || x == 12 || y == 0 || y == 15) {
                    px[y * SIZE + x] = shade(px[y * SIZE + x], 0.84f)
                }
            }
        }
    }

    private fun applyFenceMask(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val post = x in 6..9
                val bar = y in 3..5 || y in 9..11
                if (!post && !bar) px[y * SIZE + x] = 0
            }
        }
    }

    private fun applyFenceGateMask(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val post = x in 1..2 || x in 13..14
                val rails = (x in 2..13) && (y in 4..6 || y in 10..12)
                val center = (x in 7..8) && (y in 4..12)
                if (!post && !rails && !center) px[y * SIZE + x] = 0
            }
        }
    }

    private fun applyWallMask(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val post = x in 4..11
                val side = y >= 4
                if (!post && !side) px[y * SIZE + x] = 0
            }
        }
    }

    internal fun drawIronBarsTexture(px: IntArray, isHalf: Boolean = false) {
        val barHi = 0xFFBCC3CC.toInt()
        val barMid = 0xFF7B828C.toInt()
        val barDark = 0xFF3E434A.toInt()
        java.util.Arrays.fill(px, 0)
        val vCols = if (isHalf) listOf(3, 11) else listOf(2, 7, 12)
        for (y in 0 until SIZE) {
            for (vx in vCols) {
                px[y * SIZE + vx] = barHi
                px[y * SIZE + vx + 1] = if (y % 4 == 0) barDark else barMid
            }
        }
        // Horizontal iron rungs matching Vanilla Screenshot 10 & 11
        fillRect(px, 0, 2, 16, 3, barMid)
        fillRect(px, 0, 7, 16, 8, barDark)
        fillRect(px, 0, 12, 16, 13, barMid)
    }

    private fun applyPaneMask(px: IntArray, isBars: Boolean) {
        if (isBars) {
            drawIronBarsTexture(px, isHalf = false)
        } else {
            val rim = px[0].takeIf { ((it ushr 24) and 0xFF) >= 128 } ?: 0xE6DDF4FF.toInt()
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    when {
                        x !in 4..11 -> px[y * SIZE + x] = 0
                        x == 4 || x == 11 -> px[y * SIZE + x] = rim
                    }
                }
            }
        }
    }

    private fun applyCarpetMask(px: IntArray) {
        for (y in 0 until 13) {
            for (x in 0 until SIZE) px[y * SIZE + x] = 0
        }
    }

    private fun applyButtonMask(px: IntArray) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (x !in 4..11 || y !in 11..14) px[y * SIZE + x] = 0
            }
        }
    }

    private fun applySignMask(px: IntArray, base: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val board = y in 2..9 && x in 1..14
                val post = y in 10..15 && x in 7..8
                if (!board && !post) {
                    px[y * SIZE + x] = 0
                } else if (board && (y == 4 || y == 7) && x in 3..12) {
                    px[y * SIZE + x] = shade(base, 0.52f)
                }
            }
        }
    }

    private fun applyBannerMask(px: IntArray, base: Int) {
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val cloth = x in 4..11 && y in 1..13
                val pole = (x in 7..8 && y in 14..15) || (x in 3..12 && y == 1)
                if (!cloth && !pole) {
                    px[y * SIZE + x] = 0
                } else if (x in 3..12 && y == 1) {
                    px[y * SIZE + x] = 0xFF7D5933.toInt()
                } else if (cloth && (x == 4 || x == 11)) {
                    px[y * SIZE + x] = shade(base, 0.80f)
                }
            }
        }
    }

    private fun fillRect(px: IntArray, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        for (y in y0.coerceIn(0, SIZE) until y1.coerceIn(0, SIZE)) {
            for (x in x0.coerceIn(0, SIZE) until x1.coerceIn(0, SIZE)) {
                px[y * SIZE + x] = color
            }
        }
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
