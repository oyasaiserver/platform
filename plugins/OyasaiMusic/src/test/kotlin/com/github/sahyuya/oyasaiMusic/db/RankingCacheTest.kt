package com.github.sahyuya.oyasaiMusic.db

import com.google.gson.Gson
import java.nio.file.Path
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class RankingCacheTest {
  @TempDir lateinit var directory: Path
  private val file
    get() = directory.resolve("ranking_cache.json").toFile()

  private val work = ConcurrentLinkedQueue<Runnable>()
  private val calls = mutableListOf<Pair<Long?, Long?>>()
  private val restored = mutableListOf<Map<String, Any>>()
  private var generation = 1L

  private fun cache(beforeRead: () -> Unit = {}) =
      RankingCache(
          file,
          Logger.getAnonymousLogger(),
          { work.add(it) },
          { start, end, label ->
            beforeRead()
            calls.add(start to end)
            RankingSnapshot(generation, label, RankingMetric.entries.associateWith { emptyList() })
          },
          { restored.add(it) },
      )

  @Test
  fun `startup timers and commands share one rebuild and keep the period boundaries`() {
    val cache = cache()
    val today = LocalDate.now()
    val monday = today.with(DayOfWeek.MONDAY)
    fun LocalDate.start() = atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    cache.reload()
    repeat(10) {
      cache.request()
      cache.request(periods = true)
      cache.request(total = true)
    }
    assertEquals(1, work.size)
    work.remove().run()
    assertEquals(
        listOf(
            today.minusDays(1).start() to today.start(),
            monday.minusWeeks(1).start() to monday.start(),
            null to null,
        ),
        calls,
    )
    assertEquals(cache.state, Gson().fromJson(file.readText(), RankingCacheFile::class.java))
    calls.clear()
    cache.request()
    work.remove().run()
    assertTrue(calls.isEmpty())
    generation++
    cache.request(total = true)
    work.remove().run()
    assertEquals(1, calls.size)
    assertEquals(1L, cache.state.daily?.generatedAtEpochSec)
    assertEquals(2L, cache.state.total?.generatedAtEpochSec)
    generation++
    cache.request(periods = true)
    work.remove().run()
    assertEquals(3, calls.size)
    assertEquals(3L, cache.state.weekly?.generatedAtEpochSec)
    assertEquals(2L, cache.state.total?.generatedAtEpochSec)
    assertEquals(listOf(file), directory.toFile().listFiles()?.toList())
  }

  @Test
  fun `reload during a slow read invalidates both outputs and carries forward visibility tokens`() {
    val started = CountDownLatch(1)
    val release = CountDownLatch(1)
    val cache = cache {
      started.countDown()
      check(release.await(5, TimeUnit.SECONDS))
    }
    val first = Any()
    val latest = Any()
    cache.request(restore = "a" to first)
    cache.request(restore = "b" to first)
    val executor = Executors.newSingleThreadExecutor()
    try {
      val old = executor.submit(work.remove())
      assertTrue(started.await(5, TimeUnit.SECONDS))
      file.writeText("""{"lastDailyBoundaryEpochDay":99}""")
      cache.reload()
      repeat(50) { cache.request(restore = "b" to latest) }
      assertTrue(work.isEmpty())
      release.countDown()
      old.get(5, TimeUnit.SECONDS)
      assertEquals(99L, cache.state.lastDailyBoundaryEpochDay)
      assertEquals("""{"lastDailyBoundaryEpochDay":99}""", file.readText())
      assertTrue(restored.isEmpty())
      assertEquals(1, work.size)
      generation++
      work.remove().run()
      assertEquals(6, calls.size)
      assertEquals(mapOf("a" to first, "b" to latest), restored.single())
      assertEquals(2L, cache.state.total?.generatedAtEpochSec)
      assertEquals(cache.state, Gson().fromJson(file.readText(), RankingCacheFile::class.java))
      assertTrue(work.isEmpty())
    } finally {
      release.countDown()
      executor.shutdownNow()
    }
  }

  @Test
  fun `failure cannot publish a partial batch or block later requests`() {
    var reads = 0
    val cache = cache { check(++reads != 2) }
    cache.request()
    assertFailsWith<IllegalStateException> { work.remove().run() }
    assertEquals(RankingCacheFile(), cache.state)
    assertFalse(file.exists())
    cache.request()
    work.remove().run()
    assertTrue(file.exists())
    assertEquals(cache.state, Gson().fromJson(file.readText(), RankingCacheFile::class.java))
  }
}
