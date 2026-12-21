package com.example.parser

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a curated Minecraft Bedrock .mcworld ZIP file in memory containing three detailed
 * showcase structures (`torre_del_observatorio`, `invernadero_botanico`, and `faro_del_puerto`
 * stored as a LevelDB `structuretemplate_` record).
 */
object SampleWorldGenerator {

    private data class PaletteBlockSpec(
        val name: String,
        val states: Map<String, NbtTag> = emptyMap(),
    )

    fun createSampleMcWorldBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            // 1. levelname.txt
            zos.putNextEntry(ZipEntry("levelname.txt"))
            zos.write("Coleccion de Muestras 3D".toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 2. level.dat (8-byte Bedrock header + LE NBT)
            val levelTag = NbtTag.CompoundTag(
                mapOf(
                    "LevelName" to NbtTag.StringTag("Coleccion de Muestras 3D"),
                    "StorageVersion" to NbtTag.IntTag(10),
                )
            )
            val levelNbt = NbtWriter.writeRootCompound("", levelTag)
            val levelDat = ByteArrayOutputStream().apply {
                NbtWriter.writeIntLE(this, 10)
                NbtWriter.writeIntLE(this, levelNbt.size)
                write(levelNbt)
            }.toByteArray()
            zos.putNextEntry(ZipEntry("level.dat"))
            zos.write(levelDat)
            zos.closeEntry()

            // 3. Behavior pack .mcstructure #1: Torre del Observatorio
            zos.putNextEntry(ZipEntry("behavior_packs/muestras_3d/structures/torre_del_observatorio.mcstructure"))
            zos.write(buildObservatoryTowerStructure())
            zos.closeEntry()

            // 4. Behavior pack .mcstructure #2: Invernadero Botánico
            zos.putNextEntry(ZipEntry("behavior_packs/muestras_3d/structures/invernadero_botanico.mcstructure"))
            zos.write(buildBotanicalGreenhouseStructure())
            zos.closeEntry()

            // 5. LevelDB WAL .log containing a structuretemplate_ saved with Structure Block
            val lighthouseBytes = buildCoastalLighthouseStructure()
            val logBytes = buildSinglePutLogFile(
                key = "structuretemplate_mystructure:faro_del_puerto".toByteArray(Charsets.UTF_8),
                value = lighthouseBytes,
            )
            zos.putNextEntry(ZipEntry("db/000005.log"))
            zos.write(logBytes)
            zos.closeEntry()
        }
        return out.toByteArray()
    }

    /**
     * Torre del Observatorio (9x14x9):
     * Medieval stone-brick & deepslate tower with garden cobblestone wall, open spruce fence gate,
     * purple stained-glass lancet windows, oak door, interior bookshelves, enchanting table,
     * brewing stand, candles, hanging soul lanterns, spire roof, and copper lightning rod.
     */
    private fun buildObservatoryTowerStructure(): ByteArray {
        val sx = 9
        val sy = 14
        val sz = 9

        val palette = listOf(
            PaletteBlockSpec("minecraft:grass_block"),                                                     // 0
            PaletteBlockSpec("minecraft:cobblestone"),                                                     // 1
            PaletteBlockSpec("minecraft:stone_bricks"),                                                    // 2
            PaletteBlockSpec("minecraft:deepslate_bricks"),                                                // 3
            PaletteBlockSpec("minecraft:spruce_planks"),                                                   // 4
            PaletteBlockSpec("minecraft:spruce_log", mapOf("pillar_axis" to NbtTag.StringTag("y"))),       // 5
            PaletteBlockSpec("minecraft:dark_oak_stairs", mapOf("weirdo_direction" to NbtTag.IntTag(0))),  // 6 (+X)
            PaletteBlockSpec("minecraft:dark_oak_stairs", mapOf("weirdo_direction" to NbtTag.IntTag(1))),  // 7 (-X)
            PaletteBlockSpec("minecraft:dark_oak_stairs", mapOf("weirdo_direction" to NbtTag.IntTag(2))),  // 8 (+Z)
            PaletteBlockSpec("minecraft:dark_oak_stairs", mapOf("weirdo_direction" to NbtTag.IntTag(3))),  // 9 (-Z)
            PaletteBlockSpec("minecraft:purple_stained_glass_pane"),                                       // 10
            PaletteBlockSpec("minecraft:spruce_door", mapOf("direction" to NbtTag.IntTag(1), "upper_block_bit" to NbtTag.ByteTag(0))), // 11
            PaletteBlockSpec("minecraft:spruce_door", mapOf("direction" to NbtTag.IntTag(1), "upper_block_bit" to NbtTag.ByteTag(1))), // 12
            PaletteBlockSpec("minecraft:cobblestone_wall"),                                                // 13
            PaletteBlockSpec("minecraft:spruce_fence_gate", mapOf("direction" to NbtTag.IntTag(0), "open_bit" to NbtTag.ByteTag(1))), // 14
            PaletteBlockSpec("minecraft:bookshelf"),                                                       // 15
            PaletteBlockSpec("minecraft:enchanting_table"),                                                // 16
            PaletteBlockSpec("minecraft:brewing_stand"),                                                   // 17
            PaletteBlockSpec("minecraft:soul_lantern", mapOf("hanging" to NbtTag.ByteTag(1))),             // 18
            PaletteBlockSpec("minecraft:candle", mapOf("candles" to NbtTag.IntTag(2), "lit" to NbtTag.ByteTag(1))), // 19
            PaletteBlockSpec("minecraft:amethyst_cluster", mapOf("facing_direction" to NbtTag.IntTag(1))), // 20
            PaletteBlockSpec("minecraft:copper_lightning_rod"),                                            // 21
            PaletteBlockSpec("minecraft:lilac", mapOf("upper_block_bit" to NbtTag.ByteTag(0))),            // 22
            PaletteBlockSpec("minecraft:lilac", mapOf("upper_block_bit" to NbtTag.ByteTag(1))),            // 23
        )

        val grid = IntArray(sx * sy * sz) { -1 }
        fun set(x: Int, y: Int, z: Int, p: Int) {
            if (x in 0 until sx && y in 0 until sy && z in 0 until sz) {
                grid[x * (sy * sz) + y * sz + z] = p
            }
        }

        // Grass base + cobblestone entry terrace
        for (x in 0 until sx) {
            for (z in 0 until sz) {
                val inside = x in 2..6 && z in 2..6
                val walkway = x == 4 && z in 0..2
                set(x, 0, z, if (inside || walkway) 1 else 0)
            }
        }

        // Front garden cobblestone wall + open spruce fence gate + lilacs
        for (x in 1..7) {
            if (x != 4) set(x, 1, 0, 13)
        }
        set(4, 1, 0, 14)
        set(1, 1, 2, 22); set(1, 2, 2, 23)
        set(7, 1, 2, 22); set(7, 2, 2, 23)

        // Main stone & deepslate tower shaft (x in 2..6, z in 2..6, y in 1..8)
        for (y in 1..8) {
            for (x in 2..6) {
                for (z in 2..6) {
                    val isCorner = (x == 2 || x == 6) && (z == 2 || z == 6)
                    val isWall = x == 2 || x == 6 || z == 2 || z == 6
                    if (!isWall) continue
                    // Doorway at x=4, z=2, y=1..2
                    if (x == 4 && z == 2 && y in 1..2) continue

                    val isFrontWin = z == 2 && x == 4 && y in 5..6
                    val isSideWin = (x == 2 || x == 6) && z == 4 && y in 2..3
                    val isUpperSideWin = (x == 2 || x == 6 || z == 6) && (x == 4 || z == 4) && y in 6..7

                    set(
                        x, y, z,
                        when {
                            isCorner && y <= 4 -> 5
                            isCorner -> 3
                            isFrontWin || isSideWin || isUpperSideWin -> 10
                            y == 1 || y == 5 -> 3
                            else -> 2
                        },
                    )
                }
            }
        }

        // Floor divider at y=5 + interior magic workshop
        for (x in 3..5) {
            for (z in 3..5) {
                set(x, 5, z, 4)
            }
        }
        set(4, 1, 2, 11); set(4, 2, 2, 12)
        set(3, 1, 5, 15); set(3, 2, 5, 15)
        set(5, 1, 5, 15); set(5, 2, 5, 15)
        set(4, 1, 4, 16) // enchanting table
        set(5, 1, 3, 17) // brewing stand
        set(3, 1, 3, 19) // lit triple candle
        set(4, 4, 4, 18) // hanging soul lantern
        set(4, 6, 4, 20) // amethyst crystal on upper study floor

        // Pointed dark oak roof spire (y in 9..12) + copper lightning rod at y=13
        for (x in 1..7) {
            for (z in 1..7) {
                val edgeX = x == 1 || x == 7
                val edgeZ = z == 1 || z == 7
                if (edgeX || edgeZ) {
                    val p = when {
                        x == 1 -> 6
                        x == 7 -> 7
                        z == 1 -> 8
                        else -> 9
                    }
                    set(x, 9, z, p)
                } else {
                    set(x, 9, z, 3)
                }
            }
        }
        for (x in 2..6) {
            for (z in 2..6) {
                if (x == 2 || x == 6 || z == 2 || z == 6) {
                    set(x, 10, z, 3)
                } else {
                    set(x, 10, z, 4)
                }
            }
        }
        for (x in 3..5) for (z in 3..5) set(x, 11, z, 3)
        set(4, 12, 4, 3)
        set(4, 13, 4, 21)

        return encodeMcStructure(sx, sy, sz, palette, grid)
    }

    /**
     * Invernadero Botánico (11x7x9):
     * Sleek quartz & stone-brick greenhouse with crystal-clear tall `glass_pane` walls,
     * translucent `glass` vaulted ceiling, interior irrigation stream with `sea_pickle`,
     * big & small dripleaves, lilac, rose_bush, peony, pink_petals, wildflowers,
     * flowering azalea, beehive, composter, and hanging lanterns.
     */
    private fun buildBotanicalGreenhouseStructure(): ByteArray {
        val sx = 11
        val sy = 7
        val sz = 9

        val palette = listOf(
            PaletteBlockSpec("minecraft:grass_block"),                                                     // 0
            PaletteBlockSpec("minecraft:stone_bricks"),                                                    // 1
            PaletteBlockSpec("minecraft:quartz_bricks"),                                                   // 2
            PaletteBlockSpec("minecraft:oak_planks"),                                                      // 3
            PaletteBlockSpec("minecraft:glass_pane"),                                                      // 4
            PaletteBlockSpec("minecraft:glass"),                                                           // 5
            PaletteBlockSpec("minecraft:water"),                                                           // 6
            PaletteBlockSpec("minecraft:sea_pickle", mapOf("cluster_count" to NbtTag.IntTag(2))),          // 7
            PaletteBlockSpec("minecraft:oak_door", mapOf("direction" to NbtTag.IntTag(1), "upper_block_bit" to NbtTag.ByteTag(0))), // 8
            PaletteBlockSpec("minecraft:oak_door", mapOf("direction" to NbtTag.IntTag(1), "upper_block_bit" to NbtTag.ByteTag(1))), // 9
            PaletteBlockSpec("minecraft:big_dripleaf", mapOf("minecraft:cardinal_direction" to NbtTag.StringTag("south"))), // 10
            PaletteBlockSpec("minecraft:small_dripleaf"),                                                  // 11
            PaletteBlockSpec("minecraft:pink_petals", mapOf("growth" to NbtTag.IntTag(3))),                // 12
            PaletteBlockSpec("minecraft:wildflowers", mapOf("growth" to NbtTag.IntTag(3))),                // 13
            PaletteBlockSpec("minecraft:rose_bush", mapOf("upper_block_bit" to NbtTag.ByteTag(0))),        // 14
            PaletteBlockSpec("minecraft:rose_bush", mapOf("upper_block_bit" to NbtTag.ByteTag(1))),        // 15
            PaletteBlockSpec("minecraft:peony", mapOf("upper_block_bit" to NbtTag.ByteTag(0))),            // 16
            PaletteBlockSpec("minecraft:peony", mapOf("upper_block_bit" to NbtTag.ByteTag(1))),            // 17
            PaletteBlockSpec("minecraft:flowering_azalea"),                                                // 18
            PaletteBlockSpec("minecraft:composter"),                                                       // 19
            PaletteBlockSpec("minecraft:beehive", mapOf("minecraft:cardinal_direction" to NbtTag.StringTag("south"))), // 20
            PaletteBlockSpec("minecraft:lantern", mapOf("hanging" to NbtTag.ByteTag(1))),                  // 21
            PaletteBlockSpec("minecraft:torchflower"),                                                     // 22
        )

        val grid = IntArray(sx * sy * sz) { -1 }
        fun set(x: Int, y: Int, z: Int, p: Int) {
            if (x in 0 until sx && y in 0 until sy && z in 0 until sz) {
                grid[x * (sy * sz) + y * sz + z] = p
            }
        }

        // Floor foundation with central irrigation trough & lush soil beds
        for (x in 0 until sx) {
            for (z in 0 until sz) {
                val isBorder = x == 0 || x == sx - 1 || z == 0 || z == sz - 1
                val isWaterTrough = x == 5 && z in 2..6
                val isPath = z == 1 && x in 4..6
                set(
                    x, 0, z,
                    when {
                        isBorder -> 1
                        isWaterTrough -> 6
                        isPath -> 3
                        else -> 0
                    },
                )
            }
        }

        // Quartz corner & mid pillars + clear glass_pane walls (y in 1..3)
        for (y in 1..3) {
            for (x in 0 until sx) {
                for (z in 0 until sz) {
                    val isPerimeter = x == 0 || x == sx - 1 || z == 0 || z == sz - 1
                    if (!isPerimeter) continue
                    // Front doorway at x=5, z=0, y=1..2
                    if (x == 5 && z == 0 && y in 1..2) continue
                    val isPillar = ((x == 0 || x == sx - 1 || x == 5) && (z == 0 || z == sz - 1)) ||
                        ((z == 4) && (x == 0 || x == sx - 1))
                    set(
                        x, y, z,
                        when {
                            isPillar -> 2
                            y == 1 && (z == 0 || z == sz - 1) && (x == 1 || x == 9) -> 1
                            else -> 4 // crystal-clear glass pane
                        },
                    )
                }
            }
        }

        // Vaulted glass greenhouse roof (y=4..6)
        for (x in 0 until sx) {
            for (z in 0 until sz) {
                val edge = x == 0 || x == sx - 1 || z == 0 || z == sz - 1
                if (edge) {
                    set(x, 4, z, 2)
                } else if (x in 1..sx - 2 && z in 1..sz - 2) {
                    if (z == 1 || z == sz - 2) {
                        set(x, 4, z, 5)
                    } else if (z == 2 || z == sz - 3) {
                        set(x, 5, z, 5)
                    } else {
                        set(x, 6, z, if (x == 5) 2 else 5)
                    }
                }
            }
        }

        // Front oak door + hanging greenhouse lanterns
        set(5, 1, 0, 8); set(5, 2, 0, 9)
        set(3, 5, 4, 21)
        set(7, 5, 4, 21)

        // Botanical flora inside greenhouse
        set(5, 1, 4, 7) // sea pickle cluster beside water canal
        set(2, 1, 3, 10); set(3, 1, 5, 10) // big dripleaves
        set(3, 1, 3, 11); set(7, 1, 5, 11) // small dripleaves
        set(2, 1, 6, 14); set(2, 2, 6, 15) // tall rose bush
        set(8, 1, 6, 16); set(8, 2, 6, 17) // tall peony
        set(2, 1, 2, 12); set(3, 1, 2, 12) // ground pink petals
        set(7, 1, 2, 13); set(8, 1, 2, 13) // ground wildflowers
        set(7, 1, 3, 22) // torchflower
        set(8, 1, 4, 18) // flowering azalea
        set(1, 1, 7, 19) // composter
        set(9, 1, 7, 20) // beehive

        return encodeMcStructure(sx, sy, sz, palette, grid)
    }

    /**
     * Faro del Puerto (9x15x9) stored in LevelDB `structuretemplate_`:
     * Rocky coastal base with spruce harbor pier, fence & barrel cargo,
     * classic red-and-white striped lighthouse tower, interior oak ladder,
     * glass_pane & iron_bars lantern room housing a glowing sea_lantern core,
     * fluttering red & white banners, and smooth stone trim.
     */
    private fun buildCoastalLighthouseStructure(): ByteArray {
        val sx = 9
        val sy = 15
        val sz = 9

        val palette = listOf(
            PaletteBlockSpec("minecraft:water"),                                                           // 0
            PaletteBlockSpec("minecraft:cobblestone"),                                                     // 1
            PaletteBlockSpec("minecraft:stone_bricks"),                                                    // 2
            PaletteBlockSpec("minecraft:white_concrete"),                                                  // 3
            PaletteBlockSpec("minecraft:red_concrete"),                                                    // 4
            PaletteBlockSpec("minecraft:spruce_planks"),                                                   // 5
            PaletteBlockSpec("minecraft:spruce_fence"),                                                    // 6
            PaletteBlockSpec("minecraft:glass_pane"),                                                      // 7
            PaletteBlockSpec("minecraft:iron_bars"),                                                       // 8
            PaletteBlockSpec("minecraft:sea_lantern"),                                                     // 9
            PaletteBlockSpec("minecraft:smooth_stone_slab"),                                               // 10
            PaletteBlockSpec("minecraft:spruce_door", mapOf("direction" to NbtTag.IntTag(1), "upper_block_bit" to NbtTag.ByteTag(0))), // 11
            PaletteBlockSpec("minecraft:spruce_door", mapOf("direction" to NbtTag.IntTag(1), "upper_block_bit" to NbtTag.ByteTag(1))), // 12
            PaletteBlockSpec("minecraft:ladder", mapOf("facing_direction" to NbtTag.IntTag(2))),           // 13
            PaletteBlockSpec("minecraft:lantern"),                                                         // 14
            PaletteBlockSpec("minecraft:barrel"),                                                          // 15
            PaletteBlockSpec("minecraft:red_banner", mapOf("ground_sign_direction" to NbtTag.IntTag(0))),  // 16
            PaletteBlockSpec("minecraft:white_banner", mapOf("ground_sign_direction" to NbtTag.IntTag(0))), // 17
        )

        val grid = IntArray(sx * sy * sz) { -1 }
        fun set(x: Int, y: Int, z: Int, p: Int) {
            if (x in 0 until sx && y in 0 until sy && z in 0 until sz) {
                grid[x * (sy * sz) + y * sz + z] = p
            }
        }

        // Shallow sea cove + rocky outcrop + spruce harbor dock (y=0..1)
        for (x in 0 until sx) {
            for (z in 0 until sz) {
                val isPier = x in 3..5 && z in 0..2
                val isRock = x in 2..6 && z in 2..7
                when {
                    isRock -> {
                        set(x, 0, z, 1)
                        set(x, 1, z, 2)
                    }
                    isPier -> {
                        set(x, 0, z, 0)
                        set(x, 1, z, 5)
                    }
                    else -> set(x, 0, z, 0)
                }
            }
        }

        // Harbor pier posts, lantern & cargo barrels
        set(3, 2, 0, 6); set(3, 3, 0, 14)
        set(5, 2, 0, 6)
        set(2, 2, 2, 15); set(6, 2, 2, 15)

        // Striped Lighthouse Tower (x in 2..6, z in 3..7, y in 2..9)
        for (y in 2..9) {
            val stripeColor = if (((y - 2) / 2) % 2 == 0) 4 else 3
            for (x in 2..6) {
                for (z in 3..7) {
                    val isCorner = (x == 2 || x == 6) && (z == 3 || z == 7)
                    val isWall = x == 2 || x == 6 || z == 3 || z == 7
                    if (!isWall) continue
                    // Skip corners slightly higher up for classic octagonal taper look
                    if (isCorner && y >= 4) continue
                    if (x == 4 && z == 3 && y in 2..3) continue // doorway
                    val isWindow = y == 6 && ((x == 4 && (z == 3 || z == 7)) || (z == 5 && (x == 2 || x == 6)))
                    set(x, y, z, if (isWindow) 7 else stripeColor)
                }
            }
            // Diagonal infill blocks next to skipped corners so tower walls seal cleanly
            if (y >= 4) {
                set(3, y, 3, stripeColor); set(5, y, 3, stripeColor)
                set(3, y, 7, stripeColor); set(5, y, 7, stripeColor)
                set(2, y, 4, stripeColor); set(2, y, 6, stripeColor)
                set(6, y, 4, stripeColor); set(6, y, 6, stripeColor)
            }
        }

        // Entry door & interior vertical ladder shaft up to lantern deck
        set(4, 2, 3, 11); set(4, 3, 3, 12)
        for (ly in 2..10) {
            set(4, ly, 6, 13)
        }

        // Gallery balcony deck at y=10 with iron bar railings & fluttering banners
        for (x in 1..7) {
            for (z in 2..8) {
                if (x in 2..6 && z in 3..7) {
                    if (!(x == 4 && z == 6)) set(x, 10, z, 2)
                } else if (x in 2..6 || z in 3..7) {
                    set(x, 10, z, 2)
                    set(x, 11, z, 8)
                }
            }
        }
        set(2, 11, 2, 16)
        set(6, 11, 2, 17)

        // Glowing glass_pane lantern room (y=11..12) + red beacon cap (y=13..14)
        for (y in 11..12) {
            for (x in 3..5) {
                for (z in 4..6) {
                    if (x == 4 && z == 5) {
                        set(x, y, z, 9) // glowing sea_lantern beacon core
                    } else {
                        set(x, y, z, 7) // surrounding clear glass panes
                    }
                }
            }
        }
        for (x in 2..6) {
            for (z in 3..7) {
                if (!((x == 2 || x == 6) && (z == 3 || z == 7))) {
                    set(x, 13, z, 4)
                }
            }
        }
        for (x in 3..5) for (z in 4..6) set(x, 14, z, 10)
        set(4, 14, 5, 4)

        return encodeMcStructure(sx, sy, sz, palette, grid)
    }

    private fun encodeMcStructure(
        sx: Int,
        sy: Int,
        sz: Int,
        paletteSpecs: List<PaletteBlockSpec>,
        grid: IntArray,
    ): ByteArray {
        val layer0 = NbtTag.ListTag(3, grid.map { NbtTag.IntTag(it) })
        val layer1 = NbtTag.ListTag(3, List(grid.size) { NbtTag.IntTag(-1) })
        val blockIndices = NbtTag.ListTag(9, listOf(layer0, layer1))

        val paletteEntries = paletteSpecs.map { spec ->
            NbtTag.CompoundTag(
                mapOf(
                    "name" to NbtTag.StringTag(spec.name),
                    "states" to NbtTag.CompoundTag(spec.states),
                    "version" to NbtTag.IntTag(18100737),
                )
            )
        }

        val root = NbtTag.CompoundTag(
            mapOf(
                "format_version" to NbtTag.IntTag(1),
                "size" to NbtTag.ListTag(3, listOf(NbtTag.IntTag(sx), NbtTag.IntTag(sy), NbtTag.IntTag(sz))),
                "structure_world_origin" to NbtTag.ListTag(3, listOf(NbtTag.IntTag(0), NbtTag.IntTag(64), NbtTag.IntTag(0))),
                "structure" to NbtTag.CompoundTag(
                    mapOf(
                        "block_indices" to blockIndices,
                        "entities" to NbtTag.ListTag(10, emptyList()),
                        "palette" to NbtTag.CompoundTag(
                            mapOf(
                                "default" to NbtTag.CompoundTag(
                                    mapOf(
                                        "block_palette" to NbtTag.ListTag(10, paletteEntries),
                                        "block_position_data" to NbtTag.CompoundTag(emptyMap()),
                                    )
                                )
                            )
                        ),
                    )
                ),
            )
        )
        return NbtWriter.writeRootCompound("", root)
    }

    private fun buildSinglePutLogFile(key: ByteArray, value: ByteArray): ByteArray {
        val batch = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        header.putLong(1L)
        header.putInt(1)
        batch.write(header.array())
        batch.write(1) // Put
        writeVarint32(batch, key.size)
        batch.write(key)
        writeVarint32(batch, value.size)
        batch.write(value)

        val payload = batch.toByteArray()
        val record = ByteArrayOutputStream()
        val crc = CRC32().apply {
            update(1) // FULL record type
            update(payload)
        }.value.toInt()
        NbtWriter.writeIntLE(record, crc)
        record.write(payload.size and 0xFF)
        record.write((payload.size ushr 8) and 0xFF)
        record.write(1) // FULL
        record.write(payload)
        return record.toByteArray()
    }

    private fun writeVarint32(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and 0xFFFFFF80.toInt()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v and 0x7F)
    }
}
