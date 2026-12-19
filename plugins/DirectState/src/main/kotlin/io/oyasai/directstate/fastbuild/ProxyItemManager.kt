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

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * クライアント専用の偽装プロキシItemStack (RABBIT_HIDE + ITEM_MODEL + CONSUMABLE + USE_EFFECTS) を生成・復元する。
 * 元アイテムはクライアント送信用バイト列には埋め込まず、サーバー側のプレイヤー別トークンキャッシュに保持する。
 * DirectStateの編集棒など除外対象アイテムは偽装しない。
 */
internal class ProxyItemManager(
    plugin: Plugin,
    private val isExcludedItem: (ItemStack) -> Boolean = { false },
) {
    private val tokenKey = NamespacedKey(plugin, "fp_token")
    private val materialKey = NamespacedKey(plugin, "fp_material")

    private class PlayerTokenStore {
        private val order = ArrayDeque<String>()
        val items = HashMap<String, ItemStack>()

        @Synchronized
        fun findOrStore(original: ItemStack): String {
            for ((token, stored) in items) {
                if (stored.isSimilar(original)) {
                    order.remove(token)
                    order.addLast(token)
                    return token
                }
            }
            val token = UUID.randomUUID().toString()
            items[token] = original.clone().apply { amount = 1 }
            order.addLast(token)
            while (order.size > MAX_TOKENS_PER_PLAYER) {
                val evicted = order.removeFirst()
                items.remove(evicted)
            }
            return token
        }

        @Synchronized
        fun get(token: String): ItemStack? = items[token]?.clone()
    }

    private val stores = ConcurrentHashMap<UUID, PlayerTokenStore>()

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

    fun hasTokens(owner: UUID): Boolean = stores.containsKey(owner)

    fun clearOwner(owner: UUID) {
        stores.remove(owner)
    }

    fun clearAll() {
        stores.clear()
    }

    fun getTargetBlockMaterial(item: ItemStack?): Material? {
        if (item == null || item.isEmpty) return null
        if (isPlaceableBlock(item)) return item.type
        if (!isProxyItem(item)) return null
        val name = item.itemMeta?.persistentDataContainer?.get(materialKey, PersistentDataType.STRING)
        val mat = name?.let { Material.matchMaterial(it) }
        return if (mat != null && mat.isBlock) mat else null
    }

    fun wrap(original: ItemStack, owner: UUID = DEFAULT_OWNER): ItemStack {
        if (!isPlaceableBlock(original)) return original
        val blockMat = original.type
        val token = stores.computeIfAbsent(owner) { PlayerTokenStore() }.findOrStore(original)

        return ItemStack(PROXY_BASE, original.amount).apply {
            editMeta { meta ->
                val pdc = meta.persistentDataContainer
                pdc.set(tokenKey, PersistentDataType.STRING, token)
                pdc.set(materialKey, PersistentDataType.STRING, blockMat.name)
            }
            setData(DataComponentTypes.MAX_STACK_SIZE, original.maxStackSize)
            val itemModel = if (original.hasData(DataComponentTypes.ITEM_MODEL)) {
                original.getData(DataComponentTypes.ITEM_MODEL)
            } else {
                null
            }
            setData(DataComponentTypes.ITEM_MODEL, itemModel ?: blockMat.key)
            for (type in VISUAL_COMPONENTS) {
                copyComponent(this, original, type)
            }
            val displayName = when {
                original.hasData(DataComponentTypes.CUSTOM_NAME) -> original.getData(DataComponentTypes.CUSTOM_NAME)
                original.hasData(DataComponentTypes.ITEM_NAME) -> original.getData(DataComponentTypes.ITEM_NAME)
                else -> Component.translatable(blockMat.translationKey())
            }
            if (displayName != null) setData(DataComponentTypes.ITEM_NAME, displayName)
            setData(DataComponentTypes.CONSUMABLE, SILENT_CONSUMABLE)
            setData(DataComponentTypes.USE_EFFECTS, ZERO_SLOWDOWN)
        }
    }

    fun unwrap(proxy: ItemStack, owner: UUID = DEFAULT_OWNER): ItemStack {
        if (!isProxyItem(proxy)) return proxy
        val token = proxy.itemMeta?.persistentDataContainer?.get(tokenKey, PersistentDataType.STRING)
        if (token != null) {
            val stored = stores[owner]?.get(token)
            if (stored != null) {
                stored.amount = proxy.amount.coerceIn(1, stored.maxStackSize)
                return stored
            }
        }
        val mat = getTargetBlockMaterial(proxy)
        return if (mat != null) {
            ItemStack(mat, 1).apply {
                amount = proxy.amount.coerceIn(1, maxStackSize)
            }
        } else {
            proxy
        }
    }

    private fun <T : Any> copyComponent(target: ItemStack, source: ItemStack, type: DataComponentType.Valued<T>) {
        if (!source.hasData(type)) return
        val value = source.getData(type) ?: return
        target.setData(type, value)
    }

    companion object {
        private val PROXY_BASE = Material.RABBIT_HIDE
        private const val MAX_TOKENS_PER_PLAYER = 64
        private val DEFAULT_OWNER = UUID(0L, 0L)

        private val VISUAL_COMPONENTS: List<DataComponentType.Valued<*>> = listOf(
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
            DataComponentTypes.TOOLTIP_STYLE,
            DataComponentTypes.CONTAINER,
            DataComponentTypes.CONTAINER_LOOT,
            DataComponentTypes.BLOCK_DATA,
            DataComponentTypes.NOTE_BLOCK_SOUND,
            DataComponentTypes.CAN_PLACE_ON,
            DataComponentTypes.CAN_BREAK,
        )

        private val SILENT_CONSUMABLE = Consumable.consumable()
            .consumeSeconds(999999.0f)
            .animation(ItemUseAnimation.NONE)
            .hasConsumeParticles(false)
            .sound(Key.key("minecraft", "intentionally_empty"))
            .build()

        private val ZERO_SLOWDOWN = UseEffects.useEffects()
            .canSprint(true)
            .interactVibrations(false)
            .speedMultiplier(1.0f)
            .build()
    }
}
