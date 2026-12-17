package io.oyasai.directstate.fastbuild

import io.papermc.paper.datacomponent.DataComponentType
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Consumable
import io.papermc.paper.datacomponent.item.UseEffects
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/**
 * クライアント専用の偽装プロキシItemStack (RABBIT_HIDE + ITEM_MODEL + CONSUMABLE + USE_EFFECTS) を生成・復元する。
 * DirectStateの編集棒など除外対象アイテムは偽装しない。
 */
internal class ProxyItemManager(
    plugin: Plugin,
    private val isExcludedItem: (ItemStack) -> Boolean = { false },
) {
  private val originalBytesKey = NamespacedKey(plugin, "fp_original_item")
  private val materialKey = NamespacedKey(plugin, "fp_material")

  fun isPlaceableBlock(item: ItemStack?): Boolean {
    if (item == null || item.isEmpty || isProxyItem(item) || isExcludedItem(item)) return false
    val mat = item.type
    return mat.isBlock && !mat.isAir
  }

  fun isProxyItem(item: ItemStack?): Boolean {
    if (item == null || item.isEmpty || item.type != PROXY_BASE) return false
    val meta = item.itemMeta ?: return false
    return meta.persistentDataContainer.has(materialKey, PersistentDataType.STRING)
  }

  fun getTargetBlockMaterial(item: ItemStack?): Material? {
    if (item == null || item.isEmpty) return null
    if (isPlaceableBlock(item)) return item.type
    if (!isProxyItem(item)) return null
    val name = item.itemMeta?.persistentDataContainer?.get(materialKey, PersistentDataType.STRING)
    val mat = name?.let { Material.matchMaterial(it) }
    return if (mat != null && mat.isBlock) mat else null
  }

  fun wrap(original: ItemStack): ItemStack {
    if (!isPlaceableBlock(original)) return original
    val blockMat = original.type
    val snapshot = original.clone().apply { amount = 1 }

    return ItemStack(PROXY_BASE, original.amount).apply {
      editMeta { meta ->
        val pdc = meta.persistentDataContainer
        pdc.set(originalBytesKey, PersistentDataType.BYTE_ARRAY, snapshot.serializeAsBytes())
        pdc.set(materialKey, PersistentDataType.STRING, blockMat.name)
      }
      setData(DataComponentTypes.MAX_STACK_SIZE, original.maxStackSize)
      val itemModel =
          if (original.hasData(DataComponentTypes.ITEM_MODEL)) {
            original.getData(DataComponentTypes.ITEM_MODEL)
          } else {
            null
          }
      setData(DataComponentTypes.ITEM_MODEL, itemModel ?: blockMat.key)
      for (type in VISUAL_COMPONENTS) {
        copyComponent(this, original, type)
      }
      val displayName =
          if (original.hasData(DataComponentTypes.CUSTOM_NAME)) {
            original.getData(DataComponentTypes.CUSTOM_NAME)
          } else {
            Component.translatable(blockMat.translationKey())
          }
      if (displayName != null) setData(DataComponentTypes.ITEM_NAME, displayName)
      setData(DataComponentTypes.CONSUMABLE, SILENT_CONSUMABLE)
      setData(DataComponentTypes.USE_EFFECTS, ZERO_SLOWDOWN)
    }
  }

  fun unwrap(proxy: ItemStack): ItemStack {
    if (!isProxyItem(proxy)) return proxy
    val bytes =
        proxy.itemMeta
            ?.persistentDataContainer
            ?.get(originalBytesKey, PersistentDataType.BYTE_ARRAY)
    if (bytes != null) {
      runCatching {
        val restored = ItemStack.deserializeBytes(bytes)
        restored.amount = maxOf(1, proxy.amount)
        return restored
      }
    }
    val mat = getTargetBlockMaterial(proxy)
    return if (mat != null) ItemStack(mat, maxOf(1, proxy.amount)) else proxy
  }

  private fun <T : Any> copyComponent(
      target: ItemStack,
      source: ItemStack,
      type: DataComponentType.Valued<T>,
  ) {
    if (!source.hasData(type)) return
    val value = source.getData(type) ?: return
    target.setData(type, value)
  }

  companion object {
    private val PROXY_BASE = Material.RABBIT_HIDE

    private val VISUAL_COMPONENTS: List<DataComponentType.Valued<*>> =
        listOf(
            DataComponentTypes.PROFILE,
            DataComponentTypes.BANNER_PATTERNS,
            DataComponentTypes.BASE_COLOR,
            DataComponentTypes.POT_DECORATIONS,
            DataComponentTypes.DYED_COLOR,
            DataComponentTypes.CUSTOM_MODEL_DATA,
            DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,
            DataComponentTypes.ENCHANTMENTS,
            DataComponentTypes.LORE,
            DataComponentTypes.RARITY,
            DataComponentTypes.TOOLTIP_DISPLAY,
        )

    private val SILENT_CONSUMABLE =
        Consumable.consumable()
            .consumeSeconds(999999.0f)
            .animation(ItemUseAnimation.NONE)
            .hasConsumeParticles(false)
            .sound(Key.key("minecraft", "intentionally_empty"))
            .build()

    private val ZERO_SLOWDOWN =
        UseEffects.useEffects()
            .canSprint(true)
            .interactVibrations(false)
            .speedMultiplier(1.0f)
            .build()
  }
}
