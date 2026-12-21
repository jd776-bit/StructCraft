package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BedrockPackJsonParser
import com.example.ui.BedrockTexturePackManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BedrockTexturePackTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun cleanup() {
        BedrockTexturePackManager.clearPack(context)
    }

    @Test
    fun parseBlocksAndTerrainTextureJsonResolvesFacesAndFallbacks() {
        val githubPayload = """
            {
              "tag_name": "v1.21.80",
              "zipball_url": "https://api.github.com/repos/Mojang/bedrock-samples/zipball/v1.21.80"
            }
        """.trimIndent()
        val release = BedrockPackJsonParser.parseGitHubRelease(githubPayload)
        assertNotNull(release)
        assertEquals("v1.21.80", release!!.first)

        val blocksJson = """
            // Mojang blocks mapping
            {
              "format_version": [1, 21, 0],
              "furnace": {
                "textures": {
                  "up": "furnace_top",
                  "down": "furnace_top",
                  "south": "furnace_front_off",
                  "side": "furnace_side"
                }
              },
              "oak_planks": {
                "textures": "oak_planks"
              }
            }
        """.trimIndent()

        val terrainJson = """
            {
              "texture_data": {
                "furnace_front_off": { "textures": "textures/blocks/furnace_front_off" },
                "furnace_top": { "textures": ["textures/blocks/furnace_top"] },
                "furnace_side": { "textures": [{"path": "textures/blocks/furnace_side.png"}] },
                "oak_planks": { "textures": "textures/blocks/oak_planks" }
              }
            }
        """.trimIndent()

        val blocksMap = BedrockPackJsonParser.parseBlocksJson(blocksJson)
        val terrainMap = BedrockPackJsonParser.parseTerrainTextureJson(terrainJson)
        val available = setOf("furnace_front_off", "furnace_top", "furnace_side", "oak_planks")

        val frontCandidates = BedrockPackJsonParser.buildCandidateTexturePaths(
            cleanBlockName = "furnace",
            dir = 4,
            blocksMap = blocksMap,
            terrainMap = terrainMap,
            availablePngPaths = available,
        ).first
        assertEquals("furnace_front_off", frontCandidates.first())

        val topCandidates = BedrockPackJsonParser.buildCandidateTexturePaths(
            cleanBlockName = "furnace",
            dir = 0,
            blocksMap = blocksMap,
            terrainMap = terrainMap,
            availablePngPaths = available,
        ).first
        assertEquals("furnace_top", topCandidates.first())

        val stairCandidates = BedrockPackJsonParser.buildCandidateTexturePaths(
            cleanBlockName = "oak_stairs",
            dir = 2,
            blocksMap = blocksMap,
            terrainMap = terrainMap,
            availablePngPaths = available,
        ).first
        assertTrue(stairCandidates.contains("oak_planks"))
    }

    @Test
    fun extractsSyntheticBedrockSamplesZipCropsStripsTintsGrassAndPersists() {
        val packBytes = buildSyntheticBedrockSamplesZip()
        val packDir = File(context.filesDir, "bedrock_pack")
        val tempDir = File(context.filesDir, "bedrock_pack_tmp")

        val info = BedrockTexturePackManager.importFromZipStream(
            packDir = packDir,
            tempDir = tempDir,
            zipInput = ByteArrayInputStream(packBytes),
            sourceLabel = "GitHub Mojang (bedrock-samples)",
            tagName = "v1.21.90",
        )

        assertEquals("v1.21.90", info.tagName)
        assertEquals(3, info.textureCount)
        assertTrue(BedrockTexturePackManager.isActive())

        // 1. Grayscale grass_top should be biome-tinted greenish (G > R, G > B)
        val grassTop = BedrockTexturePackManager.resolveFacePixels(
            cleanBlockName = "grass_block",
            dir = 0,
            fallbackColorArgb = 0xFF5D9C41.toInt(),
        )
        assertNotNull(grassTop)
        val centerPx = grassTop!![0]
        val r = (centerPx ushr 16) and 0xFF
        val g = (centerPx ushr 8) and 0xFF
        val b = centerPx and 0xFF
        assertTrue("Expected green-dominant tinted grass pixel, got R=$r G=$g B=$b", g > r && g > b)

        // 2. Animated vertical strip 16x32 should crop frame 0 (blue) instead of frame 1 (red)
        val waterFrame = BedrockTexturePackManager.resolveFacePixels(
            cleanBlockName = "water",
            dir = 0,
            fallbackColorArgb = 0xFF3F76E4.toInt(),
        )
        assertNotNull(waterFrame)
        val waterB = waterFrame!![0] and 0xFF
        val waterR = (waterFrame[0] ushr 16) and 0xFF
        assertTrue("Expected top frame blue pixel, got R=$waterR B=$waterB", waterB > waterR)

        // 3. Derived oak_stairs resolves oak_planks texture
        val oakStairsPx = BedrockTexturePackManager.resolveFacePixels(
            cleanBlockName = "oak_stairs",
            dir = 2,
            fallbackColorArgb = 0xFFA2824E.toInt(),
        )
        assertNotNull(oakStairsPx)
        assertEquals(0xFFB8925A.toInt(), oakStairsPx!![0])

        // 4. Disable pack -> resolve returns null, re-load persists enabled=false
        val disabled = BedrockTexturePackManager.setEnabled(context, false)
        assertNotNull(disabled)
        assertFalse(BedrockTexturePackManager.isActive())
        assertNull(
            BedrockTexturePackManager.resolveFacePixels("oak_planks", 0, 0xFFA2824E.toInt()),
        )

        val reloaded = BedrockTexturePackManager.loadCachedPack(context)
        assertNotNull(reloaded)
        assertFalse(reloaded!!.enabled)

        // 5. Clear pack removes cached files
        BedrockTexturePackManager.clearPack(context)
        assertNull(BedrockTexturePackManager.loadCachedPack(context))
    }

    @Test
    fun officialMojangGlassPanesCandlesAndDoorsRenderCorrectly() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putText(name: String, text: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(text.toByteArray())
                zos.closeEntry()
            }
            fun putPng(name: String, width: Int, height: Int, colorAt: (Int, Int) -> Int) {
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        bmp.setPixel(x, y, colorAt(x, y))
                    }
                }
                val pngOut = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                bmp.recycle()
                zos.putNextEntry(ZipEntry(name))
                zos.write(pngOut.toByteArray())
                zos.closeEntry()
            }

            // Simulate Mojang blocks.json/terrain_texture.json mapping glass_pane -> glass_pane_top,
            // candles/candle.png (mostly transparent sprite), and door_wood_upper / door_wood_lower
            putText(
                "bedrock-samples/resource_pack/blocks.json",
                """
                {
                  "glass_pane": { "textures": "glass_pane_top" },
                  "candle": { "textures": "candle" },
                  "wooden_door": { "textures": { "up": "door_wood_upper", "down": "door_wood_lower" } },
                  "oak_planks": { "textures": "oak_planks" }
                }
                """.trimIndent(),
            )
            putText(
                "bedrock-samples/resource_pack/textures/terrain_texture.json",
                """
                {
                  "texture_data": {
                    "glass": { "textures": "textures/blocks/glass" },
                    "glass_pane_top": { "textures": "textures/blocks/glass_pane_top" },
                    "candle": { "textures": "textures/blocks/candles/candle" },
                    "door_wood_upper": { "textures": "textures/blocks/door_wood_upper" },
                    "door_wood_lower": { "textures": "textures/blocks/door_wood_lower" },
                    "oak_planks": { "textures": "textures/blocks/oak_planks" }
                  }
                }
                """.trimIndent(),
            )
            // Full glass.png: opaque cyan border, clear interior
            putPng("bedrock-samples/resource_pack/textures/blocks/glass.png", 16, 16) { x, y ->
                if (x == 0 || x == 15 || y == 0 || y == 15) 0xFFAADDEE.toInt() else 0
            }
            // Mojang glass_pane_top.png: 2x16 vertical strip at x=7..8, transparent elsewhere
            putPng("bedrock-samples/resource_pack/textures/blocks/glass_pane_top.png", 16, 16) { x, _ ->
                if (x in 7..8) 0xFFD0EAE9.toInt() else 0
            }
            // Mojang candles/candle.png: small opaque 2x6 wax + 1x1 dark wick, 90% transparent
            putPng("bedrock-samples/resource_pack/textures/blocks/candles/candle.png", 16, 16) { x, y ->
                when {
                    x == 0 && y == 0 -> 0xFF1A1614.toInt() // wick
                    x in 0..1 && y in 2..7 -> 0xFFE8D49E.toInt() // wax
                    else -> 0
                }
            }
            // Door upper (has window cutouts in middle) & lower (100% solid planks)
            putPng("bedrock-samples/resource_pack/textures/blocks/door_wood_upper.png", 16, 16) { x, y ->
                if ((x in 3..6 || x in 9..12) && y in 3..6) 0 else 0xFFA67B48.toInt()
            }
            putPng("bedrock-samples/resource_pack/textures/blocks/door_wood_lower.png", 16, 16) { _, _ ->
                0xFF9E7240.toInt()
            }
            putPng("bedrock-samples/resource_pack/textures/blocks/oak_planks.png", 16, 16) { _, _ ->
                0xFFB8925A.toInt()
            }
        }

        val packDir = File(context.filesDir, "bedrock_pack")
        val tempDir = File(context.filesDir, "bedrock_pack_tmp")
        BedrockTexturePackManager.importFromZipStream(
            packDir = packDir,
            tempDir = tempDir,
            zipInput = ByteArrayInputStream(baos.toByteArray()),
            sourceLabel = "Mojang",
            tagName = "v1.21.90",
        )

        // 1. Glass pane broad face uses glass.png (border at x=0 and x=15), NOT glass_pane_top.png
        val paneBroad = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:glass_pane",
            fallbackColorArgb = 0x88D0F0FA.toInt(),
            styleTag = 6f,
            dir = 4,
            variant = "",
        )
        assertEquals(0xFFAADDEE.toInt(), paneBroad[0])
        assertEquals(0xFFAADDEE.toInt(), paneBroad[15])
        assertEquals(0, paneBroad[8 * 16 + 8])

        // Glass pane 2/16 edge expands glass_pane_top.png's 2px strip across all 16 columns (no transparent holes)
        val paneEdge = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:glass_pane",
            fallbackColorArgb = 0x88D0F0FA.toInt(),
            styleTag = 6f,
            dir = 0,
            variant = "pane_edge",
        )
        assertTrue("Expected expanded pane_edge to have opaque pixels across all columns", paneEdge.all { (it ushr 24) >= 200 })

        // 2. Candle 3D wax tile must be 100% opaque and keep warm official wax color (not transparent, not black wick)
        val candleWax = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:candle",
            fallbackColorArgb = 0xFFE8D5A7.toInt(),
            styleTag = 0f,
            dir = 4,
            variant = "candle_wax",
        )
        assertTrue("Expected 100% opaque 3D candle wax pixels", candleWax.all { (it ushr 24) == 0xFF })
        val sampleR = (candleWax[8 * 16 + 8] ushr 16) and 0xFF
        val sampleB = candleWax[8 * 16 + 8] and 0xFF
        assertTrue("Expected warm cream official wax color R=$sampleR B=$sampleB", sampleR > sampleB + 40)

        // 3. Oak door splits upper (windowed) vs lower (solid), and thin edges resolve solid oak_planks
        val oakUpper = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:oak_door",
            fallbackColorArgb = 0xFFA2824E.toInt(),
            styleTag = 14f,
            dir = 4,
            variant = "door_upper",
        )
        val oakLower = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:oak_door",
            fallbackColorArgb = 0xFFA2824E.toInt(),
            styleTag = 14f,
            dir = 4,
            variant = "door_lower",
        )
        val oakEdge = com.example.ui.MinecraftBlockTextureGenerator.generateSurfacePixels3D(
            fullBlockName = "minecraft:oak_door",
            fallbackColorArgb = 0xFFA2824E.toInt(),
            styleTag = 2f,
            dir = 2,
            variant = "solid_material",
        )
        assertEquals(0, oakUpper[4 * 16 + 4])
        assertEquals(0xFF9E7240.toInt(), oakLower[4 * 16 + 4])
        assertEquals(0xFFB8925A.toInt(), oakEdge[4 * 16 + 4])
    }

    private fun buildSyntheticBedrockSamplesZip(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putText(name: String, text: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(text.toByteArray())
                zos.closeEntry()
            }

            fun putPng(name: String, width: Int, height: Int, colorAt: (Int, Int) -> Int) {
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        bmp.setPixel(x, y, colorAt(x, y))
                    }
                }
                val pngOut = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                bmp.recycle()
                zos.putNextEntry(ZipEntry(name))
                zos.write(pngOut.toByteArray())
                zos.closeEntry()
            }

            putText(
                "Mojang-bedrock-samples-123/resource_pack/blocks.json",
                """
                {
                  "grass": { "textures": { "up": "grass_top", "down": "dirt", "side": "grass_side" } },
                  "oak_planks": { "textures": "oak_planks" },
                  "water": { "textures": "water_still" }
                }
                """.trimIndent(),
            )
            putText(
                "Mojang-bedrock-samples-123/resource_pack/textures/terrain_texture.json",
                """
                {
                  "texture_data": {
                    "grass_top": { "textures": "textures/blocks/grass_top" },
                    "oak_planks": { "textures": "textures/blocks/oak_planks" },
                    "water_still": { "textures": "textures/blocks/water_still" }
                  }
                }
                """.trimIndent(),
            )
            // Grayscale grass top
            putPng("Mojang-bedrock-samples-123/resource_pack/textures/blocks/grass_top.png", 16, 16) { _, _ ->
                0xFFD0D0D0.toInt()
            }
            // Oak planks
            putPng("Mojang-bedrock-samples-123/resource_pack/textures/blocks/oak_planks.png", 16, 16) { _, _ ->
                0xFFB8925A.toInt()
            }
            // 16x32 animated strip: top 16x16 blue, bottom 16x16 red
            putPng("Mojang-bedrock-samples-123/resource_pack/textures/blocks/water_still.png", 16, 32) { _, y ->
                if (y < 16) 0xFF3366EE.toInt() else 0xFFEE2222.toInt()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun itemIconRendererProducesIsometric3DIconsAndOfficialItemSprites() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putPng(name: String, color: Int) {
                val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                for (y in 0 until 16) {
                    for (x in 0 until 16) {
                        bmp.setPixel(x, y, if (x in 4..11 && y in 2..13) color else 0)
                    }
                }
                val pngOut = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                bmp.recycle()
                zos.putNextEntry(ZipEntry(name))
                zos.write(pngOut.toByteArray())
                zos.closeEntry()
            }
            // Minimal block + item sprites
            putPng("bedrock-samples/resource_pack/textures/blocks/oak_planks.png", 0xFFB8925A.toInt())
            putPng("bedrock-samples/resource_pack/textures/items/door_wood.png", 0xFFA25A28.toInt())
        }

        val packDir = File(context.filesDir, "bedrock_pack")
        val tempDir = File(context.filesDir, "bedrock_pack_tmp")
        val info = BedrockTexturePackManager.importFromZipStream(
            packDir = packDir,
            tempDir = tempDir,
            zipInput = ByteArrayInputStream(baos.toByteArray()),
            sourceLabel = "TestPack",
            tagName = "v-items",
        )
        assertEquals(2, info.textureCount)

        // Official item sprite resolved for oak_door
        val doorIcon = com.example.ui.MinecraftItemIconRenderer.renderItemIconPixels(
            "minecraft:oak_door",
            0xFFA2824E.toInt(),
        )
        assertEquals(48 * 48, doorIcon.size)
        assertTrue("Door icon should have transparent corners", (doorIcon[0] ushr 24) == 0)
        assertTrue("Door icon should contain the official item sprite color", doorIcon.any { it == 0xFFA25A28.toInt() })

        // Isometric 3D icons render with transparent outer corners and visible 3D pixels
        val testBlocks = listOf(
            "minecraft:grass_block",
            "minecraft:oak_stairs",
            "minecraft:oak_slab",
            "minecraft:chest",
            "minecraft:red_bed",
            "minecraft:dragon_head",
            "minecraft:copper_golem_statue",
            "minecraft:dried_ghast",
            "minecraft:conduit",
            "minecraft:heavy_core",
            "minecraft:lantern",
            "minecraft:glass",
            "minecraft:torch",
            "minecraft:poppy",
            "minecraft:icicle",
        )
        for (block in testBlocks) {
            val resolved = com.example.parser.BlockColorMapper.resolve(block)
            val icon = com.example.ui.MinecraftItemIconRenderer.renderItemIconPixels(block, resolved.colorArgb)
            assertEquals("Expected 48x48 icon for $block", 48 * 48, icon.size)
            assertTrue("Expected transparent background corner for $block", (icon[0] ushr 24) == 0)
            assertTrue("Expected visible rendered pixels for $block", icon.any { (it ushr 24) > 20 })
        }

        BedrockTexturePackManager.clearPack(context)
    }
}
