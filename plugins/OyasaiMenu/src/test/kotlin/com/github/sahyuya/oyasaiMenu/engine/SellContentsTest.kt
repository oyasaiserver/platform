package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import com.github.sahyuya.oyasaiMenu.loader.ShopLoader
import com.github.sahyuya.oyasaiMenu.manager.SellWhitelistManager
import com.github.sahyuya.oyasaiMenu.manager.SellWhitelistStore
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.nio.file.Path
import java.util.function.Supplier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.Beehive
import org.bukkit.block.BlockState
import org.bukkit.block.BrushableBlock
import org.bukkit.block.Campfire
import org.bukkit.block.Chest
import org.bukkit.block.Lectern
import org.bukkit.block.ShulkerBox
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.BundleMeta
import org.bukkit.inventory.meta.CrossbowMeta
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.loot.LootTable
import org.bukkit.persistence.PersistentDataContainer
import org.junit.jupiter.api.io.TempDir
import sun.misc.Unsafe

/** 本物の ItemStack はサーバーなしで作れないため、Bukkit の型だけを模擬して売値の判定を通す。 */
class SellContentsTest {
  private val blockType =
      Material::class.java.getDeclaredField("blockType").apply { isAccessible = true }
  private val originals = Material.entries.associateWith { blockType.get(it) }

  @kotlin.test.AfterTest
  fun restoreMaterials() {
    originals.forEach { (material, value) -> blockType.set(material, value) }
  }

  @TempDir lateinit var dir: Path
  private val plugin = plugin()
  private val engine = SellEngine(plugin)

  @Test
  fun emptyContainersKeepTheirPrice() {
    assertEquals(PRICE, price(Material.STONE, meta<ItemMeta>()))
    assertEquals(PRICE, price(Material.SHULKER_BOX, block(null)))
    assertEquals(PRICE, price(Material.SHULKER_BOX, block(holder<ShulkerBox>())))
    assertEquals(PRICE, price(Material.CHEST, block(holder<Chest>())))
    assertEquals(PRICE, price(Material.CAMPFIRE, block(campfire(null))))
    assertEquals(PRICE, price(Material.BEEHIVE, block(beehive(0))))
    assertEquals(PRICE, price(Material.SUSPICIOUS_SAND, block(brushable(null))))
    assertEquals(PRICE, price(Material.BUNDLE, meta<BundleMeta>("hasItems" to false)))
    assertEquals(
        PRICE,
        price(Material.CROSSBOW, meta<CrossbowMeta>("hasChargedProjectiles" to false)),
    )
  }

  @Test
  fun filledContainersAreNotSold() {
    assertNull(price(Material.SHULKER_BOX, block(holder<ShulkerBox>(DIAMOND))))
    assertNull(price(Material.CHEST, block(holder<Chest>(null, DIAMOND))))
    assertNull(price(Material.LECTERN, block(holder<Lectern>(DIAMOND))))
    assertNull(price(Material.CAMPFIRE, block(campfire(DIAMOND))))
    assertNull(price(Material.BEEHIVE, block(beehive(1))))
    assertNull(price(Material.SUSPICIOUS_SAND, block(brushable(DIAMOND))))
    assertNull(price(Material.BUNDLE, meta<BundleMeta>("hasItems" to true)))
    assertNull(price(Material.CROSSBOW, meta<CrossbowMeta>("hasChargedProjectiles" to true)))
  }

  @Test
  fun unopenedLootContainerIsNotSold() {
    val loot = proxy<LootTable>()
    assertNull(price(Material.CHEST, block(holder<Chest>(loot = loot))))
  }

  @Test
  fun bulkSaleSkipsOnlyFilledContainers() {
    val sale =
        engine.summarizeSale(
            mapOf(
                0 to FakeStack(Material.STONE, meta<ItemMeta>(), 3),
                1 to FakeStack(Material.SHULKER_BOX, block(holder<ShulkerBox>(DIAMOND))),
                2 to FakeStack(Material.SHULKER_BOX, block(holder<ShulkerBox>())),
            )
        )
    assertEquals(SellEngine.SaleSummary(PRICE * 4, 4, 1, listOf(0, 2)), sale)
  }

  @Test
  fun diceAreExcludedByTheirMarker() {
    registerWhitelistMatchingEverything()
    for (material in listOf(Material.DIAMOND_BLOCK, Material.EMERALD_BLOCK, Material.LODESTONE)) {
      for (marker in listOf("dice_item", "dice_mode")) {
        for (named in listOf(false, true)) {
          assertNull(price(material, dice(marker, named)), "$material, $marker, named=$named")
        }
      }
      assertEquals(PRICE, price(material, meta<ItemMeta>()))
    }
  }

  @Test
  fun bulkSaleLeavesDiceAndSellsOrdinaryBlocks() {
    registerWhitelistMatchingEverything()
    val sale =
        engine.summarizeSale(
            mapOf(
                0 to FakeStack(Material.DIAMOND_BLOCK, dice("dice_item", named = false)),
                1 to FakeStack(Material.DIAMOND_BLOCK, dice("dice_item", named = true)),
                2 to FakeStack(Material.DIAMOND_BLOCK, meta<ItemMeta>(), 3),
            )
        )
    assertEquals(SellEngine.SaleSummary(PRICE * 3, 3, 2, listOf(2)), sale)
  }

  @Test
  fun otherNamedItemsKeepTheirWhitelistPrice() {
    registerWhitelistMatchingEverything()
    val named = meta<ItemMeta>("hasDisplayName" to true, "lore" to null)
    assertEquals(WHITELIST_PRICE, price(Material.DIAMOND_BLOCK, named))
  }

  private fun dice(marker: String, named: Boolean) =
      meta<ItemMeta>(
          "hasDisplayName" to named,
          "lore" to null,
          "getPersistentDataContainer" to data(NamespacedKey("oyasaigames", marker)),
      )

  private fun registerWhitelistMatchingEverything() {
    val file = dir.resolve("sell-whitelist.yml")
    Files.writeString(
        file,
        "entries:\n- id: any\n  sell_price: $WHITELIST_PRICE\n  item_data: YQ==\n",
    )
    val store = SellWhitelistStore<ItemStack>(file, ::error, { DIAMOND }, { _, _ -> true })
    store.load()
    SellWhitelistManager::class.java.getDeclaredField("store").run {
      isAccessible = true
      set(plugin.sellWhitelistManager, store)
    }
  }

  private fun price(type: Material, meta: ItemMeta) = engine.getSellPrice(FakeStack(type, meta))

  private fun block(state: BlockState?) =
      meta<BlockStateMeta>("hasBlockState" to (state != null), "getBlockState" to state)

  private inline fun <reified T : ItemMeta> meta(vararg values: Pair<String, Any?>): T =
      proxy(
          "hasDisplayName" to false,
          "hasCustomModelDataComponent" to false,
          "getPersistentDataContainer" to data(),
          *values,
      )

  private inline fun <reified T : BlockState> holder(
      vararg contents: ItemStack?,
      loot: LootTable? = null,
  ): T {
    val inventory = proxy<Inventory>("getContents" to arrayOf(*contents))
    return proxy(
        "getSnapshotInventory" to inventory,
        "getLootTable" to loot,
        "hasLootTable" to (loot != null),
    )
  }

  private fun campfire(item: ItemStack?) = proxy<Campfire>("getSize" to 4, "getItem" to item)

  private fun brushable(item: ItemStack?) =
      proxy<BrushableBlock>("getItem" to item, "hasLootTable" to false)

  private fun beehive(bees: Int) = proxy<Beehive>("getEntityCount" to bees)

  private class FakeStack(
      private val material: Material,
      private val meta: ItemMeta?,
      private val count: Int = 1,
  ) : ItemStack() {
    override fun getType() = material

    // このテストでは Bukkit のメタだけを模擬し、Paper のコンポーネントは持たない。
    override fun hasItemMeta() = false

    override fun getItemMeta() = meta

    override fun getAmount() = count

    override fun setAmount(amount: Int) = Unit

    override fun setItemMeta(itemMeta: ItemMeta?) = true

    override fun clone(): ItemStack = FakeStack(material, meta, count)

    override fun isEmpty() = false
  }

  private companion object {
    const val PRICE = 7L
    const val WHITELIST_PRICE = 30L
    val DIAMOND: ItemStack = FakeStack(Material.DIAMOND, null)

    fun data(vararg keys: NamespacedKey): PersistentDataContainer =
        PersistentDataContainer::class
            .java
            .cast(
                Proxy.newProxyInstance(
                    PersistentDataContainer::class.java.classLoader,
                    arrayOf(PersistentDataContainer::class.java),
                ) { _, method, args ->
                  check(method.name == "has") { "Unexpected method: ${method.name}" }
                  args[0] in keys
                }
            )

    inline fun <reified T> proxy(vararg values: Pair<String, Any?>): T {
      val answers = values.toMap()
      return T::class
          .java
          .cast(
              Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) {
                  _,
                  method,
                  _ ->
                check(method.name in answers) { "Unexpected method: ${method.name}" }
                answers[method.name]
              }
          )
    }

    fun <T> allocate(type: Class<T>): T {
      val field = Unsafe::class.java.getDeclaredField("theUnsafe")
      field.isAccessible = true
      return type.cast((field.get(null) as Unsafe).allocateInstance(type))
    }

    fun plugin(): OyasaiMenu {
      val plugin = allocate(OyasaiMenu::class.java)
      plugin.sellWhitelistManager = allocate(SellWhitelistManager::class.java)
      plugin.shopLoader = ShopLoader(plugin)
      val prices = ShopLoader::class.java.getDeclaredField("sellPriceMap")
      prices.isAccessible = true
      @Suppress("UNCHECKED_CAST")
      val map = prices.get(plugin.shopLoader) as MutableMap<Material, Long>
      // Material.isAir はサーバーの registry を読むため、ブロック種別の取得だけ差し替える。
      val blockType = Material::class.java.getDeclaredField("blockType")
      blockType.isAccessible = true
      Material.entries.forEach {
        map[it] = PRICE
        blockType.set(it, Supplier<Any?> { null })
      }
      return plugin
    }
  }
}
