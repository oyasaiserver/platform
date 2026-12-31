package icu.oyasai.games.weapons

import java.io.File
import java.util.UUID
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.block.Sign
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.*
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.*
import org.bukkit.event.vehicle.VehicleDamageEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

/** Device ownership is stored on entities/items; placed heads use a runtime-only journal. */
internal class WeaponDevices(
    internal val plugin: JavaPlugin,
    internal val catalog: WeaponCatalog,
    internal val effects: WeaponEffects,
    internal val schedule: (Long, () -> Unit) -> Unit,
) : Listener {
  internal val ownerKey = NamespacedKey(plugin, "device_owner")
  internal val deviceKey = NamespacedKey(plugin, "device_weapon")
  internal val remoteKey = NamespacedKey(plugin, "remote_nonce")
  internal val bombKey = NamespacedKey(plugin, "item_bomb")
  internal val sessionKey = NamespacedKey(plugin, "device_session")
  internal val sessions = mutableMapOf<UUID, String>()
  internal val file = File(plugin.dataFolder, "weapons-devices.yml")
  internal val journal = YamlConfiguration().apply { if (file.exists()) load(file) }

  internal data class Remote(
      val weapon: String,
      val owner: UUID,
      val location: Location,
      val nonce: String = UUID.randomUUID().toString(),
  )

  internal val remotes = mutableListOf<Remote>()
  internal val pendingRemote = mutableMapOf<Pair<UUID, String>, Int>()

  internal data class Bomb(val weapon: String, val owner: UUID, var location: Location)

  internal val bombs = mutableMapOf<UUID, Bomb>()
  internal val dormant = mutableListOf<Map<String, Any>>()
  internal var open = true

  init {
    restoreRemotes()
    removeBombs()
    poll()
  }

  @EventHandler
  fun worldLoaded(event: org.bukkit.event.world.WorldLoadEvent) {
    awakenRemotes(event.world)
  }

  internal fun disabled(world: org.bukkit.World): Boolean =
      world.name in catalog.general.getStringList("Disabled_Worlds")

  internal fun info(w: WeaponDefinition) =
      DeviceInfo.parse(w.s("Explosive_Devices.Device_Type"), w.s("Explosive_Devices.Device_Info"))

  internal fun mark(entity: Entity, w: WeaponDefinition, owner: Player) {
    entity.persistentDataContainer.set(
        ownerKey,
        PersistentDataType.STRING,
        owner.uniqueId.toString(),
    )
    entity.persistentDataContainer.set(deviceKey, PersistentDataType.STRING, w.id)
  }

  internal fun trigger(
      w: WeaponDefinition,
      ownerId: UUID,
      location: Location,
      victim: LivingEntity? = null,
  ): Boolean {
    if (disabled(location.world)) return false
    val owner = Bukkit.getPlayer(ownerId)
    effects.sounds(w.s("Explosive_Devices.Sounds_Trigger"), location)
    if (owner != null) {
      effects.sounds(w.s("Explosive_Devices.Sounds_Alert_Placer"), owner.location)
      fun message(path: String): String =
          color(w.s(path).replace("<shooter>", owner.name).replace("<victim>", victim?.name ?: ""))
      if (w.s("Explosive_Devices.Message_Trigger_Placer").isNotEmpty())
          owner.sendMessage(message("Explosive_Devices.Message_Trigger_Placer"))
      if (victim is Player && w.s("Explosive_Devices.Message_Trigger_Victim").isNotEmpty())
          victim.sendMessage(message("Explosive_Devices.Message_Trigger_Victim"))
    }
    effects.impactDevice(w, ownerId, location)
    return true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun interact(event: PlayerInteractEvent) {
    if (disabled(event.player.world)) return
    if (
        event.hand != EquipmentSlot.HAND ||
            event.useItemInHand() == org.bukkit.event.Event.Result.DENY
    )
        return
    val sign = event.clickedBlock?.state as? Sign
    if (event.action == Action.RIGHT_CLICK_BLOCK && sign != null) {
      val id = shopId(sign)
      val w = catalog.definitions.values.singleOrNull { it.soldAt(id) }
      if (w != null) {
        event.isCancelled = true
        buy(event.player, w)
        return
      }
    }
    val item = event.item ?: return
    val w = catalog.identify(item) ?: return
    if (!w.b("Explosive_Devices.Enable")) return
    val left = event.action == Action.LEFT_CLICK_AIR || event.action == Action.LEFT_CLICK_BLOCK
    val right = event.action == Action.RIGHT_CLICK_AIR || event.action == Action.RIGHT_CLICK_BLOCK
    if (!left && !right) return
    val info = info(w)
    when (info.type) {
      "trap" -> if (left) armTrap(event, item, w)
      "landmine" -> if (right) event.clickedBlock?.let { placeMine(event, it, item, w, info) }
      // Right-click placement proceeds through BlockPlaceEvent so protection plugins can veto it.
      "remote" ->
          if (left) {
            event.isCancelled = true
            detonateRemotes(event.player, w)
          }
      "itembomb" -> {
        event.isCancelled = true
        useItemBomb(event.player, item, w, info, detonate = left)
      }
    }
  }

  internal fun deployed(w: WeaponDefinition, player: Player, item: ItemStack) {
    effects.sounds(w.s("Explosive_Devices.Sounds_Deploy"), player.location)
    if (w.b("Extras.One_Time_Use")) {
      item.amount -= 1
      player.inventory.setItemInMainHand(item)
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun place(event: BlockPlaceEvent) {
    val w = catalog.identify(event.itemInHand) ?: return
    if (!w.b("Explosive_Devices.Enable") || info(w).type != "remote") return
    if (disabled(event.block.world)) {
      event.isCancelled = true
      return
    }
    placeRemote(event, w)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun breakBlock(event: BlockBreakEvent) {
    val signId = (event.block.state as? Sign)?.let(::shopId)
    if (
        signId != null &&
            catalog.definitions.values.any { it.soldAt(signId) } &&
            (event.player.gameMode != GameMode.CREATIVE ||
                !event.player.hasPermission("oyasaigames.weapons.admin"))
    ) {
      event.isCancelled = true
      return
    }
    breakRemote(event)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun mineDamage(event: VehicleDamageEvent) {
    if (disabled(event.vehicle.world) || !event.vehicle.persistentDataContainer.has(deviceKey))
        return
    event.damage = 0.0
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun mineDamageAccepted(event: VehicleDamageEvent) {
    if (disabled(event.vehicle.world)) return
    val (w, owner) = mine(event.vehicle) ?: return
    if (trigger(w, owner, event.vehicle.location, event.attacker as? LivingEntity))
        removeMine(event.vehicle)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun pickup(event: EntityPickupItemEvent) {
    val item = event.item.itemStack
    if (trap(item, event.item.location, 1, event.entity)) {
      event.isCancelled = true
      if (item.amount == 0) event.item.remove() else event.item.itemStack = item
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun chest(event: InventoryOpenEvent) {
    val location = event.inventory.location ?: return
    for (slot in 0 until event.inventory.size) {
      val item = event.inventory.getItem(slot) ?: continue
      if (trap(item, location, 0, event.player as? LivingEntity)) {
        event.isCancelled = true
        event.inventory.setItem(slot, item)
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun dispense(event: BlockDispenseEvent) {
    if (trap(event.item, event.block.location, 2)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun plate(event: PlayerInteractEvent) {
    val block = event.clickedBlock ?: return
    if (event.action != Action.PHYSICAL || !block.type.name.endsWith("PRESSURE_PLATE")) return
    pressurePlate(block, event.player)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun mobPlate(event: EntityInteractEvent) {
    if (event.block.type.name.endsWith("PRESSURE_PLATE"))
        pressurePlate(event.block, event.entity as? LivingEntity)
  }

  @EventHandler(ignoreCancelled = true)
  fun despawn(event: ItemDespawnEvent) {
    val w = catalog.identify(event.entity.itemStack) ?: return
    if (
        w.b("Explosive_Devices.Enable") &&
            w.s("Explosive_Devices.Device_Type") == "trap" &&
            owned(event.entity.itemStack) != null &&
            info(w).flags[4]
    )
        event.isCancelled = true
  }

  @EventHandler
  fun entitiesUnloaded(event: org.bukkit.event.world.EntitiesUnloadEvent) {
    event.entities.forEach { entity -> bombs[entity.uniqueId]?.location = entity.location.clone() }
  }

  @EventHandler
  fun entitiesLoaded(event: org.bukkit.event.world.EntitiesLoadEvent) {
    removeStaleBombs(event.entities)
  }

  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    sessions.remove(event.player.uniqueId)
    removeBombs(event.player.uniqueId)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun shield(event: EntityDamageByEntityEvent) {
    blockWithShield(event)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun sign(event: SignChangeEvent) {
    val line0 = event.line(0)?.let { PlainTextComponentSerializer.plainText().serialize(it) } ?: ""
    val id = DeviceInfo.signId(line0) ?: return
    if (catalog.definitions.values.none { it.soldAt(id) }) return
    if (disabled(event.block.world) || !event.player.hasPermission("oyasaigames.weapons.admin"))
        event.isCancelled = true
  }

  fun close() {
    open = false
    removeBombs()
    save()
  }
}
