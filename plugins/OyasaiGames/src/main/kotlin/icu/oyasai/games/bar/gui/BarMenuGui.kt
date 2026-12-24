package icu.oyasai.games.bar.gui

import icu.oyasai.games.bar.item.DrinkItems
import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.service.BarEconomy
import icu.oyasai.games.bar.service.ParticipationService
import icu.oyasai.games.bar.util.mini
import icu.oyasai.games.bar.util.sendMini
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

class BarMenuHolder : InventoryHolder {
  private lateinit var inventory: Inventory

  fun setInventory(inv: Inventory) {
    this.inventory = inv
  }

  override fun getInventory(): Inventory = inventory
}

class BarMenuGui(
    private val economy: BarEconomy,
    private val items: DrinkItems,
    private val participation: ParticipationService,
) : Listener {

  companion object {
    private const val SIZE = 27

    /** ドリンクを並べ始める位置（AlcoholType の順に並ぶ） */
    private const val FIRST_DRINK_SLOT = 10

    /** 影響を受ける・受けないを切り替えるボタンの位置 */
    private const val PARTICIPATION_SLOT = 22
  }

  fun open(player: Player) {
    val holder = BarMenuHolder()
    val inv =
        Bukkit.createInventory(
            holder,
            SIZE,
            mini("<gradient:#ffaa00:#ff5500><bold>🍹 マジカルドリンク メニュー</bold></gradient>"),
        )
    holder.setInventory(inv)

    // 背景装飾（黒の板ガラス）
    val border = ItemStack(Material.BLACK_STAINED_GLASS_PANE)
    val borderMeta = border.itemMeta
    borderMeta?.displayName(Component.empty())
    border.itemMeta = borderMeta

    for (i in 0 until SIZE) {
      inv.setItem(i, border)
    }

    AlcoholType.entries.forEachIndexed { index, alcohol ->
      val item = items.createDrink(alcohol)
      val meta = item.itemMeta ?: return@forEachIndexed
      val lore = meta.lore() ?: mutableListOf()
      lore.add(Component.empty())
      lore.add(
          Component.text("値段: ¥${economy.price(alcohol)}", NamedTextColor.GOLD)
              .decoration(TextDecoration.ITALIC, false)
      )
      lore.add(
          Component.text("▶ クリックでドリンクを入手", NamedTextColor.YELLOW)
              .decoration(TextDecoration.ITALIC, false)
      )
      meta.lore(lore)
      item.itemMeta = meta
      inv.setItem(FIRST_DRINK_SLOT + index, item)
    }

    inv.setItem(PARTICIPATION_SLOT, participationButton(player))

    player.openInventory(inv)
    player.playSound(player.location, Sound.BLOCK_CHEST_OPEN, 0.6f, 1.2f)
  }

  /** 今の設定を表示し、押すと切り替わるボタン */
  private fun participationButton(player: Player): ItemStack {
    val participating = participation.isParticipating(player)
    val button = ItemStack(if (participating) Material.LIME_DYE else Material.GRAY_DYE)
    button.editMeta { meta ->
      meta.displayName(
          Component.text(
                  if (participating) "お酒の影響: 受ける" else "お酒の影響: 受けない",
                  if (participating) NamedTextColor.GREEN else NamedTextColor.GRAY,
                  TextDecoration.BOLD,
              )
              .decoration(TextDecoration.ITALIC, false)
      )
      meta.lore(
          listOf(
              Component.text("▶ クリックで切り替え", NamedTextColor.YELLOW)
                  .decoration(TextDecoration.ITALIC, false)
          )
      )
    }
    return button
  }

  @EventHandler
  fun onClick(event: InventoryClickEvent) {
    if (event.inventory.holder !is BarMenuHolder) return
    event.isCancelled = true

    val player = event.whoClicked as? Player ?: return
    // 下側の自分の持ち物をクリックしても、購入しない
    if (event.rawSlot !in 0 until SIZE) return

    if (event.rawSlot == PARTICIPATION_SLOT) {
      participation.change(player, !participation.isParticipating(player))
      event.inventory.setItem(PARTICIPATION_SLOT, participationButton(player))
      player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.6f, 1.0f)
      return
    }

    val alcohol = items.drinkOf(event.currentItem) ?: return
    if (economy.sell(player, alcohol)) {
      player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f)
      player.sendMini(
          "<green>✔ <yellow>${alcohol.displayName}</yellow> を入手しました！ 右クリックで飲む、しゃがみ＋右クリックで投げる！"
      )
    }
  }

  @EventHandler
  fun onDrag(event: InventoryDragEvent) {
    if (event.inventory.holder is BarMenuHolder) {
      event.isCancelled = true
    }
  }
}
