package com.example

import com.example.model.StructureSource
import com.example.model.VoxelGrid
import com.example.parser.LevelDbReader
import com.example.parser.McWorldParser
import com.example.parser.SampleWorldGenerator
import com.example.viewer3d.VoxelMeshBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater

class McWorldParserTest {

    @Test
    fun `sample mcworld detects both archive mcstructure and leveldb structuretemplate`() {
        val bytes = SampleWorldGenerator.createSampleMcWorldBytes()
        val report = McWorldParser.parseFromStream(
            inputStream = ByteArrayInputStream(bytes),
            fileName = "mundo_muestra.mcworld",
            fileSizeBytes = bytes.size.toLong(),
        )

        assertEquals("Coleccion de Muestras 3D", report.worldName)
        assertEquals(3, report.structures.size)

        val sources = report.structures.map { it.source }.toSet()
        assertTrue(sources.contains(StructureSource.ARCHIVE_FILE))
        assertTrue(sources.contains(StructureSource.LEVEL_DB))

        val lighthouse = report.structures.first { it.source == StructureSource.LEVEL_DB }
        assertEquals("faro_del_puerto.mcstructure", lighthouse.sanitizedFileName)
        assertEquals(9, lighthouse.sizeX)
        assertEquals(15, lighthouse.sizeY)
        assertEquals(9, lighthouse.sizeZ)
        assertTrue(lighthouse.solidBlockCount > 0)
        assertTrue(lighthouse.paletteEntries.any { it.name == "minecraft:stone_bricks" })

        val reparsed = McWorldParser.parseFromStream(
            inputStream = ByteArrayInputStream(lighthouse.rawBytes),
            fileName = lighthouse.sanitizedFileName,
            fileSizeBytes = lighthouse.rawBytes.size.toLong(),
        )
        assertEquals(1, reparsed.structures.size)
        assertEquals(lighthouse.solidBlockCount, reparsed.structures.first().solidBlockCount)
    }

    @Test
    fun `leveldb reader parses real zlibraw compressed ldb sstable with structuretemplate`() {
        // Build a valid LevelDB SSTable (.ldb) with compressionType=4 (kZlibRawCompression)
        val userKey = "structuretemplate_mystructure:casa_test".toByteArray(Charsets.UTF_8)
        val internalKey = ByteArray(userKey.size + 8)
        System.arraycopy(userKey, 0, internalKey, 0, userKey.size)
        val tag = (42L shl 8) or 1L // seq=42, type=Put(1)
        ByteBuffer.wrap(internalKey, userKey.size, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(tag)
        val payload = "dummy_structure_payload".toByteArray(Charsets.UTF_8)

        // Data block: 1 entry + 1 restart offset (0) + numRestarts (1)
        val dataBlockRaw = ByteArrayOutputStream().apply {
            writeVarint(this, 0) // shared
            writeVarint(this, internalKey.size) // non_shared
            writeVarint(this, payload.size) // value_len
            write(internalKey)
            write(payload)
            writeIntLE(this, 0) // restart[0]
            writeIntLE(this, 1) // numRestarts
        }.toByteArray()

        val compressedData = deflateRaw(dataBlockRaw)

        // Write data block + type(4) + crc(4)
        val sst = ByteArrayOutputStream()
        val dataOffset = 0L
        val dataSize = compressedData.size.toLong()
        sst.write(compressedData)
        sst.write(4) // kZlibRawCompression
        writeIntLE(sst, 0) // crc

        // Index block pointing to dataOffset, dataSize
        val handle = ByteArrayOutputStream().apply {
            writeVarint(this, dataOffset)
            writeVarint(this, dataSize)
        }.toByteArray()
        val indexBlockRaw = ByteArrayOutputStream().apply {
            writeVarint(this, 0)
            writeVarint(this, internalKey.size)
            writeVarint(this, handle.size)
            write(internalKey)
            write(handle)
            writeIntLE(this, 0)
            writeIntLE(this, 1)
        }.toByteArray()

        val indexOffset = sst.size().toLong()
        val indexSize = indexBlockRaw.size.toLong()
        sst.write(indexBlockRaw)
        sst.write(0) // uncompressed index block
        writeIntLE(sst, 0) // crc

        // 48-byte footer
        val footerHandles = ByteArrayOutputStream().apply {
            writeVarint(this, 0L) // metaindex offset
            writeVarint(this, 0L) // metaindex size
            writeVarint(this, indexOffset)
            writeVarint(this, indexSize)
        }.toByteArray()
        sst.write(footerHandles)
        repeat(40 - footerHandles.size) { sst.write(0) }
        val magicBytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(0xdb4775248b80fb57UL.toLong()).array()
        sst.write(magicBytes)

        val extractor = LevelDbReader.StreamingExtractor()
        extractor.feedLdb(sst.toByteArray())
        val records = extractor.buildActiveRecords()

        assertEquals(1, extractor.totalRecordsScanned)
        assertEquals(1, records.size)
        assertEquals("structuretemplate_mystructure:casa_test", records[0].key)
        assertEquals("dummy_structure_payload", String(records[0].value, Charsets.UTF_8))
    }

    @Test
    fun `voxel mesh builder performs hidden face culling for solid cubes`() {
        val indices = IntArray(8) { 0 }
        val grid = VoxelGrid(
            sizeX = 2,
            sizeY = 2,
            sizeZ = 2,
            blockPaletteIndices = indices,
            paletteColors = intArrayOf(0xFF7D7D7D.toInt()),
            paletteTranslucent = booleanArrayOf(false),
        )
        val mesh = VoxelMeshBuilder.buildMesh(grid, maxYInclusive = 1)
        assertEquals(24, mesh.opaqueQuadCount)
        assertEquals(0, mesh.translucentQuadCount)

        val sliced = VoxelMeshBuilder.buildMesh(grid, maxYInclusive = 0)
        assertEquals(16, sliced.opaqueQuadCount)
    }

    @Test
    fun `mcstructure parser handles accented names, non-default palette, and IntArrayTag indices`() {
        val root = com.example.parser.NbtTag.CompoundTag(
            mapOf(
                "format_version" to com.example.parser.NbtTag.IntTag(1),
                "size" to com.example.parser.NbtTag.ListTag(
                    3,
                    listOf(
                        com.example.parser.NbtTag.IntTag(2),
                        com.example.parser.NbtTag.IntTag(1),
                        com.example.parser.NbtTag.IntTag(1),
                    ),
                ),
                "structure" to com.example.parser.NbtTag.CompoundTag(
                    mapOf(
                        "block_indices" to com.example.parser.NbtTag.ListTag(
                            11,
                            listOf(com.example.parser.NbtTag.IntArrayTag(intArrayOf(0, 0))),
                        ),
                        "palette" to com.example.parser.NbtTag.CompoundTag(
                            mapOf(
                                "custom" to com.example.parser.NbtTag.CompoundTag(
                                    mapOf(
                                        "block_palette" to com.example.parser.NbtTag.ListTag(
                                            10,
                                            listOf(
                                                com.example.parser.NbtTag.CompoundTag(
                                                    mapOf("Name" to com.example.parser.NbtTag.StringTag("minecraft:stone")),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val nbtBytes = com.example.parser.NbtWriter.writeRootCompound("", root)
        val item = McWorldParser.parseMcStructureBytes(
            id = "test_tunel",
            rawName = "mystructure:Túnel",
            archivePath = "db/structuretemplate_mystructure:Túnel",
            source = StructureSource.LEVEL_DB,
            bytes = nbtBytes,
        )!!

        assertEquals("Tunel.mcstructure", item.sanitizedFileName)
        assertEquals(2, item.solidBlockCount)
        assertEquals(1, item.paletteEntries.size)
        assertEquals("minecraft:stone", item.paletteEntries[0].name)
    }

    @Test
    fun `voxel mesh builder creates accurate non-cube models for stairs slabs lanterns and fences`() {
        // 4 blocks in X: [0]=oak_stairs, [1]=stone_slab, [2]=lantern, [3]=oak_fence
        val grid = VoxelGrid(
            sizeX = 4,
            sizeY = 1,
            sizeZ = 1,
            blockPaletteIndices = intArrayOf(0, 1, 2, 3),
            paletteColors = intArrayOf(
                0xFFA2824E.toInt(),
                0xFF7D7D7D.toInt(),
                0xFFF5A623.toInt(),
                0xFFA2824E.toInt(),
            ),
            paletteTranslucent = booleanArrayOf(false, false, false, false),
            paletteBlockNames = arrayOf(
                "minecraft:oak_stairs",
                "minecraft:stone_slab",
                "minecraft:lantern",
                "minecraft:oak_fence",
            ),
            paletteStates = arrayOf(
                mapOf("weirdo_direction" to "0"),
                mapOf("top_slot_bit" to "1"),
                mapOf("hanging" to "1"),
                emptyMap(),
            ),
        )
        val mesh = VoxelMeshBuilder.buildMesh(grid, maxYInclusive = 0)
        // stairs (2 boxes = 12) + slab (1 box = 6) + hanging lantern (3 boxes = 18) + fence (1 post = 6) = 42 quads
        assertEquals(42, mesh.opaqueQuadCount)
    }

    @Test
    fun `mcstructure parser groups same material across different block orientations`() {
        val root = com.example.parser.NbtTag.CompoundTag(
            mapOf(
                "format_version" to com.example.parser.NbtTag.IntTag(1),
                "size" to com.example.parser.NbtTag.ListTag(
                    3,
                    listOf(
                        com.example.parser.NbtTag.IntTag(3),
                        com.example.parser.NbtTag.IntTag(1),
                        com.example.parser.NbtTag.IntTag(1),
                    ),
                ),
                "structure" to com.example.parser.NbtTag.CompoundTag(
                    mapOf(
                        "block_indices" to com.example.parser.NbtTag.ListTag(
                            9,
                            listOf(
                                com.example.parser.NbtTag.ListTag(
                                    3,
                                    listOf(
                                        com.example.parser.NbtTag.IntTag(0),
                                        com.example.parser.NbtTag.IntTag(1),
                                        com.example.parser.NbtTag.IntTag(2),
                                    ),
                                ),
                            ),
                        ),
                        "palette" to com.example.parser.NbtTag.CompoundTag(
                            mapOf(
                                "default" to com.example.parser.NbtTag.CompoundTag(
                                    mapOf(
                                        "block_palette" to com.example.parser.NbtTag.ListTag(
                                            10,
                                            listOf(
                                                com.example.parser.NbtTag.CompoundTag(
                                                    mapOf(
                                                        "name" to com.example.parser.NbtTag.StringTag("minecraft:oak_stairs"),
                                                        "states" to com.example.parser.NbtTag.CompoundTag(
                                                            mapOf("weirdo_direction" to com.example.parser.NbtTag.IntTag(0)),
                                                        ),
                                                    ),
                                                ),
                                                com.example.parser.NbtTag.CompoundTag(
                                                    mapOf(
                                                        "name" to com.example.parser.NbtTag.StringTag("minecraft:oak_stairs"),
                                                        "states" to com.example.parser.NbtTag.CompoundTag(
                                                            mapOf("weirdo_direction" to com.example.parser.NbtTag.IntTag(2)),
                                                        ),
                                                    ),
                                                ),
                                                com.example.parser.NbtTag.CompoundTag(
                                                    mapOf(
                                                        "name" to com.example.parser.NbtTag.StringTag("minecraft:stone"),
                                                        "states" to com.example.parser.NbtTag.CompoundTag(emptyMap()),
                                                    ),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val nbtBytes = com.example.parser.NbtWriter.writeRootCompound("", root)
        val item = McWorldParser.parseMcStructureBytes(
            id = "test_grouped",
            rawName = "grouped",
            archivePath = "grouped.mcstructure",
            source = StructureSource.STANDALONE_FILE,
            bytes = nbtBytes,
        )!!

        assertEquals(2, item.paletteEntries.size)
        val stairsEntry = item.paletteEntries.first { it.name == "minecraft:oak_stairs" }
        assertEquals(2, stairsEntry.count)
    }

    @Test
    fun `mesh chunks include quad perimeter line indices and minecraft block texture generator produces textured pixels`() {
        val grid = VoxelGrid(
            sizeX = 2,
            sizeY = 1,
            sizeZ = 1,
            blockPaletteIndices = intArrayOf(0, 1),
            paletteColors = intArrayOf(0xFFA2824E.toInt(), 0xFF7D7D7D.toInt()),
            paletteTranslucent = booleanArrayOf(false, false),
            paletteBlockNames = arrayOf("minecraft:oak_planks", "minecraft:stone_slab"),
            paletteStates = arrayOf(emptyMap(), emptyMap()),
        )
        val mesh = VoxelMeshBuilder.buildMesh(grid, maxYInclusive = 0)
        assertTrue(mesh.opaqueChunks.isNotEmpty())
        assertTrue(mesh.atlasSizePx >= 16)
        assertTrue(mesh.atlasTilesPerRow >= 1)
        assertEquals(mesh.atlasSizePx * mesh.atlasSizePx, mesh.atlasPixels.size)
        val chunk = mesh.opaqueChunks.first()
        assertEquals((chunk.indexCount / 6) * 8, chunk.lineIndexCount)
        assertEquals(chunk.lineIndexCount, chunk.lineIndices.size)

        val planksPixels = com.example.ui.MinecraftBlockTextureGenerator.generatePixels("minecraft:oak_planks", 0xFFA2824E.toInt())
        assertEquals(256, planksPixels.size)
        assertTrue(planksPixels.toSet().size > 2)

        val stairPixels = com.example.ui.MinecraftBlockTextureGenerator.generatePixels("minecraft:oak_stairs", 0xFFA2824E.toInt())
        assertEquals(256, stairPixels.size)
        // Top-left quadrant of stair icon should be transparent
        assertEquals(0, stairPixels[0])

        val lanternPixels = com.example.ui.MinecraftBlockTextureGenerator.generatePixels("minecraft:lantern", 0xFFF5A623.toInt())
        assertEquals(256, lanternPixels.size)
        assertTrue(lanternPixels.any { it != 0 })

        val modernBlocks = listOf(
            "minecraft:observer",
            "minecraft:copper_grate",
            "minecraft:beacon",
            "minecraft:sculk_sensor",
            "minecraft:crafter",
            "minecraft:cherry_log",
            "minecraft:red_glazed_terracotta",
            "minecraft:chiseled_stone_bricks",
            "minecraft:deepslate_copper_ore",
        )
        for (blockName in modernBlocks) {
            val resolved = com.example.parser.BlockColorMapper.resolve(blockName)
            val pixels = com.example.ui.MinecraftBlockTextureGenerator.generatePixels(blockName, resolved.colorArgb)
            assertEquals(256, pixels.size)
            assertTrue("Expected distinct pixels for $blockName", pixels.toSet().size > 1)
        }
    }

    @Test
    fun `voxel mesh builder classifies extended minecraft non-cube blocks and bedrock legacy plant ids`() {
        assertEquals(VoxelMeshBuilder.BlockShape.LEVER, VoxelMeshBuilder.classifyShape("minecraft:lever", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.BEACON, VoxelMeshBuilder.classifyShape("minecraft:beacon", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SPAWNER, VoxelMeshBuilder.classifyShape("minecraft:mob_spawner", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.PORTAL, VoxelMeshBuilder.classifyShape("minecraft:portal", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.CACTUS, VoxelMeshBuilder.classifyShape("minecraft:cactus", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.WATERLILY, VoxelMeshBuilder.classifyShape("minecraft:waterlily", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.DRAGON_EGG, VoxelMeshBuilder.classifyShape("minecraft:dragon_egg", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SCULK_SENSOR, VoxelMeshBuilder.classifyShape("minecraft:sculk_sensor", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SCULK_SHRIEKER, VoxelMeshBuilder.classifyShape("minecraft:sculk_shrieker", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.DRIPLEAF, VoxelMeshBuilder.classifyShape("minecraft:big_dripleaf", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SEA_PICKLE, VoxelMeshBuilder.classifyShape("minecraft:sea_pickle", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.PLANT_CROSS, VoxelMeshBuilder.classifyShape("minecraft:tallgrass", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.PLANT_CROSS, VoxelMeshBuilder.classifyShape("minecraft:red_flower", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.PLANT_CROSS, VoxelMeshBuilder.classifyShape("minecraft:web", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SHELF, VoxelMeshBuilder.classifyShape("minecraft:oak_shelf", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SHELF, VoxelMeshBuilder.classifyShape("minecraft:cherry_shelf", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.SHELF, VoxelMeshBuilder.classifyShape("minecraft:bamboo_shelf", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.FULL_CUBE, VoxelMeshBuilder.classifyShape("minecraft:bookshelf", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.FULL_CUBE, VoxelMeshBuilder.classifyShape("minecraft:chiseled_bookshelf", emptyMap()))
    }

    @Test
    fun `shelf 3d model and icon build cleanly and same material blocks share exact color and texture`() {
        val oakColor = com.example.parser.BlockColorMapper.resolve("minecraft:oak_planks").colorArgb
        assertEquals(oakColor, com.example.parser.BlockColorMapper.resolve("minecraft:oak_trapdoor").colorArgb)
        assertEquals(oakColor, com.example.parser.BlockColorMapper.resolve("minecraft:trapdoor").colorArgb)
        assertEquals(oakColor, com.example.parser.BlockColorMapper.resolve("minecraft:oak_stairs").colorArgb)
        assertEquals(oakColor, com.example.parser.BlockColorMapper.resolve("minecraft:oak_slab").colorArgb)
        assertEquals(oakColor, com.example.parser.BlockColorMapper.resolve("minecraft:oak_door").colorArgb)
        assertEquals(oakColor, com.example.parser.BlockColorMapper.resolve("minecraft:oak_fence").colorArgb)

        // Legacy Bedrock state resolution
        val spruceColor = com.example.parser.BlockColorMapper.resolve("minecraft:spruce_planks").colorArgb
        assertEquals(
            spruceColor,
            com.example.parser.BlockColorMapper.resolve("minecraft:planks", mapOf("wood_type" to "spruce")).colorArgb,
        )

        // Stone & copper derivatives match parent materials
        assertEquals(
            com.example.parser.BlockColorMapper.resolve("minecraft:cobblestone").colorArgb,
            com.example.parser.BlockColorMapper.resolve("minecraft:cobblestone_stairs").colorArgb,
        )
        assertEquals(
            com.example.parser.BlockColorMapper.resolve("minecraft:mossy_cobblestone").colorArgb,
            com.example.parser.BlockColorMapper.resolve("minecraft:mossy_cobblestone_wall").colorArgb,
        )
        assertEquals(
            com.example.parser.BlockColorMapper.resolve("minecraft:smooth_stone").colorArgb,
            com.example.parser.BlockColorMapper.resolve("minecraft:smooth_stone_slab").colorArgb,
        )
        assertEquals(
            com.example.parser.BlockColorMapper.resolve("minecraft:oxidized_copper").colorArgb,
            com.example.parser.BlockColorMapper.resolve("minecraft:waxed_oxidized_cut_copper_stairs").colorArgb,
        )

        // 2D Shelf icon & 3D Shelf mesh (7 boxes = 42 quads)
        val shelfColor = com.example.parser.BlockColorMapper.resolve("minecraft:oak_shelf").colorArgb
        val shelfSprite = com.example.ui.MinecraftBlockTextureGenerator.generatePixels("minecraft:oak_shelf", shelfColor)
        assertEquals(256, shelfSprite.size)
        assertTrue(shelfSprite.toSet().size > 3)

        val shelfGrid = VoxelGrid(
            sizeX = 1,
            sizeY = 1,
            sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(shelfColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:oak_shelf"),
            paletteStates = arrayOf(mapOf("minecraft:cardinal_direction" to "north")),
        )
        val shelfMesh = VoxelMeshBuilder.buildMesh(shelfGrid)
        assertEquals(42, shelfMesh.opaqueQuadCount)

        // Oak trapdoor keeps true oak wood color on frame & solid edges + open window cutouts on broad face
        val oakPlanks = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D("minecraft:oak_planks", oakColor, 2f, 0)
        val oakTrapEdge = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D("minecraft:oak_trapdoor", oakColor, 2f, 2)
        val oakTrapFace = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D("minecraft:oak_trapdoor", oakColor, 14f, 0)
        assertTrue(oakPlanks.contentEquals(oakTrapEdge))
        assertEquals(oakPlanks[0], oakTrapFace[0])
        assertEquals(0, oakTrapFace[4 * 16 + 4]) // Transparent window cutout
    }

    @Test
    fun `extended block catalog classifies and builds 3d models and textures for all newly added blocks`() {
        val expectedShapes = listOf(
            "minecraft:copper_golem_statue" to VoxelMeshBuilder.BlockShape.COPPER_GOLEM,
            "minecraft:oxidized_copper_golem_statue" to VoxelMeshBuilder.BlockShape.COPPER_GOLEM,
            "minecraft:dried_ghast" to VoxelMeshBuilder.BlockShape.DRIED_GHAST,
            "minecraft:painting" to VoxelMeshBuilder.BlockShape.PAINTING,
            "minecraft:red_candle_cake" to VoxelMeshBuilder.BlockShape.CANDLE_CAKE,
            "minecraft:tripwire" to VoxelMeshBuilder.BlockShape.TRIPWIRE,
            "minecraft:comparator" to VoxelMeshBuilder.BlockShape.REPEATER,
            "minecraft:calibrated_sculk_sensor" to VoxelMeshBuilder.BlockShape.SCULK_SENSOR,
            "minecraft:chorus_plant" to VoxelMeshBuilder.BlockShape.CHORUS,
            "minecraft:chorus_flower" to VoxelMeshBuilder.BlockShape.CHORUS,
            "minecraft:ice_spike" to VoxelMeshBuilder.BlockShape.CRYSTAL_SPIRE,
            "minecraft:sulfur_spike" to VoxelMeshBuilder.BlockShape.CRYSTAL_SPIRE,
            "minecraft:pointed_dripstone" to VoxelMeshBuilder.BlockShape.CRYSTAL_SPIRE,
            "minecraft:weeping_vines" to VoxelMeshBuilder.BlockShape.VINE,
            "minecraft:twisting_vines" to VoxelMeshBuilder.BlockShape.VINE,
            "minecraft:cave_vines" to VoxelMeshBuilder.BlockShape.VINE,
            "minecraft:firefly_bush" to VoxelMeshBuilder.BlockShape.PLANT_CROSS,
            "minecraft:short_dry_grass" to VoxelMeshBuilder.BlockShape.PLANT_CROSS,
            "minecraft:mangrove_propagule" to VoxelMeshBuilder.BlockShape.PLANT_CROSS,
            "minecraft:tube_coral_wall_fan" to VoxelMeshBuilder.BlockShape.CORAL_FAN,
            "minecraft:vase" to VoxelMeshBuilder.BlockShape.DECORATED_POT,
            "minecraft:stonecutter_block" to VoxelMeshBuilder.BlockShape.STONECUTTER,
            "minecraft:oxidized_lightning_rod" to VoxelMeshBuilder.BlockShape.ROD,
        )

        val names = expectedShapes.map { it.first }.toTypedArray()
        val colors = IntArray(names.size) { i -> com.example.parser.BlockColorMapper.resolve(names[i]).colorArgb }
        val translucent = BooleanArray(names.size) { i -> com.example.parser.BlockColorMapper.resolve(names[i]).isTranslucent }
        val states = Array(names.size) { mapOf("minecraft:cardinal_direction" to "east") }

        for ((idx, pair) in expectedShapes.withIndex()) {
            assertEquals("Wrong shape for ${pair.first}", pair.second, VoxelMeshBuilder.classifyShape(pair.first, states[idx]))
            val px = com.example.ui.MinecraftBlockTextureGenerator.generatePixels(pair.first, colors[idx])
            assertEquals(256, px.size)
            assertTrue("Expected distinct sprite pixels for ${pair.first}", px.toSet().size > 1)
        }

        val grid = VoxelGrid(
            sizeX = names.size,
            sizeY = 1,
            sizeZ = 1,
            blockPaletteIndices = IntArray(names.size) { it },
            paletteColors = colors,
            paletteTranslucent = translucent,
            paletteBlockNames = names,
            paletteStates = states,
        )
        val mesh = VoxelMeshBuilder.buildMesh(grid)
        assertTrue(mesh.opaqueQuadCount > names.size * 6)
        assertTrue(mesh.translucentQuadCount >= 6)

        // Copper golem oxidized vs fresh should differ in color while sharing the 9-box statue geometry (54 quads)
        val golemGrid = VoxelGrid(
            sizeX = 1,
            sizeY = 1,
            sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(com.example.parser.BlockColorMapper.resolve("minecraft:copper_golem_statue").colorArgb),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:copper_golem_statue"),
            paletteStates = arrayOf(mapOf("minecraft:cardinal_direction" to "north")),
        )
        assertEquals(54, VoxelMeshBuilder.buildMesh(golemGrid).opaqueQuadCount)

        // Hollow Flower Pot (6 boxes = 36 quads) and potted flower (9 boxes = 54 quads) + opaque 3D pot clay tile
        assertEquals(VoxelMeshBuilder.BlockShape.FLOWER_POT, VoxelMeshBuilder.classifyShape("minecraft:flower_pot", emptyMap()))
        assertEquals(VoxelMeshBuilder.BlockShape.FLOWER_POT, VoxelMeshBuilder.classifyShape("minecraft:potted_poppy", emptyMap()))
        val potColor = com.example.parser.BlockColorMapper.resolve("minecraft:flower_pot").colorArgb
        assertEquals(potColor, com.example.parser.BlockColorMapper.resolve("minecraft:potted_poppy").colorArgb)
        val potGrid = VoxelGrid(
            sizeX = 1, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(potColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:flower_pot"),
            paletteStates = arrayOf(emptyMap()),
        )
        assertEquals(36, VoxelMeshBuilder.buildMesh(potGrid).opaqueQuadCount)
        val pot3DTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D("minecraft:flower_pot", potColor, 0f, 4)
        assertTrue(pot3DTile.all { (it ushr 24) == 0xFF })

        val pottedGrid = VoxelGrid(
            sizeX = 1, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(potColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:potted_poppy"),
            paletteStates = arrayOf(emptyMap()),
        )
        assertEquals(54, VoxelMeshBuilder.buildMesh(pottedGrid).opaqueQuadCount)

        // Decorated Pot (4 boxes = 24 quads)
        val decPotColor = com.example.parser.BlockColorMapper.resolve("minecraft:decorated_pot").colorArgb
        val decPotGrid = VoxelGrid(
            sizeX = 1, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(decPotColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:decorated_pot"),
            paletteStates = arrayOf(emptyMap()),
        )
        assertEquals(24, VoxelMeshBuilder.buildMesh(decPotGrid).opaqueQuadCount)

        // Rotated Dried Ghast (10x10x10 head + 6 low tentacles = 7 boxes = 42 quads) + non-empty 2D sprite & opaque 3D tile
        val ghastColor = com.example.parser.BlockColorMapper.resolve("minecraft:dried_ghast").colorArgb
        val ghastGrid = VoxelGrid(
            sizeX = 1, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0),
            paletteColors = intArrayOf(ghastColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:dried_ghast"),
            paletteStates = arrayOf(mapOf("minecraft:cardinal_direction" to "west")),
        )
        assertEquals(42, VoxelMeshBuilder.buildMesh(ghastGrid).opaqueQuadCount)
        val ghast2d = com.example.ui.MinecraftBlockTextureGenerator.generatePixels("minecraft:dried_ghast", ghastColor)
        assertEquals(256, ghast2d.size)
        assertTrue(ghast2d.toSet().size > 3)
        val ghast3dTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D("minecraft:dried_ghast", ghastColor, 0f, 4)
        assertTrue(ghast3dTile.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun `all directional 3d models and cube front textures rotate with block states`() {
        fun singleBlockMesh(name: String, states: Map<String, String>): VoxelMeshBuilder.VoxelMeshData {
            val resolved = com.example.parser.BlockColorMapper.resolve(name, states)
            val grid = VoxelGrid(
                sizeX = 1, sizeY = 1, sizeZ = 1,
                blockPaletteIndices = intArrayOf(0),
                paletteColors = intArrayOf(resolved.colorArgb),
                paletteTranslucent = booleanArrayOf(resolved.isTranslucent),
                paletteBlockNames = arrayOf(name),
                paletteStates = arrayOf(states),
            )
            return VoxelMeshBuilder.buildMesh(grid)
        }

        // 1. Chest latch rotates from +Z (south) to +X (east) and -Z (north)
        fun maxZFromMesh(mesh: VoxelMeshBuilder.VoxelMeshData): Float {
            val v = mesh.opaqueChunks.first().vertices
            var m = Float.NEGATIVE_INFINITY
            for (i in 0 until v.size step VoxelMeshBuilder.FLOATS_PER_VERTEX) {
                if (v[i + 2] > m) m = v[i + 2]
            }
            return m
        }
        fun maxXFromMesh(mesh: VoxelMeshBuilder.VoxelMeshData): Float {
            val v = mesh.opaqueChunks.first().vertices
            var m = Float.NEGATIVE_INFINITY
            for (i in 0 until v.size step VoxelMeshBuilder.FLOATS_PER_VERTEX) {
                if (v[i] > m) m = v[i]
            }
            return m
        }
        val chestSouth = singleBlockMesh("minecraft:chest", mapOf("minecraft:cardinal_direction" to "south"))
        val chestEast = singleBlockMesh("minecraft:chest", mapOf("minecraft:cardinal_direction" to "east"))
        assertTrue(maxZFromMesh(chestSouth) > 0.99f && maxXFromMesh(chestSouth) < 0.96f)
        assertTrue(maxXFromMesh(chestEast) > 0.99f && maxZFromMesh(chestEast) < 0.96f)

        // 2. Sideways hopper points spout toward +X when east
        val hopperEast = singleBlockMesh("minecraft:hopper", mapOf("facing_direction" to "5"))
        val hopperDown = singleBlockMesh("minecraft:hopper", mapOf("facing_direction" to "0"))
        assertEquals(18, hopperEast.opaqueQuadCount)
        assertEquals(18, hopperDown.opaqueQuadCount)
        assertTrue(maxXFromMesh(hopperEast) > 0.99f)

        // 3. Bed head has oak frame + blanket + pillow + 2 corner legs (5 boxes = 30 quads), foot has no pillow (4 boxes = 24 quads)
        assertEquals(30, singleBlockMesh("minecraft:red_bed", mapOf("direction" to "1", "head_piece_bit" to "1")).opaqueQuadCount)
        assertEquals(24, singleBlockMesh("minecraft:red_bed", mapOf("direction" to "1", "head_piece_bit" to "0")).opaqueQuadCount)

        // 4. Multi-wall vine (bits = 5 = two walls) vs single-wall vine
        assertEquals(12, singleBlockMesh("minecraft:vine", mapOf("vine_direction_bits" to "5")).opaqueQuadCount)
        assertEquals(6, singleBlockMesh("minecraft:vine", mapOf("vine_direction_bits" to "1")).opaqueQuadCount)

        // 5. All remaining oriented models build cleanly in rotated states
        assertEquals(24, singleBlockMesh("minecraft:rail", mapOf("rail_direction" to "6")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:anvil", mapOf("minecraft:cardinal_direction" to "west")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:grindstone", mapOf("direction" to "2", "attachment" to "hanging")).opaqueQuadCount)
        assertEquals(12, singleBlockMesh("minecraft:stonecutter_block", mapOf("minecraft:cardinal_direction" to "north")).opaqueQuadCount)
        assertEquals(30, singleBlockMesh("minecraft:lectern", mapOf("minecraft:cardinal_direction" to "east")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:bell", mapOf("direction" to "3", "attachment" to "side")).opaqueQuadCount)
        assertEquals(12, singleBlockMesh("minecraft:lever", mapOf("lever_direction" to "north", "open_bit" to "1")).opaqueQuadCount)
        assertEquals(12, singleBlockMesh("minecraft:tripwire_hook", mapOf("direction" to "2")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:repeater", mapOf("minecraft:cardinal_direction" to "west", "repeater_delay" to "3")).opaqueQuadCount)
        assertEquals(24, singleBlockMesh("minecraft:comparator", mapOf("minecraft:cardinal_direction" to "north")).opaqueQuadCount)
        assertEquals(6, singleBlockMesh("minecraft:oak_wall_sign", mapOf("facing_direction" to "4")).opaqueQuadCount)
        assertEquals(12, singleBlockMesh("minecraft:oak_standing_sign", mapOf("ground_sign_direction" to "8")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:white_banner", mapOf("ground_sign_direction" to "4")).opaqueQuadCount + 4)
        assertEquals(42, singleBlockMesh("minecraft:dragon_head", mapOf("facing_direction" to "2")).opaqueQuadCount)
        assertEquals(36, singleBlockMesh("minecraft:piglin_head", mapOf("facing_direction" to "2")).opaqueQuadCount)
        assertEquals(6, singleBlockMesh("minecraft:conduit", emptyMap()).opaqueQuadCount)
        assertEquals(6, singleBlockMesh("minecraft:heavy_core", emptyMap()).opaqueQuadCount)
        assertEquals(30, singleBlockMesh("minecraft:frame", mapOf("facing_direction" to "3")).opaqueQuadCount)
        assertEquals(30, singleBlockMesh("minecraft:glow_frame", mapOf("facing_direction" to "1")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:lantern", mapOf("hanging" to "0")).opaqueQuadCount)
        assertEquals(18, singleBlockMesh("minecraft:lantern", mapOf("hanging" to "1")).opaqueQuadCount)
        assertEquals(12, singleBlockMesh("minecraft:wall_torch", mapOf("torch_facing_direction" to "north")).opaqueQuadCount)
        assertEquals(12, singleBlockMesh("minecraft:piston_arm_collision", mapOf("facing_direction" to "4")).opaqueQuadCount)

        // 6. Directional full cubes rotate their front face tile in the texture atlas
        fun quadTileIndex(mesh: VoxelMeshBuilder.VoxelMeshData, normalX: Float, normalY: Float, normalZ: Float): Int {
            val v = mesh.opaqueChunks.first().vertices
            for (i in 0 until v.size step VoxelMeshBuilder.FLOATS_PER_VERTEX) {
                if (v[i + 3] == normalX && v[i + 4] == normalY && v[i + 5] == normalZ) {
                    return v[i + 12].toInt()
                }
            }
            return -1
        }
        val furnaceNorth = singleBlockMesh("minecraft:furnace", mapOf("facing_direction" to "2"))
        val tileNorthFront = quadTileIndex(furnaceNorth, 0f, 0f, -1f) // -Z (north) gets front mouth
        val tileNorthBack = quadTileIndex(furnaceNorth, 0f, 0f, 1f)   // +Z (south) gets plain stone
        assertTrue(tileNorthFront >= 0 && tileNorthBack >= 0 && tileNorthFront != tileNorthBack)

        val observerUp = singleBlockMesh("minecraft:observer", mapOf("minecraft:facing_direction" to "up"))
        val tileObsTop = quadTileIndex(observerUp, 0f, 1f, 0f)
        val tileObsBottom = quadTileIndex(observerUp, 0f, -1f, 0f)
        val tileObsSide = quadTileIndex(observerUp, 1f, 0f, 0f)
        assertTrue(tileObsTop != tileObsSide && tileObsBottom != tileObsSide && tileObsTop != tileObsBottom)
    }

    @Test
    fun `vanilla geometry and cutout textures match in-game clusters walls gates bars spires and plants`() {
        fun singleMesh(name: String, states: Map<String, String> = emptyMap()): VoxelMeshBuilder.VoxelMeshData {
            val resolved = com.example.parser.BlockColorMapper.resolve(name, states)
            val grid = VoxelGrid(
                sizeX = 1, sizeY = 1, sizeZ = 1,
                blockPaletteIndices = intArrayOf(0),
                paletteColors = intArrayOf(resolved.colorArgb),
                paletteTranslucent = booleanArrayOf(resolved.isTranslucent),
                paletteBlockNames = arrayOf(name),
                paletteStates = arrayOf(states),
            )
            return VoxelMeshBuilder.buildMesh(grid)
        }

        fun maxYFromMesh(mesh: VoxelMeshBuilder.VoxelMeshData): Float {
            val v = mesh.opaqueChunks.first().vertices
            var m = Float.NEGATIVE_INFINITY
            for (i in 0 until v.size step VoxelMeshBuilder.FLOATS_PER_VERTEX) {
                if (v[i + 1] > m) m = v[i + 1]
            }
            return m
        }

        // Candles & Sea Pickles scale 1..4 by state
        assertEquals(12, singleMesh("minecraft:candle", mapOf("candles" to "0", "lit" to "0")).opaqueQuadCount)
        assertEquals(48, singleMesh("minecraft:candle", mapOf("candles" to "3", "lit" to "0")).opaqueQuadCount)
        assertEquals(12, singleMesh("minecraft:sea_pickle", mapOf("cluster_count" to "0")).opaqueQuadCount)
        assertEquals(48, singleMesh("minecraft:sea_pickle", mapOf("cluster_count" to "3")).opaqueQuadCount)

        // Spires (dripstone, sulfur) emit 4 double-sided X-plane quads; hanging icicle adds 4 double-sided perimeter fringe quads (12 total)
        for (spireName in listOf("minecraft:icicle", "minecraft:pointed_dripstone", "minecraft:sulfur_spike")) {
            val spireMesh = singleMesh(spireName, mapOf("hanging" to "1", "dripstone_thickness" to "tip"))
            val expectedQuads = if (spireName == "minecraft:icicle") 12 else 4
            assertEquals("Expected $expectedQuads quads for $spireName", expectedQuads, spireMesh.opaqueQuadCount)
            val color = com.example.parser.BlockColorMapper.resolve(spireName).colorArgb
            val spireTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
                fullBlockName = spireName,
                fallbackColorArgb = color,
                styleTag = 14f,
                dir = 4,
                variant = "spire_down_tip",
            )
            assertTrue("Expected transparent alpha cutout around $spireName", spireTile.any { (it ushr 24) == 0 })
            assertTrue("Expected visible solid pixels for $spireName", spireTile.any { (it ushr 24) == 0xFF })
        }

        val lilacMesh = singleMesh("minecraft:lilac", mapOf("upper_block_bit" to "1"))
        assertEquals(4, lilacMesh.opaqueQuadCount)
        val lilacTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:lilac",
            fallbackColorArgb = com.example.parser.BlockColorMapper.resolve("minecraft:lilac").colorArgb,
            styleTag = 5f,
            dir = 4,
            variant = "plant_upper",
        )
        assertTrue(lilacTile.any { (it ushr 24) == 0 })
        assertTrue(lilacTile.any { (it ushr 24) == 0xFF })

        // Flat ground petals & wildflowers hug the ground cleanly
        for (groundPlant in listOf("minecraft:pink_petals", "minecraft:wildflowers")) {
            val m = singleMesh(groundPlant, mapOf("growth" to "3"))
            assertEquals(2, m.opaqueQuadCount)
            assertTrue(maxYFromMesh(m) < 0.1f)
            val tile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
                fullBlockName = groundPlant,
                fallbackColorArgb = com.example.parser.BlockColorMapper.resolve(groundPlant).colorArgb,
                styleTag = 5f,
                dir = 0,
                variant = "ground_4",
            )
            assertTrue(tile.any { (it ushr 24) == 0 })
            assertTrue(tile.any { (it ushr 24) == 0xFF })
        }

        // Cobblestone wall inline straight middle block omits post (6 quads), end blocks emit post + arm (12 each)
        val wallColor = com.example.parser.BlockColorMapper.resolve("minecraft:cobblestone_wall").colorArgb
        val wallRowGrid = VoxelGrid(
            sizeX = 3, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0, 0, 0),
            paletteColors = intArrayOf(wallColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:cobblestone_wall"),
            paletteStates = arrayOf(emptyMap()),
        )
        assertEquals(30, VoxelMeshBuilder.buildMesh(wallRowGrid).opaqueQuadCount)

        // Open vs closed fence gate geometry
        assertEquals(30, singleMesh("minecraft:oak_fence_gate", mapOf("open_bit" to "0")).opaqueQuadCount)
        assertEquals(48, singleMesh("minecraft:oak_fence_gate", mapOf("open_bit" to "1")).opaqueQuadCount)

        // Straight 3-block iron bars emit double-sided cutout lattice planes
        val barsColor = com.example.parser.BlockColorMapper.resolve("minecraft:iron_bars").colorArgb
        val barsRowGrid = VoxelGrid(
            sizeX = 3, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(0, 0, 0),
            paletteColors = intArrayOf(barsColor),
            paletteTranslucent = booleanArrayOf(false),
            paletteBlockNames = arrayOf("minecraft:iron_bars"),
            paletteStates = arrayOf(emptyMap()),
        )
        assertTrue(VoxelMeshBuilder.buildMesh(barsRowGrid).opaqueQuadCount > 2)
        val barsTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:iron_bars",
            fallbackColorArgb = barsColor,
            styleTag = 14f,
            dir = 4,
            variant = "bars",
        )
        assertTrue(barsTile.any { (it ushr 24) == 0 })
        assertTrue(barsTile.any { (it ushr 24) == 0xFF })

        // Standing banner reaches full ~1.8 block height & double-sided tilted drape
        val bannerMesh = singleMesh("minecraft:white_banner", mapOf("ground_sign_direction" to "4"))
        assertEquals(14, bannerMesh.opaqueQuadCount)
        assertTrue(maxYFromMesh(bannerMesh) > 1.75f)

        // Brewing stand emits 3 separate corner pads + central rod + iron holder arms (9 boxes = 54 quads)
        assertEquals(54, singleMesh("minecraft:brewing_stand").opaqueQuadCount)

        // Glass panes: continuous straight panes omit internal dividers, cull stacked top/bottom seams, and never squash UVs
        val glassPaneColor = com.example.parser.BlockColorMapper.resolve("minecraft:glass_pane").colorArgb
        val paneWindowGrid = VoxelGrid(
            sizeX = 4, sizeY = 1, sizeZ = 1,
            blockPaletteIndices = intArrayOf(1, 0, 0, 1),
            paletteColors = intArrayOf(glassPaneColor, 0xFF7D7D7D.toInt()),
            paletteTranslucent = booleanArrayOf(true, false),
            paletteBlockNames = arrayOf("minecraft:glass_pane", "minecraft:stone"),
            paletteStates = arrayOf(emptyMap(), emptyMap()),
        )
        val paneWindowMesh = VoxelMeshBuilder.buildMesh(paneWindowGrid)
        // 2 straight connected glass panes: 4 quads each (top + bot + front + back) = 8 translucent quads
        assertEquals(8, paneWindowMesh.translucentQuadCount)
        val transVerts = paneWindowMesh.translucentChunks.first().vertices
        for (i in 0 until transVerts.size step VoxelMeshBuilder.FLOATS_PER_VERTEX) {
            assertEquals(1f, transVerts[i + 13], 0.001f)
            assertEquals(1f, transVerts[i + 14], 0.001f)
        }

        // Vertically stacked 2-block-tall glass pane culls shared horizontal seam between y=0 and y=1
        val tallPaneGrid = VoxelGrid(
            sizeX = 3, sizeY = 2, sizeZ = 1,
            blockPaletteIndices = intArrayOf(
                1, 1,
                0, 0,
                1, 1,
            ),
            paletteColors = intArrayOf(glassPaneColor, 0xFF7D7D7D.toInt()),
            paletteTranslucent = booleanArrayOf(true, false),
            paletteBlockNames = arrayOf("minecraft:glass_pane", "minecraft:stone"),
            paletteStates = arrayOf(emptyMap(), emptyMap()),
        )
        // Each pane emits front + back + 1 exposed horizontal rim = 3 quads each -> 6 total
        assertEquals(6, VoxelMeshBuilder.buildMesh(tallPaneGrid).translucentQuadCount)

        // Crystal-clear clear glass pane interior + opaque border + distinct rim tile
        val clearGlassTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:glass_pane",
            fallbackColorArgb = glassPaneColor,
            styleTag = 6f,
            dir = 4,
        )
        assertTrue(((clearGlassTile[0] ushr 24) and 0xFF) >= 200)
        assertTrue(((clearGlassTile[8 * 16 + 8] ushr 24) and 0xFF) <= 40)
        val paneEdgeTile = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:glass_pane",
            fallbackColorArgb = glassPaneColor,
            styleTag = 6f,
            dir = 0,
            variant = "pane_edge",
        )
        assertEquals(256, paneEdgeTile.size)
        assertTrue(paneEdgeTile.toSet().size >= 2)

        val (paneCandidates, _) = com.example.ui.BedrockPackJsonParser.buildCandidateTexturePaths(
            cleanBlockName = "glass_pane",
            dir = 4,
            blocksMap = emptyMap(),
            terrainMap = emptyMap(),
            availablePngPaths = emptySet(),
        )
        assertTrue("glass" in paneCandidates)

        val (stainedPaneCandidates, _) = com.example.ui.BedrockPackJsonParser.buildCandidateTexturePaths(
            cleanBlockName = "purple_stained_glass_pane",
            dir = 4,
            blocksMap = emptyMap(),
            terrainMap = emptyMap(),
            availablePngPaths = emptySet(),
        )
        assertTrue("glass_purple" in stainedPaneCandidates)

        // Doors: upper half has window cutouts, lower half is 100% opaque paneled wood, thin edges are solid wood
        val oakColor = com.example.parser.BlockColorMapper.resolve("minecraft:oak_door").colorArgb
        val doorUpper = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:oak_door",
            fallbackColorArgb = oakColor,
            styleTag = 14f,
            dir = 4,
            variant = "door_upper",
        )
        val doorLower = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:oak_door",
            fallbackColorArgb = oakColor,
            styleTag = 14f,
            dir = 4,
            variant = "door_lower",
        )
        val doorEdge = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:oak_door",
            fallbackColorArgb = oakColor,
            styleTag = 2f,
            dir = 2,
            variant = "solid_material",
        )
        assertTrue("Expected window cutout in oak_door upper half", doorUpper.any { (it ushr 24) == 0 })
        assertTrue("Expected lower half of oak_door to be 100% solid opaque", doorLower.all { (it ushr 24) == 0xFF })
        assertTrue("Expected thin edge of oak_door to be 100% solid opaque wood", doorEdge.all { (it ushr 24) == 0xFF })
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7FL).toInt())
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Int) {
        writeVarint(out, value.toLong() and 0xFFFFFFFFL)
    }

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }
}
