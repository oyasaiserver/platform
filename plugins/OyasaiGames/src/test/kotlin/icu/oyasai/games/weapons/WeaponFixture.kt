package icu.oyasai.games.weapons

import icu.oyasai.games.FakeItemStack
import icu.oyasai.games.FakePlayer
import icu.oyasai.games.FakeServer
import java.io.File
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/** The runtime wiring of `WeaponsModule` on a [FakeServer], with weapons defined inline. */
internal class WeaponFixture(val server: FakeServer, vararg definitions: WeaponDefinition) {
  val catalog =
      WeaponCatalog(server.plugin).also { catalog ->
        WeaponCatalog::class
            .java
            .getDeclaredField("definitions")
            .apply { isAccessible = true }
            .set(catalog, definitions.associateBy { it.id.lowercase() })
      }
  val schedule = { delay: Long, action: () -> Unit ->
    if (delay <= 0) action() else server.later(delay, action)
  }
  val effects = WeaponEffects(server.plugin, schedule)

  fun devices() = WeaponDevices(server.plugin, catalog, effects, schedule)

  fun item(w: WeaponDefinition, amount: Int = 1): ItemStack =
      FakeItemStack(w.material, amount).apply {
        val meta = itemMeta
        meta.persistentDataContainer.set(catalog.key, PersistentDataType.STRING, w.id.lowercase())
        itemMeta = meta
      }

  fun click(player: FakePlayer, action: Action, item: ItemStack): PlayerInteractEvent {
    player.inventory.slots[0] = item
    return PlayerInteractEvent(
        player.player,
        action,
        item,
        null,
        org.bukkit.block.BlockFace.UP,
        EquipmentSlot.HAND,
    )
  }

  /** Keys of every sound played so far, in order. */
  fun sounds() = server.world.called("playSound").map { (it[1] as Sound).key.key }
}

internal fun weapon(id: String, material: Material, vararg values: Pair<String, Any>) =
    WeaponDefinition(
        id,
        YamlConfiguration().apply { values.forEach { (path, value) -> set(path, value) } },
        material,
    )

internal fun dataFile(folder: File) = File(folder, "weapons-devices.yml")

/** `name event priority ignoreCancelled` for each handler a listener declares. */
internal fun handlers(type: Class<out Listener>): List<String> =
    type.declaredMethods
        .mapNotNull { method ->
          val handler = method.getAnnotation(EventHandler::class.java) ?: return@mapNotNull null
          val priority: EventPriority = handler.priority
          "${method.name} ${method.parameterTypes.single().simpleName} $priority " +
              handler.ignoreCancelled
        }
        .sorted()
