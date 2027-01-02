package io.oyasai.directstate.settings

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.*
import org.bukkit.entity.Player
import org.bukkit.event.*
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

// AI生成
/** プレイヤー設定の表示とクリック受付。 */
internal class SettingsMenu(
    private val settings: (Player) -> PlayerSettings,
    private val save: (Player, (PlayerSettings) -> Unit) -> Unit,
    private val canUse: (Player, Int) -> Boolean,
    private val toggle: (Player, Int) -> Unit,
    private val isPhaseActive: (Player) -> Boolean = { false },
    private val onPhaseScaleChanged: (Player, Double) -> Unit = { _, _ -> },
    private val onPhaseGhostChanged: (Player, Boolean) -> Unit = { _, _ -> },
    private val onReset: (Player) -> Unit = {},
    private val canUsePhase: (Player) -> Boolean = { true },
    private val onTogglePhase: (Player) -> Unit = {},
    private val canUseAirPlace: (Player) -> Boolean = { true },
    private val onToggleAirPlace: (Player) -> Unit = {},
    private val canUseFastPlace: (Player) -> Boolean = { true },
    private val onToggleFastPlace: (Player) -> Unit = {},
    private val canUseFastBreak: (Player) -> Boolean = { true },
    private val onToggleFastBreak: (Player) -> Unit = {},
    private val onCycleTypeReplace: ((Player) -> Unit)? = null,
    private val canUseWhisk: (Player) -> Boolean = { true },
    private val onGiveWhiskWand: (Player) -> Unit = {},
    private val onWhiskSettingsChanged: (Player) -> Unit = {},
    private val whiskDefaultMagicRadius: Int = 3,
    private val whiskDefaultExtrudeRadius: Int = 16,
    private val whiskDefaultBigStep: Int = 5,
) : Listener {
  /** このプラグインが開いた設定画面だけを、クリックイベントで識別する印。 */
  private class SettingsHolder(val page: Page = Page.MAIN) : InventoryHolder {
    lateinit var menu: Inventory

    /** Bukkitがメニュー所有者の識別に使うインベントリを返す。 */
    override fun getInventory() = menu
  }

  private enum class Page {
    MAIN,
    SETTINGS,
    OTHER_FEATURES,
    HAND,
    UPDATE,
    REPLACE,
    GENERAL,
    OTHER_SETTINGS,
    FAST_BUILD,
    UNIT,
    HAND_DEBOUNCE,
    FAST_PLACE_COOLDOWN,
    FAST_PLACE_RAMP_UP,
    FAST_BREAK_COOLDOWN,
    FAST_BREAK_RAMP_UP,
    PHASE,
    PHASE_SCALE,
    PHASE_MARGIN,
    AIR_PLACE_DISTANCE,
    WHISK,
    WHISK_MAGIC_RADIUS,
    WHISK_EXTRUDE_RADIUS,
    WHISK_BIG_STEP,
    RESET_CONFIRM,
  }

  /** 現在設定から27枠のメニューを作り、プレイヤーへ表示する。 */
  fun open(player: Player) {
    val holder = SettingsHolder()
    val configured = settings(player)
    val itemlessDisabled = configured.itemlessModesDisabled
    val title =
        if (itemlessDisabled) {
          Component.text("DirectState [一括停止中]", NamedTextColor.RED)
        } else {
          Component.text("DirectState")
        }
    val menu = Bukkit.createInventory(holder, 27, title)
    holder.menu = menu
    if (itemlessDisabled) {
      if (canUse(player, 22)) {
        menu.setItem(22, pausedToggleItem())
      }
      player.openInventory(menu)
      return
    }
    if (canUse(player, 10))
        menu.setItem(
            10,
            settingItem(
                Material.PLAYER_HEAD,
                "素手デバッグ棒",
                if (configured.handEnabled) "ON" else "OFF",
                "素手が直感的なデバッグ棒として機能します。",
                "/dsh",
            ),
        )
    if (canUse(player, 12))
        menu.setItem(
            12,
            settingItem(
                Material.REDSTONE_TORCH,
                "更新抑制",
                if (configured.updateEnabled) "ON" else "OFF",
                "ブロックアップデートを抑制します。",
                "/dsu",
            ),
        )
    if (canUse(player, 14))
        menu.setItem(
            14,
            settingItem(
                Material.GRASS_BLOCK,
                "置換モード",
                if (configured.replacementEnabled) "ON" else "OFF",
                "ブロックを置換できます。",
                "/dsr",
            ),
        )
    menu.setItem(16, link(Material.NETHER_STAR, "その他の機能"))
    if (canUse(player, 22))
        menu.setItem(
            22,
            settingItem(
                Material.LEVER,
                "一括停止",
                "OFF",
                "各DS機能を一時停止",
                "/ds tgl",
            ),
        )
    menu.setItem(18, link(Material.CONDUIT, "設定"))
    player.openInventory(menu)
  }

  private fun pausedToggleItem() =
      ItemStack(Material.LEVER).apply {
        editMeta {
          it.displayName(Component.text("一括停止中 (クリックで再開)", NamedTextColor.RED))
          it.lore(
              listOf(
                  Component.text("現在すべてのDS機能が一括停止中です。", NamedTextColor.GRAY),
                  Component.text("クリックで一括停止を解除します。", NamedTextColor.YELLOW),
                  Component.text("/ds tgl", NamedTextColor.DARK_GRAY),
              )
          )
          it.setEnchantmentGlintOverride(true)
        }
      }

  private fun link(material: Material, name: String, vararg description: String) =
      ItemStack(material).apply {
        editMeta {
          it.displayName(Component.text(name))
          if (description.isNotEmpty()) it.lore(description.map(Component::text))
        }
      }

  private fun openPage(player: Player, page: Page) {
    if (page == Page.MAIN) {
      open(player)
      return
    }
    val holder = SettingsHolder(page)
    val menu =
        Bukkit.createInventory(
            holder,
            27,
            Component.text(
                when (page) {
                  Page.SETTINGS -> "DirectState Settings"
                  Page.OTHER_FEATURES -> "Other Features"
                  Page.HAND -> "Hand Settings"
                  Page.UPDATE -> "Update Settings"
                  Page.REPLACE -> "Replace Settings"
                  Page.GENERAL -> "General Settings"
                  Page.OTHER_SETTINGS -> "Other Settings"
                  Page.FAST_BUILD -> "FastBuild Settings"
                  Page.UNIT -> "Adjustment Unit"
                  Page.HAND_DEBOUNCE -> "Hand Chattering Guard"
                  Page.FAST_PLACE_COOLDOWN -> "FastPlace Speed"
                  Page.FAST_PLACE_RAMP_UP -> "FastPlace Ramp-Up"
                  Page.FAST_BREAK_COOLDOWN -> "FastBreak Speed"
                  Page.FAST_BREAK_RAMP_UP -> "FastBreak Ramp-Up"
                  Page.PHASE -> "Phase Settings"
                  Page.PHASE_SCALE -> "Phase Scale"
                  Page.PHASE_MARGIN -> "Phase Margin"
                  Page.AIR_PLACE_DISTANCE -> "AirPlace Distance"
                  Page.WHISK -> "Whisk 設定"
                  Page.WHISK_MAGIC_RADIUS -> "Whisk Magic半径"
                  Page.WHISK_EXTRUDE_RADIUS -> "Whisk 押し出し半径"
                  Page.WHISK_BIG_STEP -> "Whisk Shift+ホイール移動量"
                  Page.RESET_CONFIRM -> "Reset Settings?"
                }
            ),
        )
    holder.menu = menu
    val configured = settings(player)
    fun boolean(
        slot: Int,
        material: Material,
        name: String,
        value: Boolean,
        vararg description: String,
    ) {
      menu.setItem(slot, settingItem(material, name, if (value) "ON" else "OFF", *description))
    }
    when (page) {
      Page.SETTINGS -> {
        menu.setItem(10, link(Material.PLAYER_HEAD, "Hand設定"))
        menu.setItem(12, link(Material.REDSTONE_TORCH, "Update設定"))
        menu.setItem(14, link(Material.GRASS_BLOCK, "Replace設定"))
        menu.setItem(16, link(Material.NETHER_STAR, "その他の機能設定"))
        menu.setItem(22, link(Material.COMPARATOR, "General設定"))
        menu.setItem(26, link(Material.BARRIER, "設定をリセット", "すべての設定を初期値に戻します。", "クリックで確認画面を開く"))
      }
      Page.OTHER_FEATURES -> {
        val itemlessDisabled = configured.itemlessModesDisabled
        if (canUseFastPlace(player)) {
          val lore =
              if (itemlessDisabled) arrayOf("一括停止中", "/dsfp")
              else arrayOf("右クリック長押しで高速設置します。", "/dsfp")
          menu.setItem(
              10,
              settingItem(
                  Material.SCAFFOLDING,
                  "FastPlace",
                  if (configured.fastPlaceEnabled) "ON" else "OFF",
                  *lore,
              ),
          )
        }
        if (canUseFastBreak(player)) {
          val lore =
              if (itemlessDisabled) arrayOf("一括停止中", "/dsfb")
              else arrayOf("左クリック長押しで高速破壊します。", "/dsfb")
          menu.setItem(
              11,
              settingItem(
                  Material.GOLDEN_PICKAXE,
                  "FastBreak",
                  if (configured.fastBreakEnabled) "ON" else "OFF",
                  *lore,
              ),
          )
        }
        if (canUseWhisk(player)) {
          menu.setItem(
              12,
              link(Material.BREEZE_ROD, "Whisk Toolを取得", "3Dプレビュー範囲編集ツール", "/dsw wand"),
          )
        }
        val slabHalfBreakLore =
            if (itemlessDisabled) {
              arrayOf("一括停止中")
            } else {
              arrayOf("2段ハーフブロックを叩いた半分だけ壊します。")
            }
        boolean(13, Material.STONE_SLAB, "ハーフブロック半破壊", configured.slabHalfBreak, *slabHalfBreakLore)
        if (canUsePhase(player)) {
          val lore =
              if (itemlessDisabled) arrayOf("一括停止中", "/dsp")
              else arrayOf("ブロックをすり抜けて建築します。", "/dsp")
          val phaseOn = isPhaseActive(player) || configured.phaseEnabled
          menu.setItem(
              14,
              settingItem(Material.ENDER_EYE, "PhaseBuild", if (phaseOn) "ON" else "OFF", *lore),
          )
        }
        if (canUseAirPlace(player)) {
          val lore =
              if (itemlessDisabled) arrayOf("一括停止中", "/dsap")
              else arrayOf("視線の先（空中）にブロックを設置します。", "/dsap")
          menu.setItem(
              15,
              settingItem(
                  Material.FEATHER,
                  "空中設置",
                  if (configured.airPlaceEnabled) "ON" else "OFF",
                  *lore,
              ),
          )
        }
        val pickLore = if (itemlessDisabled) arrayOf("一括停止中") else arrayOf("形状や状態込みでブロックをコピー")
        boolean(16, Material.BRUSH, "Ctrl+ピックで状態コピー", configured.pickBlockState, *pickLore)
      }
      Page.HAND -> {
        boolean(
            10,
            Material.LEVER,
            "Shiftで操作方向を反転",
            configured.inverseRotateOnShift,
            "クッション移動・回転・増減を反転",
        )
        menu.setItem(12, link(Material.STICK, "調整単位: 1/${configured.adjustmentDivisor} block"))
        val debounceLabel =
            if (configured.handDebounceMs == 0) "OFF" else "${configured.handDebounceMs}ms"
        menu.setItem(14, link(Material.CLOCK, "チャタリング対策: $debounceLabel", "短時間の連続クリックを無視"))
      }
      Page.UPDATE -> {
        boolean(10, Material.PISTON, "強制設置", configured.forcePlacement, "更新抑制中のみ有効")
        boolean(
            12,
            Material.DAYLIGHT_DETECTOR,
            "特殊ブロックの状態保持",
            configured.keepState,
            "日照センサー・クッションなど",
        )
        boolean(
            14,
            Material.WHITE_CUSHION,
            "フルブロック以外でクッションを埋める",
            configured.embedCushionInNonFullBlock,
            "フルブロック以外をクリック時、同じ位置に設置",
        )
        boolean(
            16,
            Material.ARMOR_STAND,
            "自分と被っても設置",
            configured.placeThroughSelf,
            "強制設置中のみ有効",
            "自分の体と重なる位置にも設置",
        )
        boolean(
            22,
            Material.COBBLESTONE_WALL,
            "隣接ブロック更新",
            configured.connectAdjacentOnPlace,
            "更新抑制中のみ有効",
            "設置時に隣接したフェンス類のみ更新",
        )
      }
      Page.REPLACE -> {
        boolean(
            10,
            Material.BARRIER,
            "仮置きガード",
            configured.replacePlacementGuard,
            "視線先に不可視エンティティを置き",
            "置換時の一瞬の仮置きを抑制",
        )
        val type = configured.typeReplacementMode
        val itemlessDisabled = configured.itemlessModesDisabled
        menu.setItem(
            12,
            settingItem(
                Material.COMPARATOR,
                "タイプ置換",
                type.name,
                when {
                  itemlessDisabled -> "一括停止中"
                  configured.replacementEnabled -> "素材のみを置換します。"
                  else -> "置換モードがOFFです。"
                },
                "/dsr type",
            ),
        )
        boolean(
            14,
            Material.GLASS,
            "置換プレビュー",
            configured.replacePreview,
            "DSR有効時、置換後の状態を",
            "BlockDisplayでプレビュー表示",
        )
        boolean(
            16,
            Material.BRICKS,
            "Shiftで設置",
            configured.replacePlaceOnShift,
            "ON: Shift中は置換せず通常設置",
            "OFF: Shift中もブロックを置換",
        )
      }
      Page.GENERAL -> {
        boolean(13, Material.NOTE_BLOCK, "編集音", configured.editSound)
      }
      Page.OTHER_SETTINGS -> {
        boolean(
            10,
            Material.COMPASS,
            "コピーの相対方向",
            configured.pickRelativeDirection,
            "ON: プレイヤーの向きに合わせて回転",
            "OFF: コピー元の絶対方向を維持",
        )
        val previewLore =
            if (configured.itemlessModesDisabled) {
              arrayOf("一括停止中")
            } else {
              arrayOf("状態付きブロックアイテムの設置先を", "BlockDisplayでプレビュー表示")
            }
        boolean(12, Material.SPYGLASS, "状態付きアイテムプレビュー", configured.itemStatePreview, *previewLore)
        menu.setItem(14, link(Material.ENDER_EYE, "Phase設定", "PhaseBuildの詳細設定"))
        menu.setItem(16, link(Material.SCAFFOLDING, "FastBuild設定", "FastPlace / FastBreak の詳細設定"))
        if (canUseAirPlace(player)) {
          menu.setItem(
              20,
              link(
                  Material.FEATHER,
                  "空中設置距離: ${configured.airPlaceDistance} ブロック",
                  "ブロック未フォーカス時の設置距離",
              ),
          )
        }
        if (canUseWhisk(player)) {
          menu.setItem(22, link(Material.BREEZE_ROD, "Whisk設定", "モード・フラグ・Magic半径など"))
        }
      }
      Page.FAST_BUILD -> {
        val placeSpeedLabel =
            if (configured.fastPlaceCooldownTicks == 1) "最速 (1 tick)"
            else "${configured.fastPlaceCooldownTicks} tick"
        menu.setItem(
            10,
            link(
                Material.SCAFFOLDING,
                "FastPlace設置速度: $placeSpeedLabel",
                "連続設置のテンポを調整します",
                "数値が小さいほど速く積み上がります",
            ),
        )
        val placeRampLabel =
            if (configured.fastPlaceRampUpTicks == 0) "即時 (0 tick)"
            else "${configured.fastPlaceRampUpTicks} tick"
        menu.setItem(
            12,
            link(
                Material.FEATHER,
                "FastPlace立ち上がり: $placeRampLabel",
                "長押しから最高速設置までの加速時間",
            ),
        )
        val breakSpeedLabel =
            if (configured.fastBreakCooldownTicks == 1) "最速 (1 tick)"
            else "${configured.fastBreakCooldownTicks} tick"
        menu.setItem(
            14,
            link(
                Material.CLOCK,
                "FastBreak破壊速度: $breakSpeedLabel",
                "連続破壊のテンポを調整します",
                "数値が小さいほど速く削れます",
            ),
        )
        val rampLabel =
            if (configured.fastBreakRampUpTicks == 0) "即時 (0 tick)"
            else "${configured.fastBreakRampUpTicks} tick"
        menu.setItem(
            16,
            link(
                Material.GOLDEN_PICKAXE,
                "FastBreak立ち上がり: $rampLabel",
                "長押しから最高速破壊までの加速時間",
            ),
        )
      }
      Page.UNIT ->
          listOf(64, 32, 16, 8, 4).forEachIndexed { index, divisor ->
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, "1/$divisor block").apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(configured.adjustmentDivisor == divisor)
                  }
                },
            )
          }
      Page.HAND_DEBOUNCE ->
          HAND_DEBOUNCE_OPTIONS.forEachIndexed { index, ms ->
            val label = if (ms == 0) "OFF (0ms)" else "${ms}ms"
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, label).apply {
                  editMeta { it.setEnchantmentGlintOverride(configured.handDebounceMs == ms) }
                },
            )
          }
      Page.FAST_PLACE_COOLDOWN ->
          PlayerSettingsStore.FAST_BUILD_COOLDOWN_OPTIONS.forEachIndexed { index, ticks ->
            val label = if (ticks == 1) "最速 (1 tick)" else "$ticks tick"
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, label).apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(configured.fastPlaceCooldownTicks == ticks)
                  }
                },
            )
          }
      Page.FAST_PLACE_RAMP_UP ->
          PlayerSettingsStore.RAMP_UP_OPTIONS.forEachIndexed { index, ticks ->
            val label = if (ticks == 0) "即時 (0 tick)" else "$ticks tick"
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, label).apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(configured.fastPlaceRampUpTicks == ticks)
                  }
                },
            )
          }
      Page.FAST_BREAK_COOLDOWN ->
          PlayerSettingsStore.FAST_BUILD_COOLDOWN_OPTIONS.forEachIndexed { index, ticks ->
            val label = if (ticks == 1) "最速 (1 tick)" else "$ticks tick"
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, label).apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(configured.fastBreakCooldownTicks == ticks)
                  }
                },
            )
          }
      Page.FAST_BREAK_RAMP_UP ->
          PlayerSettingsStore.RAMP_UP_OPTIONS.forEachIndexed { index, ticks ->
            val label = if (ticks == 0) "即時 (0 tick)" else "$ticks tick"
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, label).apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(configured.fastBreakRampUpTicks == ticks)
                  }
                },
            )
          }
      Page.PHASE -> {
        boolean(
            10,
            Material.GLASS,
            "Ghost BlockDisplay",
            configured.phaseGhost,
            "すり抜け中のブロックを透視表示",
        )
        menu.setItem(
            12,
            link(Material.SLIME_BALL, "Scale: ${"%.2f".format(configured.phaseScale)}"),
        )
        menu.setItem(
            14,
            link(Material.SCAFFOLDING, "Margin: ${"%.2f".format(configured.phaseMargin)}"),
        )
      }
      Page.PHASE_SCALE ->
          PHASE_SCALES.forEachIndexed { index, scale ->
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, "%.2f".format(scale)).apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(
                        kotlin.math.abs(configured.phaseScale - scale) < 1e-6
                    )
                  }
                },
            )
          }
      Page.PHASE_MARGIN ->
          PHASE_MARGINS.forEachIndexed { index, margin ->
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, "%.2f".format(margin)).apply {
                  editMeta {
                    it.setEnchantmentGlintOverride(
                        kotlin.math.abs(configured.phaseMargin - margin) < 1e-6
                    )
                  }
                },
            )
          }
      Page.AIR_PLACE_DISTANCE ->
          PlayerSettingsStore.AIR_PLACE_DISTANCE_OPTIONS.forEachIndexed { index, dist ->
            menu.setItem(
                9 + index * 2,
                link(Material.PAPER, "$dist ブロック").apply {
                  editMeta { it.setEnchantmentGlintOverride(configured.airPlaceDistance == dist) }
                },
            )
          }
      Page.WHISK -> {
        menu.setItem(
            10,
            link(
                Material.BREEZE_ROD,
                "ツールモード: ${configured.whiskToolType.displayName}",
                "クリックでツールモードを切替",
            ),
        )
        menu.setItem(
            11,
            link(
                Material.GLASS,
                "プレビュー方式: ${configured.whiskPreviewMode.displayName}",
                "クリックで メッシュ ↔ 枠線",
            ),
        )
        boolean(12, Material.FEATHER, "-a 空気を無視", configured.whiskIgnoreAir, "空気ブロックを貼り付けない")
        boolean(
            13,
            Material.ARMOR_STAND,
            "-e エンティティを含める",
            configured.whiskCopyEntities,
            "エンティティをコピー対象に含める",
        )
        boolean(
            14,
            Material.GRASS_BLOCK,
            "-b バイオームを含める",
            configured.whiskCopyBiomes,
            "バイオームをコピー対象に含める",
        )
        boolean(
            15,
            Material.SPYGLASS,
            "-s 選択追従",
            configured.whiskShowSelectionBox,
            "移動/複製/貼付時に選択範囲を追従",
        )
        boolean(
            16,
            Material.SHIELD,
            "-k 既存ブロック保護",
            configured.whiskKeepExisting,
            "既存の非空気ブロックを上書きしない",
        )
        val magicRadius = configured.whiskMagicRadius ?: whiskDefaultMagicRadius
        menu.setItem(
            20,
            link(Material.AMETHYST_SHARD, "Magic Select 半径: $magicRadius", "Magic Select の探索半径"),
        )
        val extrudeRadius = configured.whiskExtrudeRadius ?: whiskDefaultExtrudeRadius
        menu.setItem(21, link(Material.STICKY_PISTON, "押し出し半径: $extrudeRadius", "押し出し・削り取りの探索半径"))
        val bindLabel = if (configured.whiskExplicitBind) "手動" else "自動"
        menu.setItem(22, link(Material.LEAD, "選択範囲バインド: $bindLabel", "クリックで 手動 ↔ 自動"))
        val bigStep = configured.whiskBigStep ?: whiskDefaultBigStep
        val stepLabel = if (bigStep <= 0) "選択サイズ分" else "$bigStep ブロック"
        menu.setItem(24, link(Material.PISTON, "Shift+ホイール移動量: $stepLabel", "Shift+ホイール時の移動ステップ"))
      }
      Page.WHISK_MAGIC_RADIUS -> {
        val current = configured.whiskMagicRadius ?: whiskDefaultMagicRadius
        PlayerSettingsStore.WHISK_MAGIC_RADIUS_OPTIONS.forEachIndexed { index, radius ->
          menu.setItem(
              9 + index * 2,
              link(Material.PAPER, "$radius ブロック").apply {
                editMeta { it.setEnchantmentGlintOverride(current == radius) }
              },
          )
        }
      }
      Page.WHISK_EXTRUDE_RADIUS -> {
        val current = configured.whiskExtrudeRadius ?: whiskDefaultExtrudeRadius
        PlayerSettingsStore.WHISK_EXTRUDE_RADIUS_OPTIONS.forEachIndexed { index, radius ->
          menu.setItem(
              9 + index * 2,
              link(Material.PAPER, "$radius ブロック").apply {
                editMeta { it.setEnchantmentGlintOverride(current == radius) }
              },
          )
        }
      }
      Page.WHISK_BIG_STEP -> {
        val current = configured.whiskBigStep ?: whiskDefaultBigStep
        PlayerSettingsStore.WHISK_BIG_STEP_OPTIONS.forEachIndexed { index, step ->
          val label = if (step == 0) "選択サイズ分" else "$step ブロック"
          menu.setItem(
              9 + index * 2,
              link(Material.PAPER, label).apply {
                editMeta { it.setEnchantmentGlintOverride(current == step) }
              },
          )
        }
      }
      Page.RESET_CONFIRM -> {
        menu.setItem(11, link(Material.LIME_WOOL, "リセットする", "すべての設定を初期値に戻します。"))
        menu.setItem(15, link(Material.RED_WOOL, "キャンセル", "設定画面へ戻ります。"))
      }
    }
    menu.setItem(18, link(Material.ARROW, "戻る"))
    player.openInventory(menu)
  }

  /** 設定名・現在値・説明を共通表示のItemStackへまとめる。 */
  private fun settingItem(
      material: Material,
      name: String,
      value: String,
      vararg description: String,
  ) =
      ItemStack(material).apply {
        editMeta {
          it.displayName(Component.text("$name: $value"))
          if (description.isNotEmpty()) it.lore(description.map(Component::text))
        }
      }

  /** 設定画面の対象スロットだけを受け付け、変更後の画面を作り直す。 */
  @EventHandler
  fun settingsClick(event: InventoryClickEvent) {
    val holder = event.view.topInventory.holder as? SettingsHolder ?: return
    event.isCancelled = true
    val player = event.whoClicked as? Player ?: return
    val slot = event.rawSlot
    if (slot !in 0..26 || event.view.topInventory.getItem(slot) == null) return
    if (slot == 18) {
      if (holder.page == Page.MAIN && settings(player).itemlessModesDisabled) return
      openPage(
          player,
          when (holder.page) {
            Page.MAIN -> Page.SETTINGS
            Page.SETTINGS,
            Page.OTHER_FEATURES -> Page.MAIN
            Page.UNIT,
            Page.HAND_DEBOUNCE -> Page.HAND
            Page.FAST_BUILD,
            Page.PHASE,
            Page.AIR_PLACE_DISTANCE,
            Page.WHISK -> Page.OTHER_SETTINGS
            Page.FAST_PLACE_COOLDOWN,
            Page.FAST_PLACE_RAMP_UP,
            Page.FAST_BREAK_COOLDOWN,
            Page.FAST_BREAK_RAMP_UP -> Page.FAST_BUILD
            Page.PHASE_SCALE,
            Page.PHASE_MARGIN -> Page.PHASE
            Page.WHISK_MAGIC_RADIUS,
            Page.WHISK_EXTRUDE_RADIUS,
            Page.WHISK_BIG_STEP -> Page.WHISK
            else -> Page.SETTINGS
          },
      )
      return
    }
    when (holder.page) {
      Page.MAIN -> {
        if (settings(player).itemlessModesDisabled) {
          if (slot == 22 && canUse(player, 22)) {
            toggle(player, 22)
            open(player)
          }
          return
        }
        if (slot == 16) {
          openPage(player, Page.OTHER_FEATURES)
          return
        }
        if (slot !in setOf(10, 12, 14, 22) || !canUse(player, slot)) return
        toggle(player, slot)
        open(player)
        return
      }
      Page.SETTINGS -> {
        val target =
            mapOf(
                10 to Page.HAND,
                12 to Page.UPDATE,
                14 to Page.REPLACE,
                16 to Page.OTHER_SETTINGS,
                22 to Page.GENERAL,
                26 to Page.RESET_CONFIRM,
            )[slot] ?: return
        openPage(player, target)
        return
      }
      Page.OTHER_FEATURES ->
          when (slot) {
            10 -> {
              if (!canUseFastPlace(player)) return
              onToggleFastPlace(player)
            }
            11 -> {
              if (!canUseFastBreak(player)) return
              onToggleFastBreak(player)
            }
            12 -> {
              if (!canUseWhisk(player)) return
              onGiveWhiskWand(player)
            }
            13 -> save(player) { it.slabHalfBreak = !it.slabHalfBreak }
            14 -> {
              if (!canUsePhase(player)) return
              onTogglePhase(player)
            }
            15 -> {
              if (!canUseAirPlace(player)) return
              onToggleAirPlace(player)
            }
            16 -> save(player) { it.pickBlockState = !it.pickBlockState }
            else -> return
          }
      Page.HAND ->
          when (slot) {
            10 -> save(player) { it.inverseRotateOnShift = !it.inverseRotateOnShift }
            12 -> {
              openPage(player, Page.UNIT)
              return
            }
            14 -> {
              openPage(player, Page.HAND_DEBOUNCE)
              return
            }
            else -> return
          }
      Page.UPDATE ->
          when (slot) {
            10 -> save(player) { it.forcePlacement = !it.forcePlacement }
            12 -> save(player) { it.keepState = !it.keepState }
            14 -> save(player) { it.embedCushionInNonFullBlock = !it.embedCushionInNonFullBlock }
            16 -> save(player) { it.placeThroughSelf = !it.placeThroughSelf }
            22 -> save(player) { it.connectAdjacentOnPlace = !it.connectAdjacentOnPlace }
            else -> return
          }
      Page.GENERAL ->
          when (slot) {
            13 -> save(player) { it.editSound = !it.editSound }
            else -> return
          }
      Page.OTHER_SETTINGS ->
          when (slot) {
            10 -> save(player) { it.pickRelativeDirection = !it.pickRelativeDirection }
            12 -> save(player) { it.itemStatePreview = !it.itemStatePreview }
            14 -> {
              openPage(player, Page.PHASE)
              return
            }
            16 -> {
              openPage(player, Page.FAST_BUILD)
              return
            }
            20 -> {
              if (!canUseAirPlace(player)) return
              openPage(player, Page.AIR_PLACE_DISTANCE)
              return
            }
            22 -> {
              if (!canUseWhisk(player)) return
              openPage(player, Page.WHISK)
              return
            }
            else -> return
          }
      Page.FAST_BUILD ->
          when (slot) {
            10 -> {
              openPage(player, Page.FAST_PLACE_COOLDOWN)
              return
            }
            12 -> {
              openPage(player, Page.FAST_PLACE_RAMP_UP)
              return
            }
            14 -> {
              openPage(player, Page.FAST_BREAK_COOLDOWN)
              return
            }
            16 -> {
              openPage(player, Page.FAST_BREAK_RAMP_UP)
              return
            }
            else -> return
          }
      Page.FAST_PLACE_COOLDOWN -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val ticks = PlayerSettingsStore.FAST_BUILD_COOLDOWN_OPTIONS[(slot - 9) / 2]
        save(player) { it.fastPlaceCooldownTicks = ticks }
      }
      Page.FAST_PLACE_RAMP_UP -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val ticks = PlayerSettingsStore.RAMP_UP_OPTIONS[(slot - 9) / 2]
        save(player) { it.fastPlaceRampUpTicks = ticks }
      }
      Page.FAST_BREAK_COOLDOWN -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val ticks = PlayerSettingsStore.FAST_BUILD_COOLDOWN_OPTIONS[(slot - 9) / 2]
        save(player) { it.fastBreakCooldownTicks = ticks }
      }
      Page.FAST_BREAK_RAMP_UP -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val ticks = PlayerSettingsStore.RAMP_UP_OPTIONS[(slot - 9) / 2]
        save(player) { it.fastBreakRampUpTicks = ticks }
      }
      Page.UNIT -> {
        val divisor = mapOf(9 to 64, 11 to 32, 13 to 16, 15 to 8, 17 to 4)[slot] ?: return
        save(player) { it.adjustmentDivisor = divisor }
      }
      Page.HAND_DEBOUNCE -> {
        val index = (slot - 9) / 2
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val ms = HAND_DEBOUNCE_OPTIONS[index]
        save(player) { it.handDebounceMs = ms }
      }
      Page.PHASE ->
          when (slot) {
            10 -> {
              val next = !settings(player).phaseGhost
              save(player) { it.phaseGhost = next }
              onPhaseGhostChanged(player, next)
            }
            12 -> {
              openPage(player, Page.PHASE_SCALE)
              return
            }
            14 -> {
              openPage(player, Page.PHASE_MARGIN)
              return
            }
            else -> return
          }
      Page.PHASE_SCALE -> {
        val index = (slot - 9) / 2
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val scale = PHASE_SCALES[index]
        save(player) { it.phaseScale = scale }
        onPhaseScaleChanged(player, scale)
      }
      Page.PHASE_MARGIN -> {
        val index = (slot - 9) / 2
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val margin = PHASE_MARGINS[index]
        save(player) { it.phaseMargin = margin }
      }
      Page.AIR_PLACE_DISTANCE -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val dist = PlayerSettingsStore.AIR_PLACE_DISTANCE_OPTIONS[(slot - 9) / 2]
        save(player) { it.airPlaceDistance = dist }
      }
      Page.WHISK ->
          when (slot) {
            10 -> {
              save(player) { it.whiskToolType = it.whiskToolType.next() }
              onWhiskSettingsChanged(player)
            }
            11 -> {
              save(player) { it.whiskPreviewMode = it.whiskPreviewMode.toggle() }
              onWhiskSettingsChanged(player)
            }
            12 -> {
              save(player) { it.whiskIgnoreAir = !it.whiskIgnoreAir }
              onWhiskSettingsChanged(player)
            }
            13 -> {
              save(player) { it.whiskCopyEntities = !it.whiskCopyEntities }
              onWhiskSettingsChanged(player)
            }
            14 -> {
              save(player) { it.whiskCopyBiomes = !it.whiskCopyBiomes }
              onWhiskSettingsChanged(player)
            }
            15 -> {
              save(player) { it.whiskShowSelectionBox = !it.whiskShowSelectionBox }
              onWhiskSettingsChanged(player)
            }
            16 -> {
              save(player) { it.whiskKeepExisting = !it.whiskKeepExisting }
              onWhiskSettingsChanged(player)
            }
            20 -> {
              openPage(player, Page.WHISK_MAGIC_RADIUS)
              return
            }
            21 -> {
              openPage(player, Page.WHISK_EXTRUDE_RADIUS)
              return
            }
            22 -> {
              save(player) { it.whiskExplicitBind = !it.whiskExplicitBind }
              onWhiskSettingsChanged(player)
            }
            24 -> {
              openPage(player, Page.WHISK_BIG_STEP)
              return
            }
            else -> return
          }
      Page.WHISK_MAGIC_RADIUS -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val radius = PlayerSettingsStore.WHISK_MAGIC_RADIUS_OPTIONS[(slot - 9) / 2]
        save(player) { it.whiskMagicRadius = radius }
        onWhiskSettingsChanged(player)
      }
      Page.WHISK_EXTRUDE_RADIUS -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val radius = PlayerSettingsStore.WHISK_EXTRUDE_RADIUS_OPTIONS[(slot - 9) / 2]
        save(player) { it.whiskExtrudeRadius = radius }
        onWhiskSettingsChanged(player)
      }
      Page.WHISK_BIG_STEP -> {
        if (slot !in setOf(9, 11, 13, 15, 17)) return
        val step = PlayerSettingsStore.WHISK_BIG_STEP_OPTIONS[(slot - 9) / 2]
        save(player) { it.whiskBigStep = step }
        onWhiskSettingsChanged(player)
      }
      Page.RESET_CONFIRM ->
          when (slot) {
            11 -> {
              onReset(player)
              open(player)
              return
            }
            15 -> {
              openPage(player, Page.SETTINGS)
              return
            }
            else -> return
          }
      Page.REPLACE ->
          when (slot) {
            10 -> save(player) { it.replacePlacementGuard = !it.replacePlacementGuard }
            12 -> {
              val custom = onCycleTypeReplace
              if (custom != null) custom(player)
              else save(player) { it.typeReplacementMode = it.typeReplacementMode.next() }
            }
            14 -> save(player) { it.replacePreview = !it.replacePreview }
            16 -> save(player) { it.replacePlaceOnShift = !it.replacePlaceOnShift }
            else -> return
          }
    }
    openPage(player, holder.page)
  }

  @EventHandler
  fun settingsDrag(event: InventoryDragEvent) {
    if (event.view.topInventory.holder is SettingsHolder && event.rawSlots.any { it < 27 })
        event.isCancelled = true
  }

  companion object {
    private val HAND_DEBOUNCE_OPTIONS = listOf(0, 50, 100, 150, 200)
    private val PHASE_SCALES = listOf(0.25, 0.4, 0.5, 0.75, 1.0)
    private val PHASE_MARGINS = listOf(0.0, 0.15, 0.25, 0.5, 1.0)
  }
}
