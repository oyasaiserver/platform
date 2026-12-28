package io.oyasai.anybuilder.carbuilder2.layout

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.EntityRuntime
import java.util.LinkedHashMap
import kotlin.math.PI
import kotlin.math.sin
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

fun CarBuilder2EntityData.reOffsetDisplayMapImpl(
    type: CarBuilder2EntityType,
    newOffset: Map<Int, Vector>,
) {
  this.reOffsetDisplay(type, newOffset.toMutableMap())
}

fun CarBuilder2EntityData.saveDefImpl(type: CarBuilder2EntityType) {
  renderState.invalidate()
  val map = LinkedHashMap<org.bukkit.entity.BlockDisplay, Transformation>()
  this.display[type]?.values?.forEach { set ->
    set.forEach { blockDisplay -> map[blockDisplay] = blockDisplay.transformation }
  }
  this.displayDef[type] = map
}

fun CarBuilder2EntityData.reOffsetDisplayImpl(
    type: CarBuilder2EntityType,
    newOffset: MutableMap<Int, Vector>,
) {
  renderState.invalidate()
  val currentTypeMap = this.display[type] ?: return
  val hitKeys = mutableListOf<Pair<Int, Vector>>()

  for ((key, displays) in currentTypeMap) {
    val offset = newOffset[key.first]
    if (offset != null) {
      hitKeys.add(key)
      val diff = offset.clone().subtract(key.second)

      if (type == CarBuilder2EntityType.Body) {
        this.bodyReOffset.add(diff)
        val pivotY = BuilderSpawnSupport.DISPLAY_PIVOT_Y_OFFSET
        val bodyDef = this.displayDef[CarBuilder2EntityType.Body]
        for ((partType, allTypeMap) in this.display) {
          for (displaySet in allTypeMap.values) {
            for (blockDisplay in displaySet) {
              if (partType == CarBuilder2EntityType.Body && EntityRuntime.optimized) {
                val def = bodyDef?.get(blockDisplay) ?: blockDisplay.transformation
                blockDisplay.transformation =
                    Transformation(
                        Vector3f(def.translation)
                            .add(this.bodyReOffset.toVector3f())
                            .add(0f, pivotY, 0f),
                        def.leftRotation,
                        def.scale,
                        def.rightRotation,
                    )
                blockDisplay.setRotation(-this.setYaw, this.pitch)
              } else {
                val trans = blockDisplay.transformation
                blockDisplay.transformation =
                    Transformation(
                        Vector3f(trans.translation)
                            .add(diff.toVector3f())
                            .rotateY(Math.toRadians(this.setYaw.toDouble()).toFloat()),
                        Quaternionf(trans.leftRotation)
                            .rotationX(Math.toRadians(this.pitch.toDouble()).toFloat())
                            .rotateY(Math.toRadians(this.setYaw.toDouble()).toFloat()),
                        trans.scale,
                        trans.rightRotation,
                    )
              }
            }
          }
        }
        if (EntityRuntime.optimized) {
          renderState.bodyUsesEntityRotation = true
        }
      } else {
        for (blockDisplay in displays) {
          val trans = blockDisplay.transformation
          blockDisplay.transformation =
              Transformation(
                  Vector3f(trans.translation)
                      .add(diff.toVector3f())
                      .rotateY(Math.toRadians(this.setYaw.toDouble()).toFloat()),
                  Quaternionf(trans.leftRotation)
                      .rotationX(Math.toRadians(this.pitch.toDouble()).toFloat())
                      .rotateY(Math.toRadians(this.setYaw.toDouble()).toFloat()),
                  trans.scale,
                  trans.rightRotation,
              )
        }
      }
    }
  }

  for (oldKey in hitKeys) {
    val displays = currentTypeMap.remove(oldKey)
    if (displays != null) {
      newOffset[oldKey.first]?.let { offset ->
        val newKey = oldKey.first to offset
        currentTypeMap[newKey] = displays
      }
    }
  }

  this.wheelZ = this.wheelZ()
  this.handleAddYawFix = (1f - sin(PI.toFloat() / 180f * this.wheelZ * 3.14f)) / 32f
}

fun CarBuilder2EntityData.wheelZImpl(): Float {
  var maxZ = 0.0
  var minZ = 0.0

  display[CarBuilder2EntityType.Wheel]?.keys?.forEach { pair ->
    val z = pair.second.z
    if (z > maxZ) maxZ = z
    if (z < minZ) minZ = z
  }

  display[CarBuilder2EntityType.Wheel2]?.keys?.forEach { pair ->
    val z = pair.second.z
    if (z > maxZ) maxZ = z
    if (z < minZ) minZ = z
  }

  return (maxZ - minZ).toFloat()
}
