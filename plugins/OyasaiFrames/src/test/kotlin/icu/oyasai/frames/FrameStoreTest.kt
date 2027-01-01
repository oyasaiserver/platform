package icu.oyasai.frames

import com.github.srain3.painttools.tools.configs.PaintRenderGate
import icu.oyasai.imageonmap.FrameRecord
import java.nio.file.Files
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FrameStoreTest {
  @Test
  fun storeConfigurationIsLocalAndFailedWritesRollBack() {
    DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
      db.createStatement().use { statement ->
        statement.execute("PRAGMA foreign_keys=OFF")
        db.configureStore()
        fun foreignKeys() =
            statement.executeQuery("PRAGMA foreign_keys").use {
              it.next()
              it.getInt(1)
            }
        assertEquals(0, foreignKeys())
        db.configureStore(enableForeignKeys = true)
        assertEquals(1, foreignKeys())
        assertFailsWith<IllegalStateException> {
          db.transaction {
            statement.execute("CREATE TABLE test (id INTEGER)")
            statement.execute("PRAGMA user_version = 2")
            error("rollback")
          }
        }
        assertTrue(db.autoCommit)
        assertTrue(db.isEmptyDatabase())
        assertEquals(0, db.schemaVersion())
      }
    }
  }

  @Test
  fun lockAndPosterCanBeRemovedIndependently() {
    val file = Files.createTempDirectory("frames-shared").resolve("frames.db").toFile()
    val id = UUID.randomUUID()
    val owner = UUID.randomUUID()
    val world = UUID.randomUUID()
    val poster = FrameRecord(id, 42, world, 1, 2, 3, "NORTH", 7L, false)
    FrameStore(file).use { store ->
      store.lock(id, owner, world, "world", 1, 2, 3)
      store.saveFrames(listOf(poster))
      assertEquals(owner, store.lockedOwners()[id])
      assertEquals(poster, store.frame(id))
      store.deleteFrames(listOf(id))
      assertNull(store.frame(id))
      assertEquals(owner, store.lockedOwners()[id])
      store.saveFrames(listOf(poster))
      store.unlock(id)
      assertNull(store.lockedOwners()[id])
      assertEquals(poster, store.frame(id))
      store.deleteFrames(listOf(id))
      assertTrue(store.allFrames().isEmpty())
    }
  }

  @Test
  fun rendererDrawsOncePerAttachment() {
    val first = PaintRenderGate()
    assertTrue(first.consume())
    assertFalse(first.consume())
    assertTrue(PaintRenderGate().consume())
  }
}
