package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import com.github.sahyuya.oyasaiMenu.manager.CooldownManager
import com.github.sahyuya.oyasaiMenu.manager.EconomyManager
import com.github.sahyuya.oyasaiMenu.model.PlayerShopState
import com.github.sahyuya.oyasaiMenu.model.ShopCategory
import com.github.sahyuya.oyasaiMenu.model.ShopItem
import com.github.sahyuya.oyasaiMenu.model.ShopQuantity
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.c
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.comp
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.makeItem
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.TooltipDisplay
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

/**
 * ShopEngine
 *
 * 変更点:
 * - buildShopItemStack(): エンチャント付きアイテムでも isInverted を反映した lore を表示 (旧: 反転モードでも常に「左クリック→購入」と表示していた)
 */
class ShopEngine(private val plugin: OyasaiMenu) : Listener {

  fun openShop(player: Player, categoryId: String, page: Int = 0) {
    if (player.gameMode == org.bukkit.GameMode.CREATIVE) {
      player.sendMessage(c("&cクリエイティブモードではショップを使用できません。"))
      return
    }
    if (!EconomyManager.isAvailable) {
      player.sendMessage(c("&cショップには OyasaiEconomy が必要です。"))
      return
    }
    val category =
        plugin.shopLoader.getCategory(categoryId)
            ?: run {
              player.sendMessage(c("&cカテゴリが見つかりません: $categoryId"))
              return
            }
    val clampedPage = page.coerceIn(0, category.pageCount - 1)
    val state = PlayerShopState(categoryId, clampedPage)
    player.openInventory(buildShopInventory(player, category, state))
  }

  private fun buildShopInventory(
      player: Player,
      category: ShopCategory,
      state: PlayerShopState,
  ): Inventory {
    val holder = ShopMenuHolder(state)
    val inv =
        Bukkit.createInventory(
            holder,
            54,
            comp("${c(category.displayName)} &8| &f${state.page + 1}&8/&f${category.pageCount}"),
        )
    holder.attach(inv)
    category.getPage(state.page).forEachIndexed { i, item ->
      if (item.material != null)
          inv.setItem(
              i,
              buildShopItemStack(
                  item,
                  if (item.enchantments.isNotEmpty()) 1 else state.quantity.amount,
                  state.isInverted,
              ),
          )
    }
    buildBottomBar(inv, player, category, state)
    return inv
  }

  private fun buildShopItemStack(
      item: ShopItem,
      quantity: Int,
      isInverted: Boolean = false,
  ): ItemStack {
    val stack = ItemStack(item.material!!, quantity.coerceIn(1, 64))
    val meta = stack.itemMeta ?: return stack
    if (item.customName?.isNotEmpty() == true) meta.displayName(comp(item.customName))
    val lore = mutableListOf<Component>()
    item.customLore.forEach { lore += comp(it) }
    if (item.customLore.isNotEmpty()) lore += comp("")
    if (item.canBuy) {
      val totalBuy =
          runCatching { Math.multiplyExact(item.buyPrice, quantity.toLong()) }
              .getOrDefault(Long.MAX_VALUE)
      lore +=
          comp(
              "&a購入: &f${EconomyManager.format(item.buyPrice)} &7× $quantity = &f${EconomyManager.format(totalBuy)}"
          )
    } else lore += comp("&7購入: &c不可")
    if (item.canSell) {
      val totalSell =
          runCatching { Math.multiplyExact(item.sellPrice, quantity.toLong()) }
              .getOrDefault(Long.MAX_VALUE)
      lore +=
          comp(
              "&b売却: &f${EconomyManager.format(item.sellPrice)} &7× $quantity = &f${EconomyManager.format(totalSell)}"
          )
    } else lore += comp("&7売却: &c不可")
    lore += comp("")
    if (item.enchantments.isEmpty()) {
      // 通常アイテム: 反転モードを反映
      if (!isInverted) {
        lore += comp("&e左クリック &7→ &a購入  &e右クリック &7→ &b売却")
        lore += comp("&eShift+左 &7→ &a64個購入  &eShift+右 &7→ &b全売却")
      } else {
        lore += comp("&e左クリック &7→ &b売却  &e右クリック &7→ &a購入")
        lore += comp("&eShift+左 &7→ &b全売却  &eShift+右 &7→ &a64個購入")
      }
    } else {
      // エンチャント付きアイテム (ツール等): 反転モードでも正しい操作説明を表示
      if (!isInverted) {
        lore += comp("&e左クリック &7→ &a購入 &71個固定")
      } else {
        lore += comp("&e左クリック &7→ &b売却 &71個固定")
      }
    }
    meta.lore(lore)
    item.enchantments.forEach { (ench, lvl) -> meta.addEnchant(ench, lvl, true) }
    stack.itemMeta = meta
    return stack
  }

  /**
   * ショップ下段バーを描画する。
   *
   * スロット配置: 45 : ← 戻る 46,47 : ガラス 48 : ← 前ページ 49 : ページ情報 50 : 次ページ → 51 : ガラス 52 : 数量セレクタ 53 :
   * 所持金表示 + 左右反転ボタン
   */
  private fun buildBottomBar(
      inv: Inventory,
      player: Player,
      category: ShopCategory,
      state: PlayerShopState,
  ) {
    val glass = makeItem(Material.BLACK_STAINED_GLASS_PANE, " ")
    listOf(46, 47, 51).forEach { inv.setItem(it, glass) }

    inv.setItem(45, makeItem(Material.ARROW, "&c← 戻る", listOf("&7ショップ一覧に戻ります")))

    val hasPrev = state.page > 0
    inv.setItem(
        48,
        makeItem(
            if (hasPrev) Material.ARROW else Material.BLACK_STAINED_GLASS_PANE,
            if (hasPrev) "&e← 前のページ" else "&8前のページなし",
        ),
    )
    inv.setItem(
        49,
        makeItem(
            Material.BOOK,
            "&fページ &e${state.page+1} &7/ &e${category.pageCount}",
            listOf("&7全 ${category.items.size} 種 / このページ ${category.getPage(state.page).size} 種"),
        ),
    )
    val hasNext = state.page < category.pageCount - 1
    inv.setItem(
        50,
        makeItem(
            if (hasNext) Material.ARROW else Material.BLACK_STAINED_GLASS_PANE,
            if (hasNext) "&e次のページ →" else "&8次のページなし",
        ),
    )

    val qty = state.quantity
    val quantitySelector =
        makeItem(
            Material.BUNDLE,
            "${qty.label} &7でやりとり",
            listOf(
                "&7クリックで切替:",
                "${mark(qty,ShopQuantity.ONE)} 1個",
                "${mark(qty,ShopQuantity.FOUR)} 4個",
                "${mark(qty,ShopQuantity.SIXTEEN)} 16個",
                "${mark(qty,ShopQuantity.SIXTY_FOUR)} 64個",
            ),
        )
    quantitySelector.setData(
        DataComponentTypes.TOOLTIP_DISPLAY,
        TooltipDisplay.tooltipDisplay()
            .addHiddenComponents(DataComponentTypes.BUNDLE_CONTENTS)
            .build(),
    )
    inv.setItem(52, quantitySelector)

    val balance = if (EconomyManager.isAvailable) EconomyManager.getBalance(player) else 0L
    val (invertMat, invertTitle, invertDesc) =
        if (state.isInverted) {
          Triple(Material.REDSTONE, "&c反転中", "&c左=売却 右=購入")
        } else {
          Triple(Material.GOLD_INGOT, "&a通常", "&a左=購入 右=売却")
        }
    inv.setItem(
        53,
        makeItem(
            invertMat,
            "&f操作モード: $invertTitle",
            listOf(
                "&7所持金: &6${if (EconomyManager.isAvailable) EconomyManager.format(balance) else "---"}",
                "",
                "&7現在: $invertDesc",
                "&7※統合版は左クリックとして実行されます",
                "",
                "&eクリックで左右クリックを反転",
            ),
        ),
    )
  }

  private fun mark(c: ShopQuantity, t: ShopQuantity) = if (c == t) "&a▶" else "&7 "

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    val state = (event.view.topInventory.holder as? ShopMenuHolder)?.state ?: return
    if (event.clickedInventory == player.inventory) {
      if (event.isShiftClick || event.action == InventoryAction.COLLECT_TO_CURSOR) {
        event.isCancelled = true
      }
      return
    }
    event.isCancelled = true
    if (player.gameMode == GameMode.CREATIVE) {
      player.sendMessage(c("&cクリエイティブモードではショップを使用できません。"))
      player.closeInventory()
      return
    }
    if (CooldownManager.isClickOnCooldown(player.uniqueId)) return
    val slot = event.rawSlot
    val category = plugin.shopLoader.getCategory(state.categoryId) ?: return
    when (slot) {
      45 -> handleBack(player)
      48 -> changePage(player, state, category, state.page - 1)
      49 -> {}
      50 -> changePage(player, state, category, state.page + 1)
      52 -> cycleQuantity(player, state, category)
      53 -> toggleInversion(player, state, category)
      in 0..44 -> {
        val item = category.getPage(state.page).getOrNull(slot) ?: return
        if (item.material == null) return
        val inv = state.isInverted
        when {
          event.isShiftClick && event.isLeftClick ->
              if (inv) handleSellAll(player, item) else handleBuy(player, item, 64)
          event.isShiftClick && event.isRightClick ->
              if (inv) handleBuy(player, item, 64) else handleSellAll(player, item)
          event.isLeftClick ->
              if (inv) handleSell(player, item, state.quantity.amount)
              else handleBuy(player, item, state.quantity.amount)
          event.isRightClick ->
              if (inv) handleBuy(player, item, state.quantity.amount)
              else handleSell(player, item, state.quantity.amount)
        }
        refreshInventory(player, category, state)
      }
    }
  }

  @EventHandler
  fun onInventoryDrag(event: InventoryDragEvent) {
    val top = event.view.topInventory
    if (top.holder !is ShopMenuHolder) return
    if (event.rawSlots.any { it < top.size }) {
      event.isCancelled = true
    }
  }

  private fun handleBuy(player: Player, item: ShopItem, quantity: Int) {
    if (player.gameMode == GameMode.CREATIVE) {
      player.sendMessage(c("&cクリエイティブモードではショップを使用できません。"))
      return
    }
    if (!item.canBuy) {
      player.sendMessage(c("&cこのアイテムは購入できません。"))
      return
    }
    val actualQty = if (item.enchantments.isNotEmpty()) 1 else quantity
    if (actualQty <= 0) return
    val totalCost =
        try {
          Math.multiplyExact(item.buyPrice, actualQty.toLong())
        } catch (_: ArithmeticException) {
          player.sendMessage(c("&c購入金額が上限を超えています。"))
          return
        }
    val err = EconomyManager.withdraw(player, totalCost)
    if (err != null) {
      player.sendMessage(c(err))
      return
    }
    val give = ItemStack(item.material!!, actualQty)
    item.enchantments.forEach { (ench, lvl) -> give.addUnsafeEnchantment(ench, lvl) }
    val leftover = player.inventory.addItem(give)
    leftover.values.forEach { player.world.dropItemNaturally(player.location, it) }
    player.sendMessage(
        c(
            "&a購入: &7${item.materialId} ×$actualQty  残高: &7${EconomyManager.format(EconomyManager.getBalance(player))}"
        )
    )
    player.playSound(player.location, org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f)
  }

  private fun handleSell(player: Player, item: ShopItem, quantity: Int) {
    if (player.gameMode == GameMode.CREATIVE) {
      player.sendMessage(c("&cクリエイティブモードではショップを使用できません。"))
      return
    }
    if (!item.canSell) {
      player.sendMessage(c("&cこのアイテムは売却できません。"))
      return
    }
    val removed = minOf(countInInventory(player, item), quantity)
    if (removed <= 0) {
      player.sendMessage(c(nothingToSellMessage(player, item)))
      return
    }
    try {
      Math.multiplyExact(item.sellPrice, removed.toLong())
    } catch (_: ArithmeticException) {
      player.sendMessage(c("&c売却金額が上限を超えています。"))
      return
    }
    val removedItems = removeFromInventory(player, item, removed)
    val totalEarned =
        try {
          Math.multiplyExact(item.sellPrice, removedItems.sumOf { it.amount }.toLong())
        } catch (_: ArithmeticException) {
          removedItems.forEach { stack ->
            player.inventory.addItem(stack).values.forEach {
              player.world.dropItemNaturally(player.location, it)
            }
          }
          player.sendMessage(c("&c売却金額が上限を超えています。"))
          return
        }
    val error = EconomyManager.deposit(player, totalEarned)
    if (error != null) {
      removedItems.forEach { stack ->
        player.inventory.addItem(stack).values.forEach {
          player.world.dropItemNaturally(player.location, it)
        }
      }
      player.sendMessage(c(error))
      return
    }
    player.sendMessage(
        c(
            "&b売却: &7${item.materialId} ×$removed  残高: &7${EconomyManager.format(EconomyManager.getBalance(player))}"
        )
    )
    player.playSound(player.location, org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.8f)
  }

  private fun handleSellAll(player: Player, item: ShopItem) {
    if (player.gameMode == GameMode.CREATIVE) {
      player.sendMessage(c("&cクリエイティブモードではショップを使用できません。"))
      return
    }
    if (!item.canSell) {
      player.sendMessage(c("&cこのアイテムは売却できません。"))
      return
    }
    val total = countInInventory(player, item)
    if (total <= 0) {
      player.sendMessage(c(nothingToSellMessage(player, item)))
      return
    }
    try {
      Math.multiplyExact(item.sellPrice, total.toLong())
    } catch (_: ArithmeticException) {
      player.sendMessage(c("&c売却金額が上限を超えています。"))
      return
    }
    val removedItems = removeFromInventory(player, item, total)
    val totalEarned =
        try {
          Math.multiplyExact(item.sellPrice, removedItems.sumOf { it.amount }.toLong())
        } catch (_: ArithmeticException) {
          removedItems.forEach { stack ->
            player.inventory.addItem(stack).values.forEach {
              player.world.dropItemNaturally(player.location, it)
            }
          }
          player.sendMessage(c("&c売却金額が上限を超えています。"))
          return
        }
    val error = EconomyManager.deposit(player, totalEarned)
    if (error != null) {
      removedItems.forEach { stack ->
        player.inventory.addItem(stack).values.forEach {
          player.world.dropItemNaturally(player.location, it)
        }
      }
      player.sendMessage(c(error))
      return
    }
    player.sendMessage(
        c(
            "&b全売却: &7${item.materialId} ×$total  残高: &7${EconomyManager.format(EconomyManager.getBalance(player))}"
        )
    )
    player.playSound(player.location, org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.8f)
  }

  private fun changePage(
      player: Player,
      state: PlayerShopState,
      category: ShopCategory,
      newPage: Int,
  ) {
    if (newPage !in 0 until category.pageCount) return
    val newState = state.copy(page = newPage)
    player.openInventory(buildShopInventory(player, category, newState))
  }

  private fun cycleQuantity(player: Player, state: PlayerShopState, category: ShopCategory) {
    val newState = state.copy(quantity = state.quantity.next())
    refreshInventory(player, category, newState)
  }

  private fun toggleInversion(player: Player, state: PlayerShopState, category: ShopCategory) {
    val newState = state.copy(isInverted = !state.isInverted)
    refreshInventory(player, category, newState)
    val msg = if (newState.isInverted) "&c左右反転: 左=売却 右=購入" else "&a通常モード: 左=購入 右=売却"
    player.sendMessage(c(msg))
    player.playSound(
        player.location,
        org.bukkit.Sound.UI_BUTTON_CLICK,
        0.5f,
        if (newState.isInverted) 0.8f else 1.2f,
    )
  }

  private fun refreshInventory(player: Player, category: ShopCategory, state: PlayerShopState) {
    val inv = player.openInventory.topInventory
    (inv.holder as? ShopMenuHolder)?.state = state
    for (i in 0..44) inv.setItem(i, null)
    category.getPage(state.page).forEachIndexed { i, item ->
      if (item.material != null)
          inv.setItem(
              i,
              buildShopItemStack(
                  item,
                  if (item.enchantments.isNotEmpty()) 1 else state.quantity.amount,
                  state.isInverted,
              ),
          )
    }
    buildBottomBar(inv, player, category, state)
  }

  private fun handleBack(player: Player) {
    plugin.popupMenuEngine.open(player, "shopindex")
  }

  private fun matchesShopItem(stack: ItemStack, item: ShopItem): Boolean {
    if (stack.type != item.material) return false
    if (plugin.sellEngine.getSellPrice(stack) == null) return false
    return stack.enchantments == item.enchantments
  }

  private fun nothingToSellMessage(player: Player, item: ShopItem): String {
    val onlyFilled =
        player.inventory.contents.any {
          it != null &&
              it.type == item.material &&
              it.enchantments == item.enchantments &&
              plugin.sellEngine.isBlockedByContents(it)
        }
    return if (onlyFilled) "&c${item.materialId} は中身が入っているため売却できません。"
    else "&c${item.materialId} を持っていません。"
  }

  private fun countInInventory(player: Player, item: ShopItem): Int =
      player.inventory.contents
          .filterNotNull()
          .filter { matchesShopItem(it, item) }
          .sumOf { it.amount }

  private fun removeFromInventory(player: Player, item: ShopItem, quantity: Int): List<ItemStack> {
    var remaining = quantity
    val removedItems = mutableListOf<ItemStack>()
    player.inventory.contents.forEachIndexed { i, stack ->
      if (remaining <= 0 || stack == null || !matchesShopItem(stack, item)) return@forEachIndexed
      removedItems.add(stack.clone().apply { amount = minOf(stack.amount, remaining) })
      if (stack.amount <= remaining) {
        remaining -= stack.amount
        player.inventory.setItem(i, null)
      } else {
        stack.amount -= remaining
        remaining = 0
      }
    }
    return removedItems
  }

  private class ShopMenuHolder(var state: PlayerShopState) : InventoryHolder {
    private lateinit var holderInventory: Inventory

    fun attach(inventory: Inventory) {
      holderInventory = inventory
    }

    override fun getInventory(): Inventory = holderInventory
  }
}
