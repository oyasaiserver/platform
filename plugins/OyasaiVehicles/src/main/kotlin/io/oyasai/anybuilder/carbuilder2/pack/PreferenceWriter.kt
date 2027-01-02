package io.oyasai.anybuilder.carbuilder2.pack

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger
import org.bukkit.configuration.file.YamlConfiguration

internal class PreferenceWriter(private val path: Path, private val logger: Logger) :
    AutoCloseable {
  private val queue = Executors.newSingleThreadExecutor { task ->
    Thread(task, "OyasaiVehicles-Preferences").apply { isDaemon = true }
  }

  // Only the writer thread touches pending. Each snapshot contains every player's setting.
  private var pending: Map<String, Any>? = null

  fun save(snapshot: Map<String, Any>) {
    queue.execute {
      pending = snapshot
      flushPending()
    }
  }

  private fun flushPending() {
    val snapshot = pending ?: return
    try {
      val yaml = YamlConfiguration()
      snapshot.forEach { (key, value) -> yaml.set(key, value) }
      Files.createDirectories(path.parent)
      val temp = Files.createTempFile(path.parent, path.fileName.toString(), ".tmp")
      try {
        Files.writeString(temp, yaml.saveToString())
        if (Thread.currentThread().isInterrupted) return
        Files.move(
            temp,
            path,
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
        pending = null
      } finally {
        Files.deleteIfExists(temp)
      }
    } catch (e: Exception) {
      logger.log(Level.SEVERE, "Could not save $path", e)
    }
  }

  override fun close() {
    if (queue.isShutdown) return
    queue.execute(::flushPending)
    queue.shutdown()
    try {
      if (!queue.awaitTermination(5, TimeUnit.SECONDS)) {
        queue.shutdownNow()
        logger.severe("Timed out saving $path")
      }
    } catch (e: InterruptedException) {
      queue.shutdownNow()
      Thread.currentThread().interrupt()
      logger.log(Level.SEVERE, "Interrupted saving $path", e)
    }
  }
}
