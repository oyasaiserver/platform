package io.oyasai.anybuilder.carbuilder2

import java.util.UUID
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration

class CarDisplaySettingTest {
  @Test
  fun onlyExplicitPackChoiceSurvivesReloadAndAllowsDelivery() {
    val id = UUID.randomUUID()
    val yaml = YamlConfiguration()
    val prefs = CarDisplayPreferences(yaml)
    assertEquals(CarDisplaySetting.STANDARD, prefs[id])
    for (choice in
        listOf(CarDisplaySetting.FULL, CarDisplaySetting.PACK, CarDisplaySetting.STANDARD)) {
      prefs[id] = choice
      val restored =
          CarDisplayPreferences(YamlConfiguration().apply { loadFromString(yaml.saveToString()) })[
              id]
      assertEquals(choice, restored)
      assertEquals(choice == CarDisplaySetting.PACK, restored.maySend(true, false))
      assertFalse(restored.maySend(false, false))
      assertFalse(restored.maySend(true, true))
    }
  }
}

class CarViewTest {
  private val policy = CarViewPolicy()

  @Test
  fun boundariesAndRiders() {
    var previous: CarView? = null
    fun move(distance: Int, riding: Boolean = false): CarView {
      val next =
          policy.choose(
              CarDisplaySetting.STANDARD,
              previous,
              distance.toDouble() * distance,
              riding,
              false,
          )
      previous = next
      return next
    }
    assertEquals(CarView.MEDIUM, move(15))
    assertEquals(CarView.MEDIUM, move(16))
    assertEquals(CarView.MEDIUM, move(13))
    assertEquals(CarView.MEDIUM, move(12))
    assertEquals(CarView.MEDIUM, move(39))
    assertEquals(CarView.COMPACT, move(40))
    assertEquals(CarView.COMPACT, move(39))
    assertEquals(CarView.COMPACT, move(33))
    assertEquals(CarView.MEDIUM, move(32))
    assertEquals(CarView.MEDIUM, move(33))
    assertEquals(CarView.COMPACT, move(60))
    assertEquals(CarView.MEDIUM, move(2))
    assertEquals(CarView.COMPACT, move(60))
    assertEquals(CarView.FULL, move(60, true))
    assertEquals(CarView.FULL, move(1, true))
    assertEquals(CarView.MEDIUM, move(1))
    assertEquals(CarView.MEDIUM, move(0))
  }

  @Test
  fun measurementModeAndCustomBoundaries() {
    val custom = CarViewPolicy(22.0, 26.0)
    fun choose(
        distance: Int,
        previous: CarView?,
        mode: CarView = CarView.COMPACT,
        riding: Boolean = false,
    ) =
        custom.choose(
            CarDisplaySetting.STANDARD,
            previous,
            distance.toDouble() * distance,
            riding,
            false,
            mode,
        )
    assertEquals(CarView.MEDIUM, choose(9, null))
    assertEquals(CarView.MEDIUM, choose(6, CarView.MEDIUM))
    assertEquals(CarView.COMPACT, choose(26, null))
    assertEquals(CarView.MEDIUM, choose(22, CarView.COMPACT))
    assertEquals(CarView.MEDIUM, choose(1, CarView.FULL, CarView.MEDIUM))
    assertEquals(CarView.FULL, choose(1, CarView.MEDIUM, CarView.MEDIUM, true))
    assertEquals(CarView.FULL, choose(20, CarView.MEDIUM, CarView.FULL))
  }

  @Test
  fun declinedOrUnmatchedPackUsesDistance() {
    assertEquals(
        CarView.COMPACT,
        policy.choose(CarDisplaySetting.PACK, CarView.PACK, 2500.0, false, false),
    )
    assertEquals(CarView.MEDIUM, policy.choose(CarDisplaySetting.PACK, null, 25.0, false, false))
    assertEquals(CarView.PACK, policy.choose(CarDisplaySetting.PACK, null, 2500.0, false, true))
    assertEquals(CarView.FULL, policy.choose(CarDisplaySetting.FULL, null, 2500.0, false, true))
  }

  @Test
  fun standardTripsKeepOneSettledViewAndReleaseOnDeparture() {
    val viewers = CarViewers()
    val id = UUID.randomUUID()
    val shown = mutableSetOf<CarView>()
    fun move(distance: Double, expected: CarView, riding: Boolean = false) {
      val next =
          policy.choose(CarDisplaySetting.STANDARD, viewers[id], distance * distance, riding, false)
      assertEquals(expected, next)
      val tasks = mutableListOf<Pair<Long, () -> Unit>>()
      viewers.change(
          id,
          next,
          { assertTrue(shown.add(next)) },
          { assertEquals(shown, it) },
          { delay, action -> tasks.add(delay to action) },
          {
            assertTrue(shown.remove(it))
            assertTrue(shown.isNotEmpty())
          },
          {},
      )
      assertTrue(next in shown)
      tasks.sortedBy { it.first }.forEach { it.second() }
      assertEquals(setOf(expected), shown.toSet())
    }
    move(5.0, CarView.MEDIUM)
    repeat(47) {
      move(40.0, CarView.COMPACT)
      move(5.0, CarView.MEDIUM)
    }
    move(1.0, CarView.FULL, riding = true)
    move(1.0, CarView.MEDIUM)
    shown.removeAll(viewers.remove(id))
    assertTrue(shown.isEmpty())
    assertNull(viewers[id])
  }

  @Test
  fun overlappingSwitchesAndDepartureCancelStaleHides() {
    val viewers = CarViewers()
    val id = UUID.randomUUID()
    val active = setOf(CarView.FULL, CarView.COMPACT)
    val events = mutableListOf<String>()
    val tasks = mutableListOf<Pair<Long, () -> Unit>>()
    fun change(next: CarView) =
        viewers.change(
            id,
            next,
            { events.add("show $next") },
            { visible ->
              assertTrue(next in visible)
              assertTrue(viewers.obsolete(visible).isEmpty())
              events.add("mount $next")
            },
            { delay, action -> tasks.add(delay to action) },
            { events.add("hide $it") },
            { events.add("release") },
        )
    fun drain() {
      tasks.sortedBy { it.first }.forEach { it.second() }
      tasks.clear()
    }
    change(CarView.FULL)
    drain()
    events.clear()
    change(CarView.COMPACT)
    assertTrue(viewers.obsolete(active).isEmpty())
    assertEquals(listOf(1L, 3L), tasks.map { it.first })
    drain()
    assertEquals(
        listOf("show COMPACT", "mount COMPACT", "mount COMPACT", "hide FULL", "release"),
        events,
    )
    assertEquals(setOf(CarView.FULL), viewers.obsolete(active))
    events.clear()
    change(CarView.FULL)
    change(CarView.COMPACT)
    drain()
    assertEquals("hide FULL", events.single { it.startsWith("hide") })
    change(CarView.FULL)
    assertEquals(active, viewers.remove(id))
    events.clear()
    change(CarView.FULL)
    drain()
    assertEquals(listOf("show FULL", "mount FULL", "mount FULL"), events)
    for (gone in viewers.departed(emptySet())) viewers.remove(gone)
    assertEquals(active, viewers.obsolete(active))
  }

  @Test
  fun saveInOrderAndDrainOnStop(@org.junit.jupiter.api.io.TempDir dir: java.nio.file.Path) {
    val file = dir.resolve("settings.yml")
    val prefs = CarDisplayPreferences(YamlConfiguration())
    val id = UUID.randomUUID()
    io.oyasai.anybuilder.carbuilder2.pack
        .PreferenceWriter(file, java.util.logging.Logger.getAnonymousLogger())
        .use { writer ->
          for (setting in CarDisplaySetting.entries) {
            prefs[id] = setting
            writer.save(prefs.snapshot())
          }
        }
    assertEquals(
        CarDisplaySetting.PACK,
        CarDisplayPreferences(YamlConfiguration().apply { load(file.toFile()) })[id],
    )
    assertEquals(1, dir.toFile().listFiles()!!.size)
  }
}
