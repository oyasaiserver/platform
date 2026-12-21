package io.oyasai.directstate.edit

import io.oyasai.directstate.whisk.WhiskToolType
import io.oyasai.directstate.whisk.input.WhiskActionBar
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Consumable
import io.papermc.paper.datacomponent.item.FoodProperties
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

/** コマンドで作る棒と、イベントで見分ける棒が同じ識別方法を使うための窓口。 */
internal class ToolItems(plugin: JavaPlugin) {
  private val toolKey = NamespacedKey(plugin, "hand_tool")

  /** コマンドで指定された種類の編集棒を作る。 */
  fun create(kind: Kind): ItemStack {
    if (kind == Kind.WHISK) return createWhiskWand(WhiskToolType.MOVE)
    return ItemStack(Material.STICK).apply {
      editMeta {
        it.displayName(Component.text("DirectState ${kind.displayName}"))
        it.lore(listOf(Component.text(kind.description)))
        it.persistentDataContainer.set(toolKey, PersistentDataType.BYTE, kind.id)
      }
      if (kind == Kind.HOLD) {
        setData(
            DataComponentTypes.CONSUMABLE,
            Consumable.consumable()
                .consumeSeconds(3600f)
                .animation(ItemUseAnimation.NONE)
                .hasConsumeParticles(false)
                .build(),
        )
        setData(
            DataComponentTypes.FOOD,
            FoodProperties.food().nutrition(0).saturation(0f).canAlwaysEat(true).build(),
        )
      }
    }
  }

  /** Whisk ワンド（Breeze Rod）を生成する。 */
  fun createWhiskWand(mode: WhiskToolType): ItemStack =
      ItemStack(Material.BREEZE_ROD).apply {
        editMeta {
          it.persistentDataContainer.set(toolKey, PersistentDataType.BYTE, Kind.WHISK.id)
          it.addEnchant(Enchantment.UNBREAKING, 1, true)
          it.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES)
          it.displayName(whiskWandDisplayName(mode))
          it.lore(
              listOf(
                  Component.text("左クリック: Pos1設定 / 確定", NamedTextColor.GRAY)
                      .decoration(TextDecoration.ITALIC, false),
                  Component.text("右クリック: Pos2設定 / 反転（Shiftで回転）", NamedTextColor.GRAY)
                      .decoration(TextDecoration.ITALIC, false),
                  Component.text("ホイール: プレビュー・移動 | F: 切替 | Q: 解除", NamedTextColor.GRAY)
                      .decoration(TextDecoration.ITALIC, false),
              ),
          )
        }
      }

  /** 手持ち Whisk ワンドの表示名を現在のモードへ更新する。 */
  fun updateWhiskWandName(item: ItemStack, mode: WhiskToolType) {
    if (!isWhiskTool(item)) return
    item.editMeta { it.displayName(whiskWandDisplayName(mode)) }
  }

  private fun whiskWandDisplayName(mode: WhiskToolType): Component =
      Component.text("Whisk ワンド ", NamedTextColor.WHITE)
          .append(Component.text("[${mode.displayName}]", WhiskActionBar.modeColor(mode)))
          .decoration(TextDecoration.ITALIC, false)

  /** 手持ちアイテムへ編集棒の種類だけを付与する。 */
  fun mark(item: ItemStack, kind: Kind) = item.editMeta {
    it.persistentDataContainer.set(toolKey, PersistentDataType.BYTE, kind.id)
  }

  /** DirectStateが発行した編集棒かを調べる。 */
  fun isTool(item: ItemStack?) = typeOf(item) != null

  /** DirectStateが発行したシンプル棒だけを判定する。 */
  fun isSimpleTool(item: ItemStack?) = typeOf(item) == Kind.SIMPLE

  /** 手に持つとHand編集を使える棒だけを判定する。 */
  fun isHandTool(item: ItemStack?) = typeOf(item) == Kind.HAND

  /** DirectStateが発行したホールド棒だけを判定する。 */
  fun isHoldTool(item: ItemStack?) = typeOf(item) == Kind.HOLD

  /** DirectStateが発行したWhiskワンドだけを判定する。 */
  fun isWhiskTool(item: ItemStack?) = typeOf(item) == Kind.WHISK

  /** PersistentDataContainerに保存した種類。通常アイテムには値がない。 */
  private fun typeOf(item: ItemStack?): Kind? {
    val id = item?.itemMeta?.persistentDataContainer?.get(toolKey, PersistentDataType.BYTE)
    return Kind.entries.firstOrNull { it.id == id }
  }

  enum class Kind(val id: Byte, val displayName: String, val description: String) {
    SIMPLE(1, "シンプル棒", "左クリック: けす / 右クリック: おく"),
    HOLD(2, "ホールド棒", "右クリック長押し・視点移動"),
    HAND(3, "編集棒", "右クリック: Hand編集"),
    WHISK(4, "Whisk ワンド", "3Dプレビュー範囲編集"),
  }
}
