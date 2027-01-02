package io.oyasai.oyasaiAdminTools.backup

import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import org.junit.jupiter.api.io.TempDir

class DuckDbSnapshotTest {
  @Test
  fun releaseChecksPublishedJobBeforeRemovingFiles(@TempDir base: Path) {
    val ready = Files.createDirectory(base.resolve("backup-ready"))
    val id = UUID.randomUUID()
    val manifest = Files.writeString(ready.resolve("manifest.json"), """{"jobId":"$id"}""")
    val snapshot = Files.writeString(ready.resolve("snapshot.duckdb"), "copy")
    val live = Files.writeString(base.resolve("database.duckdb"), "live")

    assertFailsWith<IllegalStateException> { DuckDbSnapshot.release(base, UUID.randomUUID()) }
    assertEquals("copy", Files.readString(snapshot))
    assertEquals("""{"jobId":"$id"}""", Files.readString(manifest))

    DuckDbSnapshot.release(base, id)
    assertFalse(Files.exists(ready))
    assertFalse(Files.exists(base.resolve("cpbackup-$id.tmp")))
    assertEquals("live", Files.readString(live))
  }

  @Test
  fun releaseDoesNotFollowDirectorySymlinks(@TempDir base: Path) {
    val other = Files.createDirectory(base.resolve("other"))
    val id = UUID.randomUUID()
    Files.writeString(other.resolve("manifest.json"), """{"jobId":"$id"}""")
    val snapshot = Files.writeString(other.resolve("snapshot.duckdb"), "other")
    Files.createSymbolicLink(base.resolve("backup-ready"), other)

    assertFailsWith<IllegalStateException> { DuckDbSnapshot.release(base, id) }
    assertEquals("other", Files.readString(snapshot))
  }
}
