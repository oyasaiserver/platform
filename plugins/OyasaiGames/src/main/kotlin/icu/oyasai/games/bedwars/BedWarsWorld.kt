package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType

internal class BedWarsWorld(
    private val plugin: OyasaiGamesPlugin,
    private val currentFiles: () -> BedWarsFiles,
) {
  private val files
    get() = currentFiles()

  val entityKey = NamespacedKey(plugin, "bedwars_match")
  val ownerKey = NamespacedKey(plugin, "bedwars_owner")
  val splitterKey = NamespacedKey(plugin, "bedwars_splitter")

  fun own(match: BwMatch, entity: Entity, owner: Player? = null) {
    entity.isPersistent = false
    entity.persistentDataContainer.set(entityKey, PersistentDataType.STRING, match.id)
    if (owner != null)
        entity.persistentDataContainer.set(
            ownerKey,
            PersistentDataType.STRING,
            owner.uniqueId.toString(),
        )
    match.entities.add(entity.uniqueId)
  }

  fun drop(
      match: BwMatch,
      location: Location,
      item: ItemStack,
      splittable: Boolean = false,
  ) {
    val entity = location.world!!.dropItem(location, item)
    entity.velocity = org.bukkit.util.Vector(0, 0, 0)
    own(match, entity)
    val allowed =
        files.sba.getStringList("generator-splitter.allowed-materials").ifEmpty {
          listOf("IRON_INGOT", "GOLD_INGOT")
        }
    if (splittable && item.type.name in allowed)
        entity.persistentDataContainer.set(splitterKey, PersistentDataType.BYTE, 1.toByte())
  }

  fun cleanupEntities(match: BwMatch) {
    // Tagged resources/NPCs must never survive a crashed match and leak into normal play.
    Bukkit.getWorld(match.config.world)
        ?.entities
        ?.filter {
          it.persistentDataContainer.has(entityKey, PersistentDataType.STRING) &&
              (it.uniqueId in match.entities || match.config.contains(it.location))
        }
        ?.forEach { it.remove() }
    match.entities.forEach { Bukkit.getEntity(it)?.remove() }
    match.entities.clear()
  }

  fun removeEnderPearls(match: BwMatch, player: Player) {
    val playerId = player.uniqueId.toString()
    match.entities.toList().forEach { entityId ->
      val entity = Bukkit.getEntity(entityId)
      if (
          entity is EnderPearl &&
              ((entity.shooter as? Player)?.uniqueId == player.uniqueId ||
                  entity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) ==
                      playerId)
      ) {
        entity.remove()
        match.entities.remove(entityId)
      }
    }
    listOfNotNull(player.world, Bukkit.getWorld(match.config.world))
        .distinct()
        .flatMap { it.getEntitiesByClass(EnderPearl::class.java) }
        .filter {
          (it.shooter as? Player)?.uniqueId == player.uniqueId ||
              it.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) == playerId
        }
        .forEach {
          it.remove()
          match.entities.remove(it.uniqueId)
        }
  }

  fun acquireTickets(match: BwMatch) {
    val world = Bukkit.getWorld(match.config.world) ?: error("Arena world unavailable")
    if (!files.config.getBoolean("use-chunk-tickets-if-available", true)) return
    val x1 =
        minOf(
            kotlin.math.floor(match.config.pos1.x).toInt(),
            kotlin.math.floor(match.config.pos2.x).toInt(),
        ) shr 4
    val x2 =
        maxOf(
            kotlin.math.floor(match.config.pos1.x).toInt(),
            kotlin.math.floor(match.config.pos2.x).toInt(),
        ) shr 4
    val z1 =
        minOf(
            kotlin.math.floor(match.config.pos1.z).toInt(),
            kotlin.math.floor(match.config.pos2.z).toInt(),
        ) shr 4
    val z2 =
        maxOf(
            kotlin.math.floor(match.config.pos1.z).toInt(),
            kotlin.math.floor(match.config.pos2.z).toInt(),
        ) shr 4
    require((x2 - x1 + 1).toLong() * (z2 - z1 + 1) <= 1024) { "Arena too large for chunk tickets" }
    for (x in x1..x2) for (z in z1..z2) {
      world.addPluginChunkTicket(x, z, plugin)
      match.tickets.add(x to z)
    }
  }

  fun releaseTickets(match: BwMatch) {
    Bukkit.getWorld(match.config.world)?.let { world ->
      match.tickets.forEach { world.removePluginChunkTicket(it.first, it.second, plugin) }
    }
    match.tickets.clear()
  }
}
