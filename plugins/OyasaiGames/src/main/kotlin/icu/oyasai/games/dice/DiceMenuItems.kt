package icu.oyasai.games.dice

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack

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

internal fun createOptionItem(
    mode: DiceMode,
    isSelected: Boolean,
    iconMat: Material,
): ItemStack {
  val item = ItemStack(iconMat)
  val meta = item.itemMeta ?: return item

  val statusText = if (isSelected) "【選択中】" else "▶ クリックして選択"
  val statusColor = if (isSelected) NamedTextColor.GREEN else NamedTextColor.AQUA

  val name =
      Component.text("🎲 ${mode.displayName}", NamedTextColor.GOLD, TextDecoration.BOLD)
          .decoration(TextDecoration.ITALIC, false)

  meta.customName(name)
  meta.displayName(name)

  val lore =
      listOf(
          Component.text(mode.description, NamedTextColor.YELLOW)
              .decoration(TextDecoration.ITALIC, false),
          Component.empty(),
          Component.text(statusText, statusColor, TextDecoration.BOLD)
              .decoration(TextDecoration.ITALIC, false),
      )

  meta.lore(lore)

  if (isSelected) {
    meta.setEnchantmentGlintOverride(true)
    meta.addEnchant(Enchantment.UNBREAKING, 1, true)
    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
  }
  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)

  item.itemMeta = meta
  return item
}

internal fun createCountItem(count: Int, isSelected: Boolean): ItemStack {
  val item = ItemStack(Material.RABBIT_FOOT, count)
  val meta = item.itemMeta ?: return item

  val countName = "${count}個投げる (${count}D)"
  val statusText = if (isSelected) "【選択中】" else "▶ クリックして選択"
  val statusColor = if (isSelected) NamedTextColor.GREEN else NamedTextColor.AQUA

  val name =
      Component.text("🎲 $countName", NamedTextColor.GOLD, TextDecoration.BOLD)
          .decoration(TextDecoration.ITALIC, false)

  meta.customName(name)
  meta.displayName(name)

  val descText =
      if (count == 1) {
        "ダイスを1個投げて出目を判定します。"
      } else {
        "ダイスを${count}個同時に投げて合計値を算出します。"
      }

  val lore =
      listOf(
          Component.text(descText, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
          Component.empty(),
          Component.text(statusText, statusColor, TextDecoration.BOLD)
              .decoration(TextDecoration.ITALIC, false),
      )

  meta.lore(lore)

  if (isSelected) {
    meta.setEnchantmentGlintOverride(true)
    meta.addEnchant(Enchantment.UNBREAKING, 1, true)
    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
  }
  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)

  item.itemMeta = meta
  return item
}

internal fun createBroadcastItem(isBroadcast: Boolean): ItemStack {
  val material = if (isBroadcast) Material.ENDER_EYE else Material.ENDER_PEARL
  val item = ItemStack(material)
  val meta = item.itemMeta ?: return item

  if (isBroadcast) {
    val name =
        Component.text("📢 公開設定: 【全体公開】", NamedTextColor.GREEN, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false)
    meta.customName(name)
    meta.displayName(name)
    meta.lore(
        listOf(
            Component.text("サイコロを振った結果を周囲のプレイヤーに通知します。", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false),
            Component.empty(),
            Component.text("▶ クリックして「自分のみ（非公開）」に切り替え", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false),
        )
    )
    meta.setEnchantmentGlintOverride(true)
    meta.addEnchant(Enchantment.UNBREAKING, 1, true)
    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
  } else {
    val name =
        Component.text("🔒 公開設定: 【自分のみ（非公開）】", NamedTextColor.AQUA, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false)
    meta.customName(name)
    meta.displayName(name)
    meta.lore(
        listOf(
            Component.text("結果通知はあなたのチャットにのみ届きます（周囲に通知しません）。", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false),
            Component.empty(),
            Component.text("▶ クリックして「全体公開」に切り替え", NamedTextColor.GREEN)
                .decoration(TextDecoration.ITALIC, false),
        )
    )
  }
  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)

  item.itemMeta = meta
  return item
}

internal fun createStatusItem(
    player: Player,
    mode: DiceMode,
    isBroadcast: Boolean,
    isReceiveChat: Boolean,
): ItemStack {
  val item = ItemStack(Material.BOOK)
  val meta = item.itemMeta ?: return item

  val name =
      Component.text("📖 現在の設定内容", NamedTextColor.GOLD, TextDecoration.BOLD)
          .decoration(TextDecoration.ITALIC, false)

  meta.customName(name)
  meta.displayName(name)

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

  val lore =
      listOf(
          Component.text("・プレイヤー名　：", NamedTextColor.GRAY)
              .append(Component.text(player.name, NamedTextColor.WHITE, TextDecoration.BOLD))
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・選択中ダイス　：", NamedTextColor.GRAY)
              .append(Component.text(mode.displayName, NamedTextColor.YELLOW, TextDecoration.BOLD))
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・投げる個数　　：", NamedTextColor.GRAY)
              .append(
                  Component.text(
                      "${mode.diceCount} 個 (${mode.diceCount}D)",
                      NamedTextColor.AQUA,
                      TextDecoration.BOLD,
                  )
              )
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・出目範囲　　　：", NamedTextColor.GRAY)
              .append(Component.text(eyesRange, NamedTextColor.AQUA, TextDecoration.BOLD))
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・投擲時公開設定：", NamedTextColor.GRAY)
              .append(broadcastText)
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・他人の結果受信：", NamedTextColor.GRAY)
              .append(receiveChatText)
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・クールタイム　：", NamedTextColor.GRAY)
              .append(Component.text("2 秒", NamedTextColor.WHITE, TextDecoration.BOLD))
              .decoration(TextDecoration.ITALIC, false),
          Component.text("・自動回収　　　：", NamedTextColor.GRAY)
              .append(Component.text("15 秒 (または右クリック手動回収)", NamedTextColor.WHITE))
              .decoration(TextDecoration.ITALIC, false),
          Component.empty(),
          Component.text("右クリック長押しでチャージして投擲できます！", NamedTextColor.YELLOW)
              .decoration(TextDecoration.ITALIC, false),
      )

  meta.lore(lore)
  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
  item.itemMeta = meta
  return item
}

internal fun createReceiveChatItem(isReceive: Boolean): ItemStack {
  val item = ItemStack(Material.BELL)
  val meta = item.itemMeta ?: return item

  if (isReceive) {
    val name =
        Component.text("🔔 他人の結果受信: 【ON】", NamedTextColor.GREEN, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false)
    meta.customName(name)
    meta.displayName(name)
    meta.lore(
        listOf(
            Component.text("周囲のプレイヤーがサイコロを振った結果を", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false),
            Component.text("チャットで受信します。", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false),
            Component.empty(),
            Component.text("現在の設定: ", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)
                .append(
                    Component.text("受信する (ON)", NamedTextColor.GREEN, TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false)
                ),
            Component.text("▶ クリックして「受信OFF (非表示)」に切り替え", NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false),
            Component.empty(),
            Component.text("※自分が振ったサイコロの結果は常に表示されます", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false),
        )
    )
    meta.setEnchantmentGlintOverride(true)
    meta.addEnchant(Enchantment.UNBREAKING, 1, true)
    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
  } else {
    val name =
        Component.text("🔕 他人の結果受信: 【OFF】", NamedTextColor.RED, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false)
    meta.customName(name)
    meta.displayName(name)
    meta.lore(
        listOf(
            Component.text("周囲のプレイヤーがサイコロを振った結果を", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false),
            Component.text("チャットに流さないようにミュートします。", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false),
            Component.empty(),
            Component.text("現在の設定: ", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)
                .append(
                    Component.text("非表示 (OFF)", NamedTextColor.RED, TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false)
                ),
            Component.text("▶ クリックして「受信ON (表示)」に切り替え", NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false),
            Component.empty(),
            Component.text("※自分が振ったサイコロの結果は常に表示されます", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false),
        )
    )
  }

  meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
  item.itemMeta = meta
  return item
}
