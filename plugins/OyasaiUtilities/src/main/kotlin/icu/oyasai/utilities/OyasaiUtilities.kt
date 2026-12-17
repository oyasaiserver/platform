package icu.oyasai.utilities

import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin.getPlugin

object OyasaiUtilities {
  private val STRIP_SECTION_COLOR_REGEX = Regex("§[0-9A-FK-ORXa-fk-orx]")

  /** JavaPluginクラス(Main) */
  val plugin by lazy { getPlugin(Main::class.java) }

  /** 好きな文字(デフォ:&)を§へ変換 */
  fun String.color(char: Char = '&'): String {
    return Regex("${Regex.escape(char.toString())}([0-9A-FK-ORXa-fk-orx])").replace(this) {
      "§${it.groupValues[1]}"
    }
  }

  /** §(カラーコード)を除去 */
  fun String.unColor(): String {
    return STRIP_SECTION_COLOR_REGEX.replace(this, "")
  }

  /** ItemStackに表示名と説明を追加する(自動カラー化付き) */
  fun ItemStack.addText(title: String?, lore: MutableList<String>): ItemStack {
    val meta = this.itemMeta ?: return this
    val legacy = LegacyComponentSerializer.legacySection()
    meta.displayName(
        title?.let {
          legacy
              .deserialize(it.color())
              .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
        }
    )
    meta.lore(
        lore.map {
          legacy
              .deserialize(it.color())
              .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
        }
    )
    this.itemMeta = meta
    return this
  }

  /** ItemStackの非表示フラグをすべて追加する */
  fun ItemStack.allHide(): ItemStack {
    val meta = this.itemMeta ?: return this
    ItemFlag.entries.forEach { flag -> meta.addItemFlags(flag) }
    this.itemMeta = meta
    return this
  }
}
