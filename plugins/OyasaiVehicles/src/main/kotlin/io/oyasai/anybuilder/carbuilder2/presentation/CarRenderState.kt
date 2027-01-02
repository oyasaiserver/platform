package io.oyasai.anybuilder.carbuilder2.presentation

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2DisplayType
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.runtime.EntityRuntime
import kotlin.math.floor
import org.bukkit.entity.Display
import org.bukkit.entity.Display.Brightness
import org.bukkit.util.Vector

/** 前回実際に書いた姿勢。イベントモード中に省略した車輪はここを進めない。 */
internal class CarRenderState {
  private var body: Body? = null
  private var wheels: Wheels? = null
  private var lamps: Lamps? = null
  var bodyUsesEntityRotation: Boolean = false
  val ambient = mutableMapOf<CarBuilder2EntityType, List<Display>>()
  val brightness = mutableMapOf<CarBuilder2DisplayType, Brightness>()

  private var fallbackBodyTick: Int = 0
  private var fallbackBodyDirty: Boolean = false
  private var lastFallbackYawByte: Int = Int.MIN_VALUE
  private var lastFallbackPitchByte: Int = Int.MIN_VALUE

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
    fallbackBodyTick = 0
    fallbackBodyDirty = false
    lastFallbackYawByte = Int.MIN_VALUE
    lastFallbackPitchByte = Int.MIN_VALUE
  }

  fun updateBody(yaw: Float, pitch: Float): Boolean {
    val next = Body(yaw, pitch)
    if (EntityRuntime.optimized && body == next) return false
    body = next
    return true
  }

  /**
   * Throttles entity-rotation updates for large pack-less BlockDisplay bodies (> 32 parts) to
   * [cadence]-tick intervals while interpolating smoothly on the client (`teleportDuration = 4`),
   * skipping no-op quantized byte angles and immediately flushing the final resting angle.
   */
  fun shouldFlushFallbackBody(
      entityYaw: Float,
      pitch: Float,
      bodyChanged: Boolean,
      cadence: Int = FALLBACK_ROTATION_CADENCE,
  ): Boolean {
    if (!EntityRuntime.optimized) return bodyChanged
    val yawByte = packDegrees(entityYaw)
    val pitchByte = packDegrees(pitch)
    val packedChanged = yawByte != lastFallbackYawByte || pitchByte != lastFallbackPitchByte
    if (!packedChanged) {
      fallbackBodyDirty = false
      return false
    }
    if (!bodyChanged) {
      // Turning stopped while a deferred angle was still pending -> flush exact final angle now.
      if (!fallbackBodyDirty) return false
      fallbackBodyDirty = false
      fallbackBodyTick = 0
      lastFallbackYawByte = yawByte
      lastFallbackPitchByte = pitchByte
      return true
    }
    val first = lastFallbackYawByte == Int.MIN_VALUE
    fallbackBodyDirty = true
    fallbackBodyTick++
    if (first || fallbackBodyTick >= cadence) {
      fallbackBodyDirty = false
      fallbackBodyTick = 0
      lastFallbackYawByte = yawByte
      lastFallbackPitchByte = pitchByte
      return true
    }
    return false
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

  companion object {
    const val FALLBACK_ROTATION_CADENCE = 4
    const val LARGE_BODY_THRESHOLD = 32

    fun packDegrees(degrees: Float): Int = floor(degrees * 256.0f / 360.0f).toInt() and 0xFF
  }
}

internal enum class WheelUpdate {
  NONE,
  FRONT,
  ALL,
}
