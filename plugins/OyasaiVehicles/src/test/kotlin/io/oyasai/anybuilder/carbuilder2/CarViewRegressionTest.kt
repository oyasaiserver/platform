package io.oyasai.anybuilder.carbuilder2

import io.oyasai.anybuilder.carbuilder2.pack.PreferenceWriter
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.util.Vector
import org.junit.jupiter.api.io.TempDir

class CarViewRegressionTest {
  @Test
  fun stationaryViewerStaysVisibleAtEdge() {
    val body = Vector()
    val anchor = Vector(0.0, 0.45, 0.0)
    val viewer = Vector(63, -11, 0)
    val origins = CarViewOrigins(body, anchor)
    assertSame(anchor, origins.mount)
    assertTrue(viewer.distanceSquared(anchor) > 4096.0)
    assertTrue(viewer.distanceSquared(origins.center) <= 4096.0)
    repeat(4) {
      assertEquals(4090.0, origins.nearbyDistanceSquared(viewer::distanceSquared))
    }
    body.x = -1.0
    assertNull(origins.nearbyDistanceSquared(viewer::distanceSquared))
    body.y = -11.0
    assertEquals(4096.0, origins.nearbyDistanceSquared(viewer::distanceSquared))
  }

  @Test fun retryLatestFailureAtShutdown(@TempDir dir: Path) = recover(dir, false)

  @Test fun laterChangeSupersedesFailure(@TempDir dir: Path) = recover(dir, true)

  private fun recover(dir: Path, changeAgain: Boolean) {
    val failed = CountDownLatch(1)
    val logger = Logger.getAnonymousLogger()
    logger.useParentHandlers = false
    logger.addHandler(
        object : Handler() {
          override fun publish(record: LogRecord) {
            failed.countDown()
          }

          override fun flush() {}

          override fun close() {}
        }
    )
    val parent = Files.createFile(dir.resolve("blocked"))
    val file = parent.resolve("settings.yml")
    PreferenceWriter(file, logger).use { writer ->
      writer.save(mapOf("first" to "full"))
      assertTrue(failed.await(5, TimeUnit.SECONDS))
      Files.delete(parent)
      if (changeAgain) writer.save(mapOf("first" to "standard", "second" to "full"))
    }
    assertTrue(Files.exists(file))
    val yaml = YamlConfiguration().apply { load(file.toFile()) }
    assertEquals(if (changeAgain) "standard" else "full", yaml.getString("first"))
    if (changeAgain) assertEquals("full", yaml.getString("second"))
  }
}
