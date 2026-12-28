package com.github.sahyuya.socialvotes

import com.github.sahyuya.socialvotes.data.*
import com.github.sahyuya.socialvotes.listeners.ProtectListener
import java.util.UUID
import kotlin.test.*
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.type.*
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.mockito.Mockito.*

class VoteStorageTest {
  @Test
  fun failedReplacementIsLoggedAndTempFileRemoved() {
    val dir = kotlin.io.path.createTempDirectory().toFile()
    val plugin = mock(Plugin::class.java)
    val logger = mock(java.util.logging.Logger::class.java)
    doReturn(dir).`when`(plugin).dataFolder
    doReturn(logger).`when`(plugin).logger
    val target = dir.resolve("data.yml")
    check(target.mkdir())
    try {
      DataManager(plugin).saveAndClose()
      verify(logger)
          .log(eq(java.util.logging.Level.SEVERE), contains("data.yml"), any(Throwable::class.java))
      assertTrue(target.isDirectory)
      assertEquals(listOf(target), dir.listFiles()!!.toList())
    } finally {
      target.delete()
      dir.delete()
    }
  }

  @Test fun savesVotesAndProtectsRegisteredCoordinates() = saveAndReload(throughLink = false)

  @Test
  fun keepsPermissionsAndSymbolicLinkWhenSaving() {
    assumeTrue(
        "posix" in java.nio.file.FileSystems.getDefault().supportedFileAttributeViews(),
        "POSIX permissions and symbolic links are unavailable",
    )
    saveAndReload(throughLink = true)
  }

  private fun saveAndReload(throughLink: Boolean) {
    val dir = kotlin.io.path.createTempDirectory().toFile()
    val plugin = mock(Plugin::class.java)
    doReturn(dir).`when`(plugin).dataFolder
    doReturn(java.util.logging.Logger.getAnonymousLogger()).`when`(plugin).logger
    val dm = DataManager(plugin)
    val owner = UUID(0, 1)
    val field =
        SocialVotes::class.java.getDeclaredField("dataManager").apply { isAccessible = true }
    val old = field.get(null)
    try {
      field.set(null, dm)
      val world = mock(World::class.java)
      doReturn("world").`when`(world).name
      val block = mock(Block::class.java)
      doReturn(mock(org.bukkit.block.BlockState::class.java)).`when`(block).state
      doReturn(mock(org.bukkit.block.data.BlockData::class.java)).`when`(block).blockData
      doReturn(world).`when`(block).world
      val listener = ProtectListener()
      val method =
          listener.javaClass.getDeclaredMethod("isProtectedBlock", Block::class.java).apply {
            isAccessible = true
          }
      for (id in 1..2) dm.indexSign(SVSign(id, "world", id + 5, 0, 0, "test", mutableSetOf(owner)))
      assertFalse(method.invoke(listener, block) as Boolean)
      verify(block, never()).state
      val state = mock(org.bukkit.block.Sign::class.java)
      val pdc = mock(PersistentDataContainer::class.java)
      val key = org.bukkit.NamespacedKey("socialvotes", "sv_sign_id")
      val keyField =
          SocialVotes::class.java.getDeclaredField("SV_SIGN_ID_KEY").apply { isAccessible = true }
      val previous = keyField.get(null)
      try {
        keyField.set(null, key)
        doReturn(state).`when`(block).state
        doReturn(pdc).`when`(state).persistentDataContainer
        doReturn(1).`when`(pdc).get(key, PersistentDataType.INTEGER)
        doReturn(mock(Sign::class.java)).`when`(block).blockData
        assertTrue(method.invoke(listener, block) as Boolean)
      } finally {
        keyField.set(null, previous)
      }
      doReturn(6).`when`(block).x
      assertTrue(method.invoke(listener, block) as Boolean)
      val neighbor = mock(Block::class.java)
      doReturn(neighbor).`when`(world).getBlockAt(6, 0, 0)
      doReturn(mock(org.bukkit.block.data.BlockData::class.java)).`when`(block).blockData
      doReturn(Location(world, 6.0, -1.0, 0.0)).`when`(block).location
      doReturn(-1).`when`(block).y
      doReturn(mock(Sign::class.java)).`when`(neighbor).blockData
      doReturn(block).`when`(neighbor).getRelative(0, -1, 0)
      assertTrue(method.invoke(listener, block) as Boolean)
      doReturn(Location(world, 6.0, 1.0, 0.0)).`when`(block).location
      doReturn(1).`when`(block).y
      doReturn(mock(HangingSign::class.java)).`when`(neighbor).blockData
      doReturn(block).`when`(neighbor).getRelative(0, 1, 0)
      assertTrue(method.invoke(listener, block) as Boolean)
      doReturn(0).`when`(block).y
      doReturn(Location(world, 5.0, 0.0, 0.0)).`when`(block).location
      doReturn(5).`when`(block).x
      doReturn(block).`when`(neighbor).getRelative(BlockFace.WEST)
      val wall = mock(WallSign::class.java)
      doReturn(BlockFace.EAST).`when`(wall).facing
      doReturn(wall).`when`(neighbor).blockData
      assertTrue(method.invoke(listener, block) as Boolean)
      val hanging = mock(WallHangingSign::class.java)
      doReturn(BlockFace.NORTH).`when`(hanging).facing
      doReturn(hanging).`when`(neighbor).blockData
      val other = mock(Block::class.java)
      doReturn(Location(world, 7.0, 0.0, 0.0)).`when`(other).location
      doReturn(other).`when`(neighbor).getRelative(BlockFace.EAST)
      assertTrue(method.invoke(listener, block) as Boolean)
      dm.groupByName["g"] = SVGroup("g", mutableListOf(1), owner)
      dm.playerVotes["g"] = mutableMapOf(owner to 0)
      dm.playerVotesPerSign[1] = mutableMapOf(owner to 2)
      repeat(23) {
        dm.signById.getValue(1).votes = it
        dm.save()
      }
      dm.saveAndClose()
      val data = dir.resolve("data.yml")
      val real = if (throughLink) dir.resolve("real.yml") else data
      val ownerOnly = java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")
      if (throughLink) {
        val plain = dir.resolve("plain").apply { writeText("") }
        assertEquals(
            java.nio.file.Files.getPosixFilePermissions(plain.toPath()),
            java.nio.file.Files.getPosixFilePermissions(data.toPath()),
        )
        plain.delete()
        check(data.renameTo(real))
        java.nio.file.Files.createSymbolicLink(data.toPath(), real.toPath().toAbsolutePath())
        java.nio.file.Files.setPosixFilePermissions(real.toPath(), ownerOnly)
      }
      real.writeText("")
      DataManager(plugin).let { again ->
        dm.signById.values.forEach { again.indexSign(it) }
        again.groupByName.putAll(dm.groupByName)
        again.playerVotes.putAll(dm.playerVotes)
        again.playerVotesPerSign.putAll(dm.playerVotesPerSign)
        again.saveAndClose()
      }
      if (throughLink) {
        assertTrue(java.nio.file.Files.isSymbolicLink(data.toPath()))
        assertEquals(ownerOnly, java.nio.file.Files.getPosixFilePermissions(real.toPath()))
      }
      assertFalse(dir.resolve("data.yml.tmp").exists())
      val yaml = YamlConfiguration.loadConfiguration(dir.resolve("data.yml"))
      assertEquals(22, yaml.getInt("signs.1.votes"))
      assertEquals(listOf(owner.toString()), yaml.getStringList("signs.1.creators"))
      assertEquals(-1, yaml.getInt("groups.g.startTime"))
      assertEquals(0, yaml.getInt("playerVotes.g.$owner", -1))
      assertEquals(2, yaml.getInt("playerVotesPerSign.1.$owner"))
      mockStatic(org.bukkit.Bukkit::class.java).use {
        val restored = DataManager(plugin)
        restored.load()
        try {
          assertTrue(restored.registered("world", 6, 0, 0))
          assertEquals(dm.signById, restored.signById)
          assertEquals(dm.groupByName, restored.groupByName)
          assertEquals(dm.playerVotes, restored.playerVotes)
          assertEquals(dm.playerVotesPerSign, restored.playerVotesPerSign)
          restored.updateSignLocation(1, org.bukkit.Location(world, -8.0, 3.0, 2.0))
          assertFalse(restored.registered("world", 6, 0, 0))
          assertTrue(restored.registered("world", -8, 3, 2))
          val shared = org.bukkit.Location(world, 50.0, 3.0, 2.0)
          restored.updateSignLocation(2, shared.clone())
          restored.updateSignLocation(1, shared.clone())
          restored.indexSign(SVSign(3, "world", 50, 3, 2, "third", mutableSetOf(owner)))
          val locations =
              DataManager::class.java.getDeclaredField("locations").apply { isAccessible = true }
          (locations.get(restored) as MutableMap<*, *>).clear()
          assertEquals(1, restored.getSignAt(shared)?.id)
          restored.removeSignById(3)
          restored.updateSignLocation(1, org.bukkit.Location(world, -8.0, 3.0, 2.0))
          restored.removeSignById(1)
          assertFalse(restored.registered("world", -8, 3, 2))
        } finally {
          restored.saveAndClose()
        }
      }
      assertFalse(YamlConfiguration.loadConfiguration(dir.resolve("data.yml")).contains("signs.1"))
    } finally {
      field.set(null, old)
      dir.resolve("data.yml").delete()
      dir.resolve("real.yml").delete()
      dir.delete()
    }
  }
}
