package icu.oyasai.games.weapons

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
