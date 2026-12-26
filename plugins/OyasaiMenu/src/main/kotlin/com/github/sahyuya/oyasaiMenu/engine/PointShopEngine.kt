package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import com.github.sahyuya.oyasaiMenu.manager.CooldownManager
import com.github.sahyuya.oyasaiMenu.manager.EconomyManager
import com.github.sahyuya.oyasaiMenu.manager.TokenCurrencyManager
import com.github.sahyuya.oyasaiMenu.model.PlayerPointShopState
import com.github.sahyuya.oyasaiMenu.model.PointShopCategory
import com.github.sahyuya.oyasaiMenu.model.PointShopItem
import com.github.sahyuya.oyasaiMenu.util.CustomHead
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.c
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.comp
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.makeItem
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

/**
 * PointShopEngine
 *
 * 修正:
 * - CooldownManager.isClickOnCooldown を適用
 * - close-on-purchase: GUI を閉じてからコマンドを実行する順序に修正
 * - CUSTOM_HEAD (customTexture) 対応: CustomHead.get() を使用
 * - AIR スロット対応: AIR アイコンは空スロット扱い
 */
class PointShopEngine(private val plugin: OyasaiMenu) : Listener {

  fun openShop(player: Player, categoryId: String, page: Int = 0) {
    if (!TokenCurrencyManager.isAvailable) {
      player.sendMessage(c("&cポイントショップには OyasaiEconomy が必要です。"))
      return
    }
    val category =
        plugin.pointShopLoader.getCategory(categoryId)
            ?: run {
              player.sendMessage(c("&cカテゴリが見つかりません: $categoryId"))
              return
            }
    val clampedPage = page.coerceIn(0, category.pageCount - 1)
    val state = PlayerPointShopState(categoryId = categoryId, page = clampedPage)
    player.openInventory(buildInventory(player, category, state))
  }

  private fun buildInventory(
      player: Player,
      category: PointShopCategory,
      state: PlayerPointShopState,
  ): Inventory {
    val balances = Balances(player)
    val holder = PointShopHolder(state)
    val inv =
        Bukkit.createInventory(
            holder,
            54,
            comp("${c(category.displayName)} &8| &f${state.page+1}&8/&f${category.pageCount}"),
        )
    holder.attach(inv)
    drawPage(inv, player, category, state, balances)
    return inv
  }

  private class Balances(player: Player) {
    val tokens = TokenCurrencyManager.getTokens(player)
    val balanceText =
        if (EconomyManager.isAvailable) EconomyManager.format(EconomyManager.getBalance(player))
        else "---"
  }

  private fun drawPage(
      inv: Inventory,
      player: Player,
      category: PointShopCategory,
      state: PlayerPointShopState,
      balances: Balances,
  ) {
    category.getPage(state.page).forEachIndexed { i, item ->
      if (!item.icon.isAir) inv.setItem(i, buildItemStack(player, item, balances))
    }
    buildBottomBar(inv, category, state, balances)
  }

  private fun buildItemStack(
      player: Player,
      item: PointShopItem,
      balances: Balances,
  ): ItemStack {
    val tokens = balances.tokens
    val stack: ItemStack =
        when {
          item.customTexture != null -> CustomHead.get(item.customTexture)
          else -> ItemStack(item.icon)
        }
    val meta = stack.itemMeta ?: return stack
    if (item.name.isNotEmpty()) meta.displayName(comp(item.name.replace("%player%", player.name)))
    val lore =
        item.lore
            .map { line ->
              comp(
                  line
                      .replace("%player%", player.name)
                      .replace("%tokens%", TokenCurrencyManager.format(tokens))
                      .replace("%price%", TokenCurrencyManager.format(item.cost))
                      .replace("%balance%", balances.balanceText)
              )
            }
            .toMutableList()
    lore += comp("")
    if (item.cost == 0L) lore += comp("&e左クリック &7→ &a購入")
    else if (tokens >= item.cost)
        lore += comp("&e左クリック &7→ &a購入 &7(&3${TokenCurrencyManager.format(item.cost)}&fP&7)")
    else {
      lore += comp("&cポイントが不足しています")
      lore +=
          comp(
              "&7必要: &c${TokenCurrencyManager.format(item.cost)}P &7/ 所持: &f${TokenCurrencyManager.format(tokens)}P"
          )
    }
    meta.lore(lore)
    stack.itemMeta = meta
    return stack
  }

  private fun buildBottomBar(
      inv: Inventory,
      category: PointShopCategory,
      state: PlayerPointShopState,
      balances: Balances,
  ) {
    val glass = makeItem(Material.BLACK_STAINED_GLASS_PANE, " ")
    listOf(46, 47, 51, 52).forEach { inv.setItem(it, glass) }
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
            listOf("&7全 ${category.itemList.size} 種"),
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
    inv.setItem(
        53,
        makeItem(
            Material.NETHER_STAR,
            "&f所持ポイント: &3${TokenCurrencyManager.format(balances.tokens)}&fP",
            listOf("&7所持金: &6${balances.balanceText}", "", "&eクリックで残高を更新"),
        ),
    )
  }

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    val state = (event.view.topInventory.holder as? PointShopHolder)?.state ?: return
    if (!event.routeMenuClick(player)) return
    if (CooldownManager.isClickOnCooldown(player.uniqueId)) return
    val slot = event.rawSlot
    val category = plugin.pointShopLoader.getCategory(state.categoryId) ?: return
    when (slot) {
      45 -> handleBack(player)
      48 -> changePage(player, state, category, state.page - 1)
      49 -> {}
      50 -> changePage(player, state, category, state.page + 1)
      53 -> {
        val balances = Balances(player)
        buildBottomBar(player.openInventory.topInventory, category, state, balances)
        player.playSound(player.location, org.bukkit.Sound.UI_BUTTON_CLICK, 0.5f, 1f)
      }
      in 0..44 -> {
        if (!event.isLeftClick) return
        val item = category.getPage(state.page).getOrNull(slot) ?: return
        if (item.icon.isAir) return
        PointShopPurchase(plugin, player, item).execute {
          val balances = Balances(player)
          drawPage(player.openInventory.topInventory, player, category, state, balances)
        }
      }
    }
  }

  @EventHandler
  fun onInventoryDrag(event: InventoryDragEvent) {
    event.blockMenuDrag<PointShopHolder>()
  }

  private fun changePage(
      player: Player,
      state: PlayerPointShopState,
      category: PointShopCategory,
      newPage: Int,
  ) {
    if (newPage !in 0 until category.pageCount) return
    val newState = state.copy(page = newPage)
    player.openInventory(buildInventory(player, category, newState))
  }

  private fun handleBack(player: Player) {
    plugin.popupMenuEngine.open(player, "shopindex")
  }

  private class PointShopHolder(val state: PlayerPointShopState) : MenuInventoryHolder()
}
