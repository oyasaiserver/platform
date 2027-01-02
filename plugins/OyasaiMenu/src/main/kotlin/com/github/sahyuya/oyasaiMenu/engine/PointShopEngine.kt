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
import com.github.sahyuya.oyasaiMenu.util.PlayerAccess
import org.bukkit.Bukkit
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
    val tokens = TokenCurrencyManager.getTokens(player)
    val balanceText =
        if (EconomyManager.isAvailable) EconomyManager.format(EconomyManager.getBalance(player))
        else "---"
    val holder = PointShopHolder(state, category)
    val inv =
        Bukkit.createInventory(
            holder,
            54,
            comp("${c(category.displayName)} &8| &f${state.page+1}&8/&f${category.pageCount}"),
        )
    holder.attach(inv)
    category.getPage(state.page).forEachIndexed { i, item ->
      if (!item.icon.isAir) {
        inv.setItem(i, buildItemStack(player, item, tokens, balanceText))
      }
    }
    buildBottomBar(inv, category, state, tokens, balanceText)
    return inv
  }

  private fun buildItemStack(
      player: Player,
      item: PointShopItem,
      tokens: Long,
      balanceText: String,
  ): ItemStack {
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
                      .replace("%balance%", balanceText)
              )
            }
            .toMutableList()
    lore += comp("")
    val order = PointOrder("", item)
    if (order.owned { PlayerAccess.hasPermission(player, it) }) lore += comp("&7取得済み")
    else if (order.needsConfirmation)
        lore += comp("&e左クリック &7→ &f購入内容を確認 &7(${TokenCurrencyManager.format(item.cost)}P)")
    else if (item.cost == 0L) lore += comp("&e左クリック &7→ &a購入")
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
      tokens: Long,
      balanceText: String,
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
            "&f所持ポイント: &3${TokenCurrencyManager.format(tokens)}&fP",
            listOf("&7所持金: &6$balanceText", "", "&eクリックで残高を更新"),
        ),
    )
  }

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    val holder = event.view.topInventory.holder as? PointShopHolder ?: return
    val state = holder.state
    val confirmation = holder.confirmation
    if (confirmation != null) {
      event.isCancelled = true
      if (event.isLeftClick && (event.rawSlot == 11 || event.rawSlot == 15) && !holder.clicked) {
        holder.clicked = true
        val confirmed = event.rawSlot == holder.confirmSlot
        next {
          if (!player.isOnline || player.openInventory.topInventory.holder !== holder) return@next
          if (confirmed) purchase(player, holder, confirmation, true)
          else openShop(player, state.categoryId, state.page)
        }
      }
      return
    }
    if (event.clickedInventory == player.inventory) {
      if (event.isShiftClick || event.action == InventoryAction.COLLECT_TO_CURSOR) {
        event.isCancelled = true
      }
      return
    }
    event.isCancelled = true
    if (CooldownManager.isClickOnCooldown(player.uniqueId)) return
    val slot = event.rawSlot
    val category = holder.category
    if (plugin.pointShopLoader.getCategory(state.categoryId) !== category) {
      player.sendMessage(c("&c商品情報が更新されました。ショップを開き直してください。"))
      return
    }
    when (slot) {
      45 -> handleBack(player)
      48 -> changePage(player, state, category, state.page - 1)
      49 -> {}
      50 -> changePage(player, state, category, state.page + 1)
      53 -> {
        val newTokens = TokenCurrencyManager.getTokens(player)
        val balanceText =
            if (EconomyManager.isAvailable) EconomyManager.format(EconomyManager.getBalance(player))
            else "---"
        buildBottomBar(player.openInventory.topInventory, category, state, newTokens, balanceText)
        player.playSound(player.location, org.bukkit.Sound.UI_BUTTON_CLICK, 0.5f, 1f)
      }
      in 0..44 -> {
        if (!event.isLeftClick) return
        val item = category.getPage(state.page).getOrNull(slot) ?: return
        if (item.icon.isAir) return
        val order = PointOrder(state.categoryId, item)
        if (order.needsConfirmation) {
          if (order.owned { PlayerAccess.hasPermission(player, it) }) {
            player.sendMessage(c("&cすでに所持しているため購入できません。"))
            return
          }
          next {
            if (player.isOnline && player.openInventory.topInventory.holder === holder)
                confirm(player, holder, order, slot)
          }
        } else purchase(player, holder, order, false)
      }
    }
  }

  @EventHandler
  fun onInventoryDrag(event: InventoryDragEvent) {
    val top = event.view.topInventory
    if (top.holder !is PointShopHolder) return
    if (event.rawSlots.any { it < top.size }) {
      event.isCancelled = true
    }
  }

  private fun next(action: () -> Unit) {
    Bukkit.getScheduler().runTask(plugin, Runnable(action))
  }

  private fun confirm(player: Player, shop: PointShopHolder, order: PointOrder, slot: Int) {
    // Repeated clicks on the original slot can never accept this prompt.
    val yes = if (slot == 15) 11 else 15
    val holder = PointShopHolder(shop.state, shop.category, order, yes)
    val inv = Bukkit.createInventory(holder, 27, comp("&8永久権限の購入確認"))
    holder.attach(inv)
    val item = order.item
    val title = item.name.ifBlank { item.icon.name }.replace("%player%", player.name)
    val price = "${TokenCurrencyManager.format(item.cost)}P"
    inv.setItem(
        13,
        makeItem(
            item.icon,
            title,
            listOf("&f購入者: ${player.name}", "&e価格: $price", "&c購入後に取り消せません"),
        ),
    )
    inv.setItem(
        yes,
        makeItem(Material.LIME_CONCRETE, "&a$price で購入する", listOf(title, "&f購入者: ${player.name}")),
    )
    inv.setItem(26 - yes, makeItem(Material.RED_CONCRETE, "&cキャンセルして戻る"))
    player.openInventory(inv)
  }

  private fun purchase(
      player: Player,
      holder: PointShopHolder,
      order: PointOrder,
      confirmed: Boolean,
  ) {
    val item = order.item
    val state = holder.state
    val category = holder.category
    val id = player.uniqueId
    order.submit(
        confirmed,
        plugin.trades,
        id,
        valid = {
          player.isOnline &&
              Bukkit.getPlayer(id) === player &&
              plugin.pointShopLoader.getCategory(state.categoryId) === category &&
              (!order.needsConfirmation || Bukkit.getPluginManager().isPluginEnabled("LuckPerms"))
        },
        has = { PlayerAccess.hasPermission(player, it) },
        close = {
          if (player.openInventory.topInventory.holder === holder) player.closeInventory()
        },
        dispatch = { cmd ->
          Bukkit.dispatchCommand(
              Bukkit.getConsoleSender(),
              cmd.replace("%player%", player.name)
                  .replace("%uuid%", id.toString())
                  .replace("%price%", item.cost.toString()),
          )
        },
        success = { balance ->
          if (player.isOnline) {
            val msg =
                item.message
                    .replace("%player%", player.name)
                    .replace("%price%", item.cost.toString())
                    .replace("%tokens%", TokenCurrencyManager.format(balance))
            if (msg.isNotEmpty()) player.sendMessage(c(msg))
            player.playSound(player.location, org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f)
          }
        },
        refresh = {
          if (player.isOnline && player.openInventory.topInventory.holder === holder) {
            if (confirmed || plugin.pointShopLoader.getCategory(state.categoryId) !== category)
                openShop(player, state.categoryId, state.page)
            else {
              val inv = player.openInventory.topInventory
              val tokens = TokenCurrencyManager.getTokens(player)
              val balance =
                  if (EconomyManager.isAvailable)
                      EconomyManager.format(EconomyManager.getBalance(player))
                  else "---"
              category.getPage(state.page).forEachIndexed { i, product ->
                if (!product.icon.isAir)
                    inv.setItem(i, buildItemStack(player, product, tokens, balance))
              }
              buildBottomBar(inv, category, state, tokens, balance)
            }
          }
        },
    )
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

  private class PointShopHolder(
      val state: PlayerPointShopState,
      val category: PointShopCategory,
      val confirmation: PointOrder? = null,
      val confirmSlot: Int = -1,
  ) : InventoryHolder {
    var clicked = false
    private lateinit var holderInventory: Inventory

    fun attach(inventory: Inventory) {
      holderInventory = inventory
    }

    override fun getInventory(): Inventory = holderInventory
  }
}

internal inline fun dispatchPointShopCommands(
    commands: List<String>,
    dispatch: (String) -> Boolean,
): Int? {
  commands.forEachIndexed { index, command -> if (!dispatch(command)) return index }
  return null
}
