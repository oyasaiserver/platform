package me.ankokunsan.entityPose.commands

import java.lang.reflect.Proxy
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue
import me.ankokunsan.entityPose.EntityCopyData
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.EntityType
import org.bukkit.inventory.EntityEquipment
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.EulerAngle
import org.bukkit.util.Vector

class EntityTransferTest {
  private val data =
      EntityCopyData(
          type = EntityType.ARMOR_STAND,
          offset = Vector(-0.25, 1.75, 0.5),
          yaw = -176.5f,
          pitch = 89.5f,
          customName = null,
      )

  @Test
  fun pasteUsesSignedOffsetsAndTheCopiedAnglesRatherThanTheViewersAngles() {
    val anchor = Location(null, -10.0, -64.0, 8.0, 90f, -10f)
    val paste = data.spawnLocation(anchor)
    assertEquals(Location(null, -10.25, -62.25, 8.5, -176.5f, 89.5f), paste)
    assertEquals(Location(null, -10.0, -64.0, 8.0, 90f, -10f), anchor)
    assertEquals(Vector(-0.25, 1.75, 0.5), data.offset)
  }

  @Test
  fun consecutivePastesDoNotAccumulateOffsetsOrReuseTheMutableResult() {
    val anchor = Location(null, 0.0, 0.0, 0.0)
    val first = data.spawnLocation(anchor)
    first.add(5.0, 8.0, 13.0)
    val second = data.spawnLocation(anchor)
    assertEquals(Location(null, -0.25, 1.75, 0.5, -176.5f, 89.5f), second)
    val other = data.copy(offset = Vector(0.0, -1.0, 0.0), yaw = 0f, pitch = 0f)
    assertEquals(Location(null, 0.0, -1.0, 0.0), other.spawnLocation(anchor))
  }

  // Record only what the production code asks the server to write.
  private inline fun <reified T> record(crossinline call: (String, Array<out Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        call(method.name, args ?: emptyArray())
      } as T

  private fun applyStand(snapshot: EntityCopyData): Map<String, Any?> {
    val writes = mutableMapOf<String, Any?>()
    val stand =
        record<ArmorStand> { name, args ->
          writes[name] = args.single()
          null
        }
    stand.restoreStand(snapshot)
    return writes
  }

  @Test
  fun sixDistinctRotationsKeepTheirAxesSignsAndSides() {
    val head = EulerAngle(PI / 2, 0.0, 0.0)
    val body = EulerAngle(0.0, -PI, 0.0)
    val leftArm = EulerAngle(0.0, 0.0, 0.125)
    val rightArm = EulerAngle(0.0, 0.0, -0.25)
    val leftLeg = EulerAngle(-0.5, 0.1, 0.2)
    val rightLeg = EulerAngle(0.75, -0.3, 0.4)
    val writes =
        applyStand(
            data.copy(
                headPose = head,
                bodyPose = body,
                leftArmPose = leftArm,
                rightArmPose = rightArm,
                leftLegPose = leftLeg,
                rightLegPose = rightLeg,
            )
        )
    assertEquals(head, writes["setHeadPose"])
    assertEquals(body, writes["setBodyPose"])
    assertEquals(leftArm, writes["setLeftArmPose"])
    assertEquals(rightArm, writes["setRightArmPose"])
    assertEquals(leftLeg, writes["setLeftLegPose"])
    assertEquals(rightLeg, writes["setRightLegPose"])
  }

  @Test
  fun absentLimbsAreNotResetButAnExplicitZeroPoseIsApplied() {
    val writes =
        applyStand(
            data.copy(
                hasBasePlate = false,
                hasArms = true,
                isSmall = false,
                rightArmPose = EulerAngle.ZERO,
            )
        )
    assertEquals(
        mapOf<String, Any?>(
            "setBasePlate" to false,
            "setSmall" to false,
            "setArms" to true,
            "setRightArmPose" to EulerAngle.ZERO,
        ),
        writes,
    )
  }

  @Test
  fun plateAndArmsAreIndependentOfSizeEvenWithoutAnyPose() {
    val flags = listOf(false, true)
    for (plate in flags) for (arms in flags) for (small in flags) {
      val writes = applyStand(data.copy(hasBasePlate = plate, hasArms = arms, isSmall = small))
      val case = "plate=$plate, arms=$arms, small=$small"
      assertEquals(setOf("setBasePlate", "setArms", "setSmall"), writes.keys, case)
      assertEquals(plate, writes["setBasePlate"], case)
      assertEquals(arms, writes["setArms"], case)
      assertEquals(small, writes["setSmall"], case)
    }
  }

  // No server item factory is needed to observe which stacks are cloned.
  private class Stack(private val material: Material) : ItemStack() {
    override fun getType(): Material = material

    override fun clone(): ItemStack = Stack(material)
  }

  private fun equipped(equipment: EntityEquipment): ArmorStand = record { name, _ ->
    check(name == "getEquipment") { name }
    equipment
  }

  @Test
  fun copyKeepsBothHandsAndFourArmorSlotsWithoutAliasingTheirStacks() {
    val items =
        mapOf(
            EquipmentSlot.HAND to Stack(Material.STICK),
            EquipmentSlot.OFF_HAND to Stack(Material.SHIELD),
            EquipmentSlot.HEAD to Stack(Material.IRON_HELMET),
            EquipmentSlot.CHEST to Stack(Material.IRON_CHESTPLATE),
            EquipmentSlot.LEGS to Stack(Material.IRON_LEGGINGS),
            EquipmentSlot.FEET to Stack(Material.IRON_BOOTS),
        )
    val stand =
        equipped(
            record { name, args ->
              check(name == "getItem")
              items.getValue(args.single() as EquipmentSlot)
            }
        )
    val copied = copyEquipment(stand)
    assertEquals(items.keys, copied.keys)
    for ((slot, original) in items) {
      val saved = checkNotNull(copied[slot])
      assertNotSame(original, saved)
      assertEquals(original.type, saved.type)
    }
  }

  @Test
  fun emptySlotsAndNonStandEntitiesDoNotGenerateEquipmentEntries() {
    val stand =
        equipped(
            record { name, args ->
              check(name == "getItem")
              Stack(if (args.single() == EquipmentSlot.FEET) Material.IRON_BOOTS else Material.AIR)
            }
        )
    assertEquals(setOf(EquipmentSlot.FEET), copyEquipment(stand).keys)
    assertTrue(copyEquipment(null).isEmpty())
  }

  @Test
  fun nonCreativeModesSkipEquipmentButDoNotWarnAboutEmptySnapshots() {
    val stand = record<ArmorStand> { name, _ -> error("Unexpected equipment access: $name") }
    val withItems =
        data.copy(equipment = mapOf(EquipmentSlot.HEAD to Stack(Material.CARVED_PUMPKIN)))
    for (mode in listOf(GameMode.SURVIVAL, GameMode.ADVENTURE, GameMode.SPECTATOR)) {
      assertFalse(stand.pasteEquipment(withItems, mode))
      assertTrue(stand.pasteEquipment(data, mode))
    }
    assertTrue(stand.pasteEquipment(data, GameMode.CREATIVE))
  }

  @Test
  fun creativePastesCloneEquipmentAgainForEachTarget() {
    val written = mutableListOf<Pair<EquipmentSlot, ItemStack>>()
    val stand =
        equipped(
            record { name, args ->
              check(name == "setItem")
              written += (args[0] as EquipmentSlot) to (args[1] as ItemStack)
              null
            }
        )
    val saved = Stack(Material.SHIELD)
    val withItems = data.copy(equipment = mapOf(EquipmentSlot.OFF_HAND to saved))
    repeat(2) { assertTrue(stand.pasteEquipment(withItems, GameMode.CREATIVE)) }
    assertEquals(2, written.size)
    for ((slot, item) in written) {
      assertEquals(EquipmentSlot.OFF_HAND, slot)
      assertEquals(Material.SHIELD, item.type)
      assertNotSame(saved, item)
    }
    assertNotSame(written.first().second, written.last().second)
  }
}
