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

// Shift+F で開く Whisk ツール　のメニュー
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

    val configured = settings(player)
    val currentTool = configured.whiskToolType
    val quickTools = configured.whiskQuickTools

    WhiskToolType.entries.forEachIndexed { index, tool ->
      val toolSlot = TOOL_SLOT_START + index
      val quickSlot = QUICK_SLOT_START + index
      val isSelected = tool == currentTool
      val isQuick = tool in quickTools

      menu.setItem(toolSlot, createToolItem(tool, isSelected, isQuick))
      menu.setItem(quickSlot, createQuickToggleItem(tool, isQuick))
    }

    player.openInventory(menu)
  }

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    if (event.view.topInventory.holder !is ToolMenuHolder) return
    event.isCancelled = true
    val player = event.whoClicked as? Player ?: return
    val slot = event.rawSlot
    if (slot !in 0 until MENU_SIZE) return

    val tools = WhiskToolType.entries
    when {
      slot in TOOL_SLOT_START until (TOOL_SLOT_START + tools.size) -> {
        val tool = tools[slot - TOOL_SLOT_START]
        if (event.isRightClick) {
          onToggleQuickTool(player, tool)
          playClick(player, 1.3f)
          open(player)
        } else {
          onSelectTool(player, tool)
          playClick(player, 1.2f)
          player.closeInventory()
        }
      }
      slot in QUICK_SLOT_START until (QUICK_SLOT_START + tools.size) -> {
        val tool = tools[slot - QUICK_SLOT_START]
        onToggleQuickTool(player, tool)
        playClick(player, 1.3f)
        open(player)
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
          meta.lore(
              listOf(
                  Component.text(tool.description, NamedTextColor.GRAY)
                      .decoration(TextDecoration.ITALIC, false),
                  Component.text("クイック登録: ", NamedTextColor.GRAY)
                      .append(
                          if (isQuick) Component.text("ON", NamedTextColor.GREEN)
                          else Component.text("OFF", NamedTextColor.DARK_GRAY),
                      )
                      .decoration(TextDecoration.ITALIC, false),
                  Component.text("左クリック: ツールを選択", NamedTextColor.YELLOW)
                      .decoration(TextDecoration.ITALIC, false),
                  Component.text("右クリック: クイック登録を切替", NamedTextColor.AQUA)
                      .decoration(TextDecoration.ITALIC, false),
              ),
          )
          meta.setEnchantmentGlintOverride(isSelected)
          meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        }
      }

  private fun createQuickToggleItem(tool: WhiskToolType, isQuick: Boolean): ItemStack =
      ItemStack(if (isQuick) Material.LIME_DYE else Material.GRAY_DYE).apply {
        editMeta { meta ->
          val statusColor = if (isQuick) NamedTextColor.GREEN else NamedTextColor.GRAY
          val statusLabel = if (isQuick) "ON" else "OFF"
          meta.displayName(
              Component.text("${tool.displayName} クイック: $statusLabel", statusColor)
                  .decoration(TextDecoration.ITALIC, false),
          )
          meta.lore(
              listOf(
                  Component.text("クリックでクイック登録を切替", NamedTextColor.GRAY)
                      .decoration(TextDecoration.ITALIC, false),
              ),
          )
        }
      }

  private fun playClick(player: Player, pitch: Float) {
    player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.25f, pitch)
  }

  companion object {
    private const val MENU_SIZE = 27
    internal const val TOOL_SLOT_START = 10
    internal const val QUICK_SLOT_START = 19
  }
}
