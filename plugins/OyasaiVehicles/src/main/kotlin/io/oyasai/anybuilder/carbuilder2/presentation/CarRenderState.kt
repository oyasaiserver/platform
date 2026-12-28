package io.oyasai.anybuilder.carbuilder2.presentation

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2DisplayType
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.runtime.EntityRuntime
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display.Brightness
import org.bukkit.util.Vector

/** 前回実際に書いた姿勢。イベントモード中に省略した車輪はここを進めない。 */
internal class CarRenderState {
  private var body: Body? = null
  private var wheels: Wheels? = null
  private var lamps: Lamps? = null
  var bodyUsesEntityRotation: Boolean = false
  val ambient = mutableMapOf<CarBuilder2EntityType, List<BlockDisplay>>()
  val brightness = mutableMapOf<CarBuilder2DisplayType, Brightness>()

  private data class Body(val yaw: Float, val pitch: Float)

  private data class Wheels(
      val yaw: Float,
      val rpm: Double,
      val steering: Double,
      val offset: Offset,
  )

  private data class Lamps(
      val yaw: Float,
      val pitch: Float,
      val angle: Float,
      val offset: Offset,
      val pivot: Offset,
  )

  // Bukkit Vector.equals は微小な差を無視する。設定の変更も正確に反映する。
  private data class Offset(val x: Double, val y: Double, val z: Double) {
    constructor(v: Vector) : this(v.x, v.y, v.z)
  }

  fun invalidate() {
    body = null
    wheels = null
    lamps = null
    bodyUsesEntityRotation = false
  }

  fun updateBody(yaw: Float, pitch: Float): Boolean {
    val next = Body(yaw, pitch)
    if (EntityRuntime.optimized && body == next) return false
    body = next
    return true
  }

  fun updateWheels(yaw: Float, rpm: Double, steering: Double, offset: Vector): WheelUpdate {
    val next = Wheels(yaw, rpm, steering, Offset(offset))
    val previous = wheels
    if (EntityRuntime.optimized && previous == next) return WheelUpdate.NONE
    wheels = next
    return if (EntityRuntime.optimized && previous?.copy(steering = steering) == next)
        WheelUpdate.FRONT
    else WheelUpdate.ALL
  }

  fun updateLamps(yaw: Float, pitch: Float, angle: Float, offset: Vector, pivot: Vector): Boolean {
    val next = Lamps(yaw, pitch, angle, Offset(offset), Offset(pivot))
    if (EntityRuntime.optimized && lamps == next) return false
    lamps = next
    return true
  }
}

internal enum class WheelUpdate {
  NONE,
  FRONT,
  ALL,
}
