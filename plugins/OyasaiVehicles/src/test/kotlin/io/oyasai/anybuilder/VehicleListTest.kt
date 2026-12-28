package io.oyasai.anybuilder

import io.oyasai.anybuilder.runtime.*
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.*
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player

class VehicleListTest {
  private inline fun <reified E : Entity> entity(): E {
    val id = UUID.randomUUID()
    return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(E::class.java)) {
        self,
        method,
        args ->
      when (method.name) {
        "getUniqueId" -> id
        "hashCode" -> id.hashCode()
        "equals" -> self === args[0]
        else -> error(method.name)
      }
    } as E
  }

  @Test
  fun lifecycle() {
    val driver = entity<BlockDisplay>()
    val passenger = entity<BlockDisplay>()
    val body = entity<ArmorStand>()
    val anchor = entity<BlockDisplay>()
    val driverHitbox = entity<Interaction>()
    val passengerHitbox = entity<Interaction>()
    val data =
        object : VehicleEntityData {
          override val seatArmorStands =
              mutableMapOf<Pair<Int, Entity>, Unit>(
                  (0 to driver) to Unit,
                  (1 to passenger) to Unit,
              )
          override val seatHitboxes =
              mapOf(driver.uniqueId to driverHitbox, passenger.uniqueId to passengerHitbox)
          override val seatMountByHitbox =
              mapOf<UUID, Entity>(
                  driverHitbox.uniqueId to driver,
                  passengerHitbox.uniqueId to passenger,
              )
          override val displayAnchor = anchor
          override val bodyArmorStands = mutableListOf(body)
          override val displayList = mutableSetOf<Display>()
          override var exit = false
          override var owner: UUID? = UUID.randomUUID()
          override val summoner: Player? = null

          override fun exitTask() {}
        }
    val list =
        object : BaseVehicleEntityList<VehicleEntityData>() {
          override val cache = linkedSetOf<VehicleEntityData>()
        }
    list.addEntity(data)
    assertSame(data, list.checkDrivingSeat(driver.uniqueId))
    assertNull(list.checkDrivingSeat(passenger.uniqueId))
    assertTrue(list.checkSeatArmorStand(passenger.uniqueId))
    assertFalse(list.checkSeatArmorStand(body.uniqueId))
    assertSame(data, list.checkDrivingSeat(driverHitbox.uniqueId))
    assertNull(list.checkDrivingSeat(passengerHitbox.uniqueId))
    assertTrue(list.checkSeatArmorStand(passengerHitbox.uniqueId))
    assertSame(driver, list.resolveSeatEntity(driverHitbox.uniqueId))
    assertSame(driver, list.resolveSeatEntity(driver.uniqueId))
    val all = listOf(driver, passenger, body, anchor, driverHitbox, passengerHitbox)
    for (entity in all) assertSame(data, list.getData(entity.uniqueId))
    data.owner = null
    list.removeEntity(data)
    for (entity in all) assertFalse(list.checkArmorStandUUID(entity.uniqueId))
    assertNull(list.checkDrivingSeat(driverHitbox.uniqueId))
    assertFalse(list.checkSeatArmorStand(passengerHitbox.uniqueId))
    assertNull(list.resolveSeatEntity(driverHitbox.uniqueId))
    assertNull(list.checkDrivingSeat(driver.uniqueId))
    assertFalse(list.checkSeatArmorStand(passenger.uniqueId))
  }
}
