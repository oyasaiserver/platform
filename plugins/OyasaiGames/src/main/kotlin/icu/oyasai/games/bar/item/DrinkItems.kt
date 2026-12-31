package icu.oyasai.games.bar.item

import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.util.mini
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Consumable
import io.papermc.paper.datacomponent.item.FoodProperties
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import java.util.Locale
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionType

/** ドリンクのアイテム（飲む酒瓶と、投げたときに飛ぶ瓶）の作成と判定 */
class DrinkItems(plugin: Plugin) {

  private val idKey = NamespacedKey(plugin, AlcoholType.ALCOHOL_PDC_KEY_NAME)

  /** 右クリックで飲み、しゃがみ＋右クリックで投げる酒瓶 */
  fun createDrink(alcohol: AlcoholType): ItemStack {
    val item = createBottle(Material.POTION, alcohol, alcohol.displayName, drinkLore(alcohol))

    // パンのように「しっかり飲む（1.6秒のアニメーション・効果音・パーティクル）」設定
    item.setData(
        DataComponentTypes.FOOD,
        FoodProperties.food().canAlwaysEat(true).nutrition(0).saturation(0.0f),
    )
    item.setData(
        DataComponentTypes.CONSUMABLE,
        Consumable.consumable()
            .consumeSeconds(AlcoholType.CONSUME_SECONDS)
            .animation(ItemUseAnimation.EAT)
            .hasConsumeParticles(true)
            .sound(Key.key("minecraft:entity.generic.drink")),
    )
    return item
  }

  /** 酒瓶を投げたときに飛んでいくアイテム */
  fun createThrown(alcohol: AlcoholType): ItemStack =
      createBottle(
          Material.SPLASH_POTION,
          alcohol,
          "${alcohol.displayName} <gray>(スプラッシュ)</gray>",
          listOf(line("投げて浴びせると魔力 ${splashPercent(alcohol)}%", NamedTextColor.GRAY)),
      )

  /** 飲む酒瓶ならその種類を返す */
  fun drinkOf(item: ItemStack?): AlcoholType? = typeOf(item, Material.POTION)

  /** 投げた酒瓶ならその種類を返す */
  fun thrownOf(item: ItemStack?): AlcoholType? = typeOf(item, Material.SPLASH_POTION)

  private fun typeOf(item: ItemStack?, material: Material): AlcoholType? {
    if (item == null || item.type != material) return null
    val id = item.itemMeta?.persistentDataContainer?.get(idKey, PersistentDataType.STRING)
    return id?.let { AlcoholType.fromId(it) }
  }

  private fun createBottle(
      material: Material,
      alcohol: AlcoholType,
      name: String,
      lore: List<Component>,
  ): ItemStack {
    val item = ItemStack(material)
    val meta = item.itemMeta as? PotionMeta ?: return item

    meta.displayName(mini(name).decoration(TextDecoration.ITALIC, false))
    meta.lore(lore)
    meta.color = alcohol.potionColor
    meta.setBasePotionType(PotionType.WATER)
    @Suppress("DEPRECATION") meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP)
    // PDC に ID を埋め込む
    meta.persistentDataContainer.set(idKey, PersistentDataType.STRING, alcohol.id)

    item.itemMeta = meta
    return item
  }

  private fun drinkLore(alcohol: AlcoholType): List<Component> {
    val strength =
        if (alcohol.abv > 0) {
          listOf(
              stat("マナ濃度: ", "${alcohol.abv}%", NamedTextColor.GOLD),
              stat("魔力チャージ: ", "+${alcohol.bacIncrease.toInt()}", NamedTextColor.RED),
          )
        } else {
          listOf(stat("魔力中和: ", "${alcohol.bacIncrease.toInt()}", NamedTextColor.GREEN))
        }
    return strength +
        listOf(
            Component.empty(),
            line(alcohol.description, NamedTextColor.WHITE),
            line("💡 ${alcohol.tip}", NamedTextColor.AQUA),
            line("しゃがみ＋右クリックで投げる（浴びると魔力 ${splashPercent(alcohol)}%）", NamedTextColor.LIGHT_PURPLE),
        )
  }

  private fun splashPercent(alcohol: AlcoholType): String =
      String.format(Locale.US, "%+.1f", alcohol.bacIncrease * AlcoholType.SPLASH_EFFECT_RATE)

  private fun line(text: String, color: TextColor): Component =
      Component.text(text, color).decoration(TextDecoration.ITALIC, false)

  private fun stat(label: String, value: String, color: TextColor): Component =
      Component.text(label, NamedTextColor.GRAY)
          .append(Component.text(value, color))
          .decoration(TextDecoration.ITALIC, false)
}
