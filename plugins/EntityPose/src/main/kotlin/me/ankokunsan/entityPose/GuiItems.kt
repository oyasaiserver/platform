package me.ankokunsan.entityPose

import me.ankokunsan.entityPose.EntityPose.Companion.GUI_KEY
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

internal fun legacyComponent(text: String): Component =
    LegacyComponentSerializer.legacySection().deserialize(text)

internal fun guiItemComponent(text: String): Component =
    legacyComponent(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

internal fun getFiller(): ItemStack {
  return ItemStack(Material.LIGHT_GRAY_STAINED_GLASS_PANE).apply {
    itemMeta = itemMeta?.apply {
      displayName(guiItemComponent(" "))
      persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "FILLER")
    }
  }
}

internal fun formatLoc(value: Double): String {
  return String.format("%.3f", value)
}
