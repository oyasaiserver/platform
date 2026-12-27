package io.oyasai.worldgen.portal

import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.Location
import org.bukkit.World
import org.junit.jupiter.api.io.TempDir

class PortalBoundaryTest {
  @TempDir lateinit var folder: File

  private fun parse(content: String): PortalImport {
    val source = File(folder, "portals.yml")
    source.writeText(content.trimIndent())
    return parsePortals(source)
  }

  private fun world(name: String) =
      Proxy.newProxyInstance(
          World::class.java.classLoader,
          arrayOf(World::class.java),
      ) { _, method, _ ->
        check(method.name == "getName")
        name
      } as World

  @Test
  fun reversedCornersOfADottedPortalUseFloorForEachIndependentAxis() {
    val parsed =
        parse(
            """
      portals:
        station.north:
          location: 'city:2.8,-1.1,3.75:-1.1,4.9,-0.25'
          destination: 'p:station.south'
    """
        )
    val gate = parsed.portals.getValue("station.north")
    assertEquals("city:-2,-2,-1:2,4,3", gate.locationString())
    assertEquals("p:station.south", gate.destination)
    assertTrue(gate.safeTeleport)
    assertTrue(parsed.skipped.isEmpty())
  }

  @Test
  fun wholeBoundaryBlocksAreIncludedButTheirNeighborsAreOutside() {
    val gate = Portal("gate", "city", -2, -2, -1, 2, 4, 3, "p:exit")
    val city = world("city")
    for (x in listOf(-2.0, 2.99)) for (y in listOf(-2.0, 4.99)) for (z in listOf(-1.0, 3.99)) {
      assertTrue(gate.contains(Location(city, x, y, z)))
    }
    for (x in listOf(-2.01, 3.0)) assertFalse(gate.contains(Location(city, x, 0.0, 0.0)))
    for (y in listOf(-2.01, 5.0)) assertFalse(gate.contains(Location(city, 0.0, y, 0.0)))
    for (z in listOf(-1.01, 4.0)) assertFalse(gate.contains(Location(city, 0.0, 0.0, z)))
  }

  @Test
  fun matchingCoordinatesDoNotActivateAGateInAnotherWorld() {
    val gate = Portal("gate", "city", 1, 64, 1, 1, 64, 1, "p:exit")
    val city = world("city")
    val other = world("other")
    assertTrue(gate.contains(Location(city, 1.5, 64.0, 1.5)))
    assertFalse(gate.contains(Location(other, 1.5, 64.0, 1.5)))
    assertFalse(gate.contains(Location(null, 1.5, 64.0, 1.5)))
  }

  @Test
  fun invalidCornersAreSkippedWhileValidIntegerEndpointsSurvive() {
    val parsed =
        parse(
            """
      portals:
        notFinite: {location: 'city:NaN,0,0:1,1,1'}
        infinite: {location: 'city:1,2,3:0,Infinity,0'}
        tooLarge: {location: 'city:1,2,3:2147483648,0,0'}
        tooSmall: {location: 'city:-2147483649,2,3:1,0,0'}
        incomplete: {location: 'city:1,2:0,0,0'}
        limits: {location: 'city:2147483647,0,1:-2147483648,1,0'}
    """
        )
    assertEquals(
        listOf("notFinite", "infinite", "tooLarge", "tooSmall", "incomplete"),
        parsed.skipped,
    )
    assertEquals(setOf("limits"), parsed.portals.keys)
    assertEquals(
        "city:-2147483648,0,0:2147483647,1,1",
        parsed.portals.getValue("limits").locationString(),
    )
  }

  @Test
  fun missingActionTypesAreReportedSeparatelyAndActionValuesOverrideLegacyDestinations() {
    val parsed =
        parse(
            """
      portals:
        missing:
          action: {value: 'p:exit'}
          location: 'city:0,0,0:1,1,1'
        modern:
          action: {type: multiverse-destination, value: 'p:new'}
          destination: 'p:old'
          location: 'city:0,0,0:1,1,1'
    """
        )
    assertEquals(listOf("missing:<missing>"), parsed.unsupportedActions)
    assertTrue(parsed.skipped.isEmpty())
    assertEquals(setOf("modern"), parsed.portals.keys)
    assertEquals("p:new", parsed.portals.getValue("modern").destination)
  }
}
