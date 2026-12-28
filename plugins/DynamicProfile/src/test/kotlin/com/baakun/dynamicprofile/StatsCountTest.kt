package com.baakun.dynamicprofile

import com.baakun.dynamicprofile.data.Stats
import com.baakun.dynamicprofile.model.BehType
import java.util.UUID
import kotlin.test.*

class StatsCountTest {
  @Test
  fun sharedDistanceAndWeeklyCounts() {
    val stats = Stats()
    val id = UUID.fromString(stats.uuid)
    try {
      stats.distance = 0.99
      assertNull(stats.applyCount(BehType.MOVE, 3) { error("no gain") })
      assertFalse(id in DynamicProfile.UUIDMap)
      assertEquals(0.99, stats.distance)
      stats.distance += 0.91
      assertEquals(60, stats.applyCount(BehType.FLY, 3) { 20 })
      assertEquals(3, stats.fly)
      assertEquals(0.0, stats.distance)
      assertEquals(3, DynamicProfile.UUIDMap.getValue(id).fly)
      stats.distance = 1.0
      stats.move = Int.MAX_VALUE
      assertNull(stats.applyCount(BehType.MOVE, 1) { 20 })
      assertEquals(1.0, stats.distance)
      stats.applyCount(BehType.RECEIVE_LIKE, 2) { 11 }
      assertEquals(1.0, stats.distance)
      stats.applyCount(BehType.VEHICLE, 1) { 10 }
      assertEquals(0.0, stats.distance)
      assertEquals(92, stats.exp)
      assertEquals(2, DynamicProfile.UUIDMap.getValue(id).receiveLike)
    } finally {
      DynamicProfile.UUIDMap.remove(id)
    }
  }

  @Test
  fun changedUuidAndGainAreUsedOnNextCount() {
    val stats = Stats()
    val first = UUID.fromString(stats.uuid)
    val second = UUID.randomUUID()
    try {
      stats.applyCount(BehType.JUMP, 1) { 10 }
      stats.uuid = second.toString()
      stats.applyCount(BehType.JUMP, 2) { 30 }
      assertEquals(70, stats.exp)
      assertEquals(1, DynamicProfile.UUIDMap.getValue(first).jump)
      assertEquals(2, DynamicProfile.UUIDMap.getValue(second).jump)
    } finally {
      DynamicProfile.UUIDMap.remove(first)
      DynamicProfile.UUIDMap.remove(second)
    }
  }
}

class PlaytimeOrderTest {
  @Test
  fun playtimeUsesRawTicksAndStableTiesIncludingPastPlayers() {
    val ids = List(6) { UUID.randomUUID() }
    val ticks = ids.zip(listOf(1, 1200, 1199, 1200, 0, 500000)).toMap()
    val reads = mutableListOf<UUID>()
    val order =
        com.baakun.dynamicprofile.command.LeaderBoardCommand.sortPlaytime(ids) {
          reads.add(it)
          ticks.getValue(it)
        }
    assertEquals(ids.sortedByDescending { ticks.getValue(it) }, order)
    assertEquals(ids.size, reads.size)
    assertEquals(ids.toSet(), reads.toSet())
  }
}
