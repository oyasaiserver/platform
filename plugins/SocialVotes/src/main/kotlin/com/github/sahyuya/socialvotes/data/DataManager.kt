package com.github.sahyuya.socialvotes.data

import com.github.sahyuya.socialvotes.SocialVotes
import com.github.sahyuya.socialvotes.util.SignDisplayUtil.SVLOGO
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFileAttributeView
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Sign
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

class DataManager(private val plugin: Plugin) {

  private val dataFile = File(plugin.dataFolder, "data.yml")
  private val yaml = YamlConfiguration()

  // ============================================
  // In-memory structures
  // ============================================

  private val signs = mutableMapOf<Int, SVSign>()
  val signById: Map<Int, SVSign> = java.util.Collections.unmodifiableMap(signs)

  private data class Position(val world: String, val x: Int, val y: Int, val z: Int)

  private fun SVSign.position() = Position(world, x, y, z)

  private val positions = mutableMapOf<Position, MutableSet<Int>>()

  internal fun indexSign(sign: SVSign) {
    signs.put(sign.id, sign)?.let { unindex(it) }
    positions.getOrPut(sign.position()) { linkedSetOf() }.add(sign.id)
  }

  private fun unindex(sign: SVSign) {
    val key = sign.position()
    positions[key]?.let { ids ->
      ids.remove(sign.id)
      if (ids.isEmpty()) positions.remove(key)
    }
  }

  internal fun registered(world: String, x: Int, y: Int, z: Int) =
      Position(world, x, y, z) in positions

  private val locations = mutableMapOf<Location, Int>()
  val locationToId: Map<Location, Int> = java.util.Collections.unmodifiableMap(locations)
  val groupByName: MutableMap<String, SVGroup> = mutableMapOf()

  // groupName -> (uuid -> count)
  val playerVotes: MutableMap<String, MutableMap<UUID, Int>> = mutableMapOf()

  // signId -> (uuid -> count)
  val playerVotesPerSign: MutableMap<Int, MutableMap<UUID, Int>> = mutableMapOf()

  init {
    if (!plugin.dataFolder.exists()) plugin.dataFolder.mkdirs()
  }

  // ============================================
  // Load
  // ============================================

  fun load() {
    if (!dataFile.exists()) {
      save()
      return
    }

    yaml.load(dataFile)

    // -------- Signs --------
    val sSec = yaml.getConfigurationSection("signs")
    sSec?.getKeys(false)?.forEach { idStr ->
      val sec = sSec.getConfigurationSection(idStr) ?: return@forEach
      val id = idStr.toIntOrNull() ?: return@forEach
      val creators =
          sec.getStringList("creators")
              .mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
              .toMutableSet()

      // 最低1人保証（安全策）
      if (creators.isEmpty()) {
        plugin.logger.warning("Sign $id has no valid creators.")
      }

      val sign =
          SVSign(
              id = id,
              world = sec.getString("world", "")!!,
              x = sec.getInt("x"),
              y = sec.getInt("y"),
              z = sec.getInt("z"),
              name = sec.getString("name", "SVSign")!!,
              creators = creators,
              creatorDisplayName = sec.getString("creatorDisplayName"),
              votes = sec.getInt("votes", 0),
              showVotes = sec.getBoolean("showVotes", true),
              group = sec.getString("group", null),
              maxVotesPerSign = sec.getInt("maxVotesPerSign", 1),
              createdAt = sec.getLong("createdAt", System.currentTimeMillis()),
          )

      indexSign(sign)

      // === Location Map へ登録 ===
      val world = Bukkit.getWorld(sign.world)
      if (world != null) {
        val loc = Location(world, sign.x.toDouble(), sign.y.toDouble(), sign.z.toDouble())
        locations[loc] = id
      }
    }

    // -------- Groups --------
    val gSec = yaml.getConfigurationSection("groups")
    gSec?.getKeys(false)?.forEach { name ->
      val sec = gSec.getConfigurationSection(name) ?: return@forEach
      val ownerStr = sec.getString("owner") ?: return@forEach
      val owner = runCatching { UUID.fromString(ownerStr) }.getOrNull() ?: return@forEach
      val group =
          SVGroup(
              name = name,
              signIds = sec.getIntegerList("signIds").toMutableList(),
              owner = owner,
              maxVotesPerPlayer = sec.getInt("maxVotesPerPlayer", 1),
              showVotesGroup = sec.getBoolean("showVotesGroup", true),
              sortMode = sec.getString("sortMode", "id")!!,
              startTime = sec.getLong("startTime").takeIf { it >= 0 },
              endTime = sec.getLong("endTime").takeIf { it >= 0 },
          )
      groupByName[name] = group
    }

    // -------- playerVotes --------
    val pvSec = yaml.getConfigurationSection("playerVotes")
    pvSec?.getKeys(false)?.forEach { group ->
      val map = mutableMapOf<UUID, Int>()
      val sub = pvSec.getConfigurationSection(group) ?: return@forEach
      sub.getKeys(false).forEach { uuidStr ->
        val uuid = runCatching { UUID.fromString(uuidStr) }.getOrNull() ?: return@forEach
        map[uuid] = sub.getInt(uuidStr)
      }
      playerVotes[group] = map
    }

    // -------- playerVotesPerSign --------
    val ppsSec = yaml.getConfigurationSection("playerVotesPerSign")
    ppsSec?.getKeys(false)?.forEach { idStr ->
      val id = idStr.toIntOrNull() ?: return@forEach
      val map = mutableMapOf<UUID, Int>()
      val sub = ppsSec.getConfigurationSection(idStr) ?: return@forEach
      sub.getKeys(false).forEach { uuidStr ->
        val uuid = runCatching { UUID.fromString(uuidStr) }.getOrNull() ?: return@forEach
        map[uuid] = sub.getInt(uuidStr)
      }
      playerVotesPerSign[id] = map
    }
  }

  // ============================================
  // Save
  // ============================================

  // Only the main thread submits. Each snapshot supersedes everything still waiting.
  private val writer =
      ThreadPoolExecutor(
          1,
          1,
          0,
          TimeUnit.MILLISECONDS,
          ArrayBlockingQueue(1),
          java.util.concurrent.ThreadFactory { Thread(it, "SocialVotes-save") },
          ThreadPoolExecutor.DiscardOldestPolicy(),
      )
  private val logger = plugin.logger

  fun save() {
    check(!writer.isShutdown)
    val snapshot =
        Snapshot(
            signs.mapValues { (_, s) -> s.copy(creators = s.creators.toMutableSet()) },
            groupByName.mapValues { (_, g) -> g.copy(signIds = g.signIds.toMutableList()) },
            playerVotes.mapValues { it.value.toMap() },
            playerVotesPerSign.mapValues { it.value.toMap() },
        )
    writer.execute {
      try {
        snapshot.write(yaml, dataFile)
      } catch (e: Exception) {
        logger.log(Level.SEVERE, "Failed to save $dataFile", e)
      }
    }
  }

  fun saveAndClose() {
    try {
      save()
    } finally {
      writer.shutdown()
      var interrupted = false
      while (!writer.isTerminated) {
        try {
          writer.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
        } catch (_: InterruptedException) {
          interrupted = true
        }
      }
      if (interrupted) Thread.currentThread().interrupt()
    }
  }

  private class Snapshot(
      val signById: Map<Int, SVSign>,
      val groupByName: Map<String, SVGroup>,
      val playerVotes: Map<String, Map<UUID, Int>>,
      val playerVotesPerSign: Map<Int, Map<UUID, Int>>,
  ) {
    fun write(yaml: YamlConfiguration, dataFile: File) {
      yaml.set("signs", null)
      yaml.set("groups", null)
      yaml.set("playerVotes", null)
      yaml.set("playerVotesPerSign", null)

      // signs
      signById.forEach { (id, s) ->
        val p = "signs.$id"
        yaml.set("$p.world", s.world)
        yaml.set("$p.x", s.x)
        yaml.set("$p.y", s.y)
        yaml.set("$p.z", s.z)
        yaml.set("$p.name", s.name)
        yaml.set("$p.creators", s.creators.map { it.toString() })
        yaml.set("$p.creatorDisplayName", s.creatorDisplayName)
        yaml.set("$p.votes", s.votes)
        yaml.set("$p.showVotes", s.showVotes)
        yaml.set("$p.group", s.group)
        yaml.set("$p.maxVotesPerSign", s.maxVotesPerSign)
        yaml.set("$p.createdAt", s.createdAt)
      }

      // groups
      groupByName.forEach { (name, g) ->
        val p = "groups.$name"
        yaml.set("$p.signIds", g.signIds)
        yaml.set("$p.owner", g.owner.toString())
        yaml.set("$p.maxVotesPerPlayer", g.maxVotesPerPlayer)
        yaml.set("$p.showVotesGroup", g.showVotesGroup)
        yaml.set("$p.sortMode", g.sortMode)
        yaml.set("$p.startTime", g.startTime ?: -1)
        yaml.set("$p.endTime", g.endTime ?: -1)
      }

      // playerVotes
      playerVotes.forEach { (group, map) ->
        val p = "playerVotes.$group"
        map.forEach { (uuid, count) -> yaml.set("$p.$uuid", count) }
      }

      // playerVotesPerSign
      playerVotesPerSign.forEach { (signId, map) ->
        val p = "playerVotesPerSign.$signId"
        map.forEach { (uuid, count) -> yaml.set("$p.$uuid", count) }
      }

      // Follow a symlink and keep the mode, as writing the file in place did.
      val exists = dataFile.exists()
      val target = dataFile.toPath().let { if (exists) it.toRealPath() else it }
      // createTempFile would leave data.yml owner-only. The single writer can reuse one name.
      val tmp = target.resolveSibling("${target.fileName}.tmp")
      try {
        yaml.save(tmp.toFile())
        if (exists) {
          Files.getFileAttributeView(target, PosixFileAttributeView::class.java)?.let {
            Files.setPosixFilePermissions(tmp, it.readAttributes().permissions())
          }
        }
        Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
      } finally {
        Files.deleteIfExists(tmp)
      }
    }
  }

  // ============================================
  // ID Allocation
  // ============================================

  @Synchronized
  fun nextId(): Int {
    if (signById.isEmpty()) return 1
    val used = signById.keys.sorted()
    var expect = 1
    for (u in used) {
      if (u != expect) return expect
      expect++
    }
    return expect
  }

  // ============================================
  // Sign Operations
  // ============================================

  fun registerSign(loc: Location, name: String, creators: UUID): SVSign {
    val id = nextId()
    val sign =
        SVSign(
            id = id,
            world = loc.world!!.name,
            x = loc.blockX,
            y = loc.blockY,
            z = loc.blockZ,
            name = name,
            creators = mutableSetOf(creators),
        )

    indexSign(sign)
    locations[
        Location(loc.world, loc.blockX.toDouble(), loc.blockY.toDouble(), loc.blockZ.toDouble())] =
        id

    val state = loc.block.state as? Sign
    if (state != null) {
      writeSignIdToBlock(state, id)
    }

    save()
    return sign
  }

  fun removeSignById(id: Int) {
    val sign = signById[id] ?: return
    // ===== ワールド上の看板ブロックを削除 =====
    val world = Bukkit.getWorld(sign.world)
    if (world != null) {
      val block = world.getBlockAt(sign.x, sign.y, sign.z)
      if (block.type != Material.AIR) {
        block.type = Material.AIR
      }
    }
    // ===== locationToId から削除 =====
    locations.values.removeIf { it == id }
    // ===== グループ紐付け解除 =====
    val oldGroup = sign.group
    oldGroup?.let { gName -> groupByName[gName]?.signIds?.remove(id) }
    // ===== 投票データ削除 =====
    playerVotesPerSign.remove(id)
    // ===== メインデータ削除 =====
    unindex(sign)
    signs.remove(id)
    oldGroup?.let { recalculateGroupPlayerVotes(it) }
    save()
  }

  fun recalculateGroupPlayerVotes(groupName: String) {
    val group = groupByName[groupName] ?: return
    val totals = mutableMapOf<UUID, Int>()
    for (sid in group.signIds) {
      val perSign = playerVotesPerSign[sid] ?: continue
      for ((uuid, count) in perSign) {
        if (count > 0) {
          totals[uuid] = (totals[uuid] ?: 0) + count
        }
      }
    }
    val existing = playerVotes[groupName]
    if (existing != null) {
      for (uuid in existing.keys) {
        totals.putIfAbsent(uuid, 0)
      }
    }
    playerVotes[groupName] = totals
  }

  fun updateSignLocation(id: Int, newLoc: Location) {
    val sign = signById[id] ?: return

    // 古い Location を除去
    locations.values.removeIf { it == id }

    unindex(sign)
    // 新位置へ更新
    sign.world = newLoc.world!!.name
    sign.x = newLoc.blockX
    sign.y = newLoc.blockY
    sign.z = newLoc.blockZ

    positions.getOrPut(sign.position()) { linkedSetOf() }.add(id)
    locations[newLoc] = id

    save()
  }

  fun getSignAt(loc: Location): SVSign? {
    val id = locations[loc]
    if (id != null) return signById[id]
    val worldName = loc.world?.name ?: return null
    val found =
        positions[Position(worldName, loc.blockX, loc.blockY, loc.blockZ)]?.let { ids ->
          // Overlapping signs resolve in registration order.
          if (ids.size == 1) signs[ids.first()] else signs.values.firstOrNull { it.id in ids }
        } ?: return null
    locations[Location(loc.world, found.x.toDouble(), found.y.toDouble(), found.z.toDouble())] =
        found.id
    return found
  }

  fun writeSignIdToBlock(sign: Sign, id: Int) {
    sign.persistentDataContainer.set(SocialVotes.SV_SIGN_ID_KEY, PersistentDataType.INTEGER, id)
    sign.update(true)
  }

  fun readSignIdFromBlock(sign: Sign): Int? {
    return sign.persistentDataContainer.get(SocialVotes.SV_SIGN_ID_KEY, PersistentDataType.INTEGER)
  }

  fun notifyIfAutoDelete(groupName: String) {
    val dm = SocialVotes.dataManager
    val group = dm.groupByName[groupName] ?: return
    if (group.signIds.isNotEmpty()) return
    dm.groupByName.remove(groupName)
    playerVotes.remove(groupName)
    dm.save()
    val message = SVLOGO + "§eグループ§6${group.name}§eは所属SV看板がなくなったため自動削除されました。"
    val targets = mutableSetOf<Player>()
    Bukkit.getOnlinePlayers().filter { it.isOp }.forEach { targets.add(it) }
    Bukkit.getPlayer(group.owner)?.let { targets.add(it) }
    targets.forEach { it.sendMessage(message) }
  }
}
