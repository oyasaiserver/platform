package icu.oyasai.games.bedwars

import java.io.File
import kotlin.test.*
import org.junit.jupiter.api.io.TempDir

class BedWarsShopTest {
  @Test
  fun `copper tools cannot be bought twice`() {
    for (tool in listOf("COPPER_AXE", "COPPER_PICKAXE")) {
      assertNull(BedWarsShop.equipmentRejection(tool, listOf("IRON_INGOT"), true))
      assertEquals(
          BedWarsShop.EquipmentRejection.ALREADY_OWNED,
          BedWarsShop.equipmentRejection(tool, listOf(tool), true),
      )
    }
  }

  @Test
  fun `shop material aliases cannot bypass ownership or add ladder steps`(@TempDir dir: File) {
    val file = File(dir, "shop.yml")
    file.writeText(
        """
        data:
          - minecraft:shears for 2 of iron
          - minecraft:wooden_pickaxe for 3 of iron
          - WOODEN_PICKAXE for 3 of iron
          - minecraft:iron_pickaxe for 5 of iron
        """
            .trimIndent()
    )
    val catalog = BedWarsShopCatalog.load(file) { fail(it) }
    val shears = catalog.pages.getValue("main").first().materialName
    assertEquals(
        BedWarsShop.EquipmentRejection.ALREADY_OWNED,
        BedWarsShop.equipmentRejection(shears, listOf("SHEARS"), true),
    )
    val ladder = BedWarsShop.toolLadder(catalog, "_PICKAXE").map { it.materialName }
    assertEquals(listOf("WOODEN_PICKAXE", "IRON_PICKAXE"), ladder)
    assertEquals(
        BedWarsShop.EquipmentRejection.REQUIRES_PREVIOUS_TIER,
        BedWarsShop.equipmentRejection(ladder.last(), emptyList(), true, ladder = ladder),
    )
    val saved = org.bukkit.configuration.file.YamlConfiguration()
    saved.set("1.material", "minecraft:shears")
    saved.set("1.amount", 2)
    saved.set("1.resource", "iron")
    assertEquals(shears, BedWarsShop.resolveQuickbuy(catalog, saved, "1")?.materialName)
  }

  @Test
  fun `payment plan splits stacks conserves excess and refuses partial payment`() {
    val stacks = listOf(2, 0, 5, 9)
    assertEquals(listOf(0, 0, 0, 7), BedWarsShop.debitPlan(stacks, 9))
    assertEquals(listOf(0, 0, 0, 0), BedWarsShop.debitPlan(stacks, 16))
    assertNull(BedWarsShop.debitPlan(stacks, 17))
    assertEquals(listOf(2, 0, 5, 9), stacks)
    assertFails { BedWarsShop.debitPlan(stacks, 0) }
    assertFails { BedWarsShop.debitPlan(listOf(-1), 1) }
  }

  @Test
  fun `downgrade compares only matching equipment family`() {
    assertTrue(BedWarsShop.isDowngrade("STONE_SWORD", listOf("IRON_SWORD")))
    assertTrue(BedWarsShop.isDowngrade("CHAINMAIL_BOOTS", listOf("DIAMOND_BOOTS")))
    assertTrue(BedWarsShop.isDowngrade("WOODEN_PICKAXE", listOf("IRON_PICKAXE")))
    assertFalse(BedWarsShop.isDowngrade("IRON_SWORD", listOf("IRON_SWORD")))
    assertFalse(BedWarsShop.isDowngrade("DIAMOND_SWORD", listOf("IRON_SWORD")))
    assertFalse(BedWarsShop.isDowngrade("IRON_AXE", listOf("DIAMOND_PICKAXE")))
    assertFalse(BedWarsShop.isDowngrade("STICK", listOf("DIAMOND_SWORD")))
    assertFalse(BedWarsShop.isDowngrade("GOLDEN_PICKAXE", listOf("IRON_PICKAXE")))
    assertTrue(BedWarsShop.isDowngrade("IRON_PICKAXE", listOf("GOLDEN_PICKAXE")))
  }

  @Test
  fun `equipmentRejection prevents duplicate tool shears armor and sword purchases`() {
    assertEquals(
        BedWarsShop.EquipmentRejection.ALREADY_OWNED,
        BedWarsShop.equipmentRejection("SHEARS", listOf("SHEARS"), replaceSword = true),
    )
    assertEquals(
        BedWarsShop.EquipmentRejection.ALREADY_OWNED,
        BedWarsShop.equipmentRejection("IRON_PICKAXE", listOf("IRON_PICKAXE"), replaceSword = true),
    )
    assertEquals(
        BedWarsShop.EquipmentRejection.LOWER_TIER,
        BedWarsShop.equipmentRejection(
            "IRON_PICKAXE",
            listOf("GOLDEN_PICKAXE"),
            replaceSword = true,
        ),
    )
    assertNull(
        BedWarsShop.equipmentRejection(
            "GOLDEN_PICKAXE",
            listOf("IRON_PICKAXE"),
            replaceSword = true,
        )
    )
    assertEquals(
        BedWarsShop.EquipmentRejection.ALREADY_OWNED,
        BedWarsShop.equipmentRejection("IRON_AXE", listOf("IRON_AXE"), replaceSword = true),
    )
    assertEquals(
        BedWarsShop.EquipmentRejection.ALREADY_OWNED,
        BedWarsShop.equipmentRejection("IRON_BOOTS", listOf("IRON_BOOTS"), replaceSword = true),
    )
    assertEquals(
        BedWarsShop.EquipmentRejection.ALREADY_OWNED,
        BedWarsShop.equipmentRejection("STONE_SWORD", listOf("STONE_SWORD"), replaceSword = true),
    )
    assertNull(
        BedWarsShop.equipmentRejection("STONE_SWORD", listOf("STONE_SWORD"), replaceSword = false)
    )
    assertTrue(BedWarsShop.isOwnedOrHigher("SHEARS", listOf("SHEARS")))
  }

  @Test
  fun `toolLadder orders tools by Hypixel tier and applyTeamColor maps block families`() {
    val catalog =
        BedWarsShopCatalog(
            mapOf(
                "tools" to
                    listOf(
                        BedWarsShopEntry(
                            mapOf("type" to "DIAMOND_PICKAXE"),
                            BedWarsPrice("gold", 6),
                        ),
                        BedWarsShopEntry(mapOf("type" to "IRON_PICKAXE"), BedWarsPrice("iron", 10)),
                        BedWarsShopEntry(
                            mapOf("type" to "GOLDEN_PICKAXE"),
                            BedWarsPrice("gold", 3),
                        ),
                        BedWarsShopEntry(
                            mapOf("type" to "WOODEN_PICKAXE"),
                            BedWarsPrice("iron", 10),
                        ),
                    )
            )
        )
    assertEquals(
        listOf("WOODEN_PICKAXE", "IRON_PICKAXE", "GOLDEN_PICKAXE", "DIAMOND_PICKAXE"),
        BedWarsShop.toolLadder(catalog, "_PICKAXE").map { it.stack["type"] },
    )
    assertEquals("RED_WOOL", BedWarsShop.applyTeamColor("WHITE_WOOL", "RED"))
    assertEquals("BLUE_TERRACOTTA", BedWarsShop.applyTeamColor("TERRACOTTA", "BLUE"))
    assertEquals("LIME_STAINED_GLASS", BedWarsShop.applyTeamColor("GLASS", "LIME"))
    assertEquals("YELLOW_CONCRETE", BedWarsShop.applyTeamColor("WHITE_CONCRETE", "YELLOW"))
    assertEquals("OBSIDIAN", BedWarsShop.applyTeamColor("OBSIDIAN", "RED"))
    val ladder = listOf("WOODEN_PICKAXE", "IRON_PICKAXE", "GOLDEN_PICKAXE", "DIAMOND_PICKAXE")
    assertEquals(
        BedWarsShop.EquipmentRejection.REQUIRES_PREVIOUS_TIER,
        BedWarsShop.equipmentRejection(
            "DIAMOND_PICKAXE",
            emptyList(),
            replaceSword = true,
            ladder = ladder,
        ),
    )
    assertNull(
        BedWarsShop.equipmentRejection(
            "IRON_PICKAXE",
            listOf("WOODEN_PICKAXE"),
            replaceSword = true,
            ladder = ladder,
        )
    )
  }

  @Test
  fun `quickbuy resolves original catalog stack and rejects changed prices`() {
    val entry = BedWarsShopEntry(mapOf("type" to "STONE", "amount" to 8), BedWarsPrice("iron", 3))
    val catalog = BedWarsShopCatalog(mapOf("blocks" to listOf(entry)))
    val saved = org.bukkit.configuration.file.YamlConfiguration()
    saved.set("1.material", "STONE")
    saved.set("1.amount", 3)
    saved.set("1.resource", "iron")
    assertSame(entry, BedWarsShop.resolveQuickbuy(catalog, saved, "1"))
    saved.set("1.amount", 2)
    assertNull(BedWarsShop.resolveQuickbuy(catalog, saved, "1"))
  }

  @Test
  fun `tower entrance rotates and has no floor filling the player`() {
    val north = BedWarsSpecials.towerOffsets(0, -1)
    assertFalse(Triple(0, 1, 2) in north)
    assertFalse(Triple(0, 2, 2) in north)
    assertTrue(Triple(0, 3, 2) in north)
    assertTrue(Triple(0, 5, 0) in north)
    assertFalse(north.any { it.second == 0 })
    val east = BedWarsSpecials.towerOffsets(1, 0)
    assertFalse(Triple(-2, 1, 0) in east)
    assertEquals(north.size, east.size)
    assertFails { BedWarsSpecials.towerOffsets(1, 1) }
  }

  @Test
  fun `prices reject zero negative unknown overflow and trailing text`() {
    assertEquals(BedWarsPrice("iron", 7), BedWarsShopCatalog.price("7 of IRON"))
    listOf("0 of iron", "-1 of gold", "2 of stone", "2147483648 of gold", "4 of iron extra")
        .forEach { assertNull(BedWarsShopCatalog.price(it)) }
  }

  @Test
  fun `compact stacks preserve amount name lore`() {
    val stack = BedWarsShopCatalog.stack("STONE;12;Example;first;second")
    assertEquals("STONE", stack["type"])
    assertEquals(12, stack["amount"])
    assertEquals("Example", stack["display-name"])
    assertEquals(listOf("first", "second"), stack["lore"])
  }

  @Test
  fun `recursive catalogs preserve property data and isolate invalid entries`(@TempDir dir: File) {
    val file = File(dir, "shop.yml")
    file.writeText(
        """
        data:
          - locate: '${'$'}blocks'
            stack: WHITE_WOOL;1;Example
          - id: blocks
            write: false
            stack: STONE
            items:
              - STONE;6 for 3 of iron
              - stack: EGG
                price: 1 of emerald
                properties: BridgeEgg
              - stack: STRING
                price: 2 of diamond
                properties:
                  name: trap
                  effects:
                    - type: regeneration
                      duration: 20
              - stack: STONE
                price: 0 of iron
        """
            .trimIndent()
    )
    val warnings = mutableListOf<String>()
    val catalog = BedWarsShopCatalog.load(file, warnings::add)
    assertEquals("blocks", catalog.pages["main"]!!.single().target)
    assertEquals(3, catalog.pages["blocks"]!!.size)
    assertEquals(6, catalog.pages["blocks"]!![0].stack["amount"])
    assertEquals("bridgeegg", catalog.pages["blocks"]!![1].property)
    assertEquals("trap", catalog.pages["blocks"]!![2].property)
    assertEquals(1, warnings.size)
    assertTrue(warnings.single().contains("invalid price"))
  }

  @Test
  fun `column without row means first row and invalid materials are skipped`(@TempDir dir: File) {
    val file = File(dir, "shop.yml")
    file.writeText(
        """
        data:
          - stack: STONE
            price: 2 of iron
            column: 4
            skip: 1
          - stack: UNKNOWN_MATERIAL
            price: 2 of iron
        """
            .trimIndent()
    )
    val warnings = mutableListOf<String>()
    val catalog = BedWarsShopCatalog.load(file, warnings::add)
    assertEquals(4, catalog.pages["main"]!!.single().slot)
    assertEquals(1, catalog.pages["main"]!!.single().skip)
    assertEquals(1, warnings.size)
  }

  @Test
  fun `nested upgrade shop creates a navigable page`(@TempDir dir: File) {
    val file = File(dir, "upgrade.yml")
    file.writeText(
        """
        data:
          - stack: STRING
            items:
              - stack: STRING
                price: 3 of diamond
                properties: minertrap
        """
            .trimIndent()
    )
    val catalog = BedWarsShopCatalog.load(file) { fail(it) }
    val target = catalog.pages["main"]!!.single().target!!
    assertEquals("minertrap", catalog.pages[target]!!.single().property)
  }
}
