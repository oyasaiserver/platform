package icu.oyasai.citiesskymine

import icu.oyasai.citiesskymine.storage.PlayerDataStore
import java.io.File
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito

class PlayerDataStoreTest {
  @TempDir lateinit var dir: File
  private val id = UUID.randomUUID()

  private fun store(): PlayerDataStore {
    val plugin = Mockito.mock(Main::class.java)
    Mockito.`when`(plugin.dataFolder).thenReturn(dir)
    Mockito.`when`(plugin.logger).thenReturn(Logger.getAnonymousLogger())
    return PlayerDataStore(plugin)
  }

  @Test
  fun roundTrip() {
    val data = store()
    data.set(id, "selection.previous.points.2.x", 7)
    data.set(id, "selection.previous.points", null)
    data.set(id, "selection.previous.points.0.x", 9)
    data.set(id, "hud.mode", "詳細")
    assertEquals("9", data.getString(id, "selection.previous.points.0.x"))
    data.close()
    val restored = store()
    assertNull(restored.getString(id, "selection.previous.points.2.x"))
    assertEquals("9", restored.getString(id, "selection.previous.points.0.x"))
    assertEquals("詳細", restored.getString(id, "hud.mode"))
  }

  @Test
  fun flushLatestToRegularFile() {
    val file = Files.createDirectories(dir.resolve("player-data").toPath()).resolve("$id.yml")
    Files.writeString(file, "old: value")
    flushLatest()
  }

  @Test
  fun flushLatestThroughLink() {
    assumeTrue(
        "posix" in FileSystems.getDefault().supportedFileAttributeViews(),
        "POSIX permissions and symbolic links are unavailable",
    )
    val target = dir.resolve("target.yml").toPath()
    val mode = PosixFilePermissions.fromString("rw-r-----")
    Files.writeString(target, "old: value")
    Files.setPosixFilePermissions(target, mode)
    val link = Files.createDirectories(dir.resolve("player-data").toPath()).resolve("$id.yml")
    Files.createSymbolicLink(link, target)
    flushLatest()
    assertTrue(Files.isSymbolicLink(link))
    assertEquals(mode, Files.getPosixFilePermissions(target))
  }

  private fun flushLatest() {
    val data = store()
    repeat(100) {
      data.set(id, "debug-stick.key", it)
      data.dispatch()
    }
    data.flush(id)
    assertEquals("99", store().getString(id, "debug-stick.key"))
    assertEquals("value", store().getString(id, "old"))
    data.close()
  }

  @Test
  fun brokenYamlIsPreserved() {
    val file = dir.resolve("player-data/$id.yml")
    file.parentFile.mkdirs()
    file.writeText("broken: [")
    val data = store()
    data.set(id, "hud.mode", "test")
    data.dispatch()
    data.close()
    assertEquals("broken: [", file.readText())
  }
}
