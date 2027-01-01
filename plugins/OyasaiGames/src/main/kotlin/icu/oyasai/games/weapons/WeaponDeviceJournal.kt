package icu.oyasai.games.weapons

import icu.oyasai.games.weapons.WeaponDevices.Remote
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World

internal fun WeaponDevices.save() {
  journal.set("devices", null)
  remotes.forEachIndexed { index, r ->
    val p = "devices.$index"
    journal.set("$p.weapon", r.weapon)
    journal.set("$p.owner", r.owner.toString())
    journal.set("$p.nonce", r.nonce)
    journal.set("$p.world", r.location.world.uid.toString())
    journal.set("$p.x", r.location.x)
    journal.set("$p.y", r.location.y)
    journal.set("$p.z", r.location.z)
  }
  dormant.forEachIndexed { index, data ->
    journal.createSection("devices.${remotes.size + index}", data)
  }
  file.parentFile.mkdirs()
  val temporary = Files.createTempFile(file.parentFile.toPath(), "devices-", ".tmp")
  try {
    Files.writeString(temporary, journal.saveToString())
    try {
      Files.move(
          temporary,
          file.toPath(),
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING,
      )
    } catch (_: AtomicMoveNotSupportedException) {
      Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
  } finally {
    Files.deleteIfExists(temporary)
  }
}

/** Remotes in worlds that are not loaded yet stay [WeaponDevices.dormant] until they are. */
internal fun WeaponDevices.restoreRemotes() {
  journal.getConfigurationSection("devices")?.getKeys(false)?.forEach { key ->
    val path = "devices.$key"
    val world = journal.getString("$path.world")?.let { Bukkit.getWorld(UUID.fromString(it)) }
    if (world != null)
        remotes +=
            Remote(
                journal.getString("$path.weapon")!!,
                UUID.fromString(journal.getString("$path.owner")),
                Location(
                    world,
                    journal.getDouble("$path.x"),
                    journal.getDouble("$path.y"),
                    journal.getDouble("$path.z"),
                ),
                journal.getString("$path.nonce") ?: UUID.randomUUID().toString(),
            )
    else journal.getConfigurationSection(path)?.getValues(false)?.let { dormant += it }
  }
}

internal fun WeaponDevices.awakenRemotes(world: World) {
  dormant
      .filter { it["world"] == world.uid.toString() }
      .toList()
      .forEach { data ->
        remotes +=
            Remote(
                data["weapon"].toString(),
                UUID.fromString(data["owner"].toString()),
                Location(
                    world,
                    (data["x"] as Number).toDouble(),
                    (data["y"] as Number).toDouble(),
                    (data["z"] as Number).toDouble(),
                ),
                data["nonce"]?.toString() ?: UUID.randomUUID().toString(),
            )
        dormant.remove(data)
      }
}
