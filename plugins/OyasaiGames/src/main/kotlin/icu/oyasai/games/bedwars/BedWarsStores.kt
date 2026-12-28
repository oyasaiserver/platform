package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import java.io.File
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.event.player.*
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType

internal class BedWarsStores(
    private val plugin: OyasaiGamesPlugin,
    private val folder: File,
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val worldObjects: BedWarsWorld,
    private val arenaEvents: BedWarsArenaEvents,
    private val guarded: (BwMatch, () -> Unit) -> Unit,
) {
  private val files
    get() = currentFiles()

  private val catalogs = linkedMapOf<String, BedWarsShopCatalog>()
  private val teamShop = BedWarsTeamShop(members, currentFiles, ::catalog)

  fun clearCatalogs() = catalogs.clear()

  fun catalog(name: String) =
      catalogs.getOrPut(name) {
        check(name.matches(Regex("[A-Za-z0-9_-]+\\.yml")))
        val source = File(folder, name)
        check(source.isFile) { "Shop file is unavailable" }
        BedWarsShopCatalog.load(source) { plugin.logger.warning(it) }
      }

  fun openShop(
      player: Player,
      upgrades: Boolean,
      name: String = if (upgrades) "upgradeShop.yml" else "shop.yml",
  ) = teamShop.openShop(player, upgrades, name)

  fun traps(match: BwMatch) = teamShop.traps(match)

  fun spawnStores(match: BwMatch) {
    val specials =
        BedWarsSpecials(
            plugin,
            { id ->
              val teamName =
                  members[id]?.takeIf { it.match === match }?.team?.takeIf { it.isNotEmpty() }
                      ?: match.roster[id]
              teamName?.let { team(match, it).color }
            },
            { player ->
              members[player.uniqueId]
                  ?.let { member ->
                    match.members.values
                        .filter { !it.spectator && it.team != member.team && it.respawnAt == 0.0 }
                        .map { it.player }
                  }
                  .orEmpty()
            },
            { player, loc, material -> arenaEvents.placeSpecial(player, loc, material) },
            { player ->
              members[player.uniqueId]?.let { it.match === match && combatReady(it) } == true
            },
            files.config.getConfigurationSection("specials"),
            { entity, owner -> worldObjects.own(match, entity, Bukkit.getPlayer(owner)) },
            { _, loc -> match.config.contains(loc) && !arenaEvents.protectedArea(match, loc) },
            { error -> guarded(match) { throw error } },
            { id ->
              val teamName =
                  members[id]?.takeIf { it.match === match }?.team?.takeIf { it.isNotEmpty() }
                      ?: match.roster[id]
              teamName?.let { teamColor(match, it) } ?: "§f"
            },
            { dyeColor ->
              val teamName = match.config.teams.firstOrNull { it.color == dyeColor }?.name
              if (teamName == null) emptyList()
              else
                  match.members.values
                      .filter { combatReady(it) && it.team != teamName }
                      .map { it.player }
            },
            { match.phase == BwPhase.RUNNING },
            { _, location, material ->
              if (
                  match.phase != BwPhase.RUNNING ||
                      !match.config.contains(location) ||
                      arenaEvents.protectedArea(match, location) ||
                      (material == Material.AIR && key(location.block) !in match.placed)
              )
                  false
              else {
                match.terrain.beforeChange(location.block)
                location.block.setType(material, false)
                if (material == Material.AIR) match.placed.remove(key(location.block))
                else match.placed.add(key(location.block))
                true
              }
            },
            { dyeColor, message ->
              val teamName = match.config.teams.firstOrNull { it.color == dyeColor }?.name
              if (teamName != null) {
                match.members.values
                    .filter { it.team == teamName }
                    .forEach { it.player.sendMessage(message) }
              }
            },
        )
    match.specials = specials
    plugin.server.pluginManager.registerEvents(specials, plugin)
    match.shop =
        BedWarsShop(plugin, specials, File(folder, "SBA/quickbuy")).also {
          plugin.server.pluginManager.registerEvents(it, plugin)
        }
    for (store in match.config.stores) {
      val storeLoc = store.point.location()
      val villager = storeLoc.world!!.spawn(storeLoc, Villager::class.java)
      villager.setRotation(storeLoc.yaw, storeLoc.pitch)
      villager.setAdult()
      villager.setAI(false)
      villager.setAware(false)
      villager.removeWhenFarAway = false
      villager.isInvulnerable = true
      villager.isSilent = true
      villager.isCollidable = false
      val npc =
          files.sba.getBoolean("npc.enabled", true) &&
              files.sba.getBoolean("replace-stores-with-npc", true)
      val label = if (store.shop == "upgradeShop.yml") "upgrade-shop" else "normal-shop"
      val storeName =
          (if (npc)
                  files.sba.getStringList("shop.$label.entity-name").joinToString(" ").ifBlank {
                    if (store.shop == "upgradeShop.yml") "TEAM UPGRADES" else "ITEM SHOP"
                  }
              else store.name)
              .replace('&', '§')
      villager.customName(LegacyComponentSerializer.legacySection().deserialize(storeName))
      villager.isCustomNameVisible = true
      villager.persistentDataContainer.set(
          NamespacedKey(plugin, "bedwars_shop"),
          PersistentDataType.STRING,
          store.shop,
      )
      worldObjects.own(match, villager)
    }
  }

  fun entityInteract(event: PlayerInteractEntityEvent) {
    val p = members[event.player.uniqueId]
    if (p == null) {
      if (
          event.rightClicked.persistentDataContainer.has(
              worldObjects.entityKey,
              PersistentDataType.STRING,
          )
      )
          event.isCancelled = true
      return
    }
    val store =
        event.rightClicked.persistentDataContainer.get(
            NamespacedKey(plugin, "bedwars_shop"),
            PersistentDataType.STRING,
        )
    if (store != null) {
      event.isCancelled = true
      if (
          event.hand != EquipmentSlot.HAND ||
              !combatReady(p) ||
              event.rightClicked.persistentDataContainer.get(
                  worldObjects.entityKey,
                  PersistentDataType.STRING,
              ) != p.match.id
      )
          return
      guarded(p.match) {
        check(
            event.rightClicked.persistentDataContainer.get(
                worldObjects.entityKey,
                PersistentDataType.STRING,
            ) == p.match.id
        )
        openShop(event.player, store == "upgradeShop.yml", store)
      }
    } else event.isCancelled = true
  }
}
