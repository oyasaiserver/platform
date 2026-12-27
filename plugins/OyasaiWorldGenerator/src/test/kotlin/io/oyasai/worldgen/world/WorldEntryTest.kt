package io.oyasai.worldgen.world

import io.oyasai.worldgen.config.OwgConfig
import io.oyasai.worldgen.config.OwgWorldKind
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.entity.Player

class WorldEntryTest {
  // Each entry works on the same player's previous state. Only Bukkit reads and writes are
  // simulated.
  private class Visitor(
      var mode: GameMode = GameMode.SURVIVAL,
      var allowed: Boolean = false,
      var flying: Boolean = false,
      val assigned: Map<String, Boolean> = emptyMap(),
      val defaultPermission: Boolean = false,
  ) {
    var destination = "plains"
    val writes = mutableListOf<String>()

    private val world =
        Proxy.newProxyInstance(
            World::class.java.classLoader,
            arrayOf(World::class.java),
        ) { _, method, _ ->
          check(method.name == "getName")
          destination
        } as World

    val player =
        Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, args ->
          when (method.name) {
            "getWorld" -> world
            "getGameMode" -> mode
            "getAllowFlight" -> allowed
            "isFlying" -> flying
            "isPermissionSet" -> assigned.containsKey(args.single() as String)
            "hasPermission" -> assigned[args.single() as String] ?: defaultPermission
            "setGameMode" -> {
              mode = args.single() as GameMode
              writes += "mode=$mode"
              null
            }
            "setAllowFlight" -> {
              allowed = args.single() as Boolean
              writes += "allowed=$allowed"
              null
            }
            "setFlying" -> {
              flying = args.single() as Boolean
              writes += "flying=$flying"
              null
            }
            else -> error(method.name)
          }
        } as Player
  }

  private fun normal(mode: GameMode? = null, flight: Boolean = false) =
      NormalWorld(
          "plains",
          NamespacedKey.minecraft("plains"),
          gameMode = mode,
          allowFlight = flight,
      )

  private fun high(mode: GameMode? = null, flight: Boolean = false) =
      OwgConfig.defaultWorld("sky", OwgWorldKind.FLAT).copy(gameMode = mode, allowFlight = flight)

  @Test
  fun unmanagedDestinationLeavesThePlayersStateAlone() {
    val visitor = Visitor(GameMode.ADVENTURE, allowed = true, flying = true)
    enforceWorldEntry(visitor.player, null, null)
    assertTrue(visitor.writes.isEmpty())
  }

  @Test
  fun spectatorFlightIsGrantedAfterTheModeChangeAndRevokedInOrderOnReturn() {
    val visitor = Visitor()
    visitor.destination = "sky"
    enforceWorldEntry(visitor.player, high(GameMode.SPECTATOR), null)
    assertEquals(listOf("mode=SPECTATOR", "allowed=true", "flying=true"), visitor.writes)
    visitor.writes.clear()
    visitor.destination = "plains"
    enforceWorldEntry(visitor.player, null, normal(GameMode.SURVIVAL))
    assertEquals(listOf("mode=SURVIVAL", "flying=false", "allowed=false"), visitor.writes)
  }

  @Test
  fun creativeEntryDoesNotForceTakeoffOrLanding() {
    for (inAir in listOf(true, false)) {
      val visitor = Visitor(allowed = inAir, flying = inAir)
      enforceWorldEntry(visitor.player, null, normal(GameMode.CREATIVE))
      assertEquals(GameMode.CREATIVE, visitor.mode)
      assertTrue(visitor.allowed)
      assertEquals(inAir, visitor.flying)
      assertFalse(visitor.writes.any { it.startsWith("flying=") })
    }
  }

  @Test
  fun aNormalWorldCanPreserveFlightButDoesNotGrantIt() {
    for (grant in listOf(false, true)) {
      val visitor = Visitor(GameMode.ADVENTURE, allowed = grant, flying = grant)
      enforceWorldEntry(visitor.player, null, normal(flight = true))
      assertEquals(grant, visitor.allowed)
      assertEquals(grant, visitor.flying)
      assertEquals(GameMode.ADVENTURE, visitor.mode)
    }
  }

  @Test
  fun flightFromAHeightWorldDoesNotLeakAcrossAnOrdinaryWorldWithoutFlight() {
    val visitor = Visitor()
    visitor.destination = "sky"
    enforceWorldEntry(visitor.player, high(flight = true), null)
    assertTrue(visitor.allowed)
    assertFalse(visitor.flying)
    visitor.flying = true
    visitor.destination = "plains"
    enforceWorldEntry(visitor.player, null, normal())
    assertFalse(visitor.allowed)
    assertFalse(visitor.flying)
    visitor.destination = "sky"
    enforceWorldEntry(visitor.player, high(flight = true), null)
    assertTrue(visitor.allowed)
    assertFalse(visitor.flying)
  }

  @Test
  fun aHeightDeclarationWithNoModeDoesNotBorrowTheNormalMode() {
    val visitor = Visitor(GameMode.ADVENTURE, allowed = true, flying = true)
    visitor.destination = "sky"
    enforceWorldEntry(visitor.player, high(), normal(GameMode.CREATIVE, true))
    assertEquals(GameMode.ADVENTURE, visitor.mode)
    assertFalse(visitor.allowed)
    assertFalse(visitor.flying)
  }

  @Test
  fun operatorsDefaultPermissionDoesNotSubstituteForAnExplicitBypass() {
    val visitor = Visitor(defaultPermission = true)
    enforceWorldEntry(visitor.player, null, normal(GameMode.ADVENTURE))
    assertEquals(GameMode.ADVENTURE, visitor.mode)
  }

  @Test
  fun aDeniedOrUnrelatedNodeDoesNotOverrideTheMode() {
    val visitor =
        Visitor(
            assigned =
                mapOf(
                    "mv.bypass.gamemode.plains" to false,
                    "mv.bypass.gamemode.sky" to true,
                    "mv.bypass.flight.plains" to true,
                )
        )
    enforceWorldEntry(visitor.player, null, normal(GameMode.SPECTATOR))
    assertEquals(GameMode.SPECTATOR, visitor.mode)
    assertTrue(visitor.allowed && visitor.flying)
  }

  @Test
  fun explicitBypassAppliesOnlyInTheWorldItNamesAndDoesNotBypassFlightRules() {
    val visitor =
        Visitor(
            allowed = true,
            flying = true,
            assigned = mapOf("mv.bypass.gamemode.plains" to true),
        )
    enforceWorldEntry(visitor.player, null, normal(GameMode.CREATIVE))
    assertEquals(GameMode.SURVIVAL, visitor.mode)
    assertFalse(visitor.allowed)
    assertFalse(visitor.flying)
    visitor.destination = "sky"
    enforceWorldEntry(visitor.player, high(GameMode.CREATIVE), null)
    assertEquals(GameMode.CREATIVE, visitor.mode)
    assertTrue(visitor.allowed)
  }

  @Test
  fun sameModeStillReconcilesFlightWithoutResettingGameMode() {
    val visitor = Visitor(GameMode.SPECTATOR)
    enforceWorldEntry(visitor.player, null, normal(GameMode.SPECTATOR))
    assertEquals(listOf("allowed=true", "flying=true"), visitor.writes)
  }
}
