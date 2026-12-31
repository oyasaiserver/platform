package icu.oyasai.games.dice

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack

/** 斜体にならない説明文や名前。 */
private fun line(text: String, color: NamedTextColor, vararg styles: TextDecoration): Component =
    Component.text(text, color, *styles).decoration(TextDecoration.ITALIC, false)

/** 名前・説明つきのボタン。[highlighted] なら選択中・有効として光らせる。 */
private fun button(
    material: Material,
    name: Component,
    lore: List<Component>,
    highlighted: Boolean = false,
    amount: Int = 1,
): ItemStack {
  val item = ItemStack(material, amount)
  val meta = item.itemMeta ?: return item
  meta.customName(name)
  meta.displayName(name)
  meta.lore(lore)
  if (highlighted) {
    meta.setEnchantmentGlintOverride(true)
    meta.addEnchant(Enchantment.UNBREAKING, 1, true)
    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
  }
  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
  item.itemMeta = meta
  return item
}

/** モードと個数の選択肢。 */
private fun choice(
    material: Material,
    amount: Int,
    label: String,
    description: String,
    isSelected: Boolean,
): ItemStack =
    button(
        material,
        line("🎲 $label", NamedTextColor.GOLD, TextDecoration.BOLD),
        listOf(
            line(description, NamedTextColor.YELLOW),
            Component.empty(),
            if (isSelected) line("【選択中】", NamedTextColor.GREEN, TextDecoration.BOLD)
            else line("▶ クリックして選択", NamedTextColor.AQUA, TextDecoration.BOLD),
        ),
        isSelected,
        amount,
    )

internal fun createFiller(): ItemStack {
  val filler = ItemStack(Material.GRAY_STAINED_GLASS_PANE)
  val meta = filler.itemMeta ?: return filler
  meta.displayName(Component.empty())
  filler.setItemMeta(meta)
  return filler
}

internal fun createCancelButton(): ItemStack {
  val item = ItemStack(Material.BARRIER)
  val meta = item.itemMeta ?: return item
  meta.displayName(
      Component.text("× キャンセル", NamedTextColor.RED, TextDecoration.BOLD)
          .decoration(TextDecoration.ITALIC, false)
  )
  meta.lore(
      listOf(
          Component.text("ダイス設定を終了して画面を閉じます。", NamedTextColor.GRAY)
              .decoration(TextDecoration.ITALIC, false)
      )
  )
  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
  item.itemMeta = meta
  return item
}

internal fun createOptionItem(mode: DiceMode, isSelected: Boolean): ItemStack =
    choice(mode.material, 1, mode.displayName, mode.description, isSelected)

internal fun createCountItem(count: Int, isSelected: Boolean): ItemStack =
    choice(
        Material.RABBIT_FOOT,
        count,
        "${count}個投げる (${count}D)",
        if (count == 1) "ダイスを1個投げて出目を判定します。" else "ダイスを${count}個同時に投げて合計値を算出します。",
        isSelected,
    )

internal fun createBroadcastItem(isBroadcast: Boolean): ItemStack =
    if (isBroadcast)
        button(
            Material.ENDER_EYE,
            line("📢 公開設定: 【全体公開】", NamedTextColor.GREEN, TextDecoration.BOLD),
            listOf(
                line("サイコロを振った結果を周囲のプレイヤーに通知します。", NamedTextColor.GRAY),
                Component.empty(),
                line("▶ クリックして「自分のみ（非公開）」に切り替え", NamedTextColor.AQUA),
            ),
            highlighted = true,
        )
    else
        button(
            Material.ENDER_PEARL,
            line("🔒 公開設定: 【自分のみ（非公開）】", NamedTextColor.AQUA, TextDecoration.BOLD),
            listOf(
                line("結果通知はあなたのチャットにのみ届きます（周囲に通知しません）。", NamedTextColor.GRAY),
                Component.empty(),
                line("▶ クリックして「全体公開」に切り替え", NamedTextColor.GREEN),
            ),
        )

internal fun createStatusItem(
    player: Player,
    mode: DiceMode,
    isBroadcast: Boolean,
    isReceiveChat: Boolean,
): ItemStack {
  val broadcastText =
      if (isBroadcast) {
        Component.text("全体公開 (ON)", NamedTextColor.GREEN, TextDecoration.BOLD)
      } else {
        Component.text("自分のみ（非公開）", NamedTextColor.AQUA, TextDecoration.BOLD)
      }

  val receiveChatText =
      if (isReceiveChat) {
        Component.text("受信する (ON)", NamedTextColor.GREEN, TextDecoration.BOLD)
      } else {
        Component.text("非表示 (OFF)", NamedTextColor.RED, TextDecoration.BOLD)
      }

  val eyesRange =
      if (mode.diceCount > 1) {
        "${mode.diceCount} 〜 ${mode.maxEyes * mode.diceCount} (${mode.diceCount}個合計)"
      } else {
        "1 〜 ${mode.maxEyes}"
      }

  fun entry(label: String, value: Component): Component =
      line(label, NamedTextColor.GRAY).append(value)

  return button(
      Material.BOOK,
      line("📖 現在の設定内容", NamedTextColor.GOLD, TextDecoration.BOLD),
      listOf(
          entry(
              "・プレイヤー名　：",
              Component.text(player.name, NamedTextColor.WHITE, TextDecoration.BOLD),
          ),
          entry(
              "・選択中ダイス　：",
              Component.text(mode.displayName, NamedTextColor.YELLOW, TextDecoration.BOLD),
          ),
          entry(
              "・投げる個数　　：",
              Component.text(
                  "${mode.diceCount} 個 (${mode.diceCount}D)",
                  NamedTextColor.AQUA,
                  TextDecoration.BOLD,
              ),
          ),
          entry(
              "・出目範囲　　　：",
              Component.text(eyesRange, NamedTextColor.AQUA, TextDecoration.BOLD),
          ),
          entry("・投擲時公開設定：", broadcastText),
          entry("・他人の結果受信：", receiveChatText),
          entry(
              "・クールタイム　：",
              Component.text("2 秒", NamedTextColor.WHITE, TextDecoration.BOLD),
          ),
          entry(
              "・自動回収　　　：",
              Component.text("15 秒 (または右クリック手動回収)", NamedTextColor.WHITE),
          ),
          Component.empty(),
          line("右クリック長押しでチャージして投擲できます！", NamedTextColor.YELLOW),
      ),
  )
}

internal fun createReceiveChatItem(isReceive: Boolean): ItemStack {
  fun lore(effect: String, state: Component, next: String) =
      listOf(
          line("周囲のプレイヤーがサイコロを振った結果を", NamedTextColor.GRAY),
          line(effect, NamedTextColor.GRAY),
          Component.empty(),
          line("現在の設定: ", NamedTextColor.GRAY).append(state),
          line("▶ クリックして「$next」に切り替え", NamedTextColor.YELLOW),
          Component.empty(),
          line("※自分が振ったサイコロの結果は常に表示されます", NamedTextColor.DARK_GRAY),
      )
  return if (isReceive)
      button(
          Material.BELL,
          line("🔔 他人の結果受信: 【ON】", NamedTextColor.GREEN, TextDecoration.BOLD),
          lore(
              "チャットで受信します。",
              line("受信する (ON)", NamedTextColor.GREEN, TextDecoration.BOLD),
              "受信OFF (非表示)",
          ),
          highlighted = true,
      )
  else
      button(
          Material.BELL,
          line("🔕 他人の結果受信: 【OFF】", NamedTextColor.RED, TextDecoration.BOLD),
          lore(
              "チャットに流さないようにミュートします。",
              line("非表示 (OFF)", NamedTextColor.RED, TextDecoration.BOLD),
              "受信ON (表示)",
          ),
      )
}
