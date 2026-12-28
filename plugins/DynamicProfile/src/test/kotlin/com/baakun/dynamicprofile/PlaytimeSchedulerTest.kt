package com.baakun.dynamicprofile

import com.baakun.dynamicprofile.command.PlaytimeRanking
import com.baakun.dynamicprofile.command.readPlaytime
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*
import org.junit.jupiter.api.io.TempDir

class PlaytimeSchedulerTest {
  @Test
  fun failedReadDoesNotBlockTheNextRequest() {
    val bad = UUID.randomUUID()
    val good = UUID.randomUUID()
    val jobs = ArrayDeque<() -> Unit>()
    val ranking =
        PlaytimeRanking(
            { if (it == bad) error("failed") else 1 },
            { jobs.add(it) },
            { _, job -> jobs.add(job) },
            {},
        )
    var result: List<UUID>? = null
    ranking.request(listOf(bad)) { fail("failed request was displayed") }
    ranking.request(listOf(good)) { result = it }
    jobs.removeFirst()()
    assertFailsWith<IllegalStateException> { jobs.removeFirst()() }
    while (jobs.isNotEmpty()) jobs.removeFirst()()
    assertEquals(listOf(good), result)
  }

  @Test
  fun heartbeatDoesNotDrainTheWholeRanking() {
    var tick = 0L
    val pending = mutableListOf<Pair<Long, () -> Unit>>()
    fun schedule(delay: Long, task: () -> Unit) {
      pending.add(tick + delay to task)
    }
    fun heartbeat() {
      tick++
      while (true) {
        val i = pending.indexOfFirst { it.first <= tick }
        if (i < 0) return
        pending.removeAt(i).second()
      }
    }
    var reads = 0
    var mainReads = 0
    var worker = false
    fun async(task: () -> Unit) {
      worker = true
      try {
        task()
      } finally {
        worker = false
      }
    }
    val ids = List(100) { UUID.randomUUID() }
    val phases = mutableListOf<Long>()
    val ranking =
        PlaytimeRanking(
            {
              if (!worker) mainReads++
              ++reads
            },
            ::async,
            ::schedule,
            { values ->
              assertFalse(worker)
              phases.add(tick)
              values[ids.first()] = 101
            },
        )
    var result: List<UUID>? = null
    // 非同期処理が heartbeat 中に完了しても、同期側の続きは次の tick まで走らない。
    schedule(0) {
      ranking.request(ids) {
        phases.add(tick)
        result = it
      }
    }
    heartbeat()
    assertEquals(0, mainReads, "statistics read in one heartbeat")
    assertTrue(phases.isEmpty())
    assertNull(result)
    assertEquals(100, reads)
    assertEquals(1L, tick)
    heartbeat()
    assertNull(result)
    heartbeat()
    assertEquals(listOf(2L, 3L), phases)
    assertEquals(listOf(ids.first()) + ids.drop(1).reversed(), result)
  }
}

class PlaytimeFileTest {
  @Test
  fun onlyValidPlaytimeCounts(@TempDir dir: Path) {
    val path = dir.resolve("stats.json")
    fun checkFile(expected: Int, content: String) {
      Files.writeString(path, content)
      assertEquals(expected, readPlaytime(path), content)
    }
    assertEquals(0, readPlaytime(path))
    checkFile(0, "")
    checkFile(0, "{}")
    checkFile(0, """{"stats":{"minecraft:custom":{"minecraft:play_time":123}}""")
    checkFile(0, """{"stats":{"minecraft:custom":{"minecraft:play_time":"bad"}}}""")
    checkFile(0, """{"stats":{"minecraft:mined":{"minecraft:play_time":432}}}""")
    checkFile(
        123,
        """{"stats":{"minecraft:killed":{"minecraft:mypet_wolf":8},"minecraft:custom":{"minecraft:play_time":123,"minecraft:mypet_unknown":4}}}""",
    )
    checkFile(1199, """{"stats":{"minecraft:custom":{"minecraft:play_one_minute":1199}}}""")
    checkFile(1200, """{"stat.playOneMinute":1200}""")
  }
}
