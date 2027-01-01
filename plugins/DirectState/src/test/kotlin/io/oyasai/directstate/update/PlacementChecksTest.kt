package io.oyasai.directstate.update

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.WorldBorder
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.mockito.Mockito

class PlacementChecksTest {
  private val plugin = Mockito.mock(JavaPlugin::class.java)
  private val server = Mockito.mock(Server::class.java)
  private val player = Mockito.mock(Player::class.java)
  private val world = Mockito.mock(World::class.java)
  private val border = Mockito.mock(WorldBorder::class.java)
  private val block = Mockito.mock(Block::class.java)

  init {
    Mockito.`when`(plugin.server).thenReturn(server)
    Mockito.`when`(block.world).thenReturn(world)
    Mockito.`when`(block.x).thenReturn(-16)
    Mockito.`when`(block.z).thenReturn(16)
    Mockito.`when`(block.location).thenAnswer { Location(world, -16.0, block.y.toDouble(), 16.0) }
    Mockito.`when`(world.minHeight).thenReturn(-64)
    Mockito.`when`(world.maxHeight).thenReturn(320)
    Mockito.`when`(world.isChunkLoaded(-1, 1)).thenReturn(true)
    Mockito.`when`(world.worldBorder).thenReturn(border)
    Mockito.`when`(border.isInside(Mockito.any(Location::class.java))).thenReturn(true)
  }

  private fun allowed() = withinPlacementBounds(plugin, player, block)

  @Test
  fun worldHeightIncludesTheMinimumAndExcludesTheMaximum() {
    fun allowedAt(y: Int): Boolean {
      Mockito.`when`(block.y).thenReturn(y)
      return allowed()
    }
    assertFalse(allowedAt(-65))
    assertTrue(allowedAt(-64))
    assertTrue(allowedAt(319))
    assertFalse(allowedAt(320))
  }

  @Test
  fun unloadedChunksAndOutsideBlockCentersAreRejectedEvenForOperators() {
    Mockito.`when`(player.isOp).thenReturn(true)
    Mockito.`when`(world.isChunkLoaded(-1, 1)).thenReturn(false, true)
    Mockito.`when`(border.isInside(Location(world, -15.5, 0.5, 16.5))).thenReturn(false)
    assertFalse(allowed())
    Mockito.verifyNoInteractions(border)
    assertFalse(allowed())
  }

  @Test
  fun spawnProtectionIsAnInclusiveSquareInTheFirstWorld() {
    Mockito.`when`(server.operators).thenReturn(setOf(player))
    Mockito.`when`(server.worlds).thenReturn(listOf(world))
    Mockito.`when`(world.spawnLocation).thenReturn(Location(world, 0.0, 64.0, 0.0))
    Mockito.`when`(server.spawnRadius).thenReturn(16)
    assertFalse(allowed())
    Mockito.`when`(server.spawnRadius).thenReturn(15)
    assertTrue(allowed())
    Mockito.`when`(server.spawnRadius).thenReturn(16)
    Mockito.`when`(player.isOp).thenReturn(true)
    assertTrue(allowed())
    Mockito.`when`(player.isOp).thenReturn(false)
    val firstWorld = Mockito.mock(World::class.java)
    Mockito.`when`(server.worlds).thenReturn(listOf(firstWorld, world))
    assertTrue(allowed())
  }
}
