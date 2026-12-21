package com.example.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.VoxelGrid
import com.example.parser.BlockColorMapper
import com.example.viewer3d.VoxelMeshBuilder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders Minecraft-inventory-style 48x48 ARGB item icons for the materials list:
 * - Official `textures/items/` sprites for flat inventory items (doors, lanterns, signs, etc.).
 * - Cutout flat sprites for flora, torches, fire, rails, ladders, and spires.
 * - True orthographic isometric 3D renders (yaw 45°, pitch 30°, GUI face shading) directly
 *   from [VoxelMeshBuilder] geometry and the active texture atlas for all 3D blocks.
 */
object MinecraftItemIconRenderer {

    const val ICON_SIZE = 48
    private const val TILE_SIZE = 16

    private val pixelCache = ConcurrentHashMap<String, IntArray>()
    private val bitmapCache = ConcurrentHashMap<String, ImageBitmap>()

    // Precomputed orthographic isometric basis: eye at (+1, +0.8, +1) -> yaw=45°, pitch=30°
    private const val YAW_RAD = 0.7853981633974483 // 45°
    private const val PITCH_RAD = 0.5235987755982988 // 30°
    private val COS_Y = cos(YAW_RAD).toFloat()
    private val SIN_Y = sin(YAW_RAD).toFloat()
    private val COS_P = cos(PITCH_RAD).toFloat()
    private val SIN_P = sin(PITCH_RAD).toFloat()

    // Right (+X screen), Up (+Y screen), Eye (toward camera, +Z depth)
    private val RX = COS_Y; private val RY = 0f; private val RZ = -SIN_Y
    private val UX = -SIN_P * SIN_Y; private val UY = COS_P; private val UZ = -SIN_P * COS_Y
    private val EX = COS_P * SIN_Y; private val EY = SIN_P; private val EZ = COS_P * COS_Y

    fun clearCache() {
        pixelCache.clear()
        bitmapCache.clear()
    }

    fun getItemIconBitmap(
        fullBlockName: String,
        fallbackColorArgb: Int,
        texturePackVersion: Int = 0,
    ): ImageBitmap {
        val key = "${fullBlockName.lowercase()}|$fallbackColorArgb|$texturePackVersion"
        bitmapCache[key]?.let { return it }

        val pixels = renderItemIconPixels(fullBlockName, fallbackColorArgb)
        val bmp = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, ICON_SIZE, 0, 0, ICON_SIZE, ICON_SIZE)
        val imageBitmap = bmp.asImageBitmap()
        bitmapCache[key] = imageBitmap
        return imageBitmap
    }

    internal fun renderItemIconPixels(
        fullBlockName: String,
        fallbackColorArgb: Int,
    ): IntArray {
        val clean = fullBlockName.lowercase().removePrefix("minecraft:")
        val packTag = BedrockTexturePackManager.currentInfo()?.let { "${it.enabled}_${it.updatedAtMs}" } ?: "none"
        val key = "$clean|$fallbackColorArgb|$packTag"
        pixelCache[key]?.let { return it }

        val pixels = renderUncached(fullBlockName, clean, fallbackColorArgb)
        pixelCache[key] = pixels
        return pixels
    }

    private fun renderUncached(
        fullBlockName: String,
        clean: String,
        fallbackColorArgb: Int,
    ): IntArray {
        // 1. Official inventory item sprite for flat-item blocks (doors, lanterns, signs, etc.)
        if (prefersOfficialItemSprite(clean)) {
            val itemSprite = BedrockTexturePackManager.resolveItemPixels(clean, fallbackColorArgb)
            if (itemSprite != null && hasVisiblePixels(itemSprite)) {
                return upscaleNearestCentered(itemSprite, TILE_SIZE, padding = 3)
            }
        }

        // 2. Cutout flat blocks (plants, flowers, torches, ladders, rails, fire, vines, icicles)
        if (isFlatCutoutIcon(clean)) {
            val sprite = BedrockTexturePackManager.resolveItemPixels(clean, fallbackColorArgb)
                ?: MinecraftBlockTextureGenerator.generatePixels(fullBlockName, fallbackColorArgb)
            return upscaleNearestCentered(sprite, TILE_SIZE, padding = 3)
        }

        // 3. Doors without an official item sprite fall back cleanly to the procedural door sprite
        if (clean.endsWith("_door") || clean == "wooden_door" || clean == "iron_door") {
            val doorSprite = MinecraftBlockTextureGenerator.generatePixels(fullBlockName, fallbackColorArgb)
            return upscaleNearestCentered(doorSprite, TILE_SIZE, padding = 3)
        }

        // 4. True orthographic isometric 3D render from VoxelMeshBuilder geometry + atlas
        val grid = buildDisplayGrid(fullBlockName, clean, fallbackColorArgb)
        val mesh = VoxelMeshBuilder.buildMesh(grid)
        val rendered = rasterizeIsometricMesh(mesh)
        if (hasVisiblePixels(rendered)) {
            return rendered
        }

        // Safe fallback if a rare block produced empty geometry
        val fallback = MinecraftBlockTextureGenerator.generatePixels(fullBlockName, fallbackColorArgb)
        return upscaleNearestCentered(fallback, TILE_SIZE, padding = 4)
    }

    private fun buildDisplayGrid(
        fullBlockName: String,
        clean: String,
        fallbackColorArgb: Int,
    ): VoxelGrid {
        val resolved = BlockColorMapper.resolve(fullBlockName)
        val color = if ((fallbackColorArgb ushr 24) > 0) fallbackColorArgb else resolved.colorArgb
        val isTrans = resolved.isTranslucent

        // Render full 2-block bed (foot + head with pillow) matching Minecraft's inventory bed
        if (clean == "bed" || clean.endsWith("_bed")) {
            val footStates = mapOf("minecraft:cardinal_direction" to "south", "head_piece_bit" to "0")
            val headStates = mapOf("minecraft:cardinal_direction" to "south", "head_piece_bit" to "1")
            return VoxelGrid(
                sizeX = 1, sizeY = 1, sizeZ = 2,
                blockPaletteIndices = intArrayOf(0, 1), // (0,0,0)=foot, (0,0,1)=head
                paletteColors = intArrayOf(color, color),
                paletteTranslucent = booleanArrayOf(false, false),
                paletteBlockNames = arrayOf(fullBlockName, fullBlockName),
                paletteStates = arrayOf(footStates, headStates),
            )
        }

        val states = defaultDisplayStates(clean)
        return VoxelGrid(
            sizeX = 1, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(color),
            paletteTranslucent = booleanArrayOf(isTrans),
            paletteBlockNames = arrayOf(fullBlockName),
            paletteStates = arrayOf(states),
        )
    }

    private fun defaultDisplayStates(clean: String): Map<String, String> = when {
        clean == "barrel" -> mapOf("facing_direction" to "1")
        "stairs" in clean -> mapOf("weirdo_direction" to "2", "upside_down_bit" to "0")
        "slab" in clean && "double" !in clean -> mapOf("top_slot_bit" to "0")
        "trapdoor" in clean -> mapOf("direction" to "2", "open_bit" to "0", "upside_down_bit" to "0")
        "chest" in clean || "furnace" in clean || "smoker" in clean ||
            "dispenser" in clean || "dropper" in clean || "observer" in clean ||
            "crafter" in clean || "loom" in clean || "beehive" in clean || "bee_nest" in clean ||
            "pumpkin" in clean || "jack_o_lantern" in clean || "bookshelf" in clean ||
            "lectern" in clean || "anvil" in clean || "stonecutter" in clean ||
            "grindstone" in clean || "copper_golem" in clean || "dried_ghast" in clean ||
            "dry_ghast" in clean || "skull" in clean || clean.endsWith("_head") ||
            clean == "frame" || clean == "glow_frame" || "item_frame" in clean -> {
            mapOf("minecraft:cardinal_direction" to "south", "facing_direction" to "3")
        }
        "lantern" in clean && "sea_lantern" !in clean && "jack_o_lantern" !in clean -> {
            mapOf("hanging" to "0")
        }
        clean == "candle" || clean.endsWith("_candle") -> {
            mapOf("candles" to "0", "lit" to "0")
        }
        clean == "sea_pickle" -> mapOf("cluster_count" to "0")
        else -> emptyMap()
    }

    private fun prefersOfficialItemSprite(clean: String): Boolean {
        return clean.endsWith("_door") || clean == "wooden_door" || clean == "iron_door" ||
            clean == "lantern" || clean == "soul_lantern" ||
            clean == "candle" || clean.endsWith("_candle") ||
            "sign" in clean ||
            clean == "flower_pot" || clean == "hopper" || clean == "cauldron" ||
            clean == "lava_cauldron" || clean == "campfire" || clean == "soul_campfire" ||
            clean == "chain" || clean == "iron_chain" || clean == "brewing_stand" ||
            "repeater" in clean || "comparator" in clean ||
            clean == "frame" || clean == "glow_frame" || "item_frame" in clean ||
            clean == "painting" || clean == "bell" || clean == "cake" ||
            clean == "barrier" || clean == "sugar_cane" || clean == "reeds" ||
            clean == "wheat" || clean == "nether_wart" || clean == "redstone_wire" ||
            clean == "sweet_berry_bush" || clean == "kelp" || clean == "bamboo" ||
            clean == "pink_petals" || clean == "wildflowers" || clean == "leaf_litter" ||
            clean == "glow_lichen" || clean == "pointed_dripstone" || clean == "mangrove_propagule"
    }

    private fun isFlatCutoutIcon(clean: String): Boolean {
        return "torch" in clean || clean == "fire" || clean == "soul_fire" ||
            "ladder" in clean || "rail" in clean || clean == "web" || clean == "cobweb" ||
            "vine" in clean || "sapling" in clean || "propagule" in clean ||
            clean == "poppy" || clean == "dandelion" || clean == "red_flower" ||
            clean == "yellow_flower" || clean == "blue_orchid" || clean == "allium" ||
            clean == "azure_bluet" || "tulip" in clean || clean == "oxeye_daisy" ||
            clean == "cornflower" || clean == "lily_of_the_valley" || clean == "wither_rose" ||
            clean == "torchflower" || clean == "sunflower" || clean == "lilac" ||
            clean == "rose_bush" || clean == "peony" || clean == "double_plant" ||
            clean == "tallgrass" || clean == "short_grass" || clean == "tall_grass" ||
            clean == "fern" || clean == "large_fern" || clean == "deadbush" || clean == "dead_bush" ||
            clean == "sugar_cane" || clean == "reeds" || clean == "wheat" || clean == "nether_wart" ||
            clean == "seagrass" || clean == "kelp" || clean == "sweet_berry_bush" ||
            clean == "icicle" || clean == "pointed_dripstone" || clean == "sulfur_spike" ||
            clean == "hanging_roots" || clean == "spore_blossom" || "amethyst_bud" in clean ||
            clean == "amethyst_cluster" || clean == "pink_petals" || clean == "wildflowers" ||
            clean == "leaf_litter" || clean == "glow_lichen" || clean == "lily_pad" ||
            clean == "waterlily" || clean == "iron_bars" || "glass_pane" in clean ||
            clean == "redstone_wire" || clean == "bamboo" || clean == "mushroom" ||
            clean == "red_mushroom" || clean == "brown_mushroom" || clean == "crimson_fungus" ||
            clean == "warped_fungus" || clean == "crimson_roots" || clean == "warped_roots" ||
            clean == "barrier" || clean == "tripwire_hook" || clean == "lever" ||
            clean == "firefly_bush" || clean == "bush"
    }

    private fun rasterizeIsometricMesh(mesh: VoxelMeshBuilder.VoxelMeshData): IntArray {
        val out = IntArray(ICON_SIZE * ICON_SIZE)
        val depth = FloatArray(ICON_SIZE * ICON_SIZE) { Float.NEGATIVE_INFINITY }

        val cx = mesh.sizeX * 0.5f
        val cy = mesh.sizeY * 0.5f
        val cz = mesh.sizeZ * 0.5f

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        val stride = VoxelMeshBuilder.FLOATS_PER_VERTEX
        fun scanBounds(chunks: List<VoxelMeshBuilder.MeshChunk>) {
            for (chunk in chunks) {
                val v = chunk.vertices
                var i = 0
                while (i < v.size) {
                    val px = v[i] - cx
                    val py = v[i + 1] - cy
                    val pz = v[i + 2] - cz
                    val sx = px * RX + py * RY + pz * RZ
                    val sy = -(px * UX + py * UY + pz * UZ)
                    if (sx < minX) minX = sx
                    if (sx > maxX) maxX = sx
                    if (sy < minY) minY = sy
                    if (sy > maxY) maxY = sy
                    i += stride
                }
            }
        }
        scanBounds(mesh.opaqueChunks)
        scanBounds(mesh.translucentChunks)

        if (!minX.isFinite() || !minY.isFinite()) return out

        val spanX = (maxX - minX).coerceAtLeast(0.001f)
        val spanY = (maxY - minY).coerceAtLeast(0.001f)
        val maxSpan = max(spanX, spanY)
        val targetPx = ICON_SIZE - 6f // 3px clean margin on each side
        val scale = targetPx / maxSpan
        val midX = (minX + maxX) * 0.5f
        val midY = (minY + maxY) * 0.5f
        val halfIcon = ICON_SIZE * 0.5f

        val tiles = max(1, mesh.atlasTilesPerRow)
        val atlasSize = mesh.atlasSizePx
        val atlas = mesh.atlasPixels

        fun rasterizeChunks(chunks: List<VoxelMeshBuilder.MeshChunk>, translucentPass: Boolean) {
            for (chunk in chunks) {
                val v = chunk.vertices
                val idxArr = chunk.indices
                val count = min(chunk.indexCount, idxArr.size)
                var t = 0
                while (t + 2 < count) {
                    val i0 = (idxArr[t].toInt() and 0xFFFF) * stride
                    val i1 = (idxArr[t + 1].toInt() and 0xFFFF) * stride
                    val i2 = (idxArr[t + 2].toInt() and 0xFFFF) * stride
                    t += 3

                    if (i0 + stride > v.size || i1 + stride > v.size || i2 + stride > v.size) continue

                    // Face normal & backface cull
                    val nx = v[i0 + 3]
                    val ny = v[i0 + 4]
                    val nz = v[i0 + 5]
                    if (nx * EX + ny * EY + nz * EZ <= 0.001f) continue

                    // Orthographic project vertices
                    val p0x = v[i0] - cx; val p0y = v[i0 + 1] - cy; val p0z = v[i0 + 2] - cz
                    val p1x = v[i1] - cx; val p1y = v[i1 + 1] - cy; val p1z = v[i1 + 2] - cz
                    val p2x = v[i2] - cx; val p2y = v[i2 + 1] - cy; val p2z = v[i2 + 2] - cz

                    val x0 = (p0x * RX + p0y * RY + p0z * RZ - midX) * scale + halfIcon
                    val y0 = (-(p0x * UX + p0y * UY + p0z * UZ) - midY) * scale + halfIcon
                    val z0 = p0x * EX + p0y * EY + p0z * EZ

                    val x1 = (p1x * RX + p1y * RY + p1z * RZ - midX) * scale + halfIcon
                    val y1 = (-(p1x * UX + p1y * UY + p1z * UZ) - midY) * scale + halfIcon
                    val z1 = p1x * EX + p1y * EY + p1z * EZ

                    val x2 = (p2x * RX + p2y * RY + p2z * RZ - midX) * scale + halfIcon
                    val y2 = (-(p2x * UX + p2y * UY + p2z * UZ) - midY) * scale + halfIcon
                    val z2 = p2x * EX + p2y * EY + p2z * EZ

                    val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                    if (kotlin.math.abs(area) < 1e-4f) continue
                    val invArea = 1f / area

                    val spanU = v[i0 + 13].coerceAtLeast(0.01f)
                    val spanV = v[i0 + 14].coerceAtLeast(0.01f)
                    val u0 = v[i0 + 6]; val vv0 = v[i0 + 7]
                    val u1 = v[i1 + 6]; val vv1 = v[i1 + 7]
                    val u2 = v[i2 + 6]; val vv2 = v[i2 + 7]

                    val tileIdx = v[i0 + 12].roundToInt().coerceAtLeast(0)
                    val tileCol = tileIdx % tiles
                    val tileRow = tileIdx / tiles
                    val tileBaseX = tileCol * TILE_SIZE
                    val tileBaseY = tileRow * TILE_SIZE
                    if (tileBaseX + TILE_SIZE > atlasSize || tileBaseY + TILE_SIZE > atlasSize) continue

                    // Authentic Minecraft GUI face lighting
                    val shade = when {
                        ny > 0.5f -> 1.00f
                        ny < -0.5f -> 0.52f
                        nz > 0.5f -> 0.84f
                        nx > 0.5f -> 0.64f
                        nz < -0.5f -> 0.72f
                        else -> 0.76f
                    }

                    val bx0 = floor(min(x0, min(x1, x2))).toInt().coerceIn(0, ICON_SIZE - 1)
                    val bx1 = ceil(max(x0, max(x1, x2))).toInt().coerceIn(0, ICON_SIZE - 1)
                    val by0 = floor(min(y0, min(y1, y2))).toInt().coerceIn(0, ICON_SIZE - 1)
                    val by1 = ceil(max(y0, max(y1, y2))).toInt().coerceIn(0, ICON_SIZE - 1)

                    for (py in by0..by1) {
                        val sy = py + 0.5f
                        val rowOff = py * ICON_SIZE
                        for (px in bx0..bx1) {
                            val sx = px + 0.5f
                            val w0 = ((x1 - sx) * (y2 - sy) - (y1 - sy) * (x2 - sx)) * invArea
                            val w1 = ((x2 - sx) * (y0 - sy) - (y2 - sy) * (x0 - sx)) * invArea
                            val w2 = 1f - w0 - w1
                            if (w0 < -0.001f || w1 < -0.001f || w2 < -0.001f) continue

                            val pz = w0 * z0 + w1 * z1 + w2 * z2
                            val dstIdx = rowOff + px
                            if (pz <= depth[dstIdx] - 0.0005f) continue

                            val iu = w0 * u0 + w1 * u1 + w2 * u2
                            val iv = w0 * vv0 + w1 * vv1 + w2 * vv2
                            val rawU = if (spanU >= 0.49f) iu else (iu / spanU)
                            val rawV = if (spanV >= 0.49f) iv else (iv / spanV)
                            val sampleU = rawU.coerceIn(0f, 0.9999f)
                            val sampleV = (1f - rawV).coerceIn(0f, 0.9999f)
                            val tx = (sampleU * TILE_SIZE).toInt().coerceIn(0, TILE_SIZE - 1)
                            val ty = (sampleV * TILE_SIZE).toInt().coerceIn(0, TILE_SIZE - 1)
                            val texel = atlas[(tileBaseY + ty) * atlasSize + (tileBaseX + tx)]
                            val ta = (texel ushr 24) and 0xFF
                            if (ta < 20) continue

                            val tr = (((texel ushr 16) and 0xFF) * shade).roundToInt().coerceIn(0, 255)
                            val tg = (((texel ushr 8) and 0xFF) * shade).roundToInt().coerceIn(0, 255)
                            val tb = ((texel and 0xFF) * shade).roundToInt().coerceIn(0, 255)

                            if (translucentPass && ta < 250) {
                                val dst = out[dstIdx]
                                val da = (dst ushr 24) and 0xFF
                                val alpha = ta / 255f
                                val invA = 1f - alpha
                                val outA = (ta + da * invA).roundToInt().coerceIn(0, 255)
                                val outR = (tr * alpha + ((dst ushr 16) and 0xFF) * invA).roundToInt().coerceIn(0, 255)
                                val outG = (tg * alpha + ((dst ushr 8) and 0xFF) * invA).roundToInt().coerceIn(0, 255)
                                val outB = (tb * alpha + (dst and 0xFF) * invA).roundToInt().coerceIn(0, 255)
                                out[dstIdx] = (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
                            } else {
                                out[dstIdx] = (ta shl 24) or (tr shl 16) or (tg shl 8) or tb
                                depth[dstIdx] = pz
                            }
                        }
                    }
                }
            }
        }

        rasterizeChunks(mesh.opaqueChunks, translucentPass = false)
        rasterizeChunks(mesh.translucentChunks, translucentPass = true)
        return out
    }

    private fun upscaleNearestCentered(src: IntArray, srcSize: Int, padding: Int): IntArray {
        val out = IntArray(ICON_SIZE * ICON_SIZE)
        val drawSize = (ICON_SIZE - padding * 2).coerceAtLeast(1)
        val start = (ICON_SIZE - drawSize) / 2
        for (y in 0 until drawSize) {
            val sy = (y * srcSize) / drawSize
            val dstRow = (start + y) * ICON_SIZE
            val srcRow = sy * srcSize
            for (x in 0 until drawSize) {
                val sx = (x * srcSize) / drawSize
                out[dstRow + start + x] = src[srcRow + sx]
            }
        }
        return out
    }

    private fun hasVisiblePixels(pixels: IntArray): Boolean {
        for (c in pixels) {
            if ((c ushr 24) > 20) return true
        }
        return false
    }
}
