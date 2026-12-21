package com.example.parser

import kotlin.math.abs

object BlockColorMapper {

    data class BlockVisual(
        val colorArgb: Int,
        val isTranslucent: Boolean = false,
        val isInvisible: Boolean = false,
    )

    private val exactColors = mapOf(
        "air" to BlockVisual(0x00000000, isTranslucent = true, isInvisible = true),
        "cave_air" to BlockVisual(0x00000000, isTranslucent = true, isInvisible = true),
        "void_air" to BlockVisual(0x00000000, isTranslucent = true, isInvisible = true),
        "structure_void" to BlockVisual(0x00000000, isTranslucent = true, isInvisible = true),
        "barrier" to BlockVisual(0x44FF3B30, isTranslucent = true, isInvisible = false),
        "light_block" to BlockVisual(0x44FFE066, isTranslucent = true, isInvisible = false),

        // Grass, dirt & soils
        "grass_block" to BlockVisual(0xFF5D9C41.toInt()),
        "grass" to BlockVisual(0xFF5D9C41.toInt()),
        "dirt" to BlockVisual(0xFF866043.toInt()),
        "coarse_dirt" to BlockVisual(0xFF77553B.toInt()),
        "rooted_dirt" to BlockVisual(0xFF8D6748.toInt()),
        "podzol" to BlockVisual(0xFF5A3E28.toInt()),
        "mycelium" to BlockVisual(0xFF6F626A.toInt()),
        "dirt_path" to BlockVisual(0xFF947A48.toInt()),
        "grass_path" to BlockVisual(0xFF947A48.toInt()),
        "farmland" to BlockVisual(0xFF583820.toInt()),
        "mud" to BlockVisual(0xFF3C393D.toInt()),
        "packed_mud" to BlockVisual(0xFF8C694F.toInt()),
        "mud_bricks" to BlockVisual(0xFF886859.toInt()),
        "mangrove_roots" to BlockVisual(0xFF4B3726.toInt()),
        "muddy_mangrove_roots" to BlockVisual(0xFF433834.toInt()),
        "clay" to BlockVisual(0xFF9EA4B0.toInt()),
        "moss_block" to BlockVisual(0xFF597D29.toInt()),
        "pale_moss_block" to BlockVisual(0xFF6B7169.toInt()),

        // Stone family
        "stone" to BlockVisual(0xFF7D7D7D.toInt()),
        "smooth_stone" to BlockVisual(0xFF9E9E9E.toInt()),
        "cobblestone" to BlockVisual(0xFF7A7A7A.toInt()),
        "mossy_cobblestone" to BlockVisual(0xFF65795E.toInt()),
        "stonebrick" to BlockVisual(0xFF7A7A7A.toInt()),
        "stone_bricks" to BlockVisual(0xFF7A7A7A.toInt()),
        "mossy_stone_bricks" to BlockVisual(0xFF687960.toInt()),
        "cracked_stone_bricks" to BlockVisual(0xFF727272.toInt()),
        "chiseled_stone_bricks" to BlockVisual(0xFF777777.toInt()),
        "granite" to BlockVisual(0xFF9A6B57.toInt()),
        "polished_granite" to BlockVisual(0xFF9F6E5A.toInt()),
        "diorite" to BlockVisual(0xFFBCBCBE.toInt()),
        "polished_diorite" to BlockVisual(0xFFC6C6C8.toInt()),
        "andesite" to BlockVisual(0xFF88888A.toInt()),
        "polished_andesite" to BlockVisual(0xFF86888A.toInt()),
        "tuff" to BlockVisual(0xFF6C6D66.toInt()),
        "polished_tuff" to BlockVisual(0xFF646760.toInt()),
        "tuff_bricks" to BlockVisual(0xFF62655E.toInt()),
        "chiseled_tuff" to BlockVisual(0xFF60635C.toInt()),
        "chiseled_tuff_bricks" to BlockVisual(0xFF61645D.toInt()),
        "calcite" to BlockVisual(0xFFDFE0DB.toInt()),
        "dripstone_block" to BlockVisual(0xFF866B5C.toInt()),
        "pointed_dripstone" to BlockVisual(0xFF866B5C.toInt()),
        "basalt" to BlockVisual(0xFF4D4D54.toInt()),
        "polished_basalt" to BlockVisual(0xFF5D5D64.toInt()),
        "smooth_basalt" to BlockVisual(0xFF46464E.toInt()),
        "deepslate" to BlockVisual(0xFF505057.toInt()),
        "cobbled_deepslate" to BlockVisual(0xFF4D4D54.toInt()),
        "polished_deepslate" to BlockVisual(0xFF494950.toInt()),
        "deepslate_bricks" to BlockVisual(0xFF46464D.toInt()),
        "cracked_deepslate_bricks" to BlockVisual(0xFF404047.toInt()),
        "deepslate_tiles" to BlockVisual(0xFF39393F.toInt()),
        "cracked_deepslate_tiles" to BlockVisual(0xFF34343A.toInt()),
        "chiseled_deepslate" to BlockVisual(0xFF3B3B42.toInt()),
        "reinforced_deepslate" to BlockVisual(0xFF4C5052.toInt()),
        "blackstone" to BlockVisual(0xFF2B262E.toInt()),
        "polished_blackstone" to BlockVisual(0xFF35303A.toInt()),
        "polished_blackstone_bricks" to BlockVisual(0xFF312C35.toInt()),
        "cracked_polished_blackstone_bricks" to BlockVisual(0xFF2B262F.toInt()),
        "chiseled_polished_blackstone" to BlockVisual(0xFF36313B.toInt()),
        "gilded_blackstone" to BlockVisual(0xFF48382A.toInt()),
        "obsidian" to BlockVisual(0xFF1A1228.toInt()),
        "crying_obsidian" to BlockVisual(0xFF2B1344.toInt()),
        "bedrock" to BlockVisual(0xFF545454.toInt()),

        // Sand, sandstone & bricks
        "sand" to BlockVisual(0xFFDBD2A4.toInt()),
        "red_sand" to BlockVisual(0xFFBE6621.toInt()),
        "sandstone" to BlockVisual(0xFFD9CE98.toInt()),
        "cut_sandstone" to BlockVisual(0xFFDDD2A0.toInt()),
        "chiseled_sandstone" to BlockVisual(0xFFD8CC96.toInt()),
        "smooth_sandstone" to BlockVisual(0xFFE0D5A4.toInt()),
        "red_sandstone" to BlockVisual(0xFFB85F1E.toInt()),
        "cut_red_sandstone" to BlockVisual(0xFFBF6422.toInt()),
        "chiseled_red_sandstone" to BlockVisual(0xFFB75D1C.toInt()),
        "smooth_red_sandstone" to BlockVisual(0xFFC16623.toInt()),
        "gravel" to BlockVisual(0xFF837F7E.toInt()),
        "suspicious_gravel" to BlockVisual(0xFF7B7675.toInt()),
        "brick_block" to BlockVisual(0xFF965A4B.toInt()),
        "bricks" to BlockVisual(0xFF965A4B.toInt()),
        "terracotta" to BlockVisual(0xFF985D43.toInt()),
        "hardened_clay" to BlockVisual(0xFF985D43.toInt()),
        "resin_block" to BlockVisual(0xFFD9641B.toInt()),
        "resin_bricks" to BlockVisual(0xFFC85916.toInt()),
        "chiseled_resin_bricks" to BlockVisual(0xFFC85916.toInt()),

        // Nether & End
        "netherrack" to BlockVisual(0xFF612626.toInt()),
        "crimson_nylium" to BlockVisual(0xFF831F23.toInt()),
        "warped_nylium" to BlockVisual(0xFF2B7268.toInt()),
        "nether_brick" to BlockVisual(0xFF2C161A.toInt()),
        "nether_bricks" to BlockVisual(0xFF2C161A.toInt()),
        "cracked_nether_bricks" to BlockVisual(0xFF271316.toInt()),
        "chiseled_nether_bricks" to BlockVisual(0xFF2F181C.toInt()),
        "red_nether_brick" to BlockVisual(0xFF47080A.toInt()),
        "red_nether_bricks" to BlockVisual(0xFF47080A.toInt()),
        "soul_sand" to BlockVisual(0xFF513E33.toInt()),
        "soul_soil" to BlockVisual(0xFF4B392F.toInt()),
        "magma" to BlockVisual(0xFF8E3F1E.toInt()),
        "nether_wart_block" to BlockVisual(0xFF730302.toInt()),
        "warped_wart_block" to BlockVisual(0xFF167779.toInt()),
        "bone_block" to BlockVisual(0xFFE4E0C8.toInt()),
        "end_stone" to BlockVisual(0xFFDBE09F.toInt()),
        "end_bricks" to BlockVisual(0xFFDDE3A6.toInt()),
        "end_stone_bricks" to BlockVisual(0xFFDDE3A6.toInt()),
        "purpur_block" to BlockVisual(0xFFA97BA9.toInt()),
        "purpur_pillar" to BlockVisual(0xFFAC7EAC.toInt()),
        "quartz_block" to BlockVisual(0xFFEDEAE2.toInt()),
        "quartz_bricks" to BlockVisual(0xFFEBE7DF.toInt()),
        "quartz_pillar" to BlockVisual(0xFFECE9E1.toInt()),
        "chiseled_quartz_block" to BlockVisual(0xFFEAE6DD.toInt()),
        "smooth_quartz" to BlockVisual(0xFFF0EDE5.toInt()),
        "end_portal_frame" to BlockVisual(0xFF5B8A72.toInt()),
        "end_portal" to BlockVisual(0xFF0A0D18.toInt()),
        "chorus_plant" to BlockVisual(0xFF5D365D.toInt()),
        "chorus_flower" to BlockVisual(0xFF9D72A1.toInt()),
        "dried_ghast" to BlockVisual(0xFFD6D0C6.toInt()),
        "dry_ghast" to BlockVisual(0xFFD6D0C6.toInt()),
        "portal" to BlockVisual(0x999B4DFF.toInt(), isTranslucent = true),
        "nether_portal" to BlockVisual(0x999B4DFF.toInt(), isTranslucent = true),

        // Ocean & Sculk & Trial Chambers
        "prismarine" to BlockVisual(0xFF639C97.toInt()),
        "prismarine_bricks" to BlockVisual(0xFF63AB9E.toInt()),
        "dark_prismarine" to BlockVisual(0xFF335B4C.toInt()),
        "sea_lantern" to BlockVisual(0xFFB3E5DE.toInt()),
        "conduit" to BlockVisual(0xFF9AC9C6.toInt()),
        "sponge" to BlockVisual(0xFFC4C04A.toInt()),
        "wet_sponge" to BlockVisual(0xFF9A9A35.toInt()),
        "dried_kelp_block" to BlockVisual(0xFF333B27.toInt()),
        "sculk" to BlockVisual(0xFF0C1F26.toInt()),
        "sculk_catalyst" to BlockVisual(0xFF142A32.toInt()),
        "sculk_sensor" to BlockVisual(0xFF0A3945.toInt()),
        "calibrated_sculk_sensor" to BlockVisual(0xFF423A66.toInt()),
        "sculk_shrieker" to BlockVisual(0xFF12272F.toInt()),
        "sculk_vein" to BlockVisual(0xFF072B35.toInt()),
        "heavy_core" to BlockVisual(0xFF50545E.toInt()),
        "trial_spawner" to BlockVisual(0xFF394D54.toInt()),
        "vault" to BlockVisual(0xFF384B52.toInt()),
        "crafter" to BlockVisual(0xFF7B7774.toInt()),

        // Lighting & Minerals
        "glowstone" to BlockVisual(0xFFF6C46A.toInt()),
        "shroomlight" to BlockVisual(0xFFF09246.toInt()),
        "ochre_froglight" to BlockVisual(0xFFFAF0C0.toInt()),
        "verdant_froglight" to BlockVisual(0xFFD6F7D8.toInt()),
        "pearlescent_froglight" to BlockVisual(0xFFF5DDF3.toInt()),
        "lantern" to BlockVisual(0xFFF5A623.toInt()),
        "soul_lantern" to BlockVisual(0xFF4DD0E1.toInt()),
        "torch" to BlockVisual(0xFFFFB74D.toInt()),
        "soul_torch" to BlockVisual(0xFF4DD0E1.toInt()),
        "redstone_torch" to BlockVisual(0xFFFF453A.toInt()),
        "end_rod" to BlockVisual(0xFFEDEAE2.toInt()),
        "beacon" to BlockVisual(0xFF74DCD6.toInt()),
        "emerald_block" to BlockVisual(0xFF28CC6A.toInt()),
        "emerald_ore" to BlockVisual(0xFF42A86C.toInt()),
        "diamond_block" to BlockVisual(0xFF62EFE3.toInt()),
        "diamond_ore" to BlockVisual(0xFF5DC4D0.toInt()),
        "gold_block" to BlockVisual(0xFFF6D03E.toInt()),
        "raw_gold_block" to BlockVisual(0xFFDDA92C.toInt()),
        "iron_block" to BlockVisual(0xFFDADADA.toInt()),
        "raw_iron_block" to BlockVisual(0xFFA6866A.toInt()),
        "lapis_block" to BlockVisual(0xFF224BAA.toInt()),
        "redstone_block" to BlockVisual(0xFFC21D15.toInt()),
        "redstone_lamp" to BlockVisual(0xFF643B21.toInt()),
        "lit_redstone_lamp" to BlockVisual(0xFFD99848.toInt()),
        "coal_block" to BlockVisual(0xFF1A1A1A.toInt()),
        "netherite_block" to BlockVisual(0xFF423D3F.toInt()),
        "ancient_debris" to BlockVisual(0xFF5E453D.toInt()),
        "copper_block" to BlockVisual(0xFFC06B4F.toInt()),
        "raw_copper_block" to BlockVisual(0xFFA66346.toInt()),
        "exposed_copper" to BlockVisual(0xFFA17D67.toInt()),
        "weathered_copper" to BlockVisual(0xFF6C9A7F.toInt()),
        "oxidized_copper" to BlockVisual(0xFF52A284.toInt()),
        "lightning_rod" to BlockVisual(0xFFC06B4F.toInt()),
        "exposed_lightning_rod" to BlockVisual(0xFFA17D67.toInt()),
        "weathered_lightning_rod" to BlockVisual(0xFF6C9A7F.toInt()),
        "oxidized_lightning_rod" to BlockVisual(0xFF52A284.toInt()),
        "copper_golem_statue" to BlockVisual(0xFFC06B4F.toInt()),
        "exposed_copper_golem_statue" to BlockVisual(0xFFA17D67.toInt()),
        "weathered_copper_golem_statue" to BlockVisual(0xFF6C9A7F.toInt()),
        "oxidized_copper_golem_statue" to BlockVisual(0xFF52A284.toInt()),
        "copper_golem" to BlockVisual(0xFFC06B4F.toInt()),
        "amethyst_block" to BlockVisual(0xFF8662BE.toInt()),
        "budding_amethyst" to BlockVisual(0xFF8B65C7.toInt()),
        "amethyst_cluster" to BlockVisual(0xFFA87CE5.toInt()),
        "small_amethyst_bud" to BlockVisual(0xFFA87CE5.toInt()),
        "medium_amethyst_bud" to BlockVisual(0xFFA87CE5.toInt()),
        "large_amethyst_bud" to BlockVisual(0xFFA87CE5.toInt()),
        "ice_spike" to BlockVisual(0xFF8DB4FA.toInt()),
        "ice_spikes" to BlockVisual(0xFF8DB4FA.toInt()),
        "icicle" to BlockVisual(0xFF8DB4FA.toInt()),
        "pointed_icicle" to BlockVisual(0xFF8DB4FA.toInt()),
        "ice_icicle" to BlockVisual(0xFF8DB4FA.toInt()),
        "sulfur_spike" to BlockVisual(0xFFE2D148.toInt()),
        "sulfur_crystal" to BlockVisual(0xFFE2D148.toInt()),

        // Wood Planks, Shelves & Logs (all 12 Bedrock woods)
        "oak_planks" to BlockVisual(0xFFA2824E.toInt()),
        "spruce_planks" to BlockVisual(0xFF725430.toInt()),
        "birch_planks" to BlockVisual(0xFFC4B37A.toInt()),
        "jungle_planks" to BlockVisual(0xFFA07350.toInt()),
        "acacia_planks" to BlockVisual(0xFFA85A32.toInt()),
        "dark_oak_planks" to BlockVisual(0xFF422B14.toInt()),
        "mangrove_planks" to BlockVisual(0xFF753630.toInt()),
        "cherry_planks" to BlockVisual(0xFFE2B2AC.toInt()),
        "pale_oak_planks" to BlockVisual(0xFFE4DDD6.toInt()),
        "bamboo_planks" to BlockVisual(0xFFC2AC4F.toInt()),
        "bamboo_mosaic" to BlockVisual(0xFFBBA548.toInt()),
        "crimson_planks" to BlockVisual(0xFF653046.toInt()),
        "warped_planks" to BlockVisual(0xFF2B6863.toInt()),

        // Shelves (12 woods - crafted from stripped wood)
        "oak_shelf" to BlockVisual(0xFFB18F56.toInt()),
        "spruce_shelf" to BlockVisual(0xFF735934.toInt()),
        "birch_shelf" to BlockVisual(0xFFC5B178.toInt()),
        "jungle_shelf" to BlockVisual(0xFFAB7C54.toInt()),
        "acacia_shelf" to BlockVisual(0xFFAE5D3B.toInt()),
        "dark_oak_shelf" to BlockVisual(0xFF483823.toInt()),
        "mangrove_shelf" to BlockVisual(0xFF773831.toInt()),
        "cherry_shelf" to BlockVisual(0xFFD9948E.toInt()),
        "pale_oak_shelf" to BlockVisual(0xFFF5F1EB.toInt()),
        "bamboo_shelf" to BlockVisual(0xFFC0AA49.toInt()),
        "crimson_shelf" to BlockVisual(0xFF89395A.toInt()),
        "warped_shelf" to BlockVisual(0xFF399692.toInt()),

        // Stripped Logs & Woods
        "stripped_oak_log" to BlockVisual(0xFFB18F56.toInt()),
        "stripped_oak_wood" to BlockVisual(0xFFB18F56.toInt()),
        "stripped_spruce_log" to BlockVisual(0xFF735934.toInt()),
        "stripped_spruce_wood" to BlockVisual(0xFF735934.toInt()),
        "stripped_birch_log" to BlockVisual(0xFFC5B178.toInt()),
        "stripped_birch_wood" to BlockVisual(0xFFC5B178.toInt()),
        "stripped_jungle_log" to BlockVisual(0xFFAB7C54.toInt()),
        "stripped_jungle_wood" to BlockVisual(0xFFAB7C54.toInt()),
        "stripped_acacia_log" to BlockVisual(0xFFAE5D3B.toInt()),
        "stripped_acacia_wood" to BlockVisual(0xFFAE5D3B.toInt()),
        "stripped_dark_oak_log" to BlockVisual(0xFF483823.toInt()),
        "stripped_dark_oak_wood" to BlockVisual(0xFF483823.toInt()),
        "stripped_mangrove_log" to BlockVisual(0xFF773831.toInt()),
        "stripped_mangrove_wood" to BlockVisual(0xFF773831.toInt()),
        "stripped_cherry_log" to BlockVisual(0xFFD9948E.toInt()),
        "stripped_cherry_wood" to BlockVisual(0xFFD9948E.toInt()),
        "stripped_pale_oak_log" to BlockVisual(0xFFF5F1EB.toInt()),
        "stripped_pale_oak_wood" to BlockVisual(0xFFF5F1EB.toInt()),
        "stripped_crimson_stem" to BlockVisual(0xFF89395A.toInt()),
        "stripped_crimson_hyphae" to BlockVisual(0xFF89395A.toInt()),
        "stripped_warped_stem" to BlockVisual(0xFF399692.toInt()),
        "stripped_warped_hyphae" to BlockVisual(0xFF399692.toInt()),

        "oak_log" to BlockVisual(0xFF6B5130.toInt()),
        "oak_wood" to BlockVisual(0xFF6B5130.toInt()),
        "spruce_log" to BlockVisual(0xFF3A2510.toInt()),
        "spruce_wood" to BlockVisual(0xFF3A2510.toInt()),
        "birch_log" to BlockVisual(0xFFD8D6D0.toInt()),
        "birch_wood" to BlockVisual(0xFFD8D6D0.toInt()),
        "jungle_log" to BlockVisual(0xFF554421.toInt()),
        "jungle_wood" to BlockVisual(0xFF554421.toInt()),
        "acacia_log" to BlockVisual(0xFF676157.toInt()),
        "acacia_wood" to BlockVisual(0xFF676157.toInt()),
        "dark_oak_log" to BlockVisual(0xFF3B2C1A.toInt()),
        "dark_oak_wood" to BlockVisual(0xFF3B2C1A.toInt()),
        "mangrove_log" to BlockVisual(0xFF544329.toInt()),
        "mangrove_wood" to BlockVisual(0xFF544329.toInt()),
        "cherry_log" to BlockVisual(0xFF38242C.toInt()),
        "cherry_wood" to BlockVisual(0xFF38242C.toInt()),
        "pale_oak_log" to BlockVisual(0xFF5A5652.toInt()),
        "pale_oak_wood" to BlockVisual(0xFF5A5652.toInt()),
        "crimson_stem" to BlockVisual(0xFF5C2434.toInt()),
        "crimson_hyphae" to BlockVisual(0xFF5C2434.toInt()),
        "warped_stem" to BlockVisual(0xFF2B4F50.toInt()),
        "warped_hyphae" to BlockVisual(0xFF2B4F50.toInt()),
        "bamboo_block" to BlockVisual(0xFF7D9237.toInt()),
        "stripped_bamboo_block" to BlockVisual(0xFFC0AA49.toInt()),
        "creaking_heart" to BlockVisual(0xFF5B5551.toInt()),

        // Leaves & Flora
        "oak_leaves" to BlockVisual(0xAA4A8E34.toInt(), isTranslucent = true),
        "spruce_leaves" to BlockVisual(0xAA3A603A.toInt(), isTranslucent = true),
        "birch_leaves" to BlockVisual(0xAA689B4D.toInt(), isTranslucent = true),
        "jungle_leaves" to BlockVisual(0xAA3F8A2A.toInt(), isTranslucent = true),
        "acacia_leaves" to BlockVisual(0xAA5A8E32.toInt(), isTranslucent = true),
        "dark_oak_leaves" to BlockVisual(0xAA3F7828.toInt(), isTranslucent = true),
        "mangrove_leaves" to BlockVisual(0xAA4B7E2D.toInt(), isTranslucent = true),
        "cherry_leaves" to BlockVisual(0xCCF2A6C4.toInt(), isTranslucent = true),
        "pale_oak_leaves" to BlockVisual(0xBB777B75.toInt(), isTranslucent = true),
        "azalea_leaves" to BlockVisual(0xBB567D34.toInt(), isTranslucent = true),
        "azalea_leaves_flowered" to BlockVisual(0xBB678844.toInt(), isTranslucent = true),
        "flowering_azalea_leaves" to BlockVisual(0xBB678844.toInt(), isTranslucent = true),
        "leaves" to BlockVisual(0xAA4B8F36.toInt(), isTranslucent = true),
        "azalea" to BlockVisual(0xFF5E8235.toInt()),
        "flowering_azalea" to BlockVisual(0xFF738D44.toInt()),

        // Glass, Ice, Water, Lava, Slime, Honey
        "glass" to BlockVisual(0x66AEE6F5.toInt(), isTranslucent = true),
        "glass_pane" to BlockVisual(0x66AEE6F5.toInt(), isTranslucent = true),
        "tinted_glass" to BlockVisual(0x883A2F42.toInt(), isTranslucent = true),
        "water" to BlockVisual(0x882E7BFF.toInt(), isTranslucent = true),
        "flowing_water" to BlockVisual(0x882E7BFF.toInt(), isTranslucent = true),
        "lava" to BlockVisual(0xEEFF5722.toInt(), isTranslucent = false),
        "flowing_lava" to BlockVisual(0xEEFF5722.toInt(), isTranslucent = false),
        "ice" to BlockVisual(0x998BB8FF.toInt(), isTranslucent = true),
        "packed_ice" to BlockVisual(0xFF8DB4FA.toInt()),
        "blue_ice" to BlockVisual(0xFF74A7FD.toInt()),
        "snow" to BlockVisual(0xFFF3F8FA.toInt()),
        "snow_layer" to BlockVisual(0xFFF3F8FA.toInt()),
        "top_snow" to BlockVisual(0xFFF3F8FA.toInt()),
        "powder_snow" to BlockVisual(0xFFF6FAFA.toInt()),
        "slime" to BlockVisual(0x9970C258.toInt(), isTranslucent = true),
        "honey_block" to BlockVisual(0xBBF4A832.toInt(), isTranslucent = true),
        "honeycomb_block" to BlockVisual(0xFFE5941D.toInt()),

        // Functional & Decor
        "crafting_table" to BlockVisual(0xFF9C693F.toInt()),
        "cartography_table" to BlockVisual(0xFF6B4C35.toInt()),
        "fletching_table" to BlockVisual(0xFFC4B37A.toInt()),
        "smithing_table" to BlockVisual(0xFF393A44.toInt()),
        "loom" to BlockVisual(0xFF987654.toInt()),
        "stonecutter" to BlockVisual(0xFF7E7E7E.toInt()),
        "stonecutter_block" to BlockVisual(0xFF7E7E7E.toInt()),
        "grindstone" to BlockVisual(0xFF7F7F7F.toInt()),
        "lectern" to BlockVisual(0xFFA07C48.toInt()),
        "composter" to BlockVisual(0xFF7F5832.toInt()),
        "beehive" to BlockVisual(0xFFA8834F.toInt()),
        "bee_nest" to BlockVisual(0xFFC89B42.toInt()),
        "furnace" to BlockVisual(0xFF6B6B6B.toInt()),
        "blast_furnace" to BlockVisual(0xFF53555A.toInt()),
        "smoker" to BlockVisual(0xFF5A524B.toInt()),
        "dispenser" to BlockVisual(0xFF777777.toInt()),
        "dropper" to BlockVisual(0xFF777777.toInt()),
        "observer" to BlockVisual(0xFF606064.toInt()),
        "piston" to BlockVisual(0xFF9B7A4A.toInt()),
        "sticky_piston" to BlockVisual(0xFF77A846.toInt()),
        "chest" to BlockVisual(0xFFA87732.toInt()),
        "trapped_chest" to BlockVisual(0xFFA87732.toInt()),
        "ender_chest" to BlockVisual(0xFF1F2B2C.toInt()),
        "barrel" to BlockVisual(0xFF85623B.toInt()),
        "bookshelf" to BlockVisual(0xFF8B633A.toInt()),
        "chiseled_bookshelf" to BlockVisual(0xFF987346.toInt()),
        "jukebox" to BlockVisual(0xFF6B442E.toInt()),
        "noteblock" to BlockVisual(0xFF6D452F.toInt()),
        "note_block" to BlockVisual(0xFF6D452F.toInt()),
        "tnt" to BlockVisual(0xFFD93829.toInt()),
        "target" to BlockVisual(0xFFE3C8B8.toInt()),
        "hay_block" to BlockVisual(0xFFCBB134.toInt()),
        "melon_block" to BlockVisual(0xFF6B962A.toInt()),
        "melon" to BlockVisual(0xFF6B962A.toInt()),
        "pumpkin" to BlockVisual(0xFFC7731D.toInt()),
        "carved_pumpkin" to BlockVisual(0xFFC7731D.toInt()),
        "lit_pumpkin" to BlockVisual(0xFFE58C24.toInt()),
        "jack_o_lantern" to BlockVisual(0xFFE58C24.toInt()),
        "cactus" to BlockVisual(0xFF567F2E.toInt()),
        "cake" to BlockVisual(0xFFF3EFEA.toInt()),
        "candle_cake" to BlockVisual(0xFFF7F5F2.toInt()),
        "decorated_pot" to BlockVisual(0xFF844B39.toInt()),
        "vase" to BlockVisual(0xFF844B39.toInt()),
        "flower_pot" to BlockVisual(0xFF8D4E3B.toInt()),
        "painting" to BlockVisual(0xFF8C6239.toInt()),
        "enchanting_table" to BlockVisual(0xFF3E1F3A.toInt()),
        "brewing_stand" to BlockVisual(0xFF9E8A58.toInt()),
        "anvil" to BlockVisual(0xFF454850.toInt()),
        "cauldron" to BlockVisual(0xFF404249.toInt()),
        "hopper" to BlockVisual(0xFF4C4E56.toInt()),
        "bell" to BlockVisual(0xFFF4CE3C.toInt()),
        "chain" to BlockVisual(0xFF444B57.toInt()),
        "iron_bars" to BlockVisual(0xFF7B8088.toInt()),
        "ladder" to BlockVisual(0xFF9C7847.toInt()),
        "scaffolding" to BlockVisual(0xFFC7A94E.toInt()),
        "campfire" to BlockVisual(0xFFFF9526.toInt()),
        "soul_campfire" to BlockVisual(0xFF47E5F5.toInt()),
        "mob_spawner" to BlockVisual(0xFF283440.toInt()),
        "spawner" to BlockVisual(0xFF283440.toInt()),
        "shulker_box" to BlockVisual(0xFF8E638E.toInt()),
        "undyed_shulker_box" to BlockVisual(0xFF8E638E.toInt()),
        "bamboo" to BlockVisual(0xFF6B942A.toInt()),
        "bamboo_sapling" to BlockVisual(0xFF6B942A.toInt()),
        "sugar_cane" to BlockVisual(0xFF7AA84B.toInt()),
        "reeds" to BlockVisual(0xFF7AA84B.toInt()),
        "cobweb" to BlockVisual(0xFFE6ECEE.toInt()),
        "web" to BlockVisual(0xFFE6ECEE.toInt()),
        "tripwire" to BlockVisual(0xCCDCDCDC.toInt(), isTranslucent = true),
        "trip_wire" to BlockVisual(0xCCDCDCDC.toInt(), isTranslucent = true),
        "tripwire_hook" to BlockVisual(0xFF8C693E.toInt()),
        "lever" to BlockVisual(0xFF757575.toInt()),
        "repeater" to BlockVisual(0xFF9C9E9F.toInt()),
        "powered_repeater" to BlockVisual(0xFF9C9E9F.toInt()),
        "unpowered_repeater" to BlockVisual(0xFF9C9E9F.toInt()),
        "comparator" to BlockVisual(0xFF9C9E9F.toInt()),
        "powered_comparator" to BlockVisual(0xFF9C9E9F.toInt()),
        "unpowered_comparator" to BlockVisual(0xFF9C9E9F.toInt()),
        "daylight_detector" to BlockVisual(0xFF725430.toInt()),
        "daylight_detector_inverted" to BlockVisual(0xFF566B8A.toInt()),
        "dandelion" to BlockVisual(0xFFF7D52E.toInt()),
        "yellow_flower" to BlockVisual(0xFFF7D52E.toInt()),
        "poppy" to BlockVisual(0xFFD62B24.toInt()),
        "red_flower" to BlockVisual(0xFFD62B24.toInt()),
        "blue_orchid" to BlockVisual(0xFF2EB5E5.toInt()),
        "allium" to BlockVisual(0xFFB36BE2.toInt()),
        "cornflower" to BlockVisual(0xFF4772E5.toInt()),
        "oxeye_daisy" to BlockVisual(0xFFF2F2F2.toInt()),
        "azure_bluet" to BlockVisual(0xFFEAF0F2.toInt()),
        "lily_of_the_valley" to BlockVisual(0xFFF4F6F4.toInt()),
        "wither_rose" to BlockVisual(0xFF2B2422.toInt()),
        "sunflower" to BlockVisual(0xFFF6CB2E.toInt()),
        "lilac" to BlockVisual(0xFFD48FE8.toInt()),
        "rose_bush" to BlockVisual(0xFFD62B24.toInt()),
        "peony" to BlockVisual(0xFFF5D8EE.toInt()),
        "short_grass" to BlockVisual(0xFF5D9C41.toInt()),
        "tall_grass" to BlockVisual(0xFF5D9C41.toInt()),
        "fern" to BlockVisual(0xFF56943B.toInt()),
        "large_fern" to BlockVisual(0xFF56943B.toInt()),
        "big_dripleaf" to BlockVisual(0xFF5F9E32.toInt()),
        "small_dripleaf" to BlockVisual(0xFF5F9E32.toInt()),
        "sea_pickle" to BlockVisual(0xFF576D34.toInt()),
        "candle" to BlockVisual(0xFFE8D5A7.toInt()),
        "torchflower" to BlockVisual(0xFFF07613.toInt()),
        "pitcher_plant" to BlockVisual(0xFF5B6EC4.toInt()),
        "pink_petals" to BlockVisual(0xFFF49AC1.toInt()),
        "wildflowers" to BlockVisual(0xFFF4D046.toInt()),
        "cactus_flower" to BlockVisual(0xFFF279A8.toInt()),
        "open_eyeblossom" to BlockVisual(0xFFF28E2B.toInt()),
        "closed_eyeblossom" to BlockVisual(0xFF5A5D63.toInt()),
        "spore_blossom" to BlockVisual(0xFFD96494.toInt()),
        "red_tulip" to BlockVisual(0xFFD62B24.toInt()),
        "orange_tulip" to BlockVisual(0xFFF07613.toInt()),
        "white_tulip" to BlockVisual(0xFFF2F2F2.toInt()),
        "pink_tulip" to BlockVisual(0xFFF28EC4.toInt()),
        "firefly_bush" to BlockVisual(0xFF4E8232.toInt()),
        "fireflies_bush" to BlockVisual(0xFF4E8232.toInt()),
        "bush" to BlockVisual(0xFF4B7C2E.toInt()),
        "short_dry_grass" to BlockVisual(0xFFAB8B4A.toInt()),
        "tall_dry_grass" to BlockVisual(0xFFAB8B4A.toInt()),
        "mangrove_propagule" to BlockVisual(0xFF5B8C32.toInt()),
        "crimson_roots" to BlockVisual(0xFF8B1E24.toInt()),
        "warped_roots" to BlockVisual(0xFF1A8A88.toInt()),
        "hanging_roots" to BlockVisual(0xFF7D573B.toInt()),
        "vine" to BlockVisual(0xFF498532.toInt()),
        "weeping_vines" to BlockVisual(0xFF8A1818.toInt()),
        "weeping_vines_plant" to BlockVisual(0xFF8A1818.toInt()),
        "twisting_vines" to BlockVisual(0xFF1A8E88.toInt()),
        "twisting_vines_plant" to BlockVisual(0xFF1A8E88.toInt()),
        "cave_vines" to BlockVisual(0xFF518C32.toInt()),
        "cave_vines_body_with_berries" to BlockVisual(0xFF518C32.toInt()),
        "cave_vines_head_with_berries" to BlockVisual(0xFF518C32.toInt()),
        "red_mushroom" to BlockVisual(0xFFD42C24.toInt()),
        "brown_mushroom" to BlockVisual(0xFF9C724E.toInt()),
        "dragon_egg" to BlockVisual(0xFF1A1120.toInt()),
        "turtle_egg" to BlockVisual(0xFFE8E2C8.toInt()),
        "sniffer_egg" to BlockVisual(0xFF9C4E3C.toInt()),
        "dragon_head" to BlockVisual(0xFF1D1A22.toInt()),
        "piglin_head" to BlockVisual(0xFFD89A82.toInt()),
        "creeper_head" to BlockVisual(0xFF4BA83E.toInt()),
        "zombie_head" to BlockVisual(0xFF567D46.toInt()),
        "skeleton_skull" to BlockVisual(0xFFD9D9D4.toInt()),
        "wither_skeleton_skull" to BlockVisual(0xFF28282C.toInt()),
        "player_head" to BlockVisual(0xFFC89B7B.toInt()),
        "skull" to BlockVisual(0xFFD9D9D4.toInt()),
        "coral_fan_hang" to BlockVisual(0xFFD9648A.toInt()),
        "coral_fan_hang2" to BlockVisual(0xFF4678C4.toInt()),
        "coral_fan_hang3" to BlockVisual(0xFFE5B82E.toInt()),
        "light_weighted_pressure_plate" to BlockVisual(0xFFF6D03E.toInt()),
        "heavy_weighted_pressure_plate" to BlockVisual(0xFFDADADA.toInt()),
        "polished_blackstone_pressure_plate" to BlockVisual(0xFF35303A.toInt()),
        "polished_blackstone_button" to BlockVisual(0xFF35303A.toInt()),
    )

    private val dyeColors = mapOf(
        "white" to 0xFFEAECEC.toInt(),
        "orange" to 0xFFF07613.toInt(),
        "magenta" to 0xFFBD44B3.toInt(),
        "light_blue" to 0xFF3AAFD9.toInt(),
        "yellow" to 0xFFF8C627.toInt(),
        "lime" to 0xFF70B919.toInt(),
        "pink" to 0xFFED8DAC.toInt(),
        "gray" to 0xFF3E4447.toInt(),
        "light_gray" to 0xFF8E8E86.toInt(),
        "silver" to 0xFF8E8E86.toInt(),
        "cyan" to 0xFF158991.toInt(),
        "purple" to 0xFF792AAC.toInt(),
        "blue" to 0xFF35399D.toInt(),
        "brown" to 0xFF724728.toInt(),
        "green" to 0xFF546D1B.toInt(),
        "red" to 0xFFA12722.toInt(),
        "black" to 0xFF1E1E24.toInt(),
    )

    /**
     * Resolves legacy state-split Bedrock block names (e.g. `minecraft:planks` + `wood_type=spruce`,
     * `minecraft:trapdoor`, `minecraft:stonebrick`, `minecraft:wool` + `color=red`) into canonical
     * modern block IDs so both the 3D viewer and material icons match official Minecraft materials.
     */
    fun resolveVisualName(fullBlockName: String, states: Map<String, String> = emptyMap()): String {
        val ns = fullBlockName.substringBefore(':', "minecraft")
        val clean = fullBlockName.substringAfter(':').lowercase()
        val resolvedClean = when (clean) {
            "trapdoor" -> "oak_trapdoor"
            "wooden_door" -> "oak_door"
            "fence_gate" -> "oak_fence_gate"
            "wooden_button" -> "oak_button"
            "wooden_pressure_plate" -> "oak_pressure_plate"
            "standing_sign", "wall_sign" -> "oak_sign"
            "brick_block" -> "bricks"
            "quartz_ore" -> "nether_quartz_ore"
            "planks" -> "${normalizeWood(states["wood_type"])}_planks"
            "wooden_slab" -> "${normalizeWood(states["wood_type"])}_slab"
            "double_wooden_slab" -> "double_${normalizeWood(states["wood_type"])}_slab"
            "fence" -> "${normalizeWood(states["wood_type"])}_fence"
            "log" -> when (states["old_log_type"]?.lowercase()) {
                "spruce" -> "spruce_log"
                "birch" -> "birch_log"
                "jungle" -> "jungle_log"
                else -> "oak_log"
            }
            "log2" -> when (states["new_log_type"]?.lowercase()) {
                "dark_oak" -> "dark_oak_log"
                else -> "acacia_log"
            }
            "wood" -> {
                val wt = normalizeWood(states["wood_type"])
                val stripped = states["stripped_bit"] == "1"
                if (stripped) "stripped_${wt}_wood" else "${wt}_wood"
            }
            "leaves" -> when (states["old_leaf_type"]?.lowercase()) {
                "spruce" -> "spruce_leaves"
                "birch" -> "birch_leaves"
                "jungle" -> "jungle_leaves"
                else -> "oak_leaves"
            }
            "leaves2" -> when (states["new_leaf_type"]?.lowercase()) {
                "dark_oak" -> "dark_oak_leaves"
                else -> "acacia_leaves"
            }
            "sapling" -> "${normalizeWood(states["sapling_type"])}_sapling"
            "stonebrick" -> when (states["stone_brick_type"]?.lowercase()) {
                "mossy" -> "mossy_stone_bricks"
                "cracked" -> "cracked_stone_bricks"
                "chiseled" -> "chiseled_stone_bricks"
                else -> "stone_bricks"
            }
            "stone" -> when (states["stone_type"]?.lowercase()) {
                "granite" -> "granite"
                "granite_smooth" -> "polished_granite"
                "diorite" -> "diorite"
                "diorite_smooth" -> "polished_diorite"
                "andesite" -> "andesite"
                "andesite_smooth" -> "polished_andesite"
                else -> "stone"
            }
            "sandstone" -> when (states["sand_stone_type"]?.lowercase()) {
                "heiroglyphs" -> "chiseled_sandstone"
                "cut" -> "cut_sandstone"
                "smooth" -> "smooth_sandstone"
                else -> "sandstone"
            }
            "red_sandstone" -> when (states["sand_stone_type"]?.lowercase()) {
                "heiroglyphs" -> "chiseled_red_sandstone"
                "cut" -> "cut_red_sandstone"
                "smooth" -> "smooth_red_sandstone"
                else -> "red_sandstone"
            }
            "cobblestone_wall" -> {
                val wt = states["wall_block_type"]?.lowercase()
                if (wt.isNullOrBlank() || wt == "cobblestone") "cobblestone_wall"
                else when (wt) {
                    "brick" -> "brick_wall"
                    "end_brick" -> "end_stone_brick_wall"
                    else -> "${wt}_wall"
                }
            }
            "stone_block_slab", "double_stone_block_slab" -> {
                val prefix = if (clean.startsWith("double_")) "double_" else ""
                when (val t = states["stone_slab_type"]?.lowercase()) {
                    null -> clean
                    "brick" -> "${prefix}brick_slab"
                    "stone_brick" -> "${prefix}stone_brick_slab"
                    "quartz" -> "${prefix}quartz_slab"
                    "wood" -> "${prefix}oak_slab"
                    else -> "${prefix}${t}_slab"
                }
            }
            "stone_block_slab2", "double_stone_block_slab2" -> {
                val prefix = if (clean.startsWith("double_")) "double_" else ""
                when (val t = states["stone_slab_type_2"]?.lowercase()) {
                    null -> clean
                    "prismarine_rough" -> "${prefix}prismarine_slab"
                    "prismarine_dark" -> "${prefix}dark_prismarine_slab"
                    "prismarine_brick" -> "${prefix}prismarine_brick_slab"
                    else -> "${prefix}${t}_slab"
                }
            }
            "stone_block_slab3", "double_stone_block_slab3" -> {
                val prefix = if (clean.startsWith("double_")) "double_" else ""
                when (val t = states["stone_slab_type_3"]?.lowercase()) {
                    null -> clean
                    "end_stone_brick" -> "${prefix}end_stone_brick_slab"
                    else -> "${prefix}${t}_slab"
                }
            }
            "stone_block_slab4", "double_stone_block_slab4" -> {
                val prefix = if (clean.startsWith("double_")) "double_" else ""
                val t = states["stone_slab_type_4"]?.lowercase()
                if (t == null) clean else "${prefix}${t}_slab"
            }
            "wool" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_wool" } ?: "white_wool"
            "carpet" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_carpet" } ?: "white_carpet"
            "concrete" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_concrete" } ?: "white_concrete"
            "concretepowder", "concrete_powder" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_concrete_powder" } ?: "white_concrete_powder"
            "stained_hardened_clay" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_terracotta" } ?: "terracotta"
            "stained_glass" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_stained_glass" } ?: "glass"
            "stained_glass_pane" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_stained_glass_pane" } ?: "glass_pane"
            "shulker_box" -> states["color"]?.lowercase()?.let { "${normalizeDye(it)}_shulker_box" } ?: "shulker_box"
            "quartz_block" -> when (states["chisel_type"]?.lowercase()) {
                "chiseled" -> "chiseled_quartz_block"
                "lines" -> "quartz_pillar"
                "smooth" -> "smooth_quartz"
                else -> "quartz_block"
            }
            "purpur_block" -> if (states["chisel_type"]?.lowercase() == "lines") "purpur_pillar" else "purpur_block"
            "double_plant" -> when (states["double_plant_type"]?.lowercase()) {
                "sunflower" -> "sunflower"
                "syringa", "lilac" -> "lilac"
                "grass", "tall_grass" -> "tall_grass"
                "fern", "large_fern" -> "large_fern"
                "rose", "rose_bush" -> "rose_bush"
                "paeonia", "peony" -> "peony"
                else -> "lilac"
            }
            "red_flower" -> when (states["flower_type"]?.lowercase()) {
                "orchid" -> "blue_orchid"
                "allium" -> "allium"
                "houstonia" -> "azure_bluet"
                "tulip_red" -> "red_tulip"
                "tulip_orange" -> "orange_tulip"
                "tulip_white" -> "white_tulip"
                "tulip_pink" -> "pink_tulip"
                "oxeye" -> "oxeye_daisy"
                "cornflower" -> "cornflower"
                "lily_of_the_valley" -> "lily_of_the_valley"
                else -> "poppy"
            }
            "tallgrass" -> if (states["tall_grass_type"]?.lowercase() == "fern") "fern" else "short_grass"
            else -> return fullBlockName
        }
        return "$ns:$resolvedClean"
    }

    fun resolve(fullBlockName: String, states: Map<String, String> = emptyMap()): BlockVisual {
        val visualName = resolveVisualName(fullBlockName, states)
        val rawClean = visualName.substringAfter(':').lowercase()
        val clean = rawClean.removePrefix("waxed_")

        exactColors[clean]?.let { return it }

        if ("glass" in clean) {
            val baseColor = findDyeColor(clean) ?: 0xFFAEE6F5.toInt()
            val rgb = baseColor and 0x00FFFFFF
            return BlockVisual((0x77 shl 24) or rgb, isTranslucent = true)
        }
        if ("leaves" in clean) {
            return when {
                "cherry" in clean -> BlockVisual(0xCCF2A6C4.toInt(), isTranslucent = true)
                "pale_oak" in clean -> BlockVisual(0xBB777B75.toInt(), isTranslucent = true)
                "spruce" in clean -> BlockVisual(0xAA3A603A.toInt(), isTranslucent = true)
                else -> BlockVisual(0xAA4E8F38.toInt(), isTranslucent = true)
            }
        }
        if ("water" in clean) {
            return BlockVisual(0x882E7BFF.toInt(), isTranslucent = true)
        }

        // Resolve parent material color so stairs/slabs/walls/fences/trapdoors/doors/buttons match planks & stone identically
        resolveParentMaterial(clean)?.let { parent ->
            exactColors[parent]?.let { return it }
        }

        // Copper variants (cut_copper, exposed_copper_door, weathered_copper_trapdoor, oxidized_copper_grate, lightning_rod, etc.)
        if ("copper" in clean || "lightning_rod" in clean) {
            return when {
                "oxidized" in clean -> BlockVisual(0xFF52A284.toInt())
                "weathered" in clean -> BlockVisual(0xFF6C9A7F.toInt())
                "exposed" in clean -> BlockVisual(0xFFA17D67.toInt())
                else -> BlockVisual(0xFFC06B4F.toInt())
            }
        }

        if ("candle_cake" in clean) {
            return exactColors.getValue("candle_cake")
        }

        if (clean.startsWith("potted_")) {
            return exactColors.getValue("flower_pot")
        }

        if ("moss_carpet" in clean) {
            return if ("pale" in clean) exactColors.getValue("pale_moss_block") else exactColors.getValue("moss_block")
        }

        findDyeColor(clean)?.let { return BlockVisual(it) }

        return when {
            "air" == clean || clean.endsWith("_air") -> BlockVisual(0, isTranslucent = true, isInvisible = true)
            "pale_oak" in clean -> BlockVisual(0xFFE4DDD6.toInt())
            "dark_oak" in clean -> BlockVisual(0xFF422B14.toInt())
            "oak" in clean -> BlockVisual(0xFFA2824E.toInt())
            "spruce" in clean -> BlockVisual(0xFF725430.toInt())
            "birch" in clean -> BlockVisual(0xFFC4B37A.toInt())
            "acacia" in clean -> BlockVisual(0xFFA85A32.toInt())
            "jungle" in clean -> BlockVisual(0xFFA07350.toInt())
            "cherry" in clean -> BlockVisual(0xFFE2B2AC.toInt())
            "mangrove" in clean -> BlockVisual(0xFF753630.toInt())
            "bamboo_mosaic" in clean -> BlockVisual(0xFFBBA548.toInt())
            "bamboo" in clean -> BlockVisual(0xFFC2AC4F.toInt())
            "crimson" in clean -> BlockVisual(0xFF653046.toInt())
            "warped" in clean -> BlockVisual(0xFF2B6863.toInt())
            "polished_deepslate" in clean -> exactColors.getValue("polished_deepslate")
            "cobbled_deepslate" in clean -> exactColors.getValue("cobbled_deepslate")
            "deepslate_tile" in clean -> exactColors.getValue("deepslate_tiles")
            "deepslate_brick" in clean -> exactColors.getValue("deepslate_bricks")
            "deepslate" in clean -> BlockVisual(0xFF4A4A52.toInt())
            "polished_blackstone_brick" in clean -> exactColors.getValue("polished_blackstone_bricks")
            "polished_blackstone" in clean -> exactColors.getValue("polished_blackstone")
            "blackstone" in clean -> exactColors.getValue("blackstone")
            "tuff_brick" in clean -> exactColors.getValue("tuff_bricks")
            "polished_tuff" in clean -> exactColors.getValue("polished_tuff")
            "tuff" in clean -> exactColors.getValue("tuff")
            "resin_brick" in clean -> exactColors.getValue("resin_bricks")
            "resin" in clean -> exactColors.getValue("resin_block")
            "mud_brick" in clean -> exactColors.getValue("mud_bricks")
            "mossy_cobble" in clean -> exactColors.getValue("mossy_cobblestone")
            "cobble" in clean -> exactColors.getValue("cobblestone")
            "end_stone_brick" in clean -> exactColors.getValue("end_stone_bricks")
            "mossy_stone_brick" in clean -> exactColors.getValue("mossy_stone_bricks")
            "stone_brick" in clean -> exactColors.getValue("stone_bricks")
            "smooth_stone" in clean -> exactColors.getValue("smooth_stone")
            "polished_granite" in clean -> exactColors.getValue("polished_granite")
            "granite" in clean -> exactColors.getValue("granite")
            "polished_diorite" in clean -> exactColors.getValue("polished_diorite")
            "diorite" in clean -> exactColors.getValue("diorite")
            "polished_andesite" in clean -> exactColors.getValue("polished_andesite")
            "andesite" in clean -> exactColors.getValue("andesite")
            "stone" in clean -> exactColors.getValue("stone")
            "red_nether" in clean -> exactColors.getValue("red_nether_bricks")
            "nether_brick" in clean -> exactColors.getValue("nether_bricks")
            "brick" in clean -> exactColors.getValue("bricks")
            "smooth_quartz" in clean -> exactColors.getValue("smooth_quartz")
            "quartz" in clean -> exactColors.getValue("quartz_block")
            "smooth_red_sandstone" in clean -> exactColors.getValue("smooth_red_sandstone")
            "cut_red_sandstone" in clean -> exactColors.getValue("cut_red_sandstone")
            "red_sandstone" in clean -> exactColors.getValue("red_sandstone")
            "smooth_sandstone" in clean -> exactColors.getValue("smooth_sandstone")
            "cut_sandstone" in clean -> exactColors.getValue("cut_sandstone")
            "sandstone" in clean -> exactColors.getValue("sandstone")
            "red_sand" in clean -> exactColors.getValue("red_sand")
            "sand" in clean -> exactColors.getValue("sand")
            "purpur" in clean -> exactColors.getValue("purpur_block")
            "amethyst" in clean -> exactColors.getValue("amethyst_block")
            "icicle" in clean -> exactColors.getValue("icicle")
            "sulfur" in clean -> exactColors.getValue("sulfur_spike")
            "sculk" in clean -> exactColors.getValue("sculk")
            "iron" in clean -> BlockVisual(0xFFDADADA.toInt())
            "gold" in clean -> BlockVisual(0xFFF6D03E.toInt())
            "emerald" in clean -> BlockVisual(0xFF28CC6A.toInt())
            "diamond" in clean -> BlockVisual(0xFF62EFE3.toInt())
            "redstone" in clean -> BlockVisual(0xFFC21D15.toInt())
            "dark_prismarine" in clean -> exactColors.getValue("dark_prismarine")
            "prismarine_brick" in clean -> exactColors.getValue("prismarine_bricks")
            "prismarine" in clean -> exactColors.getValue("prismarine")
            "dead" in clean && "coral" in clean -> BlockVisual(0xFF7A7876.toInt())
            "tube" in clean && "coral" in clean -> BlockVisual(0xFF3158CC.toInt())
            "brain" in clean && "coral" in clean -> BlockVisual(0xFFD15B97.toInt())
            "bubble" in clean && "coral" in clean -> BlockVisual(0xFFA22AA8.toInt())
            "fire" in clean && "coral" in clean -> BlockVisual(0xFFC2272D.toInt())
            "horn" in clean && "coral" in clean -> BlockVisual(0xFFD9BE34.toInt())
            "coral" in clean -> BlockVisual(0xFFD9648A.toInt())
            "nether" in clean -> BlockVisual(0xFF562224.toInt())
            else -> {
                val hash = abs(clean.hashCode())
                val r = 90 + (hash % 120)
                val g = 90 + ((hash / 13) % 120)
                val b = 90 + ((hash / 37) % 120)
                BlockVisual((0xFF shl 24) or (r shl 16) or (g shl 8) or b)
            }
        }
    }

    private fun resolveParentMaterial(clean: String): String? {
        val noDouble = clean.removePrefix("double_")
        val suffixes = listOf(
            "_stairs", "_slab", "_wall", "_fence_gate", "_fence",
            "_trapdoor", "_door", "_button", "_pressure_plate",
            "_wall_hanging_sign", "_hanging_sign", "_wall_sign", "_sign",
        )
        for (suffix in suffixes) {
            if (noDouble.endsWith(suffix)) {
                val stem = noDouble.removeSuffix(suffix)
                val candidates = listOf(
                    stem,
                    "${stem}s",
                    "${stem}_planks",
                    "${stem}_block",
                )
                for (c in candidates) {
                    if (c in exactColors) return c
                }
            }
        }
        return null
    }

    private fun normalizeWood(raw: String?): String = when (raw?.lowercase()) {
        "spruce" -> "spruce"
        "birch" -> "birch"
        "jungle" -> "jungle"
        "acacia" -> "acacia"
        "dark_oak" -> "dark_oak"
        "mangrove" -> "mangrove"
        "cherry" -> "cherry"
        "pale_oak" -> "pale_oak"
        "bamboo" -> "bamboo"
        "crimson" -> "crimson"
        "warped" -> "warped"
        else -> "oak"
    }

    private fun normalizeDye(raw: String): String = when (raw) {
        "silver" -> "light_gray"
        else -> raw
    }

    private fun findDyeColor(blockName: String): Int? {
        for ((dye, argb) in dyeColors) {
            if (blockName.startsWith("${dye}_") || "_${dye}_" in blockName) {
                return argb
            }
        }
        return null
    }
}
