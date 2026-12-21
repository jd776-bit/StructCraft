package com.example.viewer3d

import com.example.model.VoxelGrid
import com.example.ui.MinecraftBlockTextureGenerator

/**
 * Builds Minecraft-accurate 3D block geometries for non-cube blocks (stairs, slabs, trapdoors,
 * doors, lanterns, torches, auto-connecting fences/walls/panes, chains, chests, beds, ladders,
 * campfires, anvils, cauldrons, hoppers, grindstones, stonecutters, lecterns, brewing stands,
 * bells, enchanting tables, end portal frames, cakes, amethyst/dripstone spires, crossed plants,
 * bamboo, vines, flower pots, candles, signs, banners, skulls, rails/redstone, repeaters,
 * scaffolding, conduits, daylight detectors, composters, decorated pots, heavy cores, azaleas)
 * and assigns procedural 16x16 material texture styles per face for OpenGL ES 2.0 rendering.
 */
object VoxelMeshBuilder {

    const val FLOATS_PER_VERTEX = 15 // pos(3) + normal(3) + uv(2) + color(4) + texStyle(1) + faceSpan(2)
    private const val MAX_QUADS_PER_CHUNK = 15000

    private const val STYLE_NOISE = 0f
    private const val STYLE_BRICKS = 1f
    private const val STYLE_PLANKS = 2f
    private const val STYLE_LOG_SIDE = 3f
    private const val STYLE_LOG_END = 4f
    private const val STYLE_GRASS_SIDE = 5f
    private const val STYLE_GLASS = 6f
    private const val STYLE_ORE = 7f
    private const val STYLE_METAL = 8f
    private const val STYLE_GLOW = 9f
    private const val STYLE_LEAVES = 10f
    private const val STYLE_CHEST = 11f
    private const val STYLE_FLUID = 12f
    private const val STYLE_DARK_FRAME = 13f
    private const val STYLE_DETAIL_FACE = 14f
    private const val STYLE_METAL_PART = 15f

    enum class BlockShape {
        FULL_CUBE,
        SLAB,
        DOUBLE_SLAB,
        STAIRS,
        TRAPDOOR,
        DOOR,
        SHELF,
        LANTERN,
        TORCH,
        FENCE,
        WALL,
        PANE,
        FENCE_GATE,
        CARPET,
        BUTTON,
        CHEST,
        BED,
        CHAIN,
        ROD,
        LADDER,
        CAMPFIRE,
        ANVIL,
        CAULDRON,
        HOPPER,
        GRINDSTONE,
        STONECUTTER,
        LECTERN,
        BREWING_STAND,
        BELL,
        ENCHANTING_TABLE,
        END_PORTAL_FRAME,
        CAKE,
        CRYSTAL_SPIRE,
        PLANT_CROSS,
        BAMBOO,
        VINE,
        FLOWER_POT,
        CANDLE,
        SIGN,
        BANNER,
        HEAD,
        REPEATER,
        SCAFFOLDING,
        CONDUIT,
        DAYLIGHT_DETECTOR,
        COMPOSTER,
        DECORATED_POT,
        HEAVY_CORE,
        AZALEA,
        PATH_BLOCK,
        LEVER,
        TRIPWIRE_HOOK,
        DRAGON_EGG,
        TURTLE_EGG,
        SNIFFER_EGG,
        SCULK_SENSOR,
        SCULK_SHRIEKER,
        BEACON,
        SPAWNER,
        PORTAL,
        END_PORTAL,
        CACTUS,
        WATERLILY,
        DRIPLEAF,
        SEA_PICKLE,
        COCOA,
        CHORUS,
        PISTON_ARM,
        ITEM_FRAME,
        PAINTING,
        FIRE,
        CORAL_FAN,
        COPPER_GOLEM,
        DRIED_GHAST,
        CANDLE_CAKE,
        TRIPWIRE,
    }

    data class MeshChunk(
        val vertices: FloatArray,
        val indices: ShortArray,
        val indexCount: Int,
        val lineIndices: ShortArray,
        val lineIndexCount: Int,
    )

    data class VoxelMeshData(
        val opaqueChunks: List<MeshChunk>,
        val translucentChunks: List<MeshChunk>,
        val opaqueQuadCount: Int,
        val translucentQuadCount: Int,
        val sizeX: Int,
        val sizeY: Int,
        val sizeZ: Int,
        val atlasPixels: IntArray = IntArray(16 * 16) { 0xFF7D7D7D.toInt() },
        val atlasSizePx: Int = 16,
        val atlasTilesPerRow: Int = 1,
    )

    private data class Quad(
        val x0: Float, val y0: Float, val z0: Float,
        val x1: Float, val y1: Float, val z1: Float,
        val dir: Int,
        val argb: Int,
        var style: Float,
        val customCorners: Array<FloatArray>? = null,
        val customNormal: FloatArray? = null,
        val tileVariant: String = "",
        val customUvs: Array<FloatArray>? = null,
    )

    private val faceNormals = arrayOf(
        floatArrayOf(0f, 1f, 0f),   // 0: +Y
        floatArrayOf(0f, -1f, 0f),  // 1: -Y
        floatArrayOf(1f, 0f, 0f),   // 2: +X
        floatArrayOf(-1f, 0f, 0f),  // 3: -X
        floatArrayOf(0f, 0f, 1f),   // 4: +Z
        floatArrayOf(0f, 0f, -1f),  // 5: -Z
    )

    private val uvs = arrayOf(
        floatArrayOf(0f, 0f),
        floatArrayOf(1f, 0f),
        floatArrayOf(1f, 1f),
        floatArrayOf(0f, 1f),
    )

    fun buildMesh(grid: VoxelGrid, maxYInclusive: Int = grid.sizeY - 1): VoxelMeshData {
        val sx = grid.sizeX
        val sy = grid.sizeY
        val sz = grid.sizeZ
        val clampedMaxY = maxYInclusive.coerceIn(0, sy - 1)

        val paletteCount = grid.paletteColors.size
        val paletteShapes = Array(paletteCount) { i ->
            val name = grid.paletteBlockNames.getOrNull(i) ?: "minecraft:stone"
            val states = grid.paletteStates.getOrNull(i) ?: emptyMap()
            classifyShape(name, states)
        }
        val paletteStyles = FloatArray(paletteCount) { i ->
            val name = grid.paletteBlockNames.getOrNull(i) ?: "minecraft:stone"
            classifyStyle(name)
        }

        val opaqueQuads = ArrayList<Quad>(4096)
        val transQuads = ArrayList<Quad>(512)
        val atlasTiles = ArrayList<IntArray>(64)
        val atlasMap = HashMap<String, Int>(64)
        val directionalBlocks = setOf(
            "grass_block", "grass", "podzol", "mycelium", "crimson_nylium", "warped_nylium",
            "dirt_path", "grass_path", "farmland", "crafting_table", "bookshelf", "tnt",
            "furnace", "lit_furnace", "blast_furnace", "lit_blast_furnace", "smoker", "lit_smoker",
            "dispenser", "dropper", "observer", "crafter", "piston", "sticky_piston",
            "barrel", "beehive", "bee_nest", "carved_pumpkin", "lit_pumpkin", "jack_o_lantern",
            "loom", "chiseled_bookshelf",
        )

        fun resolveAtlasTile(
            fullBlockName: String,
            cleanName: String,
            quadArgb: Int,
            styleTag: Float,
            quadDir: Int,
            variant: String = "",
        ): Int {
            val dirSensitive = styleTag == STYLE_GRASS_SIDE || cleanName in directionalBlocks
            val dirKey = if (dirSensitive) quadDir else -1
            val key = "$cleanName|$quadArgb|${styleTag.toInt()}|$dirKey|$variant"
            atlasMap[key]?.let { return it }
            if (atlasTiles.size >= 1024) return 0
            val tilePixels = MinecraftBlockTextureGenerator.generateSurfacePixels3D(
                fullBlockName = fullBlockName,
                fallbackColorArgb = quadArgb,
                styleTag = styleTag,
                dir = quadDir,
                variant = variant,
            )
            val idx = atlasTiles.size
            atlasTiles.add(tilePixels)
            atlasMap[key] = idx
            return idx
        }

        fun isFullOpaqueCube(nx: Int, ny: Int, nz: Int): Boolean {
            if (nx < 0 || nx >= sx || ny < 0 || ny > clampedMaxY || nz < 0 || nz >= sz) return false
            val pIdx = grid.getPaletteIndex(nx, ny, nz)
            if (pIdx < 0) return false
            val shape = paletteShapes[pIdx]
            return !grid.paletteTranslucent[pIdx] && (shape == BlockShape.FULL_CUBE || shape == BlockShape.DOUBLE_SLAB)
        }

        fun isNeighborSameTranslucent(nx: Int, ny: Int, nz: Int, selfPaletteIdx: Int): Boolean {
            if (nx < 0 || nx >= sx || ny < 0 || ny > clampedMaxY || nz < 0 || nz >= sz) return false
            return grid.getPaletteIndex(nx, ny, nz) == selfPaletteIdx
        }

        fun canConnectFenceOrWall(nx: Int, ny: Int, nz: Int, targetShape: BlockShape): Boolean {
            if (nx < 0 || nx >= sx || ny < 0 || ny > clampedMaxY || nz < 0 || nz >= sz) return false
            val pIdx = grid.getPaletteIndex(nx, ny, nz)
            if (pIdx < 0) return false
            val s = paletteShapes[pIdx]
            return s == BlockShape.FULL_CUBE || s == BlockShape.DOUBLE_SLAB || s == targetShape || s == BlockShape.FENCE_GATE
        }

        fun canConnectChorus(nx: Int, ny: Int, nz: Int): Boolean {
            if (nx < 0 || nx >= sx || ny < 0 || ny > clampedMaxY || nz < 0 || nz >= sz) return false
            val pIdx = grid.getPaletteIndex(nx, ny, nz)
            if (pIdx < 0) return false
            val nName = (grid.paletteBlockNames.getOrNull(pIdx) ?: "").substringAfter(':').lowercase()
            return paletteShapes[pIdx] == BlockShape.CHORUS || nName == "end_stone"
        }

        fun emitBox(
            target: MutableList<Quad>,
            bx: Float, by: Float, bz: Float,
            minX: Float, minY: Float, minZ: Float,
            maxX: Float, maxY: Float, maxZ: Float,
            argb: Int,
            topStyle: Float,
            sideStyle: Float = topStyle,
            bottomStyle: Float = topStyle,
            xStyle: Float = sideStyle,
            zStyle: Float = sideStyle,
            topVariant: String = "",
            bottomVariant: String = "",
            xVariant: String = "",
            zVariant: String = "",
            posXVariant: String = xVariant,
            negXVariant: String = xVariant,
            posZVariant: String = zVariant,
            negZVariant: String = zVariant,
            posXStyle: Float = xStyle,
            negXStyle: Float = xStyle,
            posZStyle: Float = zStyle,
            negZStyle: Float = zStyle,
        ) {
            val x0 = bx + minX; val x1 = bx + maxX
            val y0 = by + minY; val y1 = by + maxY
            val z0 = bz + minZ; val z1 = bz + maxZ
            target.add(Quad(x0, y0, z0, x1, y1, z1, 0, argb, topStyle, tileVariant = topVariant))
            target.add(Quad(x0, y0, z0, x1, y1, z1, 1, argb, bottomStyle, tileVariant = bottomVariant))
            target.add(Quad(x0, y0, z0, x1, y1, z1, 2, argb, posXStyle, tileVariant = posXVariant))
            target.add(Quad(x0, y0, z0, x1, y1, z1, 3, argb, negXStyle, tileVariant = negXVariant))
            target.add(Quad(x0, y0, z0, x1, y1, z1, 4, argb, posZStyle, tileVariant = posZVariant))
            target.add(Quad(x0, y0, z0, x1, y1, z1, 5, argb, negZStyle, tileVariant = negZVariant))
        }

        fun emitRotatedShelfBox(
            target: MutableList<Quad>,
            bx: Float, by: Float, bz: Float,
            u0: Float, y0: Float, d0: Float,
            u1: Float, y1: Float, d1: Float,
            facing: String,
            argb: Int,
            topStyle: Float,
            sideStyle: Float = topStyle,
            bottomStyle: Float = topStyle,
            xStyle: Float = sideStyle,
            zStyle: Float = sideStyle,
            frontVariant: String = "",
            backVariant: String = "",
            sideVariant: String = "",
            topVariant: String = "",
            bottomVariant: String = "",
            frontStyle: Float = zStyle,
            backStyle: Float = zStyle,
        ) {
            when (facing) {
                "north" -> emitBox(
                    target, bx, by, bz, 1f - u1, y0, 1f - d1, 1f - u0, y1, 1f - d0, argb,
                    topStyle, sideStyle, bottomStyle, xStyle, zStyle,
                    topVariant = topVariant, bottomVariant = bottomVariant,
                    posXVariant = sideVariant, negXVariant = sideVariant,
                    posZVariant = backVariant, negZVariant = frontVariant,
                    posXStyle = xStyle, negXStyle = xStyle,
                    posZStyle = backStyle, negZStyle = frontStyle,
                )
                "east" -> emitBox(
                    target, bx, by, bz, d0, y0, 1f - u1, d1, y1, 1f - u0, argb,
                    topStyle, sideStyle, bottomStyle, zStyle, xStyle,
                    topVariant = topVariant, bottomVariant = bottomVariant,
                    posXVariant = frontVariant, negXVariant = backVariant,
                    posZVariant = sideVariant, negZVariant = sideVariant,
                    posXStyle = frontStyle, negXStyle = backStyle,
                    posZStyle = xStyle, negZStyle = xStyle,
                )
                "west" -> emitBox(
                    target, bx, by, bz, 1f - d1, y0, u0, 1f - d0, y1, u1, argb,
                    topStyle, sideStyle, bottomStyle, zStyle, xStyle,
                    topVariant = topVariant, bottomVariant = bottomVariant,
                    posXVariant = backVariant, negXVariant = frontVariant,
                    posZVariant = sideVariant, negZVariant = sideVariant,
                    posXStyle = backStyle, negXStyle = frontStyle,
                    posZStyle = xStyle, negZStyle = xStyle,
                )
                else -> emitBox( // south (+Z)
                    target, bx, by, bz, u0, y0, d0, u1, y1, d1, argb,
                    topStyle, sideStyle, bottomStyle, xStyle, zStyle,
                    topVariant = topVariant, bottomVariant = bottomVariant,
                    posXVariant = sideVariant, negXVariant = sideVariant,
                    posZVariant = frontVariant, negZVariant = backVariant,
                    posXStyle = xStyle, negXStyle = xStyle,
                    posZStyle = frontStyle, negZStyle = backStyle,
                )
            }
        }

        fun emitTiltedRotatedBox(
            target: MutableList<Quad>,
            bx: Float, by: Float, bz: Float,
            u0: Float, y0: Float, d0: Float,
            u1: Float, y1: Float, d1: Float,
            pivotU: Float, pivotY: Float, pivotD: Float,
            rotXRad: Float,
            rotZRad: Float,
            facing: String,
            argb: Int,
            style: Float,
            variant: String = "",
            topVariant: String = variant,
            bottomVariant: String = variant,
            frontVariant: String = variant,
            backVariant: String = variant,
            sideVariant: String = variant,
        ) {
            val cosX = kotlin.math.cos(rotXRad)
            val sinX = kotlin.math.sin(rotXRad)
            val cosZ = kotlin.math.cos(rotZRad)
            val sinZ = kotlin.math.sin(rotZRad)
            fun xform(lu: Float, ly: Float, ld: Float): FloatArray {
                // First tilt around D (Z) axis
                val du = lu - pivotU
                val dy0 = ly - pivotY
                val ru = pivotU + du * cosZ - dy0 * sinZ
                val ry0 = pivotY + du * sinZ + dy0 * cosZ
                // Then tilt around U (X) axis
                val dy = ry0 - pivotY
                val dd = ld - pivotD
                val ry = pivotY + dy * cosX - dd * sinX
                val rd = pivotD + dy * sinX + dd * cosX
                // Then rotate around Y by cardinal facing
                return when (facing) {
                    "north" -> floatArrayOf(bx + (1f - ru), by + ry, bz + (1f - rd))
                    "east" -> floatArrayOf(bx + rd, by + ry, bz + (1f - ru))
                    "west" -> floatArrayOf(bx + (1f - rd), by + ry, bz + ru)
                    else -> floatArrayOf(bx + ru, by + ry, bz + rd)
                }
            }
            fun addFace(c0: FloatArray, c1: FloatArray, c2: FloatArray, c3: FloatArray, dir: Int, fv: String) {
                val ux = c1[0] - c0[0]; val uy = c1[1] - c0[1]; val uz = c1[2] - c0[2]
                val vx = c3[0] - c0[0]; val vy = c3[1] - c0[1]; val vz = c3[2] - c0[2]
                val cx = uy * vz - uz * vy
                val cy = uz * vx - ux * vz
                val cz = ux * vy - uy * vx
                val len = kotlin.math.sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-5f)
                target.add(
                    Quad(
                        c0[0], c0[1], c0[2], c2[0], c2[1], c2[2], dir, argb, style,
                        customCorners = arrayOf(c0, c1, c2, c3),
                        customNormal = floatArrayOf(cx / len, cy / len, cz / len),
                        tileVariant = fv,
                    )
                )
            }
            val p000 = xform(u0, y0, d0); val p100 = xform(u1, y0, d0)
            val p010 = xform(u0, y1, d0); val p110 = xform(u1, y1, d0)
            val p001 = xform(u0, y0, d1); val p101 = xform(u1, y0, d1)
            val p011 = xform(u0, y1, d1); val p111 = xform(u1, y1, d1)
            addFace(p011, p111, p110, p010, 0, topVariant)    // +Y
            addFace(p000, p100, p101, p001, 1, bottomVariant) // -Y
            addFace(p101, p100, p110, p111, 2, sideVariant)   // +U
            addFace(p000, p001, p011, p010, 3, sideVariant)   // -U
            addFace(p001, p101, p111, p011, 4, frontVariant)  // +D
            addFace(p100, p000, p010, p110, 5, backVariant)   // -D
        }

        fun emitDoubleSidedQuad(
            target: MutableList<Quad>,
            p0: FloatArray,
            p1: FloatArray,
            p2: FloatArray,
            p3: FloatArray,
            nx: Float,
            ny: Float,
            nz: Float,
            argb: Int,
            style: Float,
            variant: String = "",
        ) {
            target.add(
                Quad(
                    p0[0], p0[1], p0[2], p2[0], p2[1], p2[2], 4, argb, style,
                    customCorners = arrayOf(p0, p1, p2, p3),
                    customNormal = floatArrayOf(nx, ny, nz),
                    tileVariant = variant,
                )
            )
            target.add(
                Quad(
                    p1[0], p1[1], p1[2], p3[0], p3[1], p3[2], 5, argb, style,
                    customCorners = arrayOf(p1, p0, p3, p2),
                    customNormal = floatArrayOf(-nx, -ny, -nz),
                    tileVariant = variant,
                )
            )
        }

        fun emitRotatedDoubleSidedQuad(
            target: MutableList<Quad>,
            bx: Float, by: Float, bz: Float,
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            facing: String,
            argb: Int,
            style: Float,
            variant: String = "",
        ) {
            fun rot(pt: FloatArray): FloatArray {
                val u = pt[0]; val y = pt[1]; val d = pt[2]
                return when (facing) {
                    "north" -> floatArrayOf(bx + (1f - u), by + y, bz + (1f - d))
                    "east" -> floatArrayOf(bx + d, by + y, bz + (1f - u))
                    "west" -> floatArrayOf(bx + (1f - d), by + y, bz + u)
                    else -> floatArrayOf(bx + u, by + y, bz + d)
                }
            }
            val rp0 = rot(p0); val rp1 = rot(p1); val rp2 = rot(p2); val rp3 = rot(p3)
            val ux = rp1[0] - rp0[0]; val uy = rp1[1] - rp0[1]; val uz = rp1[2] - rp0[2]
            val vx = rp3[0] - rp0[0]; val vy = rp3[1] - rp0[1]; val vz = rp3[2] - rp0[2]
            val cx = uy * vz - uz * vy
            val cy = uz * vx - ux * vz
            val cz = ux * vy - uy * vx
            val len = kotlin.math.sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-5f)
            emitDoubleSidedQuad(target, rp0, rp1, rp2, rp3, cx / len, cy / len, cz / len, argb, style, variant)
        }

        fun emitCrossXPlanes(
            target: MutableList<Quad>,
            bx: Float, by: Float, bz: Float,
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            argb: Int,
            style: Float,
            variant: String = "",
        ) {
            val inv = 0.70710677f
            // Diagonal blade 1: (x0, z0) -> (x1, z1)
            emitDoubleSidedQuad(
                target,
                floatArrayOf(bx + x0, by + y0, bz + z0),
                floatArrayOf(bx + x1, by + y0, bz + z1),
                floatArrayOf(bx + x1, by + y1, bz + z1),
                floatArrayOf(bx + x0, by + y1, bz + z0),
                -inv, 0f, inv, argb, style, variant,
            )
            // Diagonal blade 2: (x0, z1) -> (x1, z0)
            emitDoubleSidedQuad(
                target,
                floatArrayOf(bx + x0, by + y0, bz + z1),
                floatArrayOf(bx + x1, by + y0, bz + z0),
                floatArrayOf(bx + x1, by + y1, bz + z0),
                floatArrayOf(bx + x0, by + y1, bz + z1),
                inv, 0f, inv, argb, style, variant,
            )
        }

        val dirs = arrayOf(
            Triple(0, 1, 0),
            Triple(0, -1, 0),
            Triple(1, 0, 0),
            Triple(-1, 0, 0),
            Triple(0, 0, 1),
            Triple(0, 0, -1),
        )

        for (x in 0 until sx) {
            for (y in 0..clampedMaxY) {
                for (z in 0 until sz) {
                    val pIdx = grid.getPaletteIndex(x, y, z)
                    if (pIdx < 0) continue

                    val argb = grid.paletteColors[pIdx]
                    val isTrans = grid.paletteTranslucent[pIdx]
                    val shape = paletteShapes[pIdx]
                    val style = paletteStyles[pIdx]
                    val fullName = grid.paletteBlockNames.getOrNull(pIdx) ?: "minecraft:stone"
                    val name = fullName.substringAfter(':').lowercase()
                    val states = grid.paletteStates.getOrNull(pIdx) ?: emptyMap()
                    val target = if (isTrans) transQuads else opaqueQuads
                    val fx = x.toFloat(); val fy = y.toFloat(); val fz = z.toFloat()
                    val quadStart = target.size

                    when (shape) {
                        BlockShape.FULL_CUBE, BlockShape.DOUBLE_SLAB -> {
                            for (dir in 0 until 6) {
                                val (dx, dy, dz) = dirs[dir]
                                val nx = x + dx; val ny = y + dy; val nz = z + dz
                                val visible = if (isTrans) {
                                    !isFullOpaqueCube(nx, ny, nz) && !isNeighborSameTranslucent(nx, ny, nz, pIdx)
                                } else {
                                    !isFullOpaqueCube(nx, ny, nz)
                                }
                                if (visible) {
                                    val faceStyle = resolveFullCubeFaceStyle(dir, style, states)
                                    val faceColor = resolveFullCubeFaceColor(name, dir, argb)
                                    target.add(Quad(fx, fy, fz, fx + 1f, fy + 1f, fz + 1f, dir, faceColor, faceStyle))
                                }
                            }
                        }

                        BlockShape.SLAB -> {
                            val isTop = isTopHalf(states)
                            val y0 = if (isTop) 0.5f else 0f
                            val y1 = if (isTop) 1f else 0.5f
                            emitBox(target, fx, fy, fz, 0f, y0, 0f, 1f, y1, 1f, argb, style)
                        }

                        BlockShape.STAIRS -> {
                            val upsideDown = states["upside_down_bit"] == "1"
                            val baseY0 = if (upsideDown) 0.5f else 0f
                            val baseY1 = if (upsideDown) 1f else 0.5f
                            val stepY0 = if (upsideDown) 0f else 0.5f
                            val stepY1 = if (upsideDown) 0.5f else 1f
                            emitBox(target, fx, fy, fz, 0f, baseY0, 0f, 1f, baseY1, 1f, argb, style)
                            val dir = resolveStairOrCardinalDir(states)
                            when (dir) {
                                0 -> emitBox(target, fx, fy, fz, 0.5f, stepY0, 0f, 1f, stepY1, 1f, argb, style)
                                1 -> emitBox(target, fx, fy, fz, 0f, stepY0, 0f, 0.5f, stepY1, 1f, argb, style)
                                2 -> emitBox(target, fx, fy, fz, 0f, stepY0, 0.5f, 1f, stepY1, 1f, argb, style)
                                else -> emitBox(target, fx, fy, fz, 0f, stepY0, 0f, 1f, stepY1, 0.5f, argb, style)
                            }
                        }

                        BlockShape.TRAPDOOR -> {
                            val open = states["open_bit"] == "1"
                            val top = states["upside_down_bit"] == "1"
                            val dir = resolveHorizontalDir(states)
                            val t = 0.1875f
                            if (!open) {
                                val y0 = if (top) 1f - t else 0f
                                val y1 = if (top) 1f else t
                                emitBox(
                                    target, fx, fy, fz,
                                    0f, y0, 0f, 1f, y1, 1f,
                                    argb,
                                    topStyle = STYLE_DETAIL_FACE,
                                    sideStyle = style,
                                    bottomStyle = STYLE_DETAIL_FACE,
                                    xVariant = "solid_material",
                                    zVariant = "solid_material",
                                )
                            } else {
                                when (dir) {
                                    0 -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, t, 1f, 1f, argb, style, style, style, xStyle = STYLE_DETAIL_FACE, zStyle = style, topVariant = "solid_material", bottomVariant = "solid_material", zVariant = "solid_material")
                                    1 -> emitBox(target, fx, fy, fz, 1f - t, 0f, 0f, 1f, 1f, 1f, argb, style, style, style, xStyle = STYLE_DETAIL_FACE, zStyle = style, topVariant = "solid_material", bottomVariant = "solid_material", zVariant = "solid_material")
                                    2 -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, t, argb, style, style, style, xStyle = style, zStyle = STYLE_DETAIL_FACE, topVariant = "solid_material", bottomVariant = "solid_material", xVariant = "solid_material")
                                    else -> emitBox(target, fx, fy, fz, 0f, 0f, 1f - t, 1f, 1f, 1f, argb, style, style, style, xStyle = style, zStyle = STYLE_DETAIL_FACE, topVariant = "solid_material", bottomVariant = "solid_material", xVariant = "solid_material")
                                }
                            }
                        }

                        BlockShape.DOOR -> {
                            val open = states["open_bit"] == "1"
                            val hinge = states["door_hinge_bit"] == "1"
                            val isUpper = states["upper_block_bit"] == "1"
                            val openTurn = if (open) (if (hinge) 3 else 1) else 0
                            val dir = (resolveHorizontalDir(states) + openTurn) and 3
                            val t = 0.1875f
                            val faceVar = if (isUpper) "door_upper" else "door_lower"
                            when (dir) {
                                0 -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, t, 1f, 1f, argb, style, style, style, xStyle = STYLE_DETAIL_FACE, zStyle = style, topVariant = "solid_material", bottomVariant = "solid_material", xVariant = faceVar, zVariant = "solid_material")
                                1 -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, t, argb, style, style, style, xStyle = style, zStyle = STYLE_DETAIL_FACE, topVariant = "solid_material", bottomVariant = "solid_material", xVariant = "solid_material", zVariant = faceVar)
                                2 -> emitBox(target, fx, fy, fz, 1f - t, 0f, 0f, 1f, 1f, 1f, argb, style, style, style, xStyle = STYLE_DETAIL_FACE, zStyle = style, topVariant = "solid_material", bottomVariant = "solid_material", xVariant = faceVar, zVariant = "solid_material")
                                else -> emitBox(target, fx, fy, fz, 0f, 0f, 1f - t, 1f, 1f, 1f, argb, style, style, style, xStyle = style, zStyle = STYLE_DETAIL_FACE, topVariant = "solid_material", bottomVariant = "solid_material", xVariant = "solid_material", zVariant = faceVar)
                            }
                        }

                        BlockShape.SHELF -> {
                            val facing = resolveShelfFacing(states)
                            val backArgb = darkenArgb(argb, 0.72f)
                            // Wall backboard (0..2/16)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, 2f / 16f, facing, backArgb, STYLE_PLANKS)
                            // Top rim & bottom ledge (2/16..5/16)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 13f / 16f, 2f / 16f, 1f, 1f, 5f / 16f, facing, argb, STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 2f / 16f, 1f, 3f / 16f, 5f / 16f, facing, argb, STYLE_PLANKS)
                            // Left & right outer vertical rails
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 3f / 16f, 2f / 16f, 1.5f / 16f, 13f / 16f, 5f / 16f, facing, argb, STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 14.5f / 16f, 3f / 16f, 2f / 16f, 1f, 13f / 16f, 5f / 16f, facing, argb, STYLE_PLANKS)
                            // Two inner dividers creating 3 cubby compartments
                            emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, 3f / 16f, 2f / 16f, 6f / 16f, 13f / 16f, 5f / 16f, facing, argb, STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 10f / 16f, 3f / 16f, 2f / 16f, 11f / 16f, 13f / 16f, 5f / 16f, facing, argb, STYLE_PLANKS)
                        }

                        BlockShape.LANTERN -> {
                            val hanging = states["hanging"] == "1"
                            val isSoul = "soul" in name
                            val glowColor = if (isSoul) 0xFF47E5F5.toInt() else 0xFFFFB84D.toInt()
                            val ironColor = 0xFF393E46.toInt()
                            val yBase = if (hanging) 0.125f else 0f
                            // Main 6x7x6 lantern body with iron corner bars + glowing core
                            emitBox(
                                target, fx, fy, fz,
                                5f / 16f, yBase, 5f / 16f,
                                11f / 16f, yBase + 7f / 16f, 11f / 16f,
                                glowColor,
                                topStyle = STYLE_DETAIL_FACE,
                                sideStyle = STYLE_DETAIL_FACE,
                                bottomStyle = STYLE_DETAIL_FACE,
                                topVariant = "lantern_iron",
                                bottomVariant = "lantern_iron",
                                xVariant = "lantern_body",
                                zVariant = "lantern_body",
                            )
                            // Stepped iron cap 4x2x4
                            emitBox(
                                target, fx, fy, fz,
                                6f / 16f, yBase + 7f / 16f, 6f / 16f,
                                10f / 16f, yBase + 9f / 16f, 10f / 16f,
                                ironColor, STYLE_DETAIL_FACE,
                                topVariant = "lantern_iron", bottomVariant = "lantern_iron",
                                xVariant = "lantern_iron", zVariant = "lantern_iron",
                            )
                            // Top iron ring handle (present both standing and hanging in Minecraft)
                            val handleTop = if (hanging) 1f else yBase + 11.2f / 16f
                            emitBox(
                                target, fx, fy, fz,
                                7f / 16f, yBase + 9f / 16f, 7f / 16f,
                                9f / 16f, handleTop, 9f / 16f,
                                ironColor, STYLE_DETAIL_FACE,
                                topVariant = "lantern_iron", bottomVariant = "lantern_iron",
                                xVariant = "lantern_iron", zVariant = "lantern_iron",
                            )
                        }

                        BlockShape.TORCH -> {
                            val woodColor = 0xFF7D5933.toInt()
                            val flameColor = when {
                                "soul" in name -> 0xFF3CE8F5.toInt()
                                "redstone" in name -> 0xFFFF3B30.toInt()
                                else -> 0xFFFFC145.toInt()
                            }
                            val wallDir = states["torch_facing_direction"]?.lowercase() ?: "top"
                            if (wallDir in setOf("north", "south", "east", "west")) {
                                // torch_facing_direction points from wall INTO the block space; invert to locate wall face
                                val outFacing = when (wallDir) {
                                    "east" -> "west"
                                    "west" -> "east"
                                    "south" -> "north"
                                    else -> "south"
                                }
                                val tiltRad = Math.toRadians(22.5).toFloat()
                                emitTiltedRotatedBox(
                                    target, fx, fy, fz,
                                    7f / 16f, 3f / 16f, 0f,
                                    9f / 16f, 11f / 16f, 2f / 16f,
                                    pivotU = 8f / 16f, pivotY = 3f / 16f, pivotD = 0f,
                                    rotXRad = tiltRad, rotZRad = 0f,
                                    facing = outFacing,
                                    argb = woodColor, style = STYLE_DETAIL_FACE,
                                    variant = "torch_stick",
                                )
                                emitTiltedRotatedBox(
                                    target, fx, fy, fz,
                                    6.9f / 16f, 11f / 16f, -0.1f / 16f,
                                    9.1f / 16f, 13.4f / 16f, 2.1f / 16f,
                                    pivotU = 8f / 16f, pivotY = 3f / 16f, pivotD = 0f,
                                    rotXRad = tiltRad, rotZRad = 0f,
                                    facing = outFacing,
                                    argb = flameColor, style = STYLE_DETAIL_FACE,
                                    variant = "torch_head",
                                )
                            } else {
                                emitBox(
                                    target, fx, fy, fz,
                                    7f / 16f, 0f, 7f / 16f,
                                    9f / 16f, 8f / 16f, 9f / 16f,
                                    woodColor, STYLE_DETAIL_FACE,
                                    topVariant = "torch_stick", bottomVariant = "torch_stick",
                                    xVariant = "torch_stick", zVariant = "torch_stick",
                                )
                                emitBox(
                                    target, fx, fy, fz,
                                    6.9f / 16f, 8f / 16f, 6.9f / 16f,
                                    9.1f / 16f, 10.4f / 16f, 9.1f / 16f,
                                    flameColor, STYLE_DETAIL_FACE,
                                    topVariant = "torch_head", bottomVariant = "torch_head",
                                    xVariant = "torch_head", zVariant = "torch_head",
                                )
                            }
                        }

                        BlockShape.FENCE -> {
                            emitBox(target, fx, fy, fz, 6f / 16f, 0f, 6f / 16f, 10f / 16f, 1f, 10f / 16f, argb, style)
                            if (canConnectFenceOrWall(x + 1, y, z, BlockShape.FENCE)) {
                                emitBox(target, fx, fy, fz, 10f / 16f, 12f / 16f, 7f / 16f, 1f, 15f / 16f, 9f / 16f, argb, style)
                                emitBox(target, fx, fy, fz, 10f / 16f, 6f / 16f, 7f / 16f, 1f, 9f / 16f, 9f / 16f, argb, style)
                            }
                            if (canConnectFenceOrWall(x - 1, y, z, BlockShape.FENCE)) {
                                emitBox(target, fx, fy, fz, 0f, 12f / 16f, 7f / 16f, 6f / 16f, 15f / 16f, 9f / 16f, argb, style)
                                emitBox(target, fx, fy, fz, 0f, 6f / 16f, 7f / 16f, 6f / 16f, 9f / 16f, 9f / 16f, argb, style)
                            }
                            if (canConnectFenceOrWall(x, y, z + 1, BlockShape.FENCE)) {
                                emitBox(target, fx, fy, fz, 7f / 16f, 12f / 16f, 10f / 16f, 9f / 16f, 15f / 16f, 1f, argb, style)
                                emitBox(target, fx, fy, fz, 7f / 16f, 6f / 16f, 10f / 16f, 9f / 16f, 9f / 16f, 1f, argb, style)
                            }
                            if (canConnectFenceOrWall(x, y, z - 1, BlockShape.FENCE)) {
                                emitBox(target, fx, fy, fz, 7f / 16f, 12f / 16f, 0f, 9f / 16f, 15f / 16f, 6f / 16f, argb, style)
                                emitBox(target, fx, fy, fz, 7f / 16f, 6f / 16f, 0f, 9f / 16f, 9f / 16f, 6f / 16f, argb, style)
                            }
                        }

                        BlockShape.WALL -> {
                            val northType = states["wall_connection_type_north"]?.lowercase()
                            val southType = states["wall_connection_type_south"]?.lowercase()
                            val eastType = states["wall_connection_type_east"]?.lowercase()
                            val westType = states["wall_connection_type_west"]?.lowercase()

                            val hasAbove = (y + 1 <= clampedMaxY) && (grid.getPaletteIndex(x, y + 1, z) >= 0)
                            val cE = if (eastType != null) eastType != "none" else canConnectFenceOrWall(x + 1, y, z, BlockShape.WALL)
                            val cW = if (westType != null) westType != "none" else canConnectFenceOrWall(x - 1, y, z, BlockShape.WALL)
                            val cS = if (southType != null) southType != "none" else canConnectFenceOrWall(x, y, z + 1, BlockShape.WALL)
                            val cN = if (northType != null) northType != "none" else canConnectFenceOrWall(x, y, z - 1, BlockShape.WALL)

                            val hE = if (eastType == "tall" || (eastType == null && hasAbove)) 1f else 14f / 16f
                            val hW = if (westType == "tall" || (westType == null && hasAbove)) 1f else 14f / 16f
                            val hS = if (southType == "tall" || (southType == null && hasAbove)) 1f else 14f / 16f
                            val hN = if (northType == "tall" || (northType == null && hasAbove)) 1f else 14f / 16f

                            val isStraightEW = cE && cW && !cN && !cS
                            val isStraightNS = cN && cS && !cE && !cW
                            val postBit = states["wall_post_bit"]
                            val drawPost = when (postBit) {
                                "1" -> true
                                "0" -> false
                                else -> (!isStraightEW && !isStraightNS) || hasAbove
                            }

                            if (drawPost) {
                                emitBox(target, fx, fy, fz, 4f / 16f, 0f, 4f / 16f, 12f / 16f, 1f, 12f / 16f, argb, style)
                                if (cE) emitBox(target, fx, fy, fz, 12f / 16f, 0f, 5f / 16f, 1f, hE, 11f / 16f, argb, style)
                                if (cW) emitBox(target, fx, fy, fz, 0f, 0f, 5f / 16f, 4f / 16f, hW, 11f / 16f, argb, style)
                                if (cS) emitBox(target, fx, fy, fz, 5f / 16f, 0f, 12f / 16f, 11f / 16f, hS, 1f, argb, style)
                                if (cN) emitBox(target, fx, fy, fz, 5f / 16f, 0f, 0f, 11f / 16f, hN, 4f / 16f, argb, style)
                            } else if (isStraightEW) {
                                emitBox(target, fx, fy, fz, 0f, 0f, 5f / 16f, 1f, minOf(hE, hW), 11f / 16f, argb, style)
                            } else if (isStraightNS) {
                                emitBox(target, fx, fy, fz, 5f / 16f, 0f, 0f, 11f / 16f, minOf(hN, hS), 1f, argb, style)
                            } else {
                                if (cE) emitBox(target, fx, fy, fz, 5f / 16f, 0f, 5f / 16f, 1f, hE, 11f / 16f, argb, style)
                                if (cW) emitBox(target, fx, fy, fz, 0f, 0f, 5f / 16f, 11f / 16f, hW, 11f / 16f, argb, style)
                                if (cS) emitBox(target, fx, fy, fz, 5f / 16f, 0f, 5f / 16f, 11f / 16f, hS, 1f, argb, style)
                                if (cN) emitBox(target, fx, fy, fz, 5f / 16f, 0f, 0f, 11f / 16f, hN, 11f / 16f, argb, style)
                            }
                        }

                        BlockShape.PANE -> {
                            val isIronBars = "iron_bars" in name
                            val cE = canConnectFenceOrWall(x + 1, y, z, BlockShape.PANE)
                            val cW = canConnectFenceOrWall(x - 1, y, z, BlockShape.PANE)
                            val cS = canConnectFenceOrWall(x, y, z + 1, BlockShape.PANE)
                            val cN = canConnectFenceOrWall(x, y, z - 1, BlockShape.PANE)
                            if (isIronBars) {
                                val isStraightEW = cE && cW && !cN && !cS
                                val isStraightNS = cN && cS && !cE && !cW
                                val hasAny = cE || cW || cS || cN
                                when {
                                    isStraightEW -> emitRotatedDoubleSidedQuad(
                                        target, fx, fy, fz,
                                        floatArrayOf(0f, 0f, 8f / 16f),
                                        floatArrayOf(1f, 0f, 8f / 16f),
                                        floatArrayOf(1f, 1f, 8f / 16f),
                                        floatArrayOf(0f, 1f, 8f / 16f),
                                        "south", argb, STYLE_DETAIL_FACE, "bars",
                                    )
                                    isStraightNS -> emitRotatedDoubleSidedQuad(
                                        target, fx, fy, fz,
                                        floatArrayOf(8f / 16f, 0f, 0f),
                                        floatArrayOf(8f / 16f, 0f, 1f),
                                        floatArrayOf(8f / 16f, 1f, 1f),
                                        floatArrayOf(8f / 16f, 1f, 0f),
                                        "south", argb, STYLE_DETAIL_FACE, "bars",
                                    )
                                    !hasAny -> emitCrossXPlanes(
                                        target, fx, fy, fz,
                                        4f / 16f, 0f, 4f / 16f, 12f / 16f, 1f, 12f / 16f,
                                        argb, STYLE_DETAIL_FACE, "bars_half",
                                    )
                                    else -> {
                                        emitBox(target, fx, fy, fz, 7.2f / 16f, 0f, 7.2f / 16f, 8.8f / 16f, 1f, 8.8f / 16f, argb, STYLE_METAL)
                                        if (cE) emitRotatedDoubleSidedQuad(target, fx, fy, fz, floatArrayOf(8f / 16f, 0f, 8f / 16f), floatArrayOf(1f, 0f, 8f / 16f), floatArrayOf(1f, 1f, 8f / 16f), floatArrayOf(8f / 16f, 1f, 8f / 16f), "south", argb, STYLE_DETAIL_FACE, "bars_half")
                                        if (cW) emitRotatedDoubleSidedQuad(target, fx, fy, fz, floatArrayOf(0f, 0f, 8f / 16f), floatArrayOf(8f / 16f, 0f, 8f / 16f), floatArrayOf(8f / 16f, 1f, 8f / 16f), floatArrayOf(0f, 1f, 8f / 16f), "south", argb, STYLE_DETAIL_FACE, "bars_half")
                                        if (cS) emitRotatedDoubleSidedQuad(target, fx, fy, fz, floatArrayOf(8f / 16f, 0f, 8f / 16f), floatArrayOf(8f / 16f, 0f, 1f), floatArrayOf(8f / 16f, 1f, 1f), floatArrayOf(8f / 16f, 1f, 8f / 16f), "south", argb, STYLE_DETAIL_FACE, "bars_half")
                                        if (cN) emitRotatedDoubleSidedQuad(target, fx, fy, fz, floatArrayOf(8f / 16f, 0f, 0f), floatArrayOf(8f / 16f, 0f, 8f / 16f), floatArrayOf(8f / 16f, 1f, 8f / 16f), floatArrayOf(8f / 16f, 1f, 0f), "south", argb, STYLE_DETAIL_FACE, "bars_half")
                                    }
                                }
                            } else {
                                fun isGlassPaneAt(nx: Int, ny: Int, nz: Int): Boolean {
                                    if (nx < 0 || nx >= sx || ny < 0 || ny > clampedMaxY || nz < 0 || nz >= sz) return false
                                    val np = grid.getPaletteIndex(nx, ny, nz)
                                    if (np < 0 || paletteShapes[np] != BlockShape.PANE) return false
                                    val nName = (grid.paletteBlockNames.getOrNull(np) ?: "").lowercase()
                                    return "iron_bars" !in nName
                                }
                                val cullTop = isFullOpaqueCube(x, y + 1, z) || isGlassPaneAt(x, y + 1, z)
                                val cullBot = isFullOpaqueCube(x, y - 1, z) || isGlassPaneAt(x, y - 1, z)

                                fun emitGlassSliceFace(
                                    dir: Int,
                                    c0: FloatArray,
                                    c1: FloatArray,
                                    c2: FloatArray,
                                    c3: FloatArray,
                                    u0: Float,
                                    u1: Float,
                                    faceVariant: String,
                                    rotateUv90: Boolean = false,
                                ) {
                                    val uvQuad = if (rotateUv90) {
                                        arrayOf(
                                            floatArrayOf(0f, u0),
                                            floatArrayOf(0f, u1),
                                            floatArrayOf(1f, u1),
                                            floatArrayOf(1f, u0),
                                        )
                                    } else {
                                        arrayOf(
                                            floatArrayOf(u0, 0f),
                                            floatArrayOf(u1, 0f),
                                            floatArrayOf(u1, 1f),
                                            floatArrayOf(u0, 1f),
                                        )
                                    }
                                    target.add(
                                        Quad(
                                            c0[0], c0[1], c0[2], c2[0], c2[1], c2[2], dir, argb, STYLE_GLASS,
                                            customCorners = arrayOf(c0, c1, c2, c3),
                                            tileVariant = faceVariant,
                                            customUvs = uvQuad,
                                        )
                                    )
                                }

                                fun emitGlassBox(
                                    minX: Float, minZ: Float, maxX: Float, maxZ: Float,
                                    hideTop: Boolean, hideBot: Boolean,
                                    hidePosX: Boolean, hideNegX: Boolean,
                                    hidePosZ: Boolean, hideNegZ: Boolean,
                                    uStartX: Float = 0f, uEndX: Float = 1f,
                                    uStartZ: Float = 0f, uEndZ: Float = 1f,
                                ) {
                                    val x0 = fx + minX; val x1 = fx + maxX
                                    val y0 = fy; val y1 = fy + 1f
                                    val z0 = fz + minZ; val z1 = fz + maxZ
                                    val isEwThin = (maxZ - minZ) <= 0.16f && (maxX - minX) > (maxZ - minZ) + 0.01f
                                    if (!hideTop) {
                                        emitGlassSliceFace(
                                            0,
                                            floatArrayOf(x0, y1, z1), floatArrayOf(x1, y1, z1),
                                            floatArrayOf(x1, y1, z0), floatArrayOf(x0, y1, z0),
                                            if (isEwThin) uStartX else 0f,
                                            if (isEwThin) uEndX else 1f,
                                            "pane_edge",
                                            rotateUv90 = isEwThin,
                                        )
                                    }
                                    if (!hideBot) {
                                        emitGlassSliceFace(
                                            1,
                                            floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0),
                                            floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1),
                                            if (isEwThin) uStartX else 0f,
                                            if (isEwThin) uEndX else 1f,
                                            "pane_edge",
                                            rotateUv90 = isEwThin,
                                        )
                                    }
                                    val xFaceVariant = if ((maxZ - minZ) <= 0.16f) "pane_edge" else ""
                                    val zFaceVariant = if ((maxX - minX) <= 0.16f) "pane_edge" else ""
                                    if (!hidePosX) {
                                        emitGlassSliceFace(
                                            2,
                                            floatArrayOf(x1, y0, z1), floatArrayOf(x1, y0, z0),
                                            floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1),
                                            if (xFaceVariant.isEmpty()) uStartZ else 0f,
                                            if (xFaceVariant.isEmpty()) uEndZ else 1f,
                                            xFaceVariant,
                                        )
                                    }
                                    if (!hideNegX) {
                                        emitGlassSliceFace(
                                            3,
                                            floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1),
                                            floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0),
                                            if (xFaceVariant.isEmpty()) uStartZ else 0f,
                                            if (xFaceVariant.isEmpty()) uEndZ else 1f,
                                            xFaceVariant,
                                        )
                                    }
                                    if (!hidePosZ) {
                                        emitGlassSliceFace(
                                            4,
                                            floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1),
                                            floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1),
                                            if (zFaceVariant.isEmpty()) uStartX else 0f,
                                            if (zFaceVariant.isEmpty()) uEndX else 1f,
                                            zFaceVariant,
                                        )
                                    }
                                    if (!hideNegZ) {
                                        emitGlassSliceFace(
                                            5,
                                            floatArrayOf(x1, y0, z0), floatArrayOf(x0, y0, z0),
                                            floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0),
                                            if (zFaceVariant.isEmpty()) uStartX else 0f,
                                            if (zFaceVariant.isEmpty()) uEndX else 1f,
                                            zFaceVariant,
                                        )
                                    }
                                }

                                val p0 = 7f / 16f
                                val p1 = 9f / 16f
                                when {
                                    cE && cW && !cN && !cS -> {
                                        // Continuous E-W pane blade
                                        emitGlassBox(
                                            0f, p0, 1f, p1,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = true, hideNegX = true,
                                            hidePosZ = false, hideNegZ = false,
                                            uStartX = 0f, uEndX = 1f,
                                        )
                                    }
                                    cN && cS && !cE && !cW -> {
                                        // Continuous N-S pane blade
                                        emitGlassBox(
                                            p0, 0f, p1, 1f,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = false, hideNegX = false,
                                            hidePosZ = true, hideNegZ = true,
                                            uStartZ = 0f, uEndZ = 1f,
                                        )
                                    }
                                    cE && !cW && !cN && !cS -> {
                                        emitGlassBox(
                                            p0, p0, 1f, p1,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = true, hideNegX = false,
                                            hidePosZ = false, hideNegZ = false,
                                            uStartX = p0, uEndX = 1f,
                                        )
                                    }
                                    cW && !cE && !cN && !cS -> {
                                        emitGlassBox(
                                            0f, p0, p1, p1,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = false, hideNegX = true,
                                            hidePosZ = false, hideNegZ = false,
                                            uStartX = 0f, uEndX = p1,
                                        )
                                    }
                                    cS && !cN && !cE && !cW -> {
                                        emitGlassBox(
                                            p0, p0, p1, 1f,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = false, hideNegX = false,
                                            hidePosZ = true, hideNegZ = false,
                                            uStartZ = p0, uEndZ = 1f,
                                        )
                                    }
                                    cN && !cS && !cE && !cW -> {
                                        emitGlassBox(
                                            p0, 0f, p1, p1,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = false, hideNegX = false,
                                            hidePosZ = false, hideNegZ = true,
                                            uStartZ = 0f, uEndZ = p1,
                                        )
                                    }
                                    !cE && !cW && !cN && !cS -> {
                                        // Isolated 2x2 vertical glass rod matching Minecraft Java/Bedrock
                                        emitGlassBox(
                                            p0, p0, p1, p1,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = false, hideNegX = false,
                                            hidePosZ = false, hideNegZ = false,
                                        )
                                    }
                                    else -> {
                                        // Corner / T-junction / Cross with zero internal overlap faces
                                        emitGlassBox(
                                            p0, p0, p1, p1,
                                            hideTop = cullTop, hideBot = cullBot,
                                            hidePosX = cE, hideNegX = cW,
                                            hidePosZ = cS, hideNegZ = cN,
                                        )
                                        if (cE) emitGlassBox(p1, p0, 1f, p1, cullTop, cullBot, true, true, false, false, uStartX = p1, uEndX = 1f)
                                        if (cW) emitGlassBox(0f, p0, p0, p1, cullTop, cullBot, true, true, false, false, uStartX = 0f, uEndX = p0)
                                        if (cS) emitGlassBox(p0, p1, p1, 1f, cullTop, cullBot, false, false, true, true, uStartZ = p1, uEndZ = 1f)
                                        if (cN) emitGlassBox(p0, 0f, p1, p0, cullTop, cullBot, false, false, true, true, uStartZ = 0f, uEndZ = p0)
                                    }
                                }
                            }
                        }

                        BlockShape.FENCE_GATE -> {
                            val facing = resolveCardinalFacing(states)
                            val open = states["open_bit"] == "1"
                            fun isWallNeighbor(nx: Int, ny: Int, nz: Int): Boolean {
                                if (nx < 0 || nx >= sx || ny < 0 || ny > clampedMaxY || nz < 0 || nz >= sz) return false
                                val np = grid.getPaletteIndex(nx, ny, nz)
                                return np >= 0 && paletteShapes[np] == BlockShape.WALL
                            }
                            val connectedWall = if (facing == "north" || facing == "south") {
                                isWallNeighbor(x - 1, y, z) || isWallNeighbor(x + 1, y, z)
                            } else {
                                isWallNeighbor(x, y, z - 1) || isWallNeighbor(x, y, z + 1)
                            }
                            val inWall = states["in_wall_bit"] == "1" || (states["in_wall_bit"] != "0" && connectedWall)
                            val yOff = if (inWall) -3f / 16f else 0f

                            // 2 outer gate posts
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 5f / 16f + yOff, 7f / 16f, 2f / 16f, 1f + yOff, 9f / 16f, facing, argb, style)
                            emitRotatedShelfBox(target, fx, fy, fz, 14f / 16f, 5f / 16f + yOff, 7f / 16f, 1f, 1f + yOff, 9f / 16f, facing, argb, style)
                            if (!open) {
                                // Upper rail, lower rail, and middle join stile leaving 2 rectangular openings
                                emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 12f / 16f + yOff, 7f / 16f, 14f / 16f, 15f / 16f + yOff, 9f / 16f, facing, argb, style)
                                emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 6f / 16f + yOff, 7f / 16f, 14f / 16f, 9f / 16f + yOff, 9f / 16f, facing, argb, style)
                                emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 9f / 16f + yOff, 7f / 16f, 10f / 16f, 12f / 16f + yOff, 9f / 16f, facing, argb, style)
                            } else {
                                // Left swung-open gate leaf (90 deg)
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 12f / 16f + yOff, 9f / 16f, 2f / 16f, 15f / 16f + yOff, 15f / 16f, facing, argb, style)
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 6f / 16f + yOff, 9f / 16f, 2f / 16f, 9f / 16f + yOff, 15f / 16f, facing, argb, style)
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 9f / 16f + yOff, 13f / 16f, 2f / 16f, 12f / 16f + yOff, 15f / 16f, facing, argb, style)
                                // Right swung-open gate leaf (90 deg)
                                emitRotatedShelfBox(target, fx, fy, fz, 14f / 16f, 12f / 16f + yOff, 9f / 16f, 1f, 15f / 16f + yOff, 15f / 16f, facing, argb, style)
                                emitRotatedShelfBox(target, fx, fy, fz, 14f / 16f, 6f / 16f + yOff, 9f / 16f, 1f, 9f / 16f + yOff, 15f / 16f, facing, argb, style)
                                emitRotatedShelfBox(target, fx, fy, fz, 14f / 16f, 9f / 16f + yOff, 13f / 16f, 1f, 12f / 16f + yOff, 15f / 16f, facing, argb, style)
                            }
                        }

                        BlockShape.CARPET -> {
                            val h = when {
                                "snow" in name -> (((states["height"]?.toIntOrNull() ?: 0) + 1) * 2f / 16f).coerceIn(2f / 16f, 1f)
                                "redstone_wire" in name -> 0.5f / 16f
                                else -> 1f / 16f
                            }
                            if ("rail" in name) {
                                val railDir = states["rail_direction"]?.toIntOrNull() ?: 0
                                val metal = 0xFF9EA6B0.toInt()
                                val tie = 0xFF7D5933.toInt()
                                when (railDir) {
                                    6, 7, 8, 9 -> {
                                        val cornerFacing = when (railDir) {
                                            6 -> "south" // South-East
                                            7 -> "west"  // South-West
                                            8 -> "north" // North-West
                                            else -> "east" // North-East
                                        }
                                        emitRotatedShelfBox(target, fx, fy, fz, 11f / 16f, 0f, 3f / 16f, 13f / 16f, 1f / 16f, 1f, cornerFacing, metal, STYLE_METAL_PART)
                                        emitRotatedShelfBox(target, fx, fy, fz, 3f / 16f, 0f, 11f / 16f, 1f, 1f / 16f, 13f / 16f, cornerFacing, metal, STYLE_METAL_PART)
                                        emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 0f, 4f / 16f, 14f / 16f, 0.5f / 16f, 6f / 16f, cornerFacing, tie, STYLE_PLANKS)
                                        emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 0f, 10f / 16f, 12f / 16f, 0.5f / 16f, 12f / 16f, cornerFacing, tie, STYLE_PLANKS)
                                    }
                                    else -> {
                                        val railFacing = if (railDir == 1 || railDir == 2 || railDir == 3) "east" else "south"
                                        emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 0f, 0f, 4f / 16f, 1f / 16f, 1f, railFacing, metal, STYLE_METAL_PART)
                                        emitRotatedShelfBox(target, fx, fy, fz, 12f / 16f, 0f, 0f, 14f / 16f, 1f / 16f, 1f, railFacing, metal, STYLE_METAL_PART)
                                        emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 0f, 3f / 16f, 15f / 16f, 0.5f / 16f, 5f / 16f, railFacing, tie, STYLE_PLANKS)
                                        emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 0f, 11f / 16f, 15f / 16f, 0.5f / 16f, 13f / 16f, railFacing, tie, STYLE_PLANKS)
                                    }
                                }
                            } else if ("redstone_wire" in name) {
                                emitBox(target, fx, fy, fz, 6.5f / 16f, 0f, 0f, 9.5f / 16f, h, 1f, 0xFFD91E18.toInt(), STYLE_GLOW)
                                emitBox(target, fx, fy, fz, 0f, 0f, 6.5f / 16f, 1f, h, 9.5f / 16f, 0xFFD91E18.toInt(), STYLE_GLOW)
                            } else {
                                emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, h, 1f, argb, style)
                            }
                        }

                        BlockShape.BUTTON -> {
                            val face = states["facing_direction"]?.toIntOrNull() ?: 1
                            when (face) {
                                0 -> emitBox(target, fx, fy, fz, 5f / 16f, 14f / 16f, 6f / 16f, 11f / 16f, 1f, 10f / 16f, argb, style)
                                2 -> emitBox(target, fx, fy, fz, 5f / 16f, 6f / 16f, 14f / 16f, 11f / 16f, 10f / 16f, 1f, argb, style)
                                3 -> emitBox(target, fx, fy, fz, 5f / 16f, 6f / 16f, 0f, 11f / 16f, 10f / 16f, 2f / 16f, argb, style)
                                4 -> emitBox(target, fx, fy, fz, 14f / 16f, 6f / 16f, 5f / 16f, 1f, 10f / 16f, 11f / 16f, argb, style)
                                5 -> emitBox(target, fx, fy, fz, 0f, 6f / 16f, 5f / 16f, 2f / 16f, 10f / 16f, 11f / 16f, argb, style)
                                else -> emitBox(target, fx, fy, fz, 5f / 16f, 0f, 6f / 16f, 11f / 16f, 2f / 16f, 10f / 16f, argb, style)
                            }
                        }

                        BlockShape.CHEST -> {
                            val facing = resolveCardinalFacing(states)
                            emitRotatedShelfBox(
                                target, fx, fy, fz,
                                1f / 16f, 0f, 1f / 16f, 15f / 16f, 14f / 16f, 15f / 16f,
                                facing, argb, STYLE_CHEST,
                                frontVariant = "chest_front",
                                backVariant = "chest_side",
                                sideVariant = "chest_side",
                                topVariant = "chest_top",
                                bottomVariant = "chest_top",
                            )
                            emitRotatedShelfBox(
                                target, fx, fy, fz,
                                7f / 16f, 7f / 16f, 15f / 16f, 9f / 16f, 11f / 16f, 1f,
                                facing, 0xFFD9DCE0.toInt(), STYLE_DETAIL_FACE,
                                frontVariant = "metal_latch", backVariant = "metal_latch",
                                sideVariant = "metal_latch", topVariant = "metal_latch", bottomVariant = "metal_latch",
                            )
                        }

                        BlockShape.BED -> {
                            val facing = resolveCardinalFacing(states)
                            val isHead = states["head_piece_bit"] != "0"
                            val legWood = 0xFF9C7847.toInt()
                            // Wooden bed frame base (y=3..4.5/16) across full block
                            emitRotatedShelfBox(
                                target, fx, fy, fz,
                                0f, 3f / 16f, 0f, 1f, 4.5f / 16f, 1f,
                                facing, legWood, STYLE_PLANKS,
                                frontVariant = "oak_planks", backVariant = "oak_planks",
                                sideVariant = "oak_planks", topVariant = "oak_planks", bottomVariant = "oak_planks",
                            )
                            if (isHead) {
                                // Colored blanket front section + white quilted pillow end (d=10..16/16)
                                emitRotatedShelfBox(
                                    target, fx, fy, fz,
                                    0f, 4.5f / 16f, 0f, 1f, 9f / 16f, 10f / 16f,
                                    facing, argb, STYLE_DETAIL_FACE,
                                    frontVariant = "bed_blanket", backVariant = "bed_blanket",
                                    sideVariant = "bed_blanket", topVariant = "bed_blanket", bottomVariant = "oak_planks",
                                )
                                emitRotatedShelfBox(
                                    target, fx, fy, fz,
                                    0f, 4.5f / 16f, 10f / 16f, 1f, 9.2f / 16f, 1f,
                                    facing, 0xFFF4F6F8.toInt(), STYLE_DETAIL_FACE,
                                    frontVariant = "bed_pillow", backVariant = "bed_pillow",
                                    sideVariant = "bed_pillow", topVariant = "bed_pillow", bottomVariant = "oak_planks",
                                )
                                // Head-end chunky 3x3x3 corner legs
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 13f / 16f, 3f / 16f, 3f / 16f, 1f, facing, legWood, STYLE_PLANKS, frontVariant = "oak_planks", backVariant = "oak_planks", sideVariant = "oak_planks", topVariant = "oak_planks", bottomVariant = "oak_planks")
                                emitRotatedShelfBox(target, fx, fy, fz, 13f / 16f, 0f, 13f / 16f, 1f, 3f / 16f, 1f, facing, legWood, STYLE_PLANKS, frontVariant = "oak_planks", backVariant = "oak_planks", sideVariant = "oak_planks", topVariant = "oak_planks", bottomVariant = "oak_planks")
                            } else {
                                // Foot-piece blanket + foot-end chunky 3x3x3 corner legs
                                emitRotatedShelfBox(
                                    target, fx, fy, fz,
                                    0f, 4.5f / 16f, 0f, 1f, 9f / 16f, 1f,
                                    facing, argb, STYLE_DETAIL_FACE,
                                    frontVariant = "bed_blanket", backVariant = "bed_blanket",
                                    sideVariant = "bed_blanket", topVariant = "bed_blanket", bottomVariant = "oak_planks",
                                )
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 0f, 3f / 16f, 3f / 16f, 3f / 16f, facing, legWood, STYLE_PLANKS, frontVariant = "oak_planks", backVariant = "oak_planks", sideVariant = "oak_planks", topVariant = "oak_planks", bottomVariant = "oak_planks")
                                emitRotatedShelfBox(target, fx, fy, fz, 13f / 16f, 0f, 0f, 1f, 3f / 16f, 3f / 16f, facing, legWood, STYLE_PLANKS, frontVariant = "oak_planks", backVariant = "oak_planks", sideVariant = "oak_planks", topVariant = "oak_planks", bottomVariant = "oak_planks")
                            }
                        }

                        BlockShape.CHAIN -> {
                            val axis = states["pillar_axis"] ?: "y"
                            val metal = 0xFF333B48.toInt()
                            when (axis) {
                                "x" -> emitBox(target, fx, fy, fz, 0f, 6.5f / 16f, 6.5f / 16f, 1f, 9.5f / 16f, 9.5f / 16f, metal, STYLE_METAL)
                                "z" -> emitBox(target, fx, fy, fz, 6.5f / 16f, 6.5f / 16f, 0f, 9.5f / 16f, 9.5f / 16f, 1f, metal, STYLE_METAL)
                                else -> emitBox(target, fx, fy, fz, 6.5f / 16f, 0f, 6.5f / 16f, 9.5f / 16f, 1f, 9.5f / 16f, metal, STYLE_METAL)
                            }
                        }

                        BlockShape.ROD -> {
                            val rodColor = if ("end_rod" in name) 0xFFF3EFE6.toInt() else argb
                            val rodStyle = if ("end_rod" in name) STYLE_GLOW else STYLE_METAL_PART
                            val facing = resolveSixWayFacing(states, defaultFacing = "up")
                            when (facing) {
                                "down" -> {
                                    emitBox(target, fx, fy, fz, 6f / 16f, 14f / 16f, 6f / 16f, 10f / 16f, 1f, 10f / 16f, 0xFF6B6B72.toInt(), STYLE_METAL_PART)
                                    emitBox(target, fx, fy, fz, 7f / 16f, 0f, 7f / 16f, 9f / 16f, 14f / 16f, 9f / 16f, rodColor, rodStyle)
                                }
                                "north", "south", "east", "west" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 6f / 16f, 0f, 10f / 16f, 10f / 16f, 2f / 16f, facing, 0xFF6B6B72.toInt(), STYLE_METAL_PART)
                                    emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 7f / 16f, 2f / 16f, 9f / 16f, 9f / 16f, 1f, facing, rodColor, rodStyle)
                                }
                                else -> { // up
                                    emitBox(target, fx, fy, fz, 6f / 16f, 0f, 6f / 16f, 10f / 16f, 2f / 16f, 10f / 16f, 0xFF6B6B72.toInt(), STYLE_METAL_PART)
                                    emitBox(target, fx, fy, fz, 7f / 16f, 2f / 16f, 7f / 16f, 9f / 16f, 1f, 9f / 16f, rodColor, rodStyle)
                                }
                            }
                        }

                        BlockShape.LADDER -> {
                            val facing = resolveCardinalFacing(states)
                            val t = 1.5f / 16f
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, t, facing, argb, STYLE_PLANKS)
                        }

                        BlockShape.CAMPFIRE -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 1f / 16f, 1f, 4f / 16f, 5f / 16f, 0xFF6B4C2E.toInt(), STYLE_LOG_SIDE)
                            emitBox(target, fx, fy, fz, 0f, 0f, 11f / 16f, 1f, 4f / 16f, 15f / 16f, 0xFF6B4C2E.toInt(), STYLE_LOG_SIDE)
                            emitBox(target, fx, fy, fz, 1f / 16f, 2f / 16f, 0f, 5f / 16f, 6f / 16f, 1f, 0xFF6B4C2E.toInt(), STYLE_LOG_SIDE)
                            emitBox(target, fx, fy, fz, 11f / 16f, 2f / 16f, 0f, 15f / 16f, 6f / 16f, 1f, 0xFF6B4C2E.toInt(), STYLE_LOG_SIDE)
                            val fireColor = if ("soul" in name) 0xFF47E5F5.toInt() else 0xFFFF9526.toInt()
                            emitBox(target, fx, fy, fz, 5f / 16f, 2f / 16f, 5f / 16f, 11f / 16f, 9f / 16f, 11f / 16f, fireColor, STYLE_GLOW)
                        }

                        BlockShape.ANVIL -> {
                            val facing = resolveCardinalFacing(states)
                            val iron = 0xFF3E424A.toInt()
                            emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 0f, 2f / 16f, 14f / 16f, 4f / 16f, 14f / 16f, facing, iron, STYLE_METAL)
                            emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 5f / 16f, 12f / 16f, 10f / 16f, 11f / 16f, facing, iron, STYLE_METAL)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 10f / 16f, 3f / 16f, 1f, 1f, 13f / 16f, facing, iron, STYLE_METAL)
                        }

                        BlockShape.CAULDRON -> {
                            val iron = 0xFF3D4048.toInt()
                            emitBox(target, fx, fy, fz, 0f, 3f / 16f, 0f, 1f, 4f / 16f, 1f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 0f, 4f / 16f, 0f, 2f / 16f, 1f, 1f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 14f / 16f, 4f / 16f, 0f, 1f, 1f, 1f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 2f / 16f, 4f / 16f, 0f, 14f / 16f, 1f, 2f / 16f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 2f / 16f, 4f / 16f, 14f / 16f, 14f / 16f, 1f, 1f, iron, STYLE_METAL)
                            // 4 corner legs
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 3f / 16f, 3f / 16f, 3f / 16f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 13f / 16f, 0f, 0f, 1f, 3f / 16f, 3f / 16f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 0f, 0f, 13f / 16f, 3f / 16f, 3f / 16f, 1f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 13f / 16f, 0f, 13f / 16f, 1f, 3f / 16f, 1f, iron, STYLE_METAL)
                        }

                        BlockShape.HOPPER -> {
                            val facing = resolveSixWayFacing(states, defaultFacing = "down")
                            val iron = 0xFF474A52.toInt()
                            emitBox(target, fx, fy, fz, 0f, 10f / 16f, 0f, 1f, 1f, 1f, iron, STYLE_METAL)
                            emitBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 4f / 16f, 12f / 16f, 10f / 16f, 12f / 16f, iron, STYLE_METAL)
                            if (facing == "down" || facing == "up") {
                                emitBox(target, fx, fy, fz, 6f / 16f, 0f, 6f / 16f, 10f / 16f, 4f / 16f, 10f / 16f, iron, STYLE_METAL)
                            } else {
                                emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 4f / 16f, 12f / 16f, 10f / 16f, 8f / 16f, 1f, facing, iron, STYLE_METAL)
                            }
                        }

                        BlockShape.GRINDSTONE -> {
                            val facing = resolveCardinalFacing(states)
                            val attach = states["attachment"]?.lowercase() ?: "standing"
                            val wood = 0xFF6B4E2E.toInt()
                            val wheel = 0xFF93969A.toInt()
                            when (attach) {
                                "hanging" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 6f / 16f, 6f / 16f, 4f / 16f, 1f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 12f / 16f, 6f / 16f, 6f / 16f, 14f / 16f, 1f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 0f, 2f / 16f, 12f / 16f, 12f / 16f, 14f / 16f, facing, wheel, STYLE_NOISE)
                                }
                                "side", "multiple" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 6f / 16f, 0f, 4f / 16f, 10f / 16f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 12f / 16f, 6f / 16f, 0f, 14f / 16f, 10f / 16f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 2f / 16f, 4f / 16f, 12f / 16f, 14f / 16f, 1f, facing, wheel, STYLE_NOISE)
                                }
                                else -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 0f, 6f / 16f, 4f / 16f, 10f / 16f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 12f / 16f, 0f, 6f / 16f, 14f / 16f, 10f / 16f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 2f / 16f, 12f / 16f, 1f, 14f / 16f, facing, wheel, STYLE_NOISE)
                                }
                            }
                        }

                        BlockShape.STONECUTTER -> {
                            val facing = resolveCardinalFacing(states)
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 9f / 16f, 1f, 0xFF848688.toInt(), STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 9f / 16f, 7.5f / 16f, 15f / 16f, 15f / 16f, 8.5f / 16f, facing, 0xFFD0D4D8.toInt(), STYLE_METAL_PART)
                        }

                        BlockShape.LECTERN -> {
                            val facing = resolveCardinalFacing(states)
                            val oak = 0xFFA2824E.toInt()
                            val desk = 0xFF8D6E3E.toInt()
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 2f / 16f, 1f, oak, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 4f / 16f, 2f / 16f, 4f / 16f, 12f / 16f, 12f / 16f, 12f / 16f, oak, STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 12f / 16f, 8f / 16f, 1f, 14f / 16f, 1f, facing, desk, STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 13f / 16f, 0f, 1f, 15.5f / 16f, 9f / 16f, facing, desk, STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 14.5f / 16f, 2f / 16f, 14f / 16f, 16f / 16f, 13f / 16f, facing, 0xFFF3EFE2.toInt(), STYLE_NOISE)
                        }

                        BlockShape.BREWING_STAND -> {
                            val pad = 0xFF6B6B6B.toInt()
                            val arm = 0xFF3E3A38.toInt()
                            // 3 separate corner base pads matching Vanilla Bedrock
                            emitBox(target, fx, fy, fz, 1f / 16f, 0f, 9f / 16f, 7f / 16f, 2f / 16f, 15f / 16f, pad, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 9f / 16f, 0f, 9f / 16f, 15f / 16f, 2f / 16f, 15f / 16f, pad, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 5f / 16f, 0f, 1f / 16f, 11f / 16f, 2f / 16f, 7f / 16f, pad, STYLE_NOISE)
                            // Central golden blaze rod
                            emitBox(target, fx, fy, fz, 7f / 16f, 0f, 7f / 16f, 9f / 16f, 14f / 16f, 9f / 16f, 0xFFF2B63D.toInt(), STYLE_GLOW)
                            // Dark iron holder arms + bottle hooks extending toward the 3 pads
                            emitBox(target, fx, fy, fz, 2f / 16f, 10.5f / 16f, 10f / 16f, 14f / 16f, 12f / 16f, 11.5f / 16f, arm, STYLE_METAL_PART)
                            emitBox(target, fx, fy, fz, 7.2f / 16f, 10.5f / 16f, 2f / 16f, 8.8f / 16f, 12f / 16f, 10f / 16f, arm, STYLE_METAL_PART)
                            emitBox(target, fx, fy, fz, 2f / 16f, 6.5f / 16f, 10.5f / 16f, 3.2f / 16f, 10.5f / 16f, 11.7f / 16f, arm, STYLE_METAL_PART)
                            emitBox(target, fx, fy, fz, 12.8f / 16f, 6.5f / 16f, 10.5f / 16f, 14f / 16f, 10.5f / 16f, 11.7f / 16f, arm, STYLE_METAL_PART)
                            emitBox(target, fx, fy, fz, 7.4f / 16f, 6.5f / 16f, 2f / 16f, 8.6f / 16f, 10.5f / 16f, 3.2f / 16f, arm, STYLE_METAL_PART)
                        }

                        BlockShape.BELL -> {
                            val facing = resolveCardinalFacing(states)
                            val attach = states["attachment"]?.lowercase() ?: "standing"
                            val wood = 0xFF7A5634.toInt()
                            val gold = 0xFFF6D03E.toInt()
                            when (attach) {
                                "hanging" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 13f / 16f, 6f / 16f, 10f / 16f, 1f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                }
                                "side", "multiple" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 13f / 16f, 0f, 9f / 16f, 15f / 16f, 11f / 16f, facing, wood, STYLE_PLANKS)
                                }
                                else -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 6f / 16f, 2f / 16f, 15f / 16f, 10f / 16f, facing, 0xFF6B6E74.toInt(), STYLE_NOISE)
                                    emitRotatedShelfBox(target, fx, fy, fz, 14f / 16f, 0f, 6f / 16f, 1f, 15f / 16f, 10f / 16f, facing, 0xFF6B6E74.toInt(), STYLE_NOISE)
                                    emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 13f / 16f, 6f / 16f, 15f / 16f, 15f / 16f, 10f / 16f, facing, wood, STYLE_PLANKS)
                                }
                            }
                            emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 4f / 16f, 12f / 16f, 13f / 16f, 12f / 16f, facing, gold, STYLE_METAL_PART)
                            emitRotatedShelfBox(target, fx, fy, fz, 3f / 16f, 2f / 16f, 3f / 16f, 13f / 16f, 4f / 16f, 13f / 16f, facing, gold, STYLE_METAL_PART)
                        }

                        BlockShape.ENCHANTING_TABLE -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 12f / 16f, 1f, 0xFF231836.toInt(), STYLE_BRICKS)
                            emitBox(target, fx, fy, fz, 5f / 16f, 13f / 16f, 4f / 16f, 11f / 16f, 15f / 16f, 12f / 16f, 0xFF9E2B2B.toInt(), STYLE_CHEST)
                        }

                        BlockShape.END_PORTAL_FRAME -> {
                            val facing = resolveCardinalFacing(states)
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 13f / 16f, 1f, 0xFF47695E.toInt(), STYLE_NOISE)
                            if (states["end_portal_eye_bit"] == "1") {
                                emitRotatedShelfBox(target, fx, fy, fz, 4f / 16f, 13f / 16f, 4f / 16f, 12f / 16f, 1f, 12f / 16f, facing, 0xFF56E39F.toInt(), STYLE_GLOW)
                            }
                        }

                        BlockShape.CAKE -> {
                            val bites = states["bite_counter"]?.toIntOrNull()?.coerceIn(0, 6) ?: 0
                            val xMin = (1f + bites * 2f) / 16f
                            emitBox(target, fx, fy, fz, xMin.coerceAtMost(13f / 16f), 0f, 1f / 16f, 15f / 16f, 8f / 16f, 15f / 16f, 0xFFF7EEDB.toInt(), STYLE_NOISE)
                        }

                        BlockShape.CANDLE_CAKE -> {
                            emitBox(
                                target, fx, fy, fz,
                                1f / 16f, 0f, 1f / 16f, 15f / 16f, 8f / 16f, 15f / 16f,
                                0xFFF7EEDB.toInt(), STYLE_NOISE,
                                topVariant = "cake_body", bottomVariant = "cake_body",
                                xVariant = "cake_body", zVariant = "cake_body",
                            )
                            val candleColor = when {
                                "red" in name -> 0xFFA12722.toInt()
                                "blue" in name -> 0xFF35399D.toInt()
                                "green" in name -> 0xFF546D1B.toInt()
                                "yellow" in name -> 0xFFF8C627.toInt()
                                "purple" in name -> 0xFF792AAC.toInt()
                                "black" in name -> 0xFF282830.toInt()
                                else -> 0xFFE5C48D.toInt()
                            }
                            emitBox(
                                target, fx, fy, fz,
                                7f / 16f, 8f / 16f, 7f / 16f, 9f / 16f, 14f / 16f, 9f / 16f,
                                candleColor, STYLE_NOISE,
                                topVariant = "candle_wax", bottomVariant = "candle_wax",
                                xVariant = "candle_wax", zVariant = "candle_wax",
                            )
                            emitBox(target, fx, fy, fz, 7.4f / 16f, 14f / 16f, 7.4f / 16f, 8.6f / 16f, 1f, 8.6f / 16f, 0xFFFFC145.toInt(), STYLE_GLOW)
                        }

                        BlockShape.CRYSTAL_SPIRE -> {
                            val crystalStyle = STYLE_DETAIL_FACE
                            val hanging = states["hanging"] == "1"
                            val face = states["facing_direction"]?.toIntOrNull()
                            val thickness = states["dripstone_thickness"]?.lowercase()?.takeIf {
                                it in setOf("tip", "frustum", "middle", "base", "merge")
                            } ?: "tip"
                            val isIceLike = "icicle" in name || "ice_spike" in name
                            val orient = when {
                                face == 0 || hanging -> "down"
                                face in 2..5 -> "up" // Wall quads orient upright sprite from d=0 (base) to d=1 (tip)
                                else -> "up"
                            }
                            val variant = if ("amethyst" in name) "spire_amethyst_$orient" else "spire_${orient}_$thickness"
                            when (face) {
                                2, 3, 4, 5 -> {
                                    // Point spire outward along wall normal: d=0 anchored at wall (v=0 base), d=1 tip outward (v=1 tip)
                                    val wallFacing = when (face) {
                                        2 -> "north" // -Z outward
                                        3 -> "south" // +Z outward
                                        4 -> "west"  // -X outward
                                        else -> "east" // +X outward
                                    }
                                    emitRotatedDoubleSidedQuad(
                                        target, fx, fy, fz,
                                        floatArrayOf(0.5f / 16f, 0.5f / 16f, 0f),
                                        floatArrayOf(15.5f / 16f, 15.5f / 16f, 0f),
                                        floatArrayOf(15.5f / 16f, 15.5f / 16f, 1f),
                                        floatArrayOf(0.5f / 16f, 0.5f / 16f, 1f),
                                        wallFacing, argb, crystalStyle, variant,
                                    )
                                    emitRotatedDoubleSidedQuad(
                                        target, fx, fy, fz,
                                        floatArrayOf(0.5f / 16f, 15.5f / 16f, 0f),
                                        floatArrayOf(15.5f / 16f, 0.5f / 16f, 0f),
                                        floatArrayOf(15.5f / 16f, 0.5f / 16f, 1f),
                                        floatArrayOf(0.5f / 16f, 15.5f / 16f, 1f),
                                        wallFacing, argb, crystalStyle, variant,
                                    )
                                }
                                else -> {
                                    emitCrossXPlanes(
                                        target, fx, fy, fz,
                                        1.5f / 16f, 0f, 1.5f / 16f,
                                        14.5f / 16f, 1f, 14.5f / 16f,
                                        argb, crystalStyle, variant,
                                    )
                                    // Hanging icicles attached to ceiling get a dense perimeter fringe curtain
                                    if (isIceLike && (face == 0 || hanging)) {
                                        val m = 0.6f / 16f
                                        val n = 15.4f / 16f
                                        val fringeVar = "spire_icicle_fringe"
                                        emitDoubleSidedQuad(target, floatArrayOf(fx, fy + 4f / 16f, fz + m), floatArrayOf(fx + 1f, fy + 4f / 16f, fz + m), floatArrayOf(fx + 1f, fy + 1f, fz + m), floatArrayOf(fx, fy + 1f, fz + m), 0f, 0f, 1f, argb, crystalStyle, fringeVar)
                                        emitDoubleSidedQuad(target, floatArrayOf(fx, fy + 4f / 16f, fz + n), floatArrayOf(fx + 1f, fy + 4f / 16f, fz + n), floatArrayOf(fx + 1f, fy + 1f, fz + n), floatArrayOf(fx, fy + 1f, fz + n), 0f, 0f, -1f, argb, crystalStyle, fringeVar)
                                        emitDoubleSidedQuad(target, floatArrayOf(fx + m, fy + 4f / 16f, fz), floatArrayOf(fx + m, fy + 4f / 16f, fz + 1f), floatArrayOf(fx + m, fy + 1f, fz + 1f), floatArrayOf(fx + m, fy + 1f, fz), 1f, 0f, 0f, argb, crystalStyle, fringeVar)
                                        emitDoubleSidedQuad(target, floatArrayOf(fx + n, fy + 4f / 16f, fz), floatArrayOf(fx + n, fy + 4f / 16f, fz + 1f), floatArrayOf(fx + n, fy + 1f, fz + 1f), floatArrayOf(fx + n, fy + 1f, fz), -1f, 0f, 0f, argb, crystalStyle, fringeVar)
                                    }
                                }
                            }
                        }

                        BlockShape.PLANT_CROSS -> {
                            val isGroundLitter = name == "pink_petals" || name == "wildflowers" || name == "leaf_litter"
                            if (isGroundLitter) {
                                val growth = ((states["growth"]?.toIntOrNull()
                                    ?: states["flower_count"]?.toIntOrNull()
                                    ?: 3) + 1).coerceIn(1, 4)
                                val yFlat = fy + 0.8f / 16f
                                emitDoubleSidedQuad(
                                    target,
                                    floatArrayOf(fx, yFlat, fz + 1f),
                                    floatArrayOf(fx + 1f, yFlat, fz + 1f),
                                    floatArrayOf(fx + 1f, yFlat, fz),
                                    floatArrayOf(fx, yFlat, fz),
                                    0f, 1f, 0f, argb, STYLE_LEAVES, "ground_$growth",
                                )
                            } else {
                                val upperBit = states["upper_block_bit"]
                                val variant = when (upperBit) {
                                    "1" -> "plant_upper"
                                    "0" -> "plant_lower"
                                    else -> "plant_single"
                                }
                                emitCrossXPlanes(
                                    target, fx, fy, fz,
                                    1f / 16f, 0f, 1f / 16f,
                                    15f / 16f, 1f, 15f / 16f,
                                    argb, STYLE_LEAVES, variant,
                                )
                            }
                        }

                        BlockShape.BAMBOO -> {
                            emitBox(target, fx, fy, fz, 6.5f / 16f, 0f, 6.5f / 16f, 9.5f / 16f, 1f, 9.5f / 16f, 0xFF6DA82E.toInt(), STYLE_LOG_SIDE)
                        }

                        BlockShape.VINE -> {
                            if ("weeping_vines" in name || "twisting_vines" in name || "cave_vines" in name) {
                                emitCrossXPlanes(target, fx, fy, fz, 2f / 16f, 0f, 2f / 16f, 14f / 16f, 1f, 14f / 16f, argb, STYLE_LEAVES)
                            } else {
                                val t = 1f / 16f
                                val face = states["facing_direction"]?.toIntOrNull()
                                val bits = states["vine_direction_bits"]?.toIntOrNull()
                                if (bits != null && bits != 0) {
                                    if ((bits and 1) != 0) emitBox(target, fx, fy, fz, 0f, 0f, 1f - t, 1f, 1f, 1f, argb, STYLE_LEAVES)
                                    if ((bits and 2) != 0) emitBox(target, fx, fy, fz, 0f, 0f, 0f, t, 1f, 1f, argb, STYLE_LEAVES)
                                    if ((bits and 4) != 0) emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, t, argb, STYLE_LEAVES)
                                    if ((bits and 8) != 0) emitBox(target, fx, fy, fz, 1f - t, 0f, 0f, 1f, 1f, 1f, argb, STYLE_LEAVES)
                                } else {
                                    when (face) {
                                        0 -> emitBox(target, fx, fy, fz, 0f, 1f - t, 0f, 1f, 1f, 1f, argb, STYLE_LEAVES)
                                        2 -> emitBox(target, fx, fy, fz, 0f, 0f, 1f - t, 1f, 1f, 1f, argb, STYLE_LEAVES)
                                        3 -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, t, argb, STYLE_LEAVES)
                                        4 -> emitBox(target, fx, fy, fz, 1f - t, 0f, 0f, 1f, 1f, 1f, argb, STYLE_LEAVES)
                                        5 -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, t, 1f, 1f, argb, STYLE_LEAVES)
                                        else -> emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, t, argb, STYLE_LEAVES)
                                    }
                                }
                            }
                        }

                        BlockShape.FLOWER_POT -> {
                            val potClay = 0xFF9E5A44.toInt()
                            val rimClay = 0xFFAD654D.toInt()
                            val soil = 0xFF4F3421.toInt()
                            // Hollow terracotta pot base + 4 rim walls + recessed soil
                            emitBox(target, fx, fy, fz, 5f / 16f, 0f, 5f / 16f, 11f / 16f, 1.5f / 16f, 11f / 16f, potClay, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 5f / 16f, 1.5f / 16f, 5f / 16f, 6f / 16f, 6f / 16f, 11f / 16f, rimClay, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 10f / 16f, 1.5f / 16f, 5f / 16f, 11f / 16f, 6f / 16f, 11f / 16f, rimClay, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 6f / 16f, 1.5f / 16f, 5f / 16f, 10f / 16f, 6f / 16f, 6f / 16f, rimClay, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 6f / 16f, 1.5f / 16f, 10f / 16f, 10f / 16f, 6f / 16f, 11f / 16f, rimClay, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 6f / 16f, 1.5f / 16f, 6f / 16f, 10f / 16f, 4.5f / 16f, 10f / 16f, soil, STYLE_NOISE)
                            if (name.startsWith("potted_")) {
                                when {
                                    "cactus" in name -> {
                                        emitBox(target, fx, fy, fz, 6.2f / 16f, 4.5f / 16f, 6.2f / 16f, 9.8f / 16f, 13f / 16f, 9.8f / 16f, 0xFF568B33.toInt(), STYLE_NOISE)
                                    }
                                    "bamboo" in name -> {
                                        emitBox(target, fx, fy, fz, 7.2f / 16f, 4.5f / 16f, 7.2f / 16f, 8.8f / 16f, 15f / 16f, 8.8f / 16f, 0xFF6B9E38.toInt(), STYLE_LEAVES)
                                    }
                                    "dead_bush" in name -> {
                                        emitBox(target, fx, fy, fz, 7.4f / 16f, 4.5f / 16f, 7.4f / 16f, 8.6f / 16f, 10f / 16f, 8.6f / 16f, 0xFF7B5B38.toInt(), STYLE_LEAVES)
                                        emitBox(target, fx, fy, fz, 5.5f / 16f, 8f / 16f, 7.4f / 16f, 10.5f / 16f, 12f / 16f, 8.6f / 16f, 0xFF7B5B38.toInt(), STYLE_LEAVES)
                                    }
                                    else -> {
                                        val topColor = when {
                                            "poppy" in name || "red_tulip" in name || "rose" in name || "red_mushroom" in name -> 0xFFD93025.toInt()
                                            "dandelion" in name -> 0xFFF5CC27.toInt()
                                            "orange_tulip" in name || "torchflower" in name -> 0xFFEF7E22.toInt()
                                            "blue_orchid" in name || "cornflower" in name -> 0xFF3E8BE0.toInt()
                                            "allium" in name || "crimson" in name -> 0xFFB86EE0.toInt()
                                            "pink_tulip" in name || "cherry" in name -> 0xFFF296BF.toInt()
                                            "white_tulip" in name || "oxeye" in name || "lily_of_the_valley" in name || "azure" in name -> 0xFFF0EDE4.toInt()
                                            "wither_rose" in name -> 0xFF2B2429.toInt()
                                            "warped" in name -> 0xFF1F9A8A.toInt()
                                            "brown_mushroom" in name -> 0xFF966E4C.toInt()
                                            else -> 0xFF538E34.toInt()
                                        }
                                        emitBox(target, fx, fy, fz, 7.4f / 16f, 4.5f / 16f, 7.4f / 16f, 8.6f / 16f, 10.5f / 16f, 8.6f / 16f, 0xFF488A2C.toInt(), STYLE_LEAVES)
                                        emitBox(target, fx, fy, fz, 6f / 16f, 6.5f / 16f, 7.4f / 16f, 10f / 16f, 8.5f / 16f, 8.6f / 16f, 0xFF488A2C.toInt(), STYLE_LEAVES)
                                        emitBox(target, fx, fy, fz, 6.5f / 16f, 10.5f / 16f, 6.5f / 16f, 9.5f / 16f, 13.5f / 16f, 9.5f / 16f, topColor, STYLE_LEAVES)
                                    }
                                }
                            }
                        }

                        BlockShape.CANDLE -> {
                            val count = ((states["candles"]?.toIntOrNull() ?: 0) + 1).coerceIn(1, 4)
                            val lit = states["lit"] == "1"
                            val slots = when (count) {
                                1 -> listOf(Triple(7f, 7f, 6f))
                                2 -> listOf(Triple(5f, 7f, 6f), Triple(9f, 8f, 5f))
                                3 -> listOf(Triple(8f, 6f, 6f), Triple(5f, 8f, 5f), Triple(9f, 9f, 3f))
                                else -> listOf(Triple(7f, 5f, 6f), Triple(9f, 7f, 5f), Triple(5f, 8f, 3f), Triple(8f, 10f, 4f))
                            }
                            for ((cx, cz, ch) in slots) {
                                emitBox(
                                    target, fx, fy, fz,
                                    cx / 16f, 0f, cz / 16f, (cx + 2f) / 16f, ch / 16f, (cz + 2f) / 16f,
                                    argb, STYLE_NOISE,
                                    topVariant = "candle_wax", bottomVariant = "candle_wax",
                                    xVariant = "candle_wax", zVariant = "candle_wax",
                                )
                                emitBox(
                                    target, fx, fy, fz,
                                    (cx + 0.6f) / 16f, ch / 16f, (cz + 0.6f) / 16f, (cx + 1.4f) / 16f, (ch + 1.0f) / 16f, (cz + 1.4f) / 16f,
                                    0xFF1E1B18.toInt(), STYLE_NOISE,
                                    topVariant = "candle_wick", bottomVariant = "candle_wick",
                                    xVariant = "candle_wick", zVariant = "candle_wick",
                                )
                                if (lit) {
                                    emitBox(target, fx, fy, fz, (cx + 0.4f) / 16f, (ch + 1.0f) / 16f, (cz + 0.4f) / 16f, (cx + 1.6f) / 16f, (ch + 2.6f) / 16f, (cz + 1.6f) / 16f, 0xFFFFC145.toInt(), STYLE_GLOW)
                                }
                            }
                        }

                        BlockShape.SIGN -> {
                            val facing = resolveCardinalFacing(states)
                            if ("wall" in name) {
                                val t = 1.5f / 16f
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 4f / 16f, 0f, 1f, 12f / 16f, t, facing, argb, STYLE_PLANKS)
                            } else if ("hanging" in name) {
                                emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 10f / 16f, 7f / 16f, 4f / 16f, 1f, 9f / 16f, facing, 0xFF333B48.toInt(), STYLE_METAL_PART)
                                emitRotatedShelfBox(target, fx, fy, fz, 12f / 16f, 10f / 16f, 7f / 16f, 14f / 16f, 1f, 9f / 16f, facing, 0xFF333B48.toInt(), STYLE_METAL_PART)
                                emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 0f, 7f / 16f, 15f / 16f, 10f / 16f, 9f / 16f, facing, argb, STYLE_PLANKS)
                            } else {
                                emitBox(target, fx, fy, fz, 7f / 16f, 0f, 7f / 16f, 9f / 16f, 9f / 16f, 9f / 16f, argb, STYLE_PLANKS)
                                emitRotatedShelfBox(target, fx, fy, fz, 0f, 9f / 16f, 7f / 16f, 1f, 1f, 9f / 16f, facing, argb, STYLE_PLANKS)
                            }
                        }

                        BlockShape.BANNER -> {
                            val facing = resolveCardinalFacing(states)
                            if ("wall" in name) {
                                emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 13f / 16f, 0f, 15f / 16f, 15f / 16f, 1.5f / 16f, facing, 0xFF7D5933.toInt(), STYLE_PLANKS)
                                emitRotatedDoubleSidedQuad(
                                    target, fx, fy, fz,
                                    floatArrayOf(1f / 16f, -6f / 16f, 2.1f / 16f),
                                    floatArrayOf(15f / 16f, -6f / 16f, 2.1f / 16f),
                                    floatArrayOf(15f / 16f, 13.5f / 16f, 1.3f / 16f),
                                    floatArrayOf(1f / 16f, 13.5f / 16f, 1.3f / 16f),
                                    facing, argb, STYLE_NOISE,
                                )
                            } else {
                                // Full standing banner (~1.85 blocks tall: pole 0..29/16, crossbar 27..29/16, slanted drape 6..27/16)
                                emitBox(target, fx, fy, fz, 7f / 16f, 0f, 7f / 16f, 9f / 16f, 29f / 16f, 9f / 16f, 0xFF7D5933.toInt(), STYLE_PLANKS)
                                emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 27f / 16f, 9f / 16f, 15f / 16f, 29f / 16f, 10.5f / 16f, facing, 0xFF7D5933.toInt(), STYLE_PLANKS)
                                emitRotatedDoubleSidedQuad(
                                    target, fx, fy, fz,
                                    floatArrayOf(1f / 16f, 5.5f / 16f, 11.4f / 16f),
                                    floatArrayOf(15f / 16f, 5.5f / 16f, 11.4f / 16f),
                                    floatArrayOf(15f / 16f, 27.5f / 16f, 9.8f / 16f),
                                    floatArrayOf(1f / 16f, 27.5f / 16f, 9.8f / 16f),
                                    facing, argb, STYLE_NOISE,
                                )
                            }
                        }

                        BlockShape.HEAD -> {
                            val facing = resolveCardinalFacing(states)
                            val wallFace = states["facing_direction"]?.toIntOrNull()
                            val isWall = wallFace in 2..5
                            val yOff = if (isWall) 4f / 16f else 0f
                            val d0 = if (isWall) 0f else 4f / 16f
                            val d1 = d0 + 8f / 16f
                            if ("dragon" in name) {
                                val craniumD0 = if (isWall) 0f else 2f / 16f
                                val craniumD1 = craniumD0 + 8f / 16f
                                val darkScale = 0xFF1D1A22.toInt()
                                val hornGrey = 0xFF8C868E.toInt()
                                // Cranium with purple glowing eyes on front
                                emitRotatedShelfBox(
                                    target, fx, fy, fz,
                                    4f / 16f, yOff, craniumD0, 12f / 16f, yOff + 8f / 16f, craniumD1,
                                    facing, darkScale, STYLE_DETAIL_FACE,
                                    frontVariant = "head_front", backVariant = "head_back",
                                    sideVariant = "head_side", topVariant = "head_top", bottomVariant = "head_side",
                                )
                                // Upper snout + two raised dark nostrils near tip
                                val snoutD1 = (craniumD1 + 6f / 16f).coerceAtMost(1f)
                                emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, yOff + 2.5f / 16f, craniumD1, 11f / 16f, yOff + 5.8f / 16f, snoutD1, facing, darkScale, STYLE_DETAIL_FACE, frontVariant = "head_side", backVariant = "head_side", sideVariant = "head_side", topVariant = "head_top", bottomVariant = "head_side")
                                emitRotatedShelfBox(target, fx, fy, fz, 5.6f / 16f, yOff + 5.8f / 16f, (snoutD1 - 1.8f / 16f).coerceAtLeast(craniumD1), 6.8f / 16f, yOff + 6.6f / 16f, (snoutD1 - 0.6f / 16f).coerceAtLeast(craniumD1), facing, 0xFF0E0C12.toInt(), STYLE_NOISE)
                                emitRotatedShelfBox(target, fx, fy, fz, 9.2f / 16f, yOff + 5.8f / 16f, (snoutD1 - 1.8f / 16f).coerceAtLeast(craniumD1), 10.4f / 16f, yOff + 6.6f / 16f, (snoutD1 - 0.6f / 16f).coerceAtLeast(craniumD1), facing, 0xFF0E0C12.toInt(), STYLE_NOISE)
                                // Separate open hinged lower jaw leaving visible dark mouth gap
                                emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, yOff + 0.1f / 16f, craniumD1, 11f / 16f, yOff + 1.6f / 16f, snoutD1, facing, 0xFF151218.toInt(), STYLE_DETAIL_FACE, frontVariant = "head_side", backVariant = "head_side", sideVariant = "head_side", topVariant = "head_side", bottomVariant = "head_side")
                                // Two upright grey horns on top
                                emitRotatedShelfBox(target, fx, fy, fz, 4.6f / 16f, yOff + 8f / 16f, craniumD0 + 2f / 16f, 6f / 16f, yOff + 10.2f / 16f, craniumD0 + 4.8f / 16f, facing, hornGrey, STYLE_NOISE)
                                emitRotatedShelfBox(target, fx, fy, fz, 10f / 16f, yOff + 8f / 16f, craniumD0 + 2f / 16f, 11.4f / 16f, yOff + 10.2f / 16f, craniumD0 + 4.8f / 16f, facing, hornGrey, STYLE_NOISE)
                            } else if ("piglin" in name) {
                                val earTilt = Math.toRadians(28.0).toFloat()
                                val skin = 0xFFD89A82.toInt()
                                // Wider 10x8x8 cranium
                                emitRotatedShelfBox(
                                    target, fx, fy, fz,
                                    3f / 16f, yOff, d0, 13f / 16f, yOff + 8f / 16f, d1,
                                    facing, skin, STYLE_DETAIL_FACE,
                                    frontVariant = "head_front", backVariant = "head_back",
                                    sideVariant = "head_side", topVariant = "head_top", bottomVariant = "head_side",
                                )
                                // Floppy angled left and right ears hanging outward
                                emitTiltedRotatedBox(
                                    target, fx, fy, fz,
                                    2.2f / 16f, yOff + 1.2f / 16f, d0 + 2f / 16f,
                                    3.2f / 16f, yOff + 6.4f / 16f, d0 + 5.6f / 16f,
                                    pivotU = 3f / 16f, pivotY = yOff + 6.4f / 16f, pivotD = d0 + 3.8f / 16f,
                                    rotXRad = 0f, rotZRad = -earTilt,
                                    facing = facing, argb = 0xFFC8836B.toInt(), style = STYLE_DETAIL_FACE,
                                    variant = "head_side",
                                )
                                emitTiltedRotatedBox(
                                    target, fx, fy, fz,
                                    12.8f / 16f, yOff + 1.2f / 16f, d0 + 2f / 16f,
                                    13.8f / 16f, yOff + 6.4f / 16f, d0 + 5.6f / 16f,
                                    pivotU = 13f / 16f, pivotY = yOff + 6.4f / 16f, pivotD = d0 + 3.8f / 16f,
                                    rotXRad = 0f, rotZRad = earTilt,
                                    facing = facing, argb = 0xFFC8836B.toInt(), style = STYLE_DETAIL_FACE,
                                    variant = "head_side",
                                )
                                // Protruding pink snout + 2 white tusks
                                val snoutD1 = (d1 + 1.4f / 16f).coerceAtMost(1f)
                                emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, yOff + 1f / 16f, d1, 10f / 16f, yOff + 4.4f / 16f, snoutD1, facing, 0xFFEDAA96.toInt(), STYLE_DETAIL_FACE, frontVariant = "piglin_snout", backVariant = "head_side", sideVariant = "head_side", topVariant = "head_side", bottomVariant = "head_side")
                                emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, yOff + 0.5f / 16f, d1, 6f / 16f, yOff + 2.8f / 16f, (d1 + 1.1f / 16f).coerceAtMost(1f), facing, 0xFFF4F1E6.toInt(), STYLE_DETAIL_FACE, frontVariant = "piglin_tusk", backVariant = "piglin_tusk", sideVariant = "piglin_tusk", topVariant = "piglin_tusk", bottomVariant = "piglin_tusk")
                                emitRotatedShelfBox(target, fx, fy, fz, 10f / 16f, yOff + 0.5f / 16f, d1, 11f / 16f, yOff + 2.8f / 16f, (d1 + 1.1f / 16f).coerceAtMost(1f), facing, 0xFFF4F1E6.toInt(), STYLE_DETAIL_FACE, frontVariant = "piglin_tusk", backVariant = "piglin_tusk", sideVariant = "piglin_tusk", topVariant = "piglin_tusk", bottomVariant = "piglin_tusk")
                            } else {
                                // Zombie, Creeper, Skeleton, Wither Skeleton, Player head
                                emitRotatedShelfBox(
                                    target, fx, fy, fz,
                                    4f / 16f, yOff, d0, 12f / 16f, yOff + 8f / 16f, d1,
                                    facing, argb, STYLE_DETAIL_FACE,
                                    frontVariant = "head_front", backVariant = "head_back",
                                    sideVariant = "head_side", topVariant = "head_top", bottomVariant = "head_side",
                                )
                            }
                        }

                        BlockShape.REPEATER -> {
                            val facing = resolveCardinalFacing(states)
                            emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 2f / 16f, 1f, facing, 0xFF9C9E9F.toInt(), STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 2f / 16f, 11f / 16f, 9f / 16f, 5f / 16f, 13f / 16f, facing, 0xFFD9261C.toInt(), STYLE_GLOW)
                            if ("comparator" in name) {
                                emitRotatedShelfBox(target, fx, fy, fz, 3f / 16f, 2f / 16f, 2f / 16f, 5f / 16f, 5f / 16f, 4f / 16f, facing, 0xFFFF6B5B.toInt(), STYLE_GLOW)
                                emitRotatedShelfBox(target, fx, fy, fz, 11f / 16f, 2f / 16f, 2f / 16f, 13f / 16f, 5f / 16f, 4f / 16f, facing, 0xFFFF6B5B.toInt(), STYLE_GLOW)
                            } else {
                                val delay = (states["repeater_delay"]?.toIntOrNull() ?: 0).coerceIn(0, 3)
                                val d0 = (7f - delay * 2f) / 16f
                                emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 2f / 16f, d0, 9f / 16f, 5f / 16f, d0 + 2f / 16f, facing, 0xFFD9261C.toInt(), STYLE_GLOW)
                            }
                        }

                        BlockShape.SCAFFOLDING -> {
                            val wood = 0xFFC2AC4F.toInt()
                            emitBox(target, fx, fy, fz, 0f, 14f / 16f, 0f, 1f, 1f, 1f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 2f / 16f, 14f / 16f, 2f / 16f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 14f / 16f, 0f, 0f, 1f, 14f / 16f, 2f / 16f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 0f, 0f, 14f / 16f, 2f / 16f, 14f / 16f, 1f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 14f / 16f, 0f, 14f / 16f, 1f, 14f / 16f, 1f, wood, STYLE_PLANKS)
                        }

                        BlockShape.CONDUIT -> {
                            emitBox(
                                target, fx, fy, fz,
                                5f / 16f, 5f / 16f, 5f / 16f, 11f / 16f, 11f / 16f, 11f / 16f,
                                0xFFD9C7AE.toInt(), STYLE_DETAIL_FACE,
                                topVariant = "conduit", bottomVariant = "conduit",
                                xVariant = "conduit", zVariant = "conduit",
                            )
                        }

                        BlockShape.DAYLIGHT_DETECTOR -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 6f / 16f, 1f, 0xFF8CA5C2.toInt(), STYLE_GLASS, STYLE_PLANKS, STYLE_PLANKS)
                        }

                        BlockShape.COMPOSTER -> {
                            val wood = 0xFF85623B.toInt()
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 2f / 16f, 1f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 0f, 2f / 16f, 0f, 2f / 16f, 1f, 1f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 14f / 16f, 2f / 16f, 0f, 1f, 1f, 1f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 2f / 16f, 2f / 16f, 0f, 14f / 16f, 1f, 2f / 16f, wood, STYLE_PLANKS)
                            emitBox(target, fx, fy, fz, 2f / 16f, 2f / 16f, 14f / 16f, 14f / 16f, 1f, 1f, wood, STYLE_PLANKS)
                        }

                        BlockShape.DECORATED_POT -> {
                            val clay = 0xFF965A4B.toInt()
                            val neck = darkenArgb(clay, 0.88f)
                            val rim = darkenArgb(clay, 1.05f)
                            emitBox(target, fx, fy, fz, 1.5f / 16f, 0f, 1.5f / 16f, 14.5f / 16f, 12f / 16f, 14.5f / 16f, clay, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 5.5f / 16f, 12f / 16f, 5.5f / 16f, 10.5f / 16f, 13.5f / 16f, 10.5f / 16f, neck, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 4f / 16f, 13.5f / 16f, 4f / 16f, 12f / 16f, 1f, 12f / 16f, rim, STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 5.5f / 16f, 15.8f / 16f, 5.5f / 16f, 10.5f / 16f, 16.05f / 16f, 10.5f / 16f, 0xFF2D1712.toInt(), STYLE_NOISE)
                        }

                        BlockShape.HEAVY_CORE -> {
                            emitBox(
                                target, fx, fy, fz,
                                4f / 16f, 0f, 4f / 16f, 12f / 16f, 8f / 16f, 12f / 16f,
                                0xFF535862.toInt(), STYLE_DETAIL_FACE,
                                topVariant = "heavy_core", bottomVariant = "heavy_core",
                                xVariant = "heavy_core", zVariant = "heavy_core",
                            )
                        }

                        BlockShape.AZALEA -> {
                            emitBox(target, fx, fy, fz, 6.5f / 16f, 0f, 6.5f / 16f, 9.5f / 16f, 6f / 16f, 9.5f / 16f, 0xFF6B5130.toInt(), STYLE_LOG_SIDE)
                            emitBox(target, fx, fy, fz, 0f, 4f / 16f, 0f, 1f, 1f, 1f, argb, STYLE_LEAVES)
                        }

                        BlockShape.PATH_BLOCK -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 15f / 16f, 1f, argb, style)
                        }

                        BlockShape.LEVER -> {
                            val leverDir = states["lever_direction"]?.lowercase() ?: "up_north_south"
                            val stone = 0xFF6F6F6F.toInt()
                            val stick = 0xFF7D5933.toInt()
                            when (leverDir) {
                                "north", "south", "east", "west" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, 4f / 16f, 0f, 11f / 16f, 12f / 16f, 3f / 16f, leverDir, stone, STYLE_NOISE)
                                    val stickY0 = if (states["open_bit"] == "1") 4f / 16f else 7f / 16f
                                    emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, stickY0, 3f / 16f, 9f / 16f, stickY0 + 3f / 16f, 11f / 16f, leverDir, stick, STYLE_PLANKS)
                                }
                                "down_east_west", "down_north_south" -> {
                                    val f = if (leverDir.endsWith("east_west")) "east" else "south"
                                    emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, 13f / 16f, 4f / 16f, 11f / 16f, 1f, 12f / 16f, f, stone, STYLE_NOISE)
                                    emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 5f / 16f, 7f / 16f, 9f / 16f, 13f / 16f, 9f / 16f, f, stick, STYLE_PLANKS)
                                }
                                else -> {
                                    val f = if ("east_west" in leverDir) "east" else "south"
                                    emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, 0f, 4f / 16f, 11f / 16f, 3f / 16f, 12f / 16f, f, stone, STYLE_NOISE)
                                    emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 3f / 16f, 7f / 16f, 9f / 16f, 11f / 16f, 9f / 16f, f, stick, STYLE_PLANKS)
                                }
                            }
                        }

                        BlockShape.TRIPWIRE_HOOK -> {
                            val facing = resolveCardinalFacing(states)
                            emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 3f / 16f, 0f, 10f / 16f, 10f / 16f, 2f / 16f, facing, 0xFF8C693E.toInt(), STYLE_PLANKS)
                            emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 5f / 16f, 2f / 16f, 9f / 16f, 7f / 16f, 6f / 16f, facing, 0xFFC5CBD3.toInt(), STYLE_METAL_PART)
                        }

                        BlockShape.DRAGON_EGG -> {
                            emitBox(target, fx, fy, fz, 2f / 16f, 0f, 2f / 16f, 14f / 16f, 4f / 16f, 14f / 16f, 0xFF1D152C.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 1f / 16f, 4f / 16f, 1f / 16f, 15f / 16f, 10f / 16f, 15f / 16f, 0xFF1D152C.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 3f / 16f, 10f / 16f, 3f / 16f, 13f / 16f, 14f / 16f, 13f / 16f, 0xFF1D152C.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 5f / 16f, 14f / 16f, 5f / 16f, 11f / 16f, 1f, 11f / 16f, 0xFF1D152C.toInt(), STYLE_NOISE)
                        }

                        BlockShape.TURTLE_EGG -> {
                            emitBox(target, fx, fy, fz, 4f / 16f, 0f, 4f / 16f, 9f / 16f, 7f / 16f, 9f / 16f, 0xFFE6E2CE.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 9f / 16f, 0f, 8f / 16f, 13f / 16f, 5f / 16f, 12f / 16f, 0xFFDCD8C0.toInt(), STYLE_NOISE)
                        }

                        BlockShape.SNIFFER_EGG -> {
                            emitBox(target, fx, fy, fz, 1f / 16f, 0f, 2f / 16f, 15f / 16f, 1f, 14f / 16f, 0xFFB84C3D.toInt(), STYLE_NOISE)
                        }

                        BlockShape.SCULK_SENSOR -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 8f / 16f, 1f, 0xFF103642.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 2f / 16f, 8f / 16f, 2f / 16f, 5f / 16f, 14f / 16f, 5f / 16f, 0xFF28B5BA.toInt(), STYLE_GLOW)
                            emitBox(target, fx, fy, fz, 11f / 16f, 8f / 16f, 2f / 16f, 14f / 16f, 14f / 16f, 5f / 16f, 0xFF28B5BA.toInt(), STYLE_GLOW)
                            emitBox(target, fx, fy, fz, 2f / 16f, 8f / 16f, 11f / 16f, 5f / 16f, 14f / 16f, 14f / 16f, 0xFF28B5BA.toInt(), STYLE_GLOW)
                            emitBox(target, fx, fy, fz, 11f / 16f, 8f / 16f, 11f / 16f, 14f / 16f, 14f / 16f, 14f / 16f, 0xFF28B5BA.toInt(), STYLE_GLOW)
                            if ("calibrated" in name) {
                                emitBox(target, fx, fy, fz, 6.5f / 16f, 8f / 16f, 6.5f / 16f, 9.5f / 16f, 15f / 16f, 9.5f / 16f, 0xFFA87CE5.toInt(), STYLE_GLOW)
                            }
                        }

                        BlockShape.SCULK_SHRIEKER -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 8f / 16f, 1f, 0xFF0C2330.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 1f / 16f, 8f / 16f, 1f / 16f, 5f / 16f, 1f, 5f / 16f, 0xFFD9D6B8.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 11f / 16f, 8f / 16f, 1f / 16f, 15f / 16f, 1f, 5f / 16f, 0xFFD9D6B8.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 1f / 16f, 8f / 16f, 11f / 16f, 5f / 16f, 1f, 15f / 16f, 0xFFD9D6B8.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 11f / 16f, 8f / 16f, 11f / 16f, 15f / 16f, 1f, 15f / 16f, 0xFFD9D6B8.toInt(), STYLE_NOISE)
                        }

                        BlockShape.BEACON -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, 1f, 0x66AEE6F5.toInt(), STYLE_GLASS)
                            emitBox(target, fx, fy, fz, 2f / 16f, 0f, 2f / 16f, 14f / 16f, 3f / 16f, 14f / 16f, 0xFF1D152C.toInt(), STYLE_NOISE)
                            emitBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 4f / 16f, 12f / 16f, 12f / 16f, 12f / 16f, 0xFF7AF5EC.toInt(), STYLE_GLOW)
                        }

                        BlockShape.SPAWNER -> {
                            emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 1f, 1f, 0x88334155.toInt(), STYLE_DARK_FRAME)
                            emitBox(target, fx, fy, fz, 5f / 16f, 4f / 16f, 5f / 16f, 11f / 16f, 12f / 16f, 11f / 16f, 0xFFFF9800.toInt(), STYLE_GLOW)
                        }

                        BlockShape.PORTAL -> {
                            val axis = states["portal_axis"] ?: "x"
                            if (axis == "z") {
                                emitBox(target, fx, fy, fz, 6f / 16f, 0f, 0f, 10f / 16f, 1f, 1f, 0x999B4DFF.toInt(), STYLE_FLUID)
                            } else {
                                emitBox(target, fx, fy, fz, 0f, 0f, 6f / 16f, 1f, 1f, 10f / 16f, 0x999B4DFF.toInt(), STYLE_FLUID)
                            }
                        }

                        BlockShape.END_PORTAL -> {
                            emitBox(target, fx, fy, fz, 0f, 10f / 16f, 0f, 1f, 12f / 16f, 1f, 0xFF0A0F18.toInt(), STYLE_GLOW)
                        }

                        BlockShape.CACTUS -> {
                            emitBox(target, fx, fy, fz, 1f / 16f, 0f, 1f / 16f, 15f / 16f, 1f, 15f / 16f, 0xFF568B33.toInt(), STYLE_NOISE)
                        }

                        BlockShape.WATERLILY -> {
                            emitBox(target, fx, fy, fz, 1f / 16f, 0f, 1f / 16f, 15f / 16f, 1f / 16f, 15f / 16f, 0xFF3E8C2E.toInt(), STYLE_LEAVES)
                        }

                        BlockShape.DRIPLEAF -> {
                            val facing = resolveCardinalFacing(states)
                            if ("small" in name) {
                                emitCrossXPlanes(target, fx, fy, fz, 1f / 16f, 0f, 1f / 16f, 15f / 16f, 1f, 15f / 16f, argb, STYLE_LEAVES, "small_dripleaf")
                            } else {
                                // Big dripleaf: slender crooked back stem + wide flat drooping leaf blade
                                emitCrossXPlanes(target, fx, fy, fz, 4f / 16f, 0f, 8f / 16f, 12f / 16f, 14.5f / 16f, 15f / 16f, 0xFF538629.toInt(), STYLE_LEAVES, "dripleaf_stem")
                                val topY = fy + 14.8f / 16f
                                emitRotatedDoubleSidedQuad(
                                    target, fx, fy, fz,
                                    floatArrayOf(1f / 16f, 14.8f / 16f, 1f / 16f),
                                    floatArrayOf(15f / 16f, 14.8f / 16f, 1f / 16f),
                                    floatArrayOf(15f / 16f, 14.8f / 16f, 15f / 16f),
                                    floatArrayOf(1f / 16f, 14.8f / 16f, 15f / 16f),
                                    facing, argb, STYLE_LEAVES, "dripleaf_top",
                                )
                                emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 12f / 16f, 14f / 16f, 15f / 16f, 14.8f / 16f, 15f / 16f, facing, darkenArgb(argb, 0.88f), STYLE_LEAVES)
                            }
                        }

                        BlockShape.SEA_PICKLE -> {
                            val count = ((states["cluster_count"]?.toIntOrNull() ?: 0) + 1).coerceIn(1, 4)
                            val dead = states["dead_bit"] == "1"
                            val slots = when (count) {
                                1 -> listOf(Triple(6f, 6f, 6f))
                                2 -> listOf(Triple(3f, 4f, 6f), Triple(9f, 8f, 5f))
                                3 -> listOf(Triple(3f, 4f, 7f), Triple(9f, 5f, 4f), Triple(7f, 10f, 5f))
                                else -> listOf(Triple(3f, 3f, 7f), Triple(9f, 4f, 5f), Triple(4f, 9f, 6f), Triple(10f, 10f, 3f))
                            }
                            val cupColor = if (dead) 0xFF3E442F.toInt() else 0xFF283A18.toInt()
                            for ((px, pz, ph) in slots) {
                                emitBox(target, fx, fy, fz, px / 16f, 0f, pz / 16f, (px + 4f) / 16f, ph / 16f, (pz + 4f) / 16f, argb, STYLE_NOISE)
                                emitBox(target, fx, fy, fz, (px + 1f) / 16f, ph / 16f, (pz + 1f) / 16f, (px + 3f) / 16f, (ph + 0.35f) / 16f, (pz + 3f) / 16f, cupColor, STYLE_NOISE)
                            }
                        }

                        BlockShape.COCOA -> {
                            val facing = resolveCardinalFacing(states)
                            val age = (states["age"]?.toIntOrNull() ?: 2).coerceIn(0, 2)
                            val half = (2f + age * 0.6f) / 16f
                            val depth = (5f + age * 1f) / 16f
                            emitRotatedShelfBox(target, fx, fy, fz, 0.5f - half, 4f / 16f, 1f / 16f, 0.5f + half, 12f / 16f, 1f / 16f + depth, facing, 0xFF8C5328.toInt(), STYLE_NOISE)
                        }

                        BlockShape.CHORUS -> {
                            if (name == "chorus_flower") {
                                emitBox(target, fx, fy, fz, 2f / 16f, 0f, 2f / 16f, 14f / 16f, 14f / 16f, 14f / 16f, 0xFF9D72A1.toInt(), STYLE_NOISE)
                            } else {
                                emitBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 4f / 16f, 12f / 16f, 12f / 16f, 12f / 16f, 0xFF5D365D.toInt(), STYLE_NOISE)
                                if (canConnectChorus(x + 1, y, z)) emitBox(target, fx, fy, fz, 12f / 16f, 4f / 16f, 4f / 16f, 1f, 12f / 16f, 12f / 16f, 0xFF5D365D.toInt(), STYLE_NOISE)
                                if (canConnectChorus(x - 1, y, z)) emitBox(target, fx, fy, fz, 0f, 4f / 16f, 4f / 16f, 4f / 16f, 12f / 16f, 12f / 16f, 0xFF5D365D.toInt(), STYLE_NOISE)
                                if (canConnectChorus(x, y + 1, z)) emitBox(target, fx, fy, fz, 4f / 16f, 12f / 16f, 4f / 16f, 12f / 16f, 1f, 12f / 16f, 0xFF5D365D.toInt(), STYLE_NOISE)
                                if (canConnectChorus(x, y - 1, z)) emitBox(target, fx, fy, fz, 4f / 16f, 0f, 4f / 16f, 12f / 16f, 4f / 16f, 12f / 16f, 0xFF5D365D.toInt(), STYLE_NOISE)
                                if (canConnectChorus(x, y, z + 1)) emitBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 12f / 16f, 12f / 16f, 12f / 16f, 1f, 0xFF5D365D.toInt(), STYLE_NOISE)
                                if (canConnectChorus(x, y, z - 1)) emitBox(target, fx, fy, fz, 4f / 16f, 4f / 16f, 0f, 12f / 16f, 12f / 16f, 4f / 16f, 0xFF5D365D.toInt(), STYLE_NOISE)
                            }
                        }

                        BlockShape.PISTON_ARM -> {
                            val facing = resolveSixWayFacing(states, defaultFacing = "up")
                            when (facing) {
                                "down" -> {
                                    emitBox(target, fx, fy, fz, 0f, 0f, 0f, 1f, 4f / 16f, 1f, 0xFFA2824E.toInt(), STYLE_PLANKS)
                                    emitBox(target, fx, fy, fz, 6f / 16f, 4f / 16f, 6f / 16f, 10f / 16f, 1f, 10f / 16f, 0xFF9E8050.toInt(), STYLE_PLANKS)
                                }
                                "north", "south", "east", "west" -> {
                                    emitRotatedShelfBox(target, fx, fy, fz, 0f, 0f, 12f / 16f, 1f, 1f, 1f, facing, 0xFFA2824E.toInt(), STYLE_PLANKS)
                                    emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 6f / 16f, 0f, 10f / 16f, 10f / 16f, 12f / 16f, facing, 0xFF9E8050.toInt(), STYLE_PLANKS)
                                }
                                else -> {
                                    emitBox(target, fx, fy, fz, 0f, 12f / 16f, 0f, 1f, 1f, 1f, 0xFFA2824E.toInt(), STYLE_PLANKS)
                                    emitBox(target, fx, fy, fz, 6f / 16f, 0f, 6f / 16f, 10f / 16f, 12f / 16f, 10f / 16f, 0xFF9E8050.toInt(), STYLE_PLANKS)
                                }
                            }
                        }

                        BlockShape.ITEM_FRAME -> {
                            val face = states["facing_direction"]?.toIntOrNull() ?: 2
                            val isGlow = "glow" in name
                            val woodColor = 0xFFD0BF8E.toInt()
                            val innerColor = if (isGlow) 0xFFD89A48.toInt() else 0xFFA24D2E.toInt()
                            fun emitFrameOnPlane(mountFacing: String, isFloorOrCeiling: Int) {
                                // 4 outer birch wood frame bars (2..14/16, 1/16 thick) + recessed inner canvas (4..12/16, 0.55/16 deep)
                                when (isFloorOrCeiling) {
                                    0 -> { // Ceiling (top of block, facing down)
                                        emitBox(target, fx, fy, fz, 2f / 16f, 15f / 16f, 2f / 16f, 14f / 16f, 1f, 3.5f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 2f / 16f, 15f / 16f, 12.5f / 16f, 14f / 16f, 1f, 14f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 2f / 16f, 15f / 16f, 3.5f / 16f, 3.5f / 16f, 1f, 12.5f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 12.5f / 16f, 15f / 16f, 3.5f / 16f, 14f / 16f, 1f, 12.5f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 3.5f / 16f, 15.45f / 16f, 3.5f / 16f, 12.5f / 16f, 1f, 12.5f / 16f, innerColor, STYLE_DETAIL_FACE, topVariant = "frame_inner", bottomVariant = "frame_inner", xVariant = "frame_inner", zVariant = "frame_inner")
                                    }
                                    1 -> { // Floor (bottom of block, facing up)
                                        emitBox(target, fx, fy, fz, 2f / 16f, 0f, 2f / 16f, 14f / 16f, 1f / 16f, 3.5f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 2f / 16f, 0f, 12.5f / 16f, 14f / 16f, 1f / 16f, 14f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 2f / 16f, 0f, 3.5f / 16f, 3.5f / 16f, 1f / 16f, 12.5f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 12.5f / 16f, 0f, 3.5f / 16f, 14f / 16f, 1f / 16f, 12.5f / 16f, woodColor, STYLE_DETAIL_FACE, topVariant = "frame_wood", bottomVariant = "frame_wood", xVariant = "frame_wood", zVariant = "frame_wood")
                                        emitBox(target, fx, fy, fz, 3.5f / 16f, 0f, 3.5f / 16f, 12.5f / 16f, 0.55f / 16f, 12.5f / 16f, innerColor, STYLE_DETAIL_FACE, topVariant = "frame_inner", bottomVariant = "frame_inner", xVariant = "frame_inner", zVariant = "frame_inner")
                                    }
                                    else -> { // Wall-mounted against d=0 (facing outward into block)
                                        emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 2f / 16f, 0f, 14f / 16f, 3.5f / 16f, 1f / 16f, mountFacing, woodColor, STYLE_DETAIL_FACE, frontVariant = "frame_wood", backVariant = "frame_wood", sideVariant = "frame_wood", topVariant = "frame_wood", bottomVariant = "frame_wood")
                                        emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 12.5f / 16f, 0f, 14f / 16f, 14f / 16f, 1f / 16f, mountFacing, woodColor, STYLE_DETAIL_FACE, frontVariant = "frame_wood", backVariant = "frame_wood", sideVariant = "frame_wood", topVariant = "frame_wood", bottomVariant = "frame_wood")
                                        emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 3.5f / 16f, 0f, 3.5f / 16f, 12.5f / 16f, 1f / 16f, mountFacing, woodColor, STYLE_DETAIL_FACE, frontVariant = "frame_wood", backVariant = "frame_wood", sideVariant = "frame_wood", topVariant = "frame_wood", bottomVariant = "frame_wood")
                                        emitRotatedShelfBox(target, fx, fy, fz, 12.5f / 16f, 3.5f / 16f, 0f, 14f / 16f, 12.5f / 16f, 1f / 16f, mountFacing, woodColor, STYLE_DETAIL_FACE, frontVariant = "frame_wood", backVariant = "frame_wood", sideVariant = "frame_wood", topVariant = "frame_wood", bottomVariant = "frame_wood")
                                        emitRotatedShelfBox(target, fx, fy, fz, 3.5f / 16f, 3.5f / 16f, 0f, 12.5f / 16f, 12.5f / 16f, 0.55f / 16f, mountFacing, innerColor, STYLE_DETAIL_FACE, frontVariant = "frame_inner", backVariant = "frame_inner", sideVariant = "frame_inner", topVariant = "frame_inner", bottomVariant = "frame_inner")
                                    }
                                }
                            }
                            when (face) {
                                0 -> emitFrameOnPlane("south", 0)
                                1 -> emitFrameOnPlane("south", 1)
                                2 -> emitFrameOnPlane("north", -1)
                                3 -> emitFrameOnPlane("south", -1)
                                4 -> emitFrameOnPlane("west", -1)
                                5 -> emitFrameOnPlane("east", -1)
                                else -> emitFrameOnPlane("north", -1)
                            }
                        }

                        BlockShape.PAINTING -> {
                            val facing = resolveShelfFacing(states)
                            emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 1f / 16f, 0f, 15f / 16f, 15f / 16f, 1f / 16f, facing, argb, STYLE_NOISE)
                        }

                        BlockShape.FIRE -> {
                            val fireColor = if ("soul" in name) 0xFF47E5F5.toInt() else 0xFFFF8C24.toInt()
                            // 4 layered upright cutout flame sheets matching Minecraft fire/soul_fire
                            emitDoubleSidedQuad(target, floatArrayOf(fx + 0.5f / 16f, fy, fz + 2f / 16f), floatArrayOf(fx + 15.5f / 16f, fy, fz + 2f / 16f), floatArrayOf(fx + 15.5f / 16f, fy + 1f, fz + 4.5f / 16f), floatArrayOf(fx + 0.5f / 16f, fy + 1f, fz + 4.5f / 16f), 0f, 0.15f, 0.99f, fireColor, STYLE_DETAIL_FACE, "fire_flame")
                            emitDoubleSidedQuad(target, floatArrayOf(fx + 0.5f / 16f, fy, fz + 14f / 16f), floatArrayOf(fx + 15.5f / 16f, fy, fz + 14f / 16f), floatArrayOf(fx + 15.5f / 16f, fy + 1f, fz + 11.5f / 16f), floatArrayOf(fx + 0.5f / 16f, fy + 1f, fz + 11.5f / 16f), 0f, 0.15f, -0.99f, fireColor, STYLE_DETAIL_FACE, "fire_flame")
                            emitDoubleSidedQuad(target, floatArrayOf(fx + 2f / 16f, fy, fz + 0.5f / 16f), floatArrayOf(fx + 2f / 16f, fy, fz + 15.5f / 16f), floatArrayOf(fx + 4.5f / 16f, fy + 1f, fz + 15.5f / 16f), floatArrayOf(fx + 4.5f / 16f, fy + 1f, fz + 0.5f / 16f), 0.99f, 0.15f, 0f, fireColor, STYLE_DETAIL_FACE, "fire_flame")
                            emitDoubleSidedQuad(target, floatArrayOf(fx + 14f / 16f, fy, fz + 0.5f / 16f), floatArrayOf(fx + 14f / 16f, fy, fz + 15.5f / 16f), floatArrayOf(fx + 11.5f / 16f, fy + 1f, fz + 15.5f / 16f), floatArrayOf(fx + 11.5f / 16f, fy + 1f, fz + 0.5f / 16f), -0.99f, 0.15f, 0f, fireColor, STYLE_DETAIL_FACE, "fire_flame")
                            emitCrossXPlanes(target, fx, fy, fz, 1.5f / 16f, 0f, 1.5f / 16f, 14.5f / 16f, 1f, 14.5f / 16f, fireColor, STYLE_DETAIL_FACE, "fire_flame")
                        }

                        BlockShape.CORAL_FAN -> {
                            if ("wall" in name || "hang" in name) {
                                val facing = resolveShelfFacing(states)
                                emitRotatedShelfBox(target, fx, fy, fz, 2f / 16f, 6f / 16f, 0f, 14f / 16f, 9f / 16f, 10f / 16f, facing, argb, STYLE_LEAVES)
                            } else {
                                emitBox(target, fx, fy, fz, 1f / 16f, 0f, 1f / 16f, 15f / 16f, 3f / 16f, 15f / 16f, argb, STYLE_LEAVES)
                            }
                        }

                        BlockShape.COPPER_GOLEM -> {
                            val facing = resolveShelfFacing(states)
                            val darkCopper = darkenArgb(argb, 0.80f)
                            val noseCopper = darkenArgb(argb, 1.12f)
                            // Stubby legs
                            emitRotatedShelfBox(target, fx, fy, fz, 5f / 16f, 0f, 6f / 16f, 7.6f / 16f, 3f / 16f, 10f / 16f, facing, darkCopper, STYLE_METAL_PART)
                            emitRotatedShelfBox(target, fx, fy, fz, 8.4f / 16f, 0f, 6f / 16f, 11f / 16f, 3f / 16f, 10f / 16f, facing, darkCopper, STYLE_METAL_PART)
                            // Squat torso
                            emitRotatedShelfBox(target, fx, fy, fz, 4.5f / 16f, 3f / 16f, 5.5f / 16f, 11.5f / 16f, 7.6f / 16f, 10.5f / 16f, facing, argb, STYLE_METAL)
                            // Boxy hanging arms
                            emitRotatedShelfBox(target, fx, fy, fz, 2.5f / 16f, 2.2f / 16f, 6.2f / 16f, 4.5f / 16f, 7.8f / 16f, 9.8f / 16f, facing, argb, STYLE_METAL)
                            emitRotatedShelfBox(target, fx, fy, fz, 11.5f / 16f, 2.2f / 16f, 6.2f / 16f, 13.5f / 16f, 7.8f / 16f, 9.8f / 16f, facing, argb, STYLE_METAL)
                            // Wide boxy head with sunken dark eye sockets on front face
                            emitRotatedShelfBox(
                                target, fx, fy, fz,
                                3.2f / 16f, 7.6f / 16f, 4.5f / 16f, 12.8f / 16f, 12.8f / 16f, 11.5f / 16f,
                                facing, argb, STYLE_METAL,
                                frontStyle = STYLE_DETAIL_FACE,
                                frontVariant = "copper_golem_head_front",
                            )
                            // Prominent protruding nose
                            emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 7.5f / 16f, 11.5f / 16f, 9f / 16f, 10f / 16f, 13.2f / 16f, facing, noseCopper, STYLE_METAL_PART)
                            // Lightning rod stem + wider flat 4x1.7x4 cap on top of head
                            emitRotatedShelfBox(target, fx, fy, fz, 7f / 16f, 12.8f / 16f, 7f / 16f, 9f / 16f, 14.3f / 16f, 9f / 16f, facing, darkCopper, STYLE_METAL_PART)
                            emitRotatedShelfBox(target, fx, fy, fz, 6f / 16f, 14.3f / 16f, 6f / 16f, 10f / 16f, 16f / 16f, 10f / 16f, facing, noseCopper, STYLE_METAL_PART)
                        }

                        BlockShape.DRIED_GHAST -> {
                            val facing = resolveShelfFacing(states)
                            val gill = darkenArgb(argb, 0.84f)
                            // Main 10x10x10 dried body with explicit per-face variants (no double-rotation)
                            emitRotatedShelfBox(
                                target, fx, fy, fz,
                                3f / 16f, 0f, 3f / 16f, 13f / 16f, 10f / 16f, 13f / 16f,
                                facing, argb, STYLE_DETAIL_FACE,
                                frontVariant = "ghast_front",
                                backVariant = "ghast_back",
                                sideVariant = "ghast_side",
                                topVariant = "ghast_top",
                                bottomVariant = "ghast_side",
                            )
                            // Flush low tentacles resting flat on ground (y=0..1.5/16)
                            emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 0f, 4.5f / 16f, 3f / 16f, 1.5f / 16f, 6.5f / 16f, facing, gill, STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 1f / 16f, 0f, 9f / 16f, 3f / 16f, 1.5f / 16f, 11f / 16f, facing, gill, STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 13f / 16f, 0f, 4.5f / 16f, 15f / 16f, 1.5f / 16f, 6.5f / 16f, facing, gill, STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 13f / 16f, 0f, 9f / 16f, 15f / 16f, 1.5f / 16f, 11f / 16f, facing, gill, STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 4.5f / 16f, 0f, 1f / 16f, 6.5f / 16f, 1.5f / 16f, 3f / 16f, facing, gill, STYLE_NOISE)
                            emitRotatedShelfBox(target, fx, fy, fz, 9.5f / 16f, 0f, 1f / 16f, 11.5f / 16f, 1.5f / 16f, 3f / 16f, facing, gill, STYLE_NOISE)
                        }

                        BlockShape.TRIPWIRE -> {
                            emitBox(target, fx, fy, fz, 0f, 1f / 16f, 7.6f / 16f, 1f, 1.8f / 16f, 8.4f / 16f, argb, STYLE_NOISE)
                        }
                    }

                    for (qi in quadStart until target.size) {
                        val q = target[qi]
                        val lookupDir = when (shape) {
                            BlockShape.FULL_CUBE -> resolveFullCubeAtlasDir(name, q.dir, states)
                            else -> q.dir
                        }
                        q.style = resolveAtlasTile(fullName, name, q.argb, q.style, lookupDir, q.tileVariant).toFloat()
                    }
                }
            }
        }

        var tilesPerRow = 1
        while (tilesPerRow * tilesPerRow < atlasTiles.size && tilesPerRow < 32) {
            tilesPerRow *= 2
        }
        val atlasSizePx = tilesPerRow * 16
        val atlasPixels = IntArray(atlasSizePx * atlasSizePx) { 0xFF7D7D7D.toInt() }
        for (tIdx in atlasTiles.indices) {
            val tile = atlasTiles[tIdx]
            val col = tIdx % tilesPerRow
            val row = tIdx / tilesPerRow
            val baseX = col * 16
            val baseY = row * 16
            for (py in 0 until 16) {
                System.arraycopy(tile, py * 16, atlasPixels, (baseY + py) * atlasSizePx + baseX, 16)
            }
        }

        return VoxelMeshData(
            opaqueChunks = packChunks(opaqueQuads),
            translucentChunks = packChunks(transQuads),
            opaqueQuadCount = opaqueQuads.size,
            translucentQuadCount = transQuads.size,
            sizeX = sx,
            sizeY = sy,
            sizeZ = sz,
            atlasPixels = atlasPixels,
            atlasSizePx = atlasSizePx,
            atlasTilesPerRow = tilesPerRow,
        )
    }

    private fun isTopHalf(states: Map<String, String>): Boolean {
        return states["top_slot_bit"] == "1" || states["minecraft:vertical_half"] == "top"
    }

    private fun resolveStairOrCardinalDir(states: Map<String, String>): Int {
        states["weirdo_direction"]?.toIntOrNull()?.let { return it and 3 }
        return resolveCardinalString(states["minecraft:cardinal_direction"]) ?: 0
    }

    private fun resolveHorizontalDir(states: Map<String, String>): Int {
        states["direction"]?.toIntOrNull()?.let { return it and 3 }
        return resolveCardinalString(states["minecraft:cardinal_direction"]) ?: 0
    }

    private fun resolveCardinalString(dir: String?): Int? = when (dir?.lowercase()) {
        "east" -> 0
        "west" -> 1
        "south" -> 2
        "north" -> 3
        else -> null
    }

    private fun resolveShelfFacing(states: Map<String, String>): String = resolveCardinalFacing(states)

    private fun resolveCardinalFacing(states: Map<String, String>): String {
        states["minecraft:cardinal_direction"]?.lowercase()?.let {
            if (it in setOf("north", "south", "east", "west")) return it
        }
        states["minecraft:facing_direction"]?.lowercase()?.let {
            if (it in setOf("north", "south", "east", "west")) return it
        }
        states["orientation"]?.lowercase()?.substringBefore('_')?.let {
            if (it in setOf("north", "south", "east", "west")) return it
        }
        when (states["facing_direction"]?.toIntOrNull()) {
            2 -> return "north"
            3 -> return "south"
            4 -> return "west"
            5 -> return "east"
        }
        when (states["direction"]?.toIntOrNull()) {
            0 -> return "south"
            1 -> return "west"
            2 -> return "north"
            3 -> return "east"
        }
        val rot16 = states["ground_sign_direction"]?.toIntOrNull()
            ?: states["rotation"]?.toIntOrNull()
        if (rot16 != null) {
            return when (((rot16 + 2) and 15) ushr 2) {
                1 -> "west"
                2 -> "north"
                3 -> "east"
                else -> "south"
            }
        }
        return "south"
    }

    private fun resolveSixWayFacing(states: Map<String, String>, defaultFacing: String = "south"): String {
        states["minecraft:facing_direction"]?.lowercase()?.let {
            if (it in setOf("down", "up", "north", "south", "east", "west")) return it
        }
        states["orientation"]?.lowercase()?.substringBefore('_')?.let {
            if (it in setOf("down", "up", "north", "south", "east", "west")) return it
        }
        when (states["facing_direction"]?.toIntOrNull()) {
            0 -> return "down"
            1 -> return "up"
            2 -> return "north"
            3 -> return "south"
            4 -> return "west"
            5 -> return "east"
        }
        val card = resolveCardinalFacing(states)
        return if (card != "south" || states.containsKey("minecraft:cardinal_direction") ||
            states.containsKey("direction")
        ) {
            card
        } else {
            defaultFacing
        }
    }

    private fun resolveFullCubeAtlasDir(cleanName: String, worldDir: Int, states: Map<String, String>): Int {
        val isSixWay = cleanName in setOf(
            "dispenser", "dropper", "observer", "crafter", "piston", "sticky_piston", "barrel",
        )
        val isFourWay = cleanName in setOf(
            "furnace", "lit_furnace", "blast_furnace", "lit_blast_furnace", "smoker", "lit_smoker",
            "carved_pumpkin", "lit_pumpkin", "jack_o_lantern", "beehive", "bee_nest",
            "loom", "chiseled_bookshelf",
        )
        if (!isSixWay && !isFourWay) return worldDir

        val facing = if (isSixWay) {
            val def = if (cleanName == "barrel") "up" else "south"
            resolveSixWayFacing(states, defaultFacing = def)
        } else {
            resolveCardinalFacing(states)
        }
        return when (facing) {
            "down" -> when (worldDir) {
                1 -> 4
                0 -> 5
                else -> 2
            }
            "up" -> when (worldDir) {
                0 -> 4
                1 -> 5
                else -> 2
            }
            "north" -> when (worldDir) {
                5 -> 4
                4 -> 5
                0 -> 0
                1 -> 1
                else -> 2
            }
            "east" -> when (worldDir) {
                2 -> 4
                3 -> 5
                0 -> 0
                1 -> 1
                else -> 2
            }
            "west" -> when (worldDir) {
                3 -> 4
                2 -> 5
                0 -> 0
                1 -> 1
                else -> 2
            }
            else -> when (worldDir) { // south (+Z)
                4 -> 4
                5 -> 5
                0 -> 0
                1 -> 1
                else -> 2
            }
        }
    }

    private fun darkenArgb(argb: Int, factor: Float): Int {
        val a = (argb ushr 24) and 0xFF
        val r = (((argb ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun classifyShape(fullBlockName: String, states: Map<String, String>): BlockShape {
        val clean = fullBlockName.substringAfter(':').lowercase()
        return when {
            "double" in clean && "slab" in clean -> BlockShape.DOUBLE_SLAB
            clean.endsWith("_stairs") || "stairs" in clean -> BlockShape.STAIRS
            clean.endsWith("_slab") || "slab" in clean -> BlockShape.SLAB
            "trapdoor" in clean -> BlockShape.TRAPDOOR
            clean.endsWith("_door") || "_door_" in clean || clean == "wooden_door" -> BlockShape.DOOR
            clean.endsWith("_shelf") || clean == "shelf" -> BlockShape.SHELF
            "lantern" in clean && "sea_lantern" !in clean && "jack_o_lantern" !in clean -> BlockShape.LANTERN
            "torch" in clean -> BlockShape.TORCH
            "fence_gate" in clean -> BlockShape.FENCE_GATE
            clean.endsWith("_fence") || clean == "fence" || clean == "nether_brick_fence" -> BlockShape.FENCE
            clean.endsWith("_wall") || "cobblestone_wall" in clean -> BlockShape.WALL
            "glass_pane" in clean || "iron_bars" in clean -> BlockShape.PANE
            clean == "chain" -> BlockShape.CHAIN
            "end_rod" in clean || "lightning_rod" in clean -> BlockShape.ROD
            "ladder" in clean -> BlockShape.LADDER
            "campfire" in clean -> BlockShape.CAMPFIRE
            "anvil" in clean -> BlockShape.ANVIL
            "cauldron" in clean -> BlockShape.CAULDRON
            "hopper" in clean -> BlockShape.HOPPER
            "grindstone" in clean -> BlockShape.GRINDSTONE
            "stonecutter" in clean -> BlockShape.STONECUTTER
            "lectern" in clean -> BlockShape.LECTERN
            "brewing_stand" in clean -> BlockShape.BREWING_STAND
            clean == "bell" -> BlockShape.BELL
            "enchanting_table" in clean -> BlockShape.ENCHANTING_TABLE
            "end_portal_frame" in clean -> BlockShape.END_PORTAL_FRAME
            clean == "end_portal" || clean == "end_gateway" -> BlockShape.END_PORTAL
            clean == "portal" || clean == "nether_portal" -> BlockShape.PORTAL
            clean == "beacon" -> BlockShape.BEACON
            "spawner" in clean || clean == "vault" -> BlockShape.SPAWNER
            "sculk_sensor" in clean -> BlockShape.SCULK_SENSOR
            "sculk_shrieker" in clean -> BlockShape.SCULK_SHRIEKER
            clean == "dragon_egg" -> BlockShape.DRAGON_EGG
            clean == "turtle_egg" -> BlockShape.TURTLE_EGG
            clean == "sniffer_egg" -> BlockShape.SNIFFER_EGG
            clean == "cactus" -> BlockShape.CACTUS
            clean == "waterlily" || clean == "lily_pad" -> BlockShape.WATERLILY
            "dripleaf" in clean -> BlockShape.DRIPLEAF
            "sea_pickle" in clean -> BlockShape.SEA_PICKLE
            clean == "cocoa" -> BlockShape.COCOA
            clean == "chorus_flower" || clean == "chorus_plant" -> BlockShape.CHORUS
            "piston_arm" in clean || clean == "piston_head" -> BlockShape.PISTON_ARM
            "copper_golem" in clean -> BlockShape.COPPER_GOLEM
            clean == "dried_ghast" || clean == "dry_ghast" -> BlockShape.DRIED_GHAST
            clean == "painting" -> BlockShape.PAINTING
            clean == "frame" || clean == "glow_frame" || "item_frame" in clean -> BlockShape.ITEM_FRAME
            clean == "fire" || clean == "soul_fire" -> BlockShape.FIRE
            "coral_fan" in clean || ("coral" in clean && "fan" in clean) || "sea_fan" in clean -> BlockShape.CORAL_FAN
            clean == "lever" -> BlockShape.LEVER
            "tripwire_hook" in clean -> BlockShape.TRIPWIRE_HOOK
            clean == "tripwire" || clean == "trip_wire" -> BlockShape.TRIPWIRE
            clean == "candle_cake" || clean.endsWith("_candle_cake") -> BlockShape.CANDLE_CAKE
            clean == "cake" -> BlockShape.CAKE
            "amethyst_cluster" in clean || "amethyst_bud" in clean || "pointed_dripstone" in clean ||
                clean == "ice_spike" || clean == "ice_spikes" || "icicle" in clean ||
                "sulfur_spike" in clean || "sulfur_crystal" in clean -> BlockShape.CRYSTAL_SPIRE
            "flower_pot" in clean || clean.startsWith("potted_") -> BlockShape.FLOWER_POT
            "candle" in clean && "cake" !in clean -> BlockShape.CANDLE
            "sign" in clean -> BlockShape.SIGN
            "banner" in clean -> BlockShape.BANNER
            "skull" in clean || clean.endsWith("_head") -> BlockShape.HEAD
            "repeater" in clean || "comparator" in clean -> BlockShape.REPEATER
            clean == "scaffolding" -> BlockShape.SCAFFOLDING
            clean == "conduit" -> BlockShape.CONDUIT
            "daylight_detector" in clean -> BlockShape.DAYLIGHT_DETECTOR
            clean == "composter" -> BlockShape.COMPOSTER
            clean == "decorated_pot" || clean == "vase" -> BlockShape.DECORATED_POT
            clean == "heavy_core" -> BlockShape.HEAVY_CORE
            "azalea" in clean && "leaves" !in clean -> BlockShape.AZALEA
            clean == "dirt_path" || clean == "grass_path" || clean == "farmland" -> BlockShape.PATH_BLOCK
            clean == "bamboo" || clean == "bamboo_sapling" -> BlockShape.BAMBOO
            clean == "vine" || "weeping_vines" in clean || "twisting_vines" in clean ||
                "cave_vines" in clean || "glow_lichen" in clean || "sculk_vein" in clean -> BlockShape.VINE
            "chest" in clean -> BlockShape.CHEST
            clean == "bed" || clean.endsWith("_bed") -> BlockShape.BED
            "button" in clean -> BlockShape.BUTTON
            "carpet" in clean || "pressure_plate" in clean || clean == "snow_layer" ||
                clean == "top_snow" || "rail" in clean || clean == "redstone_wire" ||
                clean == "frogspawn" || clean == "leaf_litter" -> BlockShape.CARPET
            isCrossPlant(clean) -> BlockShape.PLANT_CROSS
            else -> BlockShape.FULL_CUBE
        }
    }

    private fun isCrossPlant(clean: String): Boolean {
        return clean in setOf(
            // Modern names
            "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
            "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy",
            "cornflower", "lily_of_the_valley", "wither_rose", "torchflower", "pitcher_plant",
            "sunflower", "lilac", "rose_bush", "peony", "tall_grass", "short_grass",
            "short_dry_grass", "tall_dry_grass", "bush", "firefly_bush", "fireflies_bush",
            "fern", "large_fern", "dead_bush", "seagrass", "kelp", "sugar_cane",
            "sweet_berry_bush", "nether_sprouts", "crimson_roots", "warped_roots",
            "red_mushroom", "brown_mushroom", "crimson_fungus", "warped_fungus",
            "wheat", "carrots", "potatoes", "beetroots", "nether_wart", "cobweb",
            "pink_petals", "spore_blossom", "hanging_roots", "mangrove_propagule",
            "melon_stem", "pumpkin_stem", "torchflower_crop", "pitcher_crop",
            "wildflowers", "cactus_flower", "open_eyeblossom", "closed_eyeblossom",
            // Bedrock legacy names
            "tallgrass", "double_plant", "red_flower", "yellow_flower",
            "sapling", "deadbush", "reeds", "web", "beetroot",
        ) || clean.endsWith("_sapling") || clean.endsWith("_tulip") ||
            (clean.endsWith("_coral") && "block" !in clean)
    }

    private fun classifyStyle(fullBlockName: String): Float {
        val clean = fullBlockName.substringAfter(':').lowercase()
        return when {
            "water" in clean || "lava" in clean -> STYLE_FLUID
            "glass" in clean || "ice" == clean -> STYLE_GLASS
            "leaves" in clean || isCrossPlant(clean) || "azalea" in clean -> STYLE_LEAVES
            "brick" in clean -> STYLE_BRICKS
            "plank" in clean || "door" in clean || "fence" in clean || "sign" in clean || "barrel" in clean || "shelf" in clean -> STYLE_PLANKS
            clean.endsWith("_log") || clean.endsWith("_wood") || clean.endsWith("_stem") || clean.endsWith("_hyphae") -> STYLE_LOG_SIDE
            "grass_block" == clean || clean == "grass" -> STYLE_GRASS_SIDE
            "ore" in clean || "ancient_debris" in clean -> STYLE_ORE
            "iron_block" == clean || "gold_block" == clean || "emerald_block" == clean ||
                "diamond_block" == clean || "copper" in clean || "lightning_rod" in clean || "netherite" in clean ||
                "anvil" in clean || "hopper" in clean || "iron_bars" in clean || "cauldron" in clean -> STYLE_METAL
            "glowstone" in clean || "sea_lantern" in clean || "shroomlight" in clean ||
                "redstone_lamp" in clean || "froglight" in clean -> STYLE_GLOW
            "chest" in clean || "crafting_table" in clean || "bookshelf" in clean -> STYLE_CHEST
            else -> STYLE_NOISE
        }
    }

    private fun resolveFullCubeFaceStyle(
        dir: Int,
        defaultStyle: Float,
        states: Map<String, String>,
    ): Float {
        if (defaultStyle == STYLE_LOG_SIDE) {
            val axis = states["pillar_axis"] ?: "y"
            val isEnd = when (axis) {
                "x" -> dir == 2 || dir == 3
                "z" -> dir == 4 || dir == 5
                else -> dir == 0 || dir == 1
            }
            return if (isEnd) STYLE_LOG_END else STYLE_LOG_SIDE
        }
        if (defaultStyle == STYLE_GRASS_SIDE) {
            return when (dir) {
                0 -> STYLE_NOISE
                1 -> STYLE_NOISE
                else -> STYLE_GRASS_SIDE
            }
        }
        return defaultStyle
    }

    private fun resolveFullCubeFaceColor(cleanName: String, dir: Int, defaultArgb: Int): Int {
        if (cleanName == "grass_block" || cleanName == "grass") {
            return if (dir == 1) 0xFF866043.toInt() else defaultArgb
        }
        return defaultArgb
    }

    private fun packChunks(quads: List<Quad>): List<MeshChunk> {
        if (quads.isEmpty()) return emptyList()
        val chunks = ArrayList<MeshChunk>((quads.size / MAX_QUADS_PER_CHUNK) + 1)

        var start = 0
        while (start < quads.size) {
            val count = minOf(MAX_QUADS_PER_CHUNK, quads.size - start)
            val verts = FloatArray(count * 4 * FLOATS_PER_VERTEX)
            val indices = ShortArray(count * 6)
            val lineIndices = ShortArray(count * 8)

            for (i in 0 until count) {
                val q = quads[start + i]
                val norm = q.customNormal ?: faceNormals[q.dir]

                val a = ((q.argb ushr 24) and 0xFF) / 255f
                val r = ((q.argb ushr 16) and 0xFF) / 255f
                val g = ((q.argb ushr 8) and 0xFF) / 255f
                val b = (q.argb and 0xFF) / 255f

                val x0 = q.x0; val y0 = q.y0; val z0 = q.z0
                val x1 = q.x1; val y1 = q.y1; val z1 = q.z1

                val corners = q.customCorners ?: when (q.dir) {
                    0 -> arrayOf(floatArrayOf(x0, y1, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y1, z0), floatArrayOf(x0, y1, z0))
                    1 -> arrayOf(floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1))
                    2 -> arrayOf(floatArrayOf(x1, y0, z1), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1))
                    3 -> arrayOf(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1), floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0))
                    4 -> arrayOf(floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1))
                    else -> arrayOf(floatArrayOf(x1, y0, z0), floatArrayOf(x0, y0, z0), floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0))
                }

                val uScale: Float
                val vScale: Float
                if (q.customCorners != null || q.customUvs != null) {
                    uScale = 1f
                    vScale = 1f
                } else {
                    when (q.dir) {
                        0, 1 -> { uScale = (x1 - x0); vScale = (z1 - z0) }
                        2, 3 -> { uScale = (z1 - z0); vScale = (y1 - y0) }
                        else -> { uScale = (x1 - x0); vScale = (y1 - y0) }
                    }
                }
                val quadUvs = q.customUvs ?: uvs

                val vBase = i * 4 * FLOATS_PER_VERTEX
                for (k in 0 until 4) {
                    val p = vBase + k * FLOATS_PER_VERTEX
                    val c = corners[k]
                    verts[p] = c[0]
                    verts[p + 1] = c[1]
                    verts[p + 2] = c[2]
                    verts[p + 3] = norm[0]
                    verts[p + 4] = norm[1]
                    verts[p + 5] = norm[2]
                    verts[p + 6] = quadUvs[k][0] * uScale
                    verts[p + 7] = quadUvs[k][1] * vScale
                    verts[p + 8] = r
                    verts[p + 9] = g
                    verts[p + 10] = b
                    verts[p + 11] = a
                    verts[p + 12] = q.style
                    verts[p + 13] = uScale
                    verts[p + 14] = vScale
                }

                val vertStart = i * 4
                val idxBase = i * 6
                indices[idxBase] = vertStart.toShort()
                indices[idxBase + 1] = (vertStart + 1).toShort()
                indices[idxBase + 2] = (vertStart + 2).toShort()
                indices[idxBase + 3] = vertStart.toShort()
                indices[idxBase + 4] = (vertStart + 2).toShort()
                indices[idxBase + 5] = (vertStart + 3).toShort()

                val lineBase = i * 8
                lineIndices[lineBase] = vertStart.toShort()
                lineIndices[lineBase + 1] = (vertStart + 1).toShort()
                lineIndices[lineBase + 2] = (vertStart + 1).toShort()
                lineIndices[lineBase + 3] = (vertStart + 2).toShort()
                lineIndices[lineBase + 4] = (vertStart + 2).toShort()
                lineIndices[lineBase + 5] = (vertStart + 3).toShort()
                lineIndices[lineBase + 6] = (vertStart + 3).toShort()
                lineIndices[lineBase + 7] = vertStart.toShort()
            }

            chunks.add(MeshChunk(verts, indices, count * 6, lineIndices, count * 8))
            start += count
        }
        return chunks
    }
}
