package icu.oyasai.games.timer.gui

import icu.oyasai.games.timer.util.Messages
import org.bukkit.Material
import org.bukkit.block.data.type.Light
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockDataMeta
import org.bukkit.inventory.meta.SkullMeta

/** おやさいタイマーの GUI で使用するアイコンアイテムおよび説明文（Lore）のビルダーオブジェクト。 GUIのレイアウト・制御コードとアイテム描画ロジックを分離して保守性を高めます。 */
object TimerGuiItems {

  fun createItem(
      material: Material,
      name: String,
      lore: List<String> = emptyList(),
  ): ItemStack {
    val item = ItemStack(material)
    val meta = item.itemMeta ?: return item
    meta.displayName(Messages.parse(name))
    if (lore.isNotEmpty()) {
      meta.lore(lore.map { Messages.parse(it) })
    }
    item.itemMeta = meta
    return item
  }

  fun createLightItem(
      level: Int,
      name: String,
      lore: List<String> = emptyList(),
  ): ItemStack {
    val item = ItemStack(Material.LIGHT)
    val meta = item.itemMeta as? BlockDataMeta ?: return item
    val lightData = Material.LIGHT.createBlockData() as? Light
    if (lightData != null) {
      lightData.level = level.coerceIn(0, 15)
      meta.setBlockData(lightData)
    }
    meta.displayName(Messages.parse(name))
    if (lore.isNotEmpty()) {
      meta.lore(lore.map { Messages.parse(it) })
    }
    item.itemMeta = meta
    return item
  }

  /** プレイヤーの頭アイテム。クリックでグループに追加するための選択肢として使う。 */
  fun createPlayerHead(
      player: Player,
      name: String,
      lore: List<String> = emptyList(),
      glow: Boolean = false,
  ): ItemStack {
    val item = ItemStack(Material.PLAYER_HEAD)
    val meta = item.itemMeta as? SkullMeta ?: return item
    meta.owningPlayer = player
    meta.displayName(Messages.parse(name))
    if (lore.isNotEmpty()) {
      meta.lore(lore.map { Messages.parse(it) })
    }
    if (glow) {
      meta.setEnchantmentGlintOverride(true)
    }
    item.itemMeta = meta
    return item
  }

  /** 5行目の「グループ」ボタン。メンバー一覧を見せ、クリックでメンバー追加画面を開く。 */
  fun createGroupItem(viewer: Player, memberNames: List<Pair<String, Boolean>>): ItemStack {
    val lore = mutableListOf<String>()
    if (memberNames.size <= 1) {
      lore.add("<gray>いまは <aqua>自分専用</aqua> のタイマーです。</gray>")
      lore.add("<gray>誰かを追加すると、その人とタイマーを共有できます。</gray>")
    } else {
      lore.add("<gray>メンバー ${memberNames.size}人 でタイマーを共有中:</gray>")
      for ((name, online) in memberNames) {
        lore.add(
            if (online) "<green> ・ $name</green>" else "<dark_gray> ・ $name (オフライン)</dark_gray>"
        )
      }
      lore.add("<gray>メンバーなら誰でもタイマーを操作できます。</gray>")
    }
    lore.add("<gray>---------------------------</gray>")
    lore.add("<yellow>クリックでメンバーを追加する</yellow>")
    return createPlayerHead(
        viewer,
        "<green><bold>👥 グループ (${memberNames.size}人)</bold></green>",
        lore,
        glow = memberNames.size > 1,
    )
  }

  /** 「グループから抜ける」ボタン。自分1人だけのときは押せない見た目にする。 */
  fun createLeaveItem(canLeave: Boolean): ItemStack {
    return if (canLeave) {
      createItem(
          Material.OAK_DOOR,
          "<red><bold>🚪 グループから抜ける</bold></red>",
          listOf(
              "<gray>いまのグループから抜けて、</gray>",
              "<gray>自分専用のタイマーに戻ります。</gray>",
              "<gray>---------------------------</gray>",
              "<yellow>クリックで抜ける</yellow>",
          ),
      )
    } else {
      createItem(
          Material.IRON_DOOR,
          "<gray>🚪 グループから抜ける</gray>",
          listOf("<gray>いまは自分1人だけなので、抜けるグループはありません。</gray>"),
      )
    }
  }

  /** 「全体表示」ボタン。切り替えは OP だけが操作できる。 */
  fun createGlobalItem(isGlobal: Boolean, isHidden: Boolean): ItemStack {
    val status = if (isGlobal) "<green><bold>全体表示中 (ON)</bold></green>" else "<gray>オフ (OFF)</gray>"
    val own = if (isHidden) "<red>非表示</red>" else "<green>表示</green>"
    val item =
        createItem(
            Material.BEACON,
            "<gold><bold>📢 全体表示の切り替え</bold></gold>",
            listOf(
                "<gray>このグループのタイマーをサーバー全員に見せます。</gray>",
                "<gray>現在: $status</gray>",
                "<red><bold>※ 全体表示の切り替えは OP だけが操作できます。</bold></red>",
                "<gray>ほかの人は見るだけで、操作できません。</gray>",
                "<gray>---------------------------</gray>",
                "<yellow>左クリック</yellow>: <white>全体表示を切り替え (OPのみ)</white>",
                "<aqua>右クリック</aqua>: <white>自分の画面の表示を切り替え</white>",
                "<gray>自分の画面: $own</gray>",
                "<gray>---------------------------</gray>",
                "<gray>※ 全体表示はサーバーで1つだけです。再起動するとオフに戻ります。</gray>",
            ),
        )
    if (isGlobal) {
      val meta = item.itemMeta ?: return item
      meta.setEnchantmentGlintOverride(true)
      item.itemMeta = meta
    }
    return item
  }

  fun createWorldTimerItem(hasWorld: Boolean): ItemStack {
    val item = ItemStack(Material.SPYGLASS)
    val meta = item.itemMeta ?: return item

    val statusText =
        if (hasWorld) "<green><bold>表示中 (ON)</bold></green>" else "<gray>非表示 (OFF)</gray>"

    meta.displayName(Messages.parse("<gold><bold>🔭 ワールド設置型タイマー</bold></gold>"))
    meta.lore(
        listOf(
            Messages.parse("<gray>ワールド内に立体表示するタイマー（TextDisplay）</gray>"),
            Messages.parse("<gray>表示状態: $statusText</gray>"),
            Messages.parse("<gray>---------------------------</gray>"),
            Messages.parse("<yellow>クリック</yellow>: <white>表示 / 非表示を切り替え</white>"),
            Messages.parse("<gray>---------------------------</gray>"),
            Messages.parse("<aqua>※ グループのメンバーだけに見えます。</aqua>"),
            Messages.parse("<aqua>※ グループごとに1つのみ表示されます。</aqua>"),
            Messages.parse("<gray>※ 時間設定せずに放置した場合、アクションバーと同時に非表示になります。</gray>"),
        )
    )

    if (hasWorld) {
      meta.setEnchantmentGlintOverride(true)
      meta.addEnchant(Enchantment.UNBREAKING, 1, true)
      meta.addItemFlags(ItemFlag.HIDE_ENCHANTS)
    }
    meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
    item.itemMeta = meta
    return item
  }

  fun createTimeAdjustLore(
      formattedTime: String,
      posName: String,
      posAction: String,
      negName: String,
      negAction: String,
  ): List<String> {
    return listOf(
        "<gray>現在のセット時間: <yellow><bold>$formattedTime</bold></yellow></gray>",
        "<gray>---------------------------</gray>",
        "<yellow>左クリック</yellow>: <blue><bold>$posName</bold></blue> ($posAction)",
        "<red>右クリック</red>: <red>$negName</red> ($negAction)",
    )
  }
}
