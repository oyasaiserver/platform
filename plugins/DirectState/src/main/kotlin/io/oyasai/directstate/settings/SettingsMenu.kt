package io.oyasai.directstate.settings

import net.kyori.adventure.text.Component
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
    HAND,
    UPDATE,
    REPLACE,
    GENERAL,
    UNIT,
    PHASE,
    PHASE_SCALE,
    PHASE_MARGIN,
    RESET_CONFIRM,
  }

  /** 現在設定から27枠のメニューを作り、プレイヤーへ表示する。 */
  fun open(player: Player) {
    val holder = SettingsHolder()
    val menu = Bukkit.createInventory(holder, 27, Component.text("DirectState"))
    holder.menu = menu
    val configured = settings(player)
    val itemlessDisabled = configured.itemlessModesDisabled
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
    val type = configured.typeReplacementMode
    if (canUse(player, 16))
        menu.setItem(
            16,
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
    if (canUse(player, 20))
        menu.setItem(
            20,
            settingItem(
                Material.ENDER_EYE,
                "PhaseBuild",
                if (isPhaseActive(player)) "ON" else "OFF",
                "ブロックをすり抜けて建築します。",
                "/dsp",
            ),
        )
    if (canUse(player, 22))
        menu.setItem(
            22,
            settingItem(
                Material.LEVER,
                "一括停止",
                if (itemlessDisabled) "ON" else "OFF",
                "Hand / Update / Replaceを一時停止",
                "/ds tgl",
            ),
        )
    menu.setItem(18, link(Material.CONDUIT, "設定"))
    player.openInventory(menu)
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
                  Page.HAND -> "Hand Settings"
                  Page.UPDATE -> "Update Settings"
                  Page.REPLACE -> "Replace Settings"
                  Page.GENERAL -> "General Settings"
                  Page.UNIT -> "Adjustment Unit"
                  Page.PHASE -> "Phase Settings"
                  Page.PHASE_SCALE -> "Phase Scale"
                  Page.PHASE_MARGIN -> "Phase Margin"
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
        menu.setItem(16, link(Material.COMPARATOR, "General設定"))
        menu.setItem(20, link(Material.ENDER_EYE, "Phase設定"))
        menu.setItem(26, link(Material.BARRIER, "設定をリセット", "すべての設定を初期値に戻します。", "クリックで確認画面を開く"))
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
      }
      Page.REPLACE ->
          boolean(
              13,
              Material.BARRIER,
              "仮置きガード",
              configured.replacePlacementGuard,
              "視線先に不可視エンティティを置き",
              "置換時の一瞬の仮置きを抑制",
          )
      Page.GENERAL -> {
        boolean(10, Material.NOTE_BLOCK, "編集音", configured.editSound)
        boolean(12, Material.BRUSH, "Ctrl+ピックで状態コピー", configured.pickBlockState, "形状や状態込みでブロックをコピー")
        boolean(
            14,
            Material.COMPASS,
            "コピーの相対方向",
            configured.pickRelativeDirection,
            "ON: プレイヤーの向きに合わせて回転",
            "OFF: コピー元の絶対方向を維持",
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
      Page.PHASE -> {
        boolean(10, Material.GLASS, "Ghost BlockDisplay", configured.phaseGhost, "すり抜け中のブロックを透視表示")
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
          it.lore(description.map(Component::text) + Component.text("クリックで変更"))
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
      openPage(
          player,
          when (holder.page) {
            Page.MAIN -> Page.SETTINGS
            Page.SETTINGS -> Page.MAIN
            Page.UNIT -> Page.HAND
            Page.PHASE_SCALE,
            Page.PHASE_MARGIN -> Page.PHASE
            else -> Page.SETTINGS
          },
      )
      return
    }
    when (holder.page) {
      Page.MAIN -> {
        if (slot !in setOf(10, 12, 14, 16, 20, 22) || !canUse(player, slot)) return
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
                16 to Page.GENERAL,
                20 to Page.PHASE,
                26 to Page.RESET_CONFIRM,
            )[slot] ?: return
        openPage(player, target)
        return
      }
      Page.HAND ->
          when (slot) {
            10 -> save(player) { it.inverseRotateOnShift = !it.inverseRotateOnShift }
            12 -> {
              openPage(player, Page.UNIT)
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
            else -> return
          }
      Page.GENERAL ->
          when (slot) {
            10 -> save(player) { it.editSound = !it.editSound }
            12 -> save(player) { it.pickBlockState = !it.pickBlockState }
            14 -> save(player) { it.pickRelativeDirection = !it.pickRelativeDirection }
            else -> return
          }
      Page.UNIT -> {
        val divisor = mapOf(9 to 64, 11 to 32, 13 to 16, 15 to 8, 17 to 4)[slot] ?: return
        save(player) { it.adjustmentDivisor = divisor }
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
            13 -> save(player) { it.replacePlacementGuard = !it.replacePlacementGuard }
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
    private val PHASE_SCALES = listOf(0.25, 0.4, 0.5, 0.75, 1.0)
    private val PHASE_MARGINS = listOf(0.0, 0.15, 0.25, 0.5, 1.0)
  }
}
