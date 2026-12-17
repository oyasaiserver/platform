package com.github.sahyuya.socialvotes.gui

import com.github.sahyuya.socialvotes.util.SignDisplayUtil.SVLOGOSHORT
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

internal fun legacyComponent(text: String): Component =
    LegacyComponentSerializer.legacySection().deserialize(text)

internal fun guiItemComponent(text: String): Component =
    legacyComponent(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

internal val TITLE_SIMPLE_GUI: Component = legacyComponent(SVLOGOSHORT + "簡易GUI")
internal val TITLE_DETAIL_GUI: Component = legacyComponent(SVLOGOSHORT + "詳細設定GUI")
internal val TITLE_RESULT_GUI: Component = legacyComponent(SVLOGOSHORT + "投票結果")
internal val TITLE_VOTER_LIST_GUI: Component = legacyComponent(SVLOGOSHORT + "投票者一覧")

internal fun createGuiItem(
    material: Material,
    name: String,
    lore: List<String> = listOf(),
): ItemStack {
  val it = ItemStack(material)
  val meta = it.itemMeta!!
  meta.displayName(guiItemComponent(name))
  if (lore.isNotEmpty()) meta.lore(lore.map(::guiItemComponent))
  it.itemMeta = meta
  return it
}
