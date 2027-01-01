package icu.oyasai.games.tank

import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.*
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.io.TempDir

class TankBattlePlayersTest {
  @TempDir lateinit var directory: File
  private val id = UUID.randomUUID()
  private var playing = true
  private var seated = false
  private var leaves = 0
  private var onTeleport: () -> Boolean = { false }

  private inline fun <reified T> proxy(crossinline call: (String) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        call(method.name)
      } as T

  private val player =
      proxy<Player> {
        when (it) {
          "getUniqueId" -> id
          "isInsideVehicle" -> seated
          "isOnline" -> true
          "isDead" -> false
          "teleport" -> onTeleport()
          "sendMessage" -> Unit
          else -> error("Unexpected player call: $it")
        }
      }

  private val players by lazy {
    val plugin = proxy<Plugin> { if (it == "getDataFolder") directory else error(it) }
    TankBattlePlayers(plugin, { it == id && playing }) {
      leaves++
      playing = false
    }
  }

  @Test
  fun `only battle commands are accepted while playing`() {
    fun blocked(text: String) =
        PlayerCommandPreprocessEvent(player, text, emptySet()).also(players::command).isCancelled

    assertFalse(blocked("/tank select heavy"))
    assertFalse(blocked("/tank pack off"))
    assertFalse(blocked("/OyasaiGames:tank  LEAVE"))
    assertTrue(blocked("/other:tank leave"))
    assertTrue(blocked("/tank spawn heavy"))
    assertTrue(blocked("/tank clear"))
    assertTrue(blocked("/pa join"))
    playing = false
    assertFalse(blocked("/pa join"))
  }

  @Test
  fun `leaving on disconnect releases movement and inventory restrictions`() {
    val start = Location(null, 0.0, 1.0, 2.0)
    fun move() =
        PlayerMoveEvent(player, start, start.clone().add(1.0, 0.0, 0.0)).also(players::move)
    fun drop() = PlayerDropItemEvent(player, proxy<Item> { error(it) }).also(players::drop)
    assertTrue(move().isCancelled)
    assertTrue(drop().isCancelled)
    seated = true
    assertFalse(move().isCancelled)
    seated = false
    repeat(2) {
      players.quit(
          PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED)
      )
    }
    assertEquals(1, leaves)
    assertFalse(move().isCancelled)
    assertFalse(drop().isCancelled)
  }

  @Test
  fun `failed deployment does not leave teleportation unlocked`() {
    val target = Location(null, 1.0, 2.0, 3.0)
    fun blocked() =
        PlayerTeleportEvent(player, target, target, PlayerTeleportEvent.TeleportCause.PLUGIN)
            .also(players::teleport)
            .isCancelled
    onTeleport = {
      assertFalse(blocked())
      false
    }
    assertTrue(blocked())
    assertFailsWith<IllegalStateException> { players.teleport(player, target) }
    assertTrue(blocked())
    playing = false
    assertFalse(blocked())
  }

  @Test
  fun `existing tank snapshot is never captured over or restored mid match`() {
    val module = players
    val journal = directory.resolve("tank/players/$id.yml")
    journal.parentFile.mkdirs()
    journal.writeText("original")
    module.restore(player)
    playing = false
    assertFailsWith<IllegalStateException> { module.capture(player) }
    assertEquals("original", journal.readText())
  }
}
