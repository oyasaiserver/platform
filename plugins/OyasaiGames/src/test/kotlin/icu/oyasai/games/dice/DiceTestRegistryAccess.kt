package icu.oyasai.games.dice

import icu.oyasai.games.FakeItemStack
import icu.oyasai.games.concreteSubclass
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import java.lang.reflect.Proxy
import net.kyori.adventure.key.Key
import org.bukkit.Keyed
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.block.BlockType
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemType
import org.bukkit.potion.PotionEffectType

/** Supplies the registry entries used by unit tests without starting a Minecraft server. */
class DiceTestRegistryAccess : RegistryAccess {
  @Suppress("UNCHECKED_CAST", "OVERRIDE_DEPRECATION")
  override fun <T : Keyed> getRegistry(type: Class<T>): Registry<T> = registry(null) as Registry<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T : Keyed> getRegistry(key: RegistryKey<T>): Registry<T> =
      registry(
          when (key) {
            RegistryKey.BLOCK -> ::block
            RegistryKey.ITEM -> ::item
            RegistryKey.SOUND_EVENT -> ::sound
            RegistryKey.ATTRIBUTE -> ::attribute
            RegistryKey.ENCHANTMENT -> { _ ->
              concreteSubclass(Enchantment::class.java)
            }
            RegistryKey.MOB_EFFECT -> { _ ->
              concreteSubclass(PotionEffectType::class.java)
            }
            else -> null
          }
      )
          as Registry<T>

  private fun registry(create: ((Key) -> Any?)?): Registry<*> {
    val entries = mutableMapOf<String, Any?>()
    return proxy(Registry::class.java) { name, args ->
      check(create != null && name in listOf("get", "getOrThrow")) {
        "Unexpected registry method: $name"
      }
      val key = args!![0] as Key
      synchronized(entries) { entries.getOrPut(key.asString()) { create(key) } }
    }
  }

  /**
   * Constant names tell blocks from items, so `Material.isBlock` and `isItem` answer truthfully.
   */
  private val blockNames by lazy {
    BlockType::class.java.fields.map { it.name.lowercase() }.toSet()
  }
  private val itemNames by lazy { ItemType::class.java.fields.map { it.name.lowercase() }.toSet() }

  private fun block(key: Key): Any? =
      if (key.value() !in blockNames) null
      else
          proxy(BlockType.Typed::class.java) { name, _ ->
            when (name) {
              "isAir" -> key.value() in listOf("air", "cave_air", "void_air")
              else -> error("Unexpected block type method: $name")
            }
          }

  private fun item(key: Key): Any? =
      if (key.value() !in itemNames) null
      else
          proxy(ItemType.Typed::class.java) { name, args ->
            when (name) {
              "createItemStack" ->
                  FakeItemStack(
                      Material.valueOf(key.value().uppercase()),
                      args?.get(0) as? Int ?: 1,
                  )
              "getMaxDurability" -> 100.toShort()
              "getMaxStackSize" -> 64
              else -> error("Unexpected item type method: $name")
            }
          }

  private val soundKeys by lazy {
    Sound::class.java.fields.map { it.name.lowercase().replace('_', '.') }.toSet()
  }

  /** Field names and keys differ only in separators, which is enough to reject unknown sounds. */
  private fun sound(key: Key): Any? =
      if (key.value().replace('_', '.') !in soundKeys) null
      else
          proxy(Sound::class.java) { name, _ ->
            when (name) {
              "getKey",
              "key" -> NamespacedKey(key.namespace(), key.value())
              "toString" -> key.asString()
              "hashCode" -> key.hashCode()
              else -> error("Unexpected sound method: $name")
            }
          }

  private fun attribute(key: Key): Any =
      proxy(Attribute::class.java) { name, _ ->
        when (name) {
          "toString" -> key.asString()
          "hashCode" -> key.hashCode()
          else -> error("Unexpected attribute method: $name")
        }
      }

  private fun <T> proxy(type: Class<T>, call: (String, Array<Any?>?) -> Any?): T =
      type.cast(
          Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, args ->
            if (method.name == "equals") self === args[0] else call(method.name, args)
          }
      )
}
