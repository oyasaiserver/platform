package icu.oyasai.games.tank

import java.lang.reflect.Proxy
import java.util.concurrent.CompletableFuture
import kotlin.test.*
import org.bukkit.Chunk
import org.bukkit.World
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.Plugin

class TankBattleChunksTest {
  private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args ?: emptyArray())
      } as T

  private val config =
      checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
        TankBattleConfig.read(YamlConfiguration.loadConfiguration(it))
      }
  private val tickets = mutableSetOf<Pair<Int, Int>>()
  private val loaded = mutableSetOf<Pair<Int, Int>>()
  private val pending = mutableMapOf<Pair<Int, Int>, CompletableFuture<Chunk>>()
  private val plugin = proxy<Plugin> { name, _ -> error(name) }
  private val world =
      proxy<World> { name, args ->
        val pos = (args[0] as Int) to (args[1] as Int)
        when (name) {
          "addPluginChunkTicket" -> tickets.add(pos)
          "removePluginChunkTicket" -> tickets.remove(pos)
          "isChunkLoaded" -> pos in loaded
          "getChunkAtAsync" ->
              CompletableFuture<Chunk>().also { check(pending.put(pos, it) == null) }
          else -> error(name)
        }
      }
  private val chunks = TankBattleChunks(plugin, world)
  private val spawn = config.spawnPoints.getValue(BattleTeam.RED).first()
  private val destination = battleDestination(config, BattleTeam.RED, 0, 2, spawn)

  @Test
  fun `outstanding loads are limited and late completions cannot reopen the match`() {
    chunks.hold(config)
    chunks.route(spawn, destination)
    chunks.route(spawn, destination)
    assertEquals(setOf(-9 to -2), tickets)
    chunks.tick()
    assertEquals(4, pending.size)
    repeat(20) { chunks.tick() }
    assertEquals(8, pending.size)
    val first = pending.entries.first()
    loaded.add(first.key)
    first.value.complete(null)
    pending.remove(first.key)
    chunks.tick()
    assertTrue(first.key in tickets)
    chunks.close()
    pending.forEach { (key, request) ->
      loaded.add(key)
      request.complete(null)
    }
    chunks.tick()
    assertTrue(tickets.isEmpty())
  }

  @Test
  fun `only tickets acquired here are released and full routes are covered`() {
    val existing = setOf(-9 to -2, 0 to 0)
    tickets.addAll(existing)
    for (x in -10..9) for (z in -7..6) loaded.add(x to z)
    val via = mutableSetOf<Pair<Int, Int>>()
    chunks.hold(config)
    for ((team, positions) in config.spawnPoints) {
      for ((index, point) in positions.withIndex()) {
        val path = battleDestination(config, team, index, positions.size, point)
        chunks.route(point, path)
        for (p in path.waypoints + path.goal) {
          via.add((p.cell().x shr 4) to (p.cell().z shr 4))
        }
      }
    }
    repeat(80) { chunks.tick() }
    assertTrue(tickets.containsAll(via))
    assertTrue(tickets.size < loaded.size)
    assertTrue(pending.isEmpty())
    chunks.update(emptyList())
    chunks.close()
    chunks.close()
    assertEquals(existing, tickets)
  }

  @Test
  fun `extreme waypoints are rejected before any chunks are requested`() {
    chunks.hold(config)
    assertFailsWith<IllegalArgumentException> {
      chunks.route(spawn, destination.copy(goal = BotPoint(10000000.0, 64.0, 0.0)))
    }
    chunks.tick()
    assertTrue(pending.isEmpty())
    assertTrue(tickets.isEmpty())
  }
}
