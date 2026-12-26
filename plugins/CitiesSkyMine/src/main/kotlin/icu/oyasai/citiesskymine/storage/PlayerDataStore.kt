package icu.oyasai.citiesskymine.storage

import icu.oyasai.citiesskymine.Main
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFileAttributes
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player

class PlayerDataStore(plugin: Main) {

  private val folder = File(plugin.dataFolder, "player-data")
  private val cache = mutableMapOf<UUID, YamlConfiguration>()
  private val logger = plugin.logger
  private val writer = Executors.newSingleThreadExecutor { Thread(it, "CitiesSkyMine-YAML") }
  // Only the main thread touches the cache, dirty set and outstanding futures.
  private val dirty = mutableSetOf<UUID>()
  private val unreadable = mutableSetOf<UUID>()
  private val pending = mutableMapOf<UUID, CompletableFuture<Boolean>>()

  fun getString(player: Player, path: String): String? = data(player).getString(path)

  fun getString(playerId: UUID, path: String): String? = data(playerId).getString(path)

  fun getInt(player: Player, path: String): Int? =
      if (data(player).isInt(path)) data(player).getInt(path) else null

  fun getDouble(player: Player, path: String): Double? =
      if (data(player).isDouble(path) || data(player).isInt(path)) data(player).getDouble(path)
      else null

  fun getBoolean(player: Player, path: String): Boolean? =
      if (data(player).isBoolean(path)) data(player).getBoolean(path) else null

  fun getKeys(player: Player, path: String): Set<String> =
      data(player).getConfigurationSection(path)?.getKeys(false).orEmpty()

  fun set(player: Player, path: String, value: Any?) {
    val yaml = data(player)
    yaml.set(path, value)
    dirty.add(player.uniqueId)
  }

  fun set(playerId: UUID, path: String, value: Any?) {
    val yaml = data(playerId)
    yaml.set(path, value)
    dirty.add(playerId)
  }

  fun setMany(player: Player, values: Map<String, Any?>) {
    val yaml = data(player)
    for ((path, value) in values) {
      yaml.set(path, value)
    }
    dirty.add(player.uniqueId)
  }

  internal fun dispatch() {
    if (dirty.isEmpty()) return
    for (id in dirty.toList()) {
      if (pending[id]?.isDone != false) submit(id)
    }
  }

  private fun submit(id: UUID) {
    dirty.remove(id)
    if (id in unreadable) return
    val snapshot =
        try {
          cache.getValue(id).saveToString()
        } catch (error: Exception) {
          warn(id, error)
          pending[id] = CompletableFuture.completedFuture(false)
          return
        }
    pending[id] =
        CompletableFuture.supplyAsync(
            {
              try {
                replace(id, snapshot)
                true
              } catch (error: Exception) {
                warn(id, error)
                false
              }
            },
            writer,
        )
  }

  internal fun flush(id: UUID) {
    val saved = pending.remove(id)?.join()
    if (id in dirty || saved == false) {
      submit(id)
      if (pending.remove(id)?.join() == false)
          pending[id] = CompletableFuture.completedFuture(false)
    }
  }

  fun close() {
    try {
      (dirty + pending.keys).forEach(::flush)
    } finally {
      writer.shutdown()
    }
  }

  private fun data(player: Player): YamlConfiguration {
    val yaml = data(player.uniqueId)
    if (yaml.getString("name") != player.name) {
      yaml.set("name", player.name)
      dirty.add(player.uniqueId)
    }
    return yaml
  }

  private fun data(playerId: UUID): YamlConfiguration =
      cache.getOrPut(playerId) {
        val path = file(playerId)
        try {
          YamlConfiguration().apply {
            if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS))
                loadFromString(Files.readString(path))
          }
        } catch (error: Exception) {
          unreadable.add(playerId)
          logger.warning("プレイヤーデータを読み込めないため保存を停止します: $playerId / ${error.message}")
          YamlConfiguration()
        }
      }

  private fun warn(id: UUID, error: Exception) {
    logger.warning("プレイヤーデータの保存に失敗しました: $id / ${error.message}")
  }

  private fun file(id: UUID) = folder.toPath().resolve("$id.yml")

  private fun replace(id: UUID, snapshot: String) {
    Files.createDirectories(folder.toPath())
    val path = file(id)
    val existing = !Files.notExists(path, LinkOption.NOFOLLOW_LINKS)
    val target = if (existing) path.toRealPath() else path
    val temp = target.resolveSibling(".$id-${UUID.randomUUID()}.tmp")
    Files.createFile(temp)
    try {
      if (existing) {
        require(Files.isRegularFile(target) && Files.isWritable(target))
        val views = target.fileSystem.supportedFileAttributeViews()
        if ("unix" in views)
            require(Files.getAttribute(target, "unix:nlink") == 1) { "hard link: $target" }
        if ("posix" in views) {
          val attrs = Files.readAttributes(target, PosixFileAttributes::class.java)
          val view = Files.getFileAttributeView(temp, PosixFileAttributeView::class.java)
          val created = view.readAttributes()
          if (created.owner() != attrs.owner()) view.setOwner(attrs.owner())
          if (created.group() != attrs.group()) view.setGroup(attrs.group())
          view.setPermissions(attrs.permissions())
        }
      }
      Files.writeString(temp, snapshot)
      Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
      Files.deleteIfExists(temp)
    }
  }
}
