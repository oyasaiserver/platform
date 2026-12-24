package icu.oyasai.games.timer.gui

import icu.oyasai.games.timer.model.DisplayMode
import icu.oyasai.games.timer.model.TimerName
import icu.oyasai.games.timer.util.Messages
import org.bukkit.Material
import org.bukkit.block.data.type.Light
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockDataMeta
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.meta.SkullMeta

/** おやさいタイマーの GUI で使用するアイコンアイテムおよび説明文（Lore）のビルダーオブジェクト。 GUIのレイアウト・制御コードとアイテム描画ロジックを分離して保守性を高めます。 */
object TimerGuiItems {
  /** 説明文の区切り線 */
  const val DIVIDER = "<gray>---------------------------</gray>"

  fun createItem(
      material: Material,
      name: String,
      lore: List<String> = emptyList(),
  ): ItemStack = ItemStack(material).withMeta { applyText(name, lore) }

  /** 明るさ（0〜15）を持つライトのアイテム。ライトのアイコンの見た目で、設定の入／切を表す。 */
  fun createLightItem(
      level: Int,
      name: String,
      lore: List<String> = emptyList(),
  ): ItemStack =
      ItemStack(Material.LIGHT).withMeta {
        if (this is BlockDataMeta) {
          val lightData = Material.LIGHT.createBlockData() as? Light
          if (lightData != null) {
            lightData.level = level.coerceIn(0, 15)
            setBlockData(lightData)
          }
        }
        applyText(name, lore)
      }

  /** プレイヤーの頭アイテム。クリックでグループに追加するための選択肢として使う。 */
  fun createPlayerHead(
      player: Player,
      name: String,
      lore: List<String> = emptyList(),
      glow: Boolean = false,
  ): ItemStack =
      ItemStack(Material.PLAYER_HEAD).withMeta {
        if (this is SkullMeta) owningPlayer = player
        applyText(name, lore)
        if (glow) setEnchantmentGlintOverride(true)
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
    lore.add(DIVIDER)
    lore.add("<yellow>クリックでメンバーを追加する</yellow>")
    return createPlayerHead(
        viewer,
        "<green><bold>👥 グループ (${memberNames.size}人)</bold></green>",
        lore,
        glow = memberNames.size > 1,
    )
  }

  /** 「グループから抜ける」ボタン。自分1人だけのときは押せない見た目にする。 */
  fun createLeaveItem(canLeave: Boolean): ItemStack =
      if (canLeave) {
        createItem(
            Material.OAK_DOOR,
            "<red><bold>🚪 グループから抜ける</bold></red>",
            listOf(
                "<gray>いまのグループから抜けて、</gray>",
                "<gray>自分専用のタイマーに戻ります。</gray>",
                DIVIDER,
                "<yellow>クリックで抜ける</yellow>",
            ),
        )
      } else {
        createItem(
            Material.OAK_DOOR,
            "<gray>🚪 グループから抜ける</gray>",
            listOf("<gray>いまは自分1人だけなので、抜けるグループはありません。</gray>"),
        )
      }

  /** 「全体表示」ボタン。切り替えは OP だけが操作できる。 */
  fun createGlobalItem(isGlobal: Boolean, isHidden: Boolean): ItemStack {
    val status = if (isGlobal) "<green><bold>全体表示中 (ON)</bold></green>" else "<gray>オフ (OFF)</gray>"
    val own = if (isHidden) "<red>非表示</red>" else "<green>表示</green>"
    return createItem(
            Material.BEACON,
            "<gold><bold>📢 全体表示の切り替え</bold></gold>",
            listOf(
                "<gray>このグループのタイマーをサーバー全員に見せます。</gray>",
                "<gray>現在: $status</gray>",
                "<red><bold>※ 全体表示の切り替えは OP だけが操作できます。</bold></red>",
                "<gray>ほかの人は見るだけで、操作できません。</gray>",
                DIVIDER,
                "<yellow>左クリック</yellow>: <white>全体表示を切り替え (OPのみ)</white>",
                "<aqua>右クリック</aqua>: <white>自分の画面の表示を切り替え</white>",
                "<gray>自分の画面: $own</gray>",
                DIVIDER,
                "<gray>※ 全体表示はサーバーで1つだけです。再起動するとオフに戻ります。</gray>",
            ),
        )
        .withMeta { if (isGlobal) setEnchantmentGlintOverride(true) }
  }

  /** 「名前」ボタン。クリックすると、チャットで名前を入力する。 */
  fun createNameItem(name: String?): ItemStack {
    val current = name?.let { "<yellow>${Messages.escape(it)}</yellow>" } ?: "<gray>なし</gray>"
    return createItem(
            Material.NAME_TAG,
            "<gold><bold>🏷 タイマーの名前</bold></gold>",
            listOf(
                "<gray>現在: $current</gray>",
                "<gray>名前は、タイマーの表示とお知らせの頭に付きます。</gray>",
                DIVIDER,
                "<yellow>クリック</yellow>: <white>チャットで名前を入力</white>",
                "<gray>（${TimerName.MAX_LENGTH}文字まで。コマンドなら /timer name 名前）</gray>",
            ),
        )
        .withMeta { if (name != null) setEnchantmentGlintOverride(true) }
  }

  /** 「表示場所」ボタン（望遠鏡）。押すたびに [DisplayMode] の順で切り替わる。 */
  fun createDisplayModeItem(mode: DisplayMode): ItemStack {
    val choices =
        DisplayMode.entries.map {
          if (it == mode) "<green><bold>▶ ${it.displayName}</bold></green>"
          else "<dark_gray>・ ${it.displayName}</dark_gray>"
        }
    return createItem(
            Material.SPYGLASS,
            "<gold><bold>🔭 タイマーの表示場所</bold></gold>",
            choices +
                listOf(
                    DIVIDER,
                    "<yellow>クリック</yellow>: <white>「${mode.next().displayName}」に切り替え</white>",
                    DIVIDER,
                    "<aqua>※ ワールド設置型は、時間をセットするたびに、</aqua>",
                    "<aqua>　 なければ操作した人の目の前に置きます。</aqua>",
                    "<aqua>※ グループごとの設定で、1つだけ置けます。</aqua>",
                    "<gray>※ 再起動すると「ホットバーの上」に戻ります。</gray>",
                ),
        )
        .withMeta {
          if (mode.usesWorld) setEnchantmentGlintOverride(true)
          addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        }
  }

  fun createTimeAdjustLore(
      formattedTime: String,
      posName: String,
      posAction: String,
      negName: String,
      negAction: String,
  ): List<String> =
      listOf(
          "<gray>現在のセット時間: <yellow><bold>$formattedTime</bold></yellow></gray>",
          DIVIDER,
          "<yellow>左クリック</yellow>: <blue><bold>$posName</bold></blue> ($posAction)",
          "<red>右クリック</red>: <red>$negName</red> ($negAction)",
      )

  /** アイテムの設定（名前・説明文・光り方など）を書き換えて、そのアイテムを返す。 */
  private fun ItemStack.withMeta(edit: ItemMeta.() -> Unit): ItemStack {
    val meta = itemMeta ?: return this
    meta.edit()
    itemMeta = meta
    return this
  }

  /** 名前と説明文（MiniMessage 形式）を設定する。 */
  private fun ItemMeta.applyText(name: String, lore: List<String>) {
    displayName(Messages.parse(name))
    if (lore.isNotEmpty()) {
      lore(lore.map { Messages.parse(it) })
    }
  }
}
