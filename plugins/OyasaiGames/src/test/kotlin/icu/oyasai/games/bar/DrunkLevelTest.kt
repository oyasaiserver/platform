package icu.oyasai.games.bar

import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.model.DrunkLevel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DrunkLevelTest {

  @Test
  fun testDrunkLevelFromBac() {
    assertEquals(DrunkLevel.SOBER, DrunkLevel.fromBac(0.0))
    assertEquals(DrunkLevel.SOBER, DrunkLevel.fromBac(10.0))
    assertEquals(DrunkLevel.SOBER, DrunkLevel.fromBac(19.9))

    assertEquals(DrunkLevel.TIPSY, DrunkLevel.fromBac(20.0))
    assertEquals(DrunkLevel.TIPSY, DrunkLevel.fromBac(39.9))

    assertEquals(DrunkLevel.ECSTASY, DrunkLevel.fromBac(40.0))
    assertEquals(DrunkLevel.ECSTASY, DrunkLevel.fromBac(50.0))
    assertEquals(DrunkLevel.ECSTASY, DrunkLevel.fromBac(54.9))

    assertEquals(DrunkLevel.DRUNK, DrunkLevel.fromBac(55.0))
    assertEquals(DrunkLevel.DRUNK, DrunkLevel.fromBac(79.9))

    assertEquals(DrunkLevel.VERY_DRUNK, DrunkLevel.fromBac(80.0))
    assertEquals(DrunkLevel.VERY_DRUNK, DrunkLevel.fromBac(99.9))

    assertEquals(DrunkLevel.BLACKOUT, DrunkLevel.fromBac(100.0))
    assertEquals(DrunkLevel.BLACKOUT, DrunkLevel.fromBac(150.0))
  }

  @Test
  fun testBlackoutFlag() {
    assertFalse(DrunkLevel.SOBER.isBlackout)
    assertFalse(DrunkLevel.TIPSY.isBlackout)
    assertFalse(DrunkLevel.DRUNK.isBlackout)
    assertFalse(DrunkLevel.VERY_DRUNK.isBlackout)
    assertFalse(DrunkLevel.ECSTASY.isBlackout)
    assertTrue(DrunkLevel.BLACKOUT.isBlackout)
  }

  @Test
  fun testAlcoholTypes() {
    val spirytus = AlcoholType.fromId("spirytus")
    assertNotNull(spirytus)
    assertEquals(96.0, spirytus?.abv)
    assertEquals(70.0, spirytus?.bacIncrease)

    val beer = AlcoholType.fromId("beer")
    assertNotNull(beer)
    assertEquals(5.0, beer?.abv)

    val detox = AlcoholType.fromId("detox_water")
    assertNotNull(detox)
    assertEquals(-15.0, detox?.bacIncrease)
  }
}
