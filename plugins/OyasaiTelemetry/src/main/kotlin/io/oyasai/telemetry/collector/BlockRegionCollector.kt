package io.oyasai.telemetry.collector

import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.ActivityBits
import io.oyasai.telemetry.model.TelemetryRecord
import io.oyasai.telemetry.util.GeoMath
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.hanging.HangingPlaceEvent
import org.bukkit.plugin.Plugin

class BlockRegionCollector(
    private val plugin: Plugin,
    private val config: TelemetryConfig,
    private val writer: TelemetryWriter,
    private val presence: PresenceCollector,
) : Listener {
  private data class Key(
      val dayJst: LocalDate,
      val uuid: UUID,
      val worldName: String,
      val regionX: Int,
      val regionZ: Int,
      val materialKey: String,
  )

  private class Counter {
    val placed = AtomicInteger(0)
    val broken = AtomicInteger(0)
  }

  private val jstZone = ZoneId.of("Asia/Tokyo")
  private val counters = ConcurrentHashMap<Key, Counter>()

  fun start() {
    // Flush aggregated block counts every 30 seconds to keep DB writes tiny.
    plugin.server.scheduler.runTaskTimer(plugin, Runnable { flush() }, 600L, 600L)
  }

  fun flush() {
    if (counters.isEmpty()) return
    val keys = counters.keys.toList()
    for (key in keys) {
      val counter = counters.remove(key) ?: continue
      val placed = counter.placed.get()
      val broken = counter.broken.get()
      if (placed == 0 && broken == 0) continue
      writer.offer(
          TelemetryRecord.BlockRegionDelta(
              dayJst = key.dayJst,
              serverId = config.serverId,
              uuid = key.uuid,
              worldName = key.worldName,
              regionX = key.regionX,
              regionZ = key.regionZ,
              materialKey = key.materialKey,
              placedCnt = placed,
              brokenCnt = broken,
          )
      )
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onPlace(event: BlockPlaceEvent) {
    val block = event.blockPlaced
    val uuid = event.player.uniqueId
    val worldName = block.world.name
    presence.markBit(uuid, ActivityBits.BLOCK)
    val key =
        Key(
            dayJst = LocalDate.now(jstZone),
            uuid = uuid,
            worldName = worldName,
            regionX = GeoMath.regionCoord(block.x),
            regionZ = GeoMath.regionCoord(block.z),
            materialKey = block.type.name.lowercase().take(64),
        )
    counters.computeIfAbsent(key) { Counter() }.placed.incrementAndGet()
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onBreak(event: BlockBreakEvent) {
    val block = event.block
    val uuid = event.player.uniqueId
    val worldName = block.world.name
    presence.markBit(uuid, ActivityBits.BLOCK)
    if (worldName.lowercase() in config.miningWorlds) {
      presence.markBit(uuid, ActivityBits.MINING)
    }
    val key =
        Key(
            dayJst = LocalDate.now(jstZone),
            uuid = uuid,
            worldName = worldName,
            regionX = GeoMath.regionCoord(block.x),
            regionZ = GeoMath.regionCoord(block.z),
            materialKey = block.type.name.lowercase().take(64),
        )
    counters.computeIfAbsent(key) { Counter() }.broken.incrementAndGet()
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onSignChange(event: SignChangeEvent) {
    presence.markBit(event.player.uniqueId, ActivityBits.BLOCK)
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onHangingPlace(event: HangingPlaceEvent) {
    event.player?.let { presence.markBit(it.uniqueId, ActivityBits.BLOCK) }
  }
}
