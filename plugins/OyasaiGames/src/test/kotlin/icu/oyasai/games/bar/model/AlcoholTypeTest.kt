package icu.oyasai.games.bar.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AlcoholTypeTest {

  @Test
  fun testAlcoholTypeValues() {
    assertEquals(7, AlcoholType.entries.size)

    val beer = AlcoholType.BEER
    assertEquals("beer", beer.id)
    assertEquals(5.0, beer.abv)
    assertEquals(6.0, beer.bacIncrease)

    val detox = AlcoholType.DETOX_WATER
    assertEquals("detox_water", detox.id)
    assertEquals(0.0, detox.abv)
    assertTrue(detox.bacIncrease < 0, "Detox water must reduce BAC")
  }

  @Test
  fun testFromId() {
    assertEquals(AlcoholType.BEER, AlcoholType.fromId("beer"))
    assertEquals(AlcoholType.BEER, AlcoholType.fromId("BEER"))
    assertEquals(AlcoholType.WINE, AlcoholType.fromId("wine"))
    assertEquals(AlcoholType.SAKE, AlcoholType.fromId("sake"))
    assertEquals(AlcoholType.WHISKY, AlcoholType.fromId("whisky"))
    assertEquals(AlcoholType.TEQUILA, AlcoholType.fromId("tequila"))
    assertEquals(AlcoholType.SPIRYTUS, AlcoholType.fromId("spirytus"))
    assertEquals(AlcoholType.DETOX_WATER, AlcoholType.fromId("detox_water"))
    assertNull(AlcoholType.fromId("invalid_drink_xyz"))
  }

  @Test
  fun testConstants() {
    assertEquals(1.6f, AlcoholType.CONSUME_SECONDS)
    assertEquals("alcohol_id", AlcoholType.ALCOHOL_PDC_KEY_NAME)
  }
}
