package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.settings.PlayerSettings
import io.oyasai.directstate.whisk.WhiskToolType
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
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack

// Shift+F で開く Whisk ツール選択メニュー
internal class WhiskToolMenu(
    private val settings: (Player) -> PlayerSettings,
    private val onSelectTool: (Player, WhiskToolType) -> Unit,
    private val onToggleQuickTool: (Player, WhiskToolType) -> Unit,
) : Listener {
  private class ToolMenuHolder : InventoryHolder {
    lateinit var menu: Inventory

    override fun getInventory(): Inventory = menu
  }

  fun open(player: Player) {
    val holder = ToolMenuHolder()
    val menu = Bukkit.createInventory(holder, MENU_SIZE, Component.text("Whisk ツール選択"))
    holder.menu = menu
    render(player, menu)
    player.openInventory(menu)
  }

  private fun render(player: Player, menu: Inventory) {
    val configured = settings(player)
    val currentTool = configured.whiskToolType
    val quickTools = configured.whiskQuickTools

    WhiskToolType.entries.forEachIndexed { index, tool ->
      val toolSlot = TOOL_SLOT_START + index
      val isSelected = tool == currentTool
      val isQuick = tool in quickTools
      val pane = createQuickPane(isQuick)

      menu.setItem(toolSlot - ROW_SIZE, pane)
      menu.setItem(toolSlot, createToolItem(tool, isSelected, isQuick))
      menu.setItem(toolSlot + ROW_SIZE, pane)
    }
  }

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    if (event.view.topInventory.holder !is ToolMenuHolder) return
    event.isCancelled = true
    val player = event.whoClicked as? Player ?: return
    val slot = event.rawSlot
    if (slot !in 0 until MENU_SIZE) return

    val tools = WhiskToolType.entries
    val index = slot - TOOL_SLOT_START
    if (index !in tools.indices) return

    val tool = tools[index]
    when {
      event.isRightClick -> {
        onToggleQuickTool(player, tool)
        playClick(player, 1.3f)
        render(player, event.view.topInventory)
      }
      event.isLeftClick -> {
        onSelectTool(player, tool)
        playClick(player, 1.2f)
        player.closeInventory()
      }
    }
  }

  @EventHandler
  fun onInventoryDrag(event: InventoryDragEvent) {
    if (event.view.topInventory.holder is ToolMenuHolder && event.rawSlots.any { it < MENU_SIZE }) {
      event.isCancelled = true
    }
  }

  private fun createToolItem(
      tool: WhiskToolType,
      isSelected: Boolean,
      isQuick: Boolean,
  ): ItemStack =
      ItemStack(tool.icon).apply {
        editMeta { meta ->
          val color = WhiskActionBar.modeColor(tool)
          val title =
              if (isSelected) {
                Component.text("[選択中] ", NamedTextColor.WHITE)
                    .append(Component.text(tool.displayName, color))
              } else {
                Component.text(tool.displayName, color)
              }
          meta.displayName(title.decoration(TextDecoration.ITALIC, false))
          val lore = buildList {
            add(
                Component.text(tool.description, NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false)
            )
            if (isQuick) {
              add(
                  Component.text("クイックツール", NamedTextColor.GREEN)
                      .decoration(TextDecoration.ITALIC, false)
              )
            }
            add(
                Component.text("左: 選択 / 右: クイック切替", NamedTextColor.DARK_GRAY)
                    .decoration(TextDecoration.ITALIC, false)
            )
          }
          meta.lore(lore)
          meta.setEnchantmentGlintOverride(isSelected)
          meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        }
      }

  private fun createQuickPane(isQuick: Boolean): ItemStack =
      ItemStack(if (isQuick) Material.LIME_STAINED_GLASS_PANE else Material.GRAY_STAINED_GLASS_PANE)
          .apply {
            editMeta { meta ->
              meta.displayName(Component.empty())
              meta.isHideTooltip = true
            }
          }

  private fun playClick(player: Player, pitch: Float) {
    player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.25f, pitch)
  }

  companion object {
    private const val ROW_SIZE = 9
    internal const val MENU_SIZE = 27
    internal const val TOOL_SLOT_START = 10
  }
}
