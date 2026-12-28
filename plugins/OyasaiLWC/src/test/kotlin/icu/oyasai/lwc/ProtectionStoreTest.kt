package icu.oyasai.lwc

import java.io.File
import java.sql.DriverManager
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.Material
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito

class ProtectionStoreTest {
  @TempDir lateinit var dir: File

  private fun store(): ProtectionStore {
    val plugin = Mockito.mock(JavaPlugin::class.java)
    Mockito.`when`(plugin.dataFolder).thenReturn(dir)
    Mockito.`when`(plugin.logger).thenReturn(Logger.getAnonymousLogger())
    return ProtectionStore(plugin)
  }

  @Test
  fun roundTrip() {
    val data = store()
    val p = Protection.create(BlockKey("world", 1, 2, 3), UUID.randomUUID(), 2)
    try {
      data.add(p, Material.CHEST)
      assertTrue(p.id > 0)
      assertEquals(p, data.get(p.key))
    } finally {
      data.close()
    }
    val restored = store()
    try {
      assertEquals(p.owner, restored.get(p.key)?.owner)
    } finally {
      restored.close()
    }
  }

  @Test
  fun failedProtectionRollsBackNewMaterial() {
    val data = store()
    val p = Protection.create(BlockKey("world", 1, 2, 3), UUID.randomUUID(), 2)
    try {
      DriverManager.getConnection("jdbc:sqlite:${dir.resolve("lwc.db")}").use { db ->
        db.createStatement().use { sql ->
          sql.execute(
              "CREATE TRIGGER fail BEFORE INSERT ON lwc_protections BEGIN SELECT RAISE(ABORT,'test'); END"
          )
          assertFailsWith<ExecutionException> { data.add(p, Material.CHEST) }
          assertNull(data.get(p.key))
          sql.executeQuery("SELECT count(*) FROM lwc_blocks").use {
            it.next()
            assertEquals(0, it.getInt(1))
          }
          sql.execute("DROP TRIGGER fail")
          data.add(p, Material.CHEST)
          data.add(Protection.create(BlockKey("world", 2, 2, 3), p.owner, 2), Material.CHEST)
          sql.executeQuery(
                  "SELECT count(*) FROM lwc_protections WHERE blockId = (SELECT id FROM lwc_blocks)"
              )
              .use {
                it.next()
                assertEquals(2, it.getInt(1))
              }
        }
      }
    } finally {
      data.close()
    }
  }
}
