package com.baakun.dynamicprofile

import com.baakun.dynamicprofile.command.PlaytimeRanking
import com.baakun.dynamicprofile.command.PlaytimeResult
import com.baakun.dynamicprofile.command.formatPlaytime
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
    ranking.request(listOf(good)) { result = it.order }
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
        result = it.order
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

class PlaytimeDisplayTest {
  private val jobs = ArrayDeque<() -> Unit>()

  private fun runJobs() {
    while (jobs.isNotEmpty()) jobs.removeFirst()()
  }

  @Test
  fun displayUsesTheCountedTicksWithoutReadingAgain() {
    val offline = UUID.randomUUID()
    val online = UUID.randomUUID()
    val saved = mutableMapOf(offline to 72_000 * 199 + 4 * 1200, online to 1200)
    var reads = 0
    var now = 0L
    val ranking =
        PlaytimeRanking(
            {
              reads++
              saved.getValue(it)
            },
            { jobs.add(it) },
            { _, job -> jobs.add(job) },
            { it[online] = 2400 },
            { now },
        )
    fun show(): List<String> {
      var lines: List<String>? = null
      ranking.request(listOf(online, offline)) { result ->
        lines =
            result.order.map { result.text(it, if (it == online) 3600 else null) } +
                result.text(online, null)
      }
      runJobs()
      return lines!!
    }
    // 順位と同じ集計値を出す。オンラインの人は表示時点の値があればそれを使う。
    val expected = listOf("199時間4分", "0時間3分", "0時間2分")
    assertEquals(expected, show())
    assertEquals(2, reads, "display read statistics again")
    saved[offline] = 0
    now = 29_000_000_000L
    assertEquals(expected, show())
    assertEquals(2, reads, "cached display read statistics again")
  }

  @Test
  fun offlineNamesAreLoadedOnePerTickAndKept() {
    val online = UUID.randomUUID()
    val named = UUID.randomUUID()
    val unknown = UUID.randomUUID()
    val ids = listOf(online, named, unknown)
    val result = PlaytimeResult(ids, emptyMap())
    val loaded = mutableListOf<UUID>()
    var shown = 0
    fun prepare() =
        result.withNames(
            ids,
            { if (it == online) "on" else null },
            {
              loaded.add(it)
              if (it == named) "off" else null
            },
            { jobs.add(it) },
        ) {
          shown++
        }
    prepare()
    assertEquals(emptyList(), loaded, "names loaded in the display tick")
    jobs.removeFirst()()
    assertEquals(listOf(named), loaded)
    assertEquals(0, shown)
    runJobs()
    assertEquals(1, shown)
    assertEquals(listOf("on", "off", null), ids.map(result::name))
    prepare()
    assertEquals(2, shown)
    assertEquals(listOf(named, unknown), loaded)
  }

  @Test
  fun playtimeTextKeepsTheFormat() {
    assertEquals("0時間0分", formatPlaytime(1199))
    assertEquals("0時間1分", formatPlaytime(1200))
    assertEquals("1時間0分", formatPlaytime(72_000))
    assertEquals("199時間5分", formatPlaytime(72_000 * 199 + 5 * 1200))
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
