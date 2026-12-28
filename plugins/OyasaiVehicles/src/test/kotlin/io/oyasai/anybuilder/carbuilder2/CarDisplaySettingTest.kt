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
    assertEquals(CarView.FULL, move(39))
    assertEquals(CarView.COMPACT, move(40))
    assertEquals(CarView.COMPACT, move(39))
    assertEquals(CarView.COMPACT, move(33))
    assertEquals(CarView.FULL, move(32))
    assertEquals(CarView.FULL, move(33))
    assertEquals(CarView.FULL, move(60, true))
  }

  @Test
  fun declinedOrUnmatchedPackUsesDistance() {
    assertEquals(
        CarView.COMPACT,
        policy.choose(CarDisplaySetting.PACK, CarView.PACK, 2500.0, false, false),
    )
    assertEquals(CarView.FULL, policy.choose(CarDisplaySetting.PACK, null, 25.0, false, false))
    assertEquals(CarView.PACK, policy.choose(CarDisplaySetting.PACK, null, 2500.0, false, true))
    assertEquals(CarView.FULL, policy.choose(CarDisplaySetting.FULL, null, 2500.0, false, true))
  }

  @Test
  fun lastNearbyViewerReleasesDetail() {
    val viewers = CarViewers()
    val a = UUID.randomUUID()
    val b = UUID.randomUUID()
    val active = setOf(CarView.FULL, CarView.COMPACT)
    viewers.change(a, CarView.FULL)
    viewers.change(b, CarView.COMPACT)
    assertTrue(viewers.obsolete(active).isEmpty())
    viewers.change(a, CarView.COMPACT)
    assertEquals(setOf(CarView.FULL), viewers.obsolete(active))
    viewers.change(a, CarView.FULL)
    for (id in viewers.departed(setOf(b))) viewers.change(id, null)
    assertEquals(setOf(CarView.FULL), viewers.obsolete(active))
    viewers.change(b, null)
    assertEquals(active, viewers.obsolete(active))
  }
}
