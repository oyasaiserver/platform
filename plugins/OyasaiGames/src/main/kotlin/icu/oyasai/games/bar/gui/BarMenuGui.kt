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

    /** NOMERGE ドリンクを並べ始める位置（AlcoholType の順に並ぶ） */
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

    // 背景を敷いてから、ドリンクとボタンを置く
    val background = background()
    for (slot in 0 until SIZE) inv.setItem(slot, background)
    AlcoholType.entries.forEachIndexed { index, alcohol ->
      inv.setItem(FIRST_DRINK_SLOT + index, drinkButton(alcohol))
    }
    inv.setItem(PARTICIPATION_SLOT, participationButton(player))

    player.openInventory(inv)
    player.playSound(player.location, Sound.BLOCK_CHEST_OPEN, 0.6f, 1.2f)
  }

  @EventHandler
  fun onClick(event: InventoryClickEvent) {
    if (event.inventory.holder !is BarMenuHolder) return
    event.isCancelled = true

    val player = event.whoClicked as? Player ?: return
    // 下側の自分の持ち物をクリックしても、何もしない
    if (event.rawSlot !in 0 until SIZE) return

    if (event.rawSlot == PARTICIPATION_SLOT) {
      participation.toggle(player)
      event.inventory.setItem(PARTICIPATION_SLOT, participationButton(player))
      player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.6f, 1.0f)
    } else {
      buy(player, items.drinkOf(event.currentItem) ?: return)
    }
  }

  private fun buy(player: Player, alcohol: AlcoholType) {
    if (!economy.sell(player, alcohol)) return
    player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f)
    player.sendMini(
        "<green>✔ <yellow>${alcohol.displayName}</yellow> を入手しました！ 右クリックで飲む、しゃがみ＋右クリックで投げる！"
    )
  }

  private fun background(): ItemStack {
    val pane = ItemStack(Material.BLACK_STAINED_GLASS_PANE)
    pane.editMeta { it.displayName(Component.empty()) }
    return pane
  }

  /** 酒瓶の見本に、値段と操作の説明を足したボタン */
  private fun drinkButton(alcohol: AlcoholType): ItemStack {
    val button = items.createDrink(alcohol)
    button.editMeta { meta ->
      meta.lore(
          meta.lore().orEmpty() +
              listOf(
                  Component.empty(),
                  label("値段: ¥${economy.price(alcohol)}", NamedTextColor.GOLD),
                  label("▶ クリックでドリンクを入手", NamedTextColor.YELLOW),
              )
      )
    }
    return button
  }

  /** 今の設定を表示し、押すと切り替わるボタン */
  private fun participationButton(player: Player): ItemStack {
    val participating = participation.isParticipating(player)
    val button = ItemStack(if (participating) Material.LIME_DYE else Material.GRAY_DYE)
    button.editMeta { meta ->
      meta.displayName(
          label(
                  if (participating) "お酒の影響: 受ける" else "お酒の影響: 受けない",
                  if (participating) NamedTextColor.GREEN else NamedTextColor.GRAY,
              )
              .decorate(TextDecoration.BOLD)
      )
      meta.lore(listOf(label("▶ クリックで切り替え", NamedTextColor.YELLOW)))
    }
    return button
  }

  /** アイテム名や説明文の文字（自動で斜体になるのを打ち消す） */
  private fun label(text: String, color: NamedTextColor): Component =
      Component.text(text, color).decoration(TextDecoration.ITALIC, false)

  @EventHandler
  fun onDrag(event: InventoryDragEvent) {
    if (event.inventory.holder is BarMenuHolder) {
      event.isCancelled = true
    }
  }
}
