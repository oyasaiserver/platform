package io.oyasai.anybuilder.carbuilder2.presentation

import org.bukkit.util.Vector
import org.joml.Vector3f

/** 同じ角度の部品で三角関数を共有する。Vector3f.rotateX/rotateY と演算順序を揃える。 */
internal class PartRotation(pitch: Float, yaw: Float) {
  private val sinX = org.joml.Math.sin(pitch)
  private val cosX = org.joml.Math.cosFromSin(sinX, pitch)
  private val sinY = org.joml.Math.sin(yaw)
  private val cosY = org.joml.Math.cosFromSin(sinY, yaw)

  fun rotate(v: Vector3f): Vector3f {
    v.set(v.x, v.y * cosX - v.z * sinX, v.y * sinX + v.z * cosX)
    return rotateY(v)
  }

  fun rotateY(v: Vector3f): Vector3f = v.set(v.x * cosY + v.z * sinY, v.y, -v.x * sinY + v.z * cosY)
}

/** 車輪のローカル座標はオフセットを加えるまで倍精度を保つ。 */
internal class WheelRotation(rpm: Double, steering: Double) {
  private val sinX = Math.sin(rpm)
  private val cosX = Math.cos(rpm)
  private val sinY = Math.sin(steering)
  private val cosY = Math.cos(steering)

  fun rotate(v: Vector3f, front: Boolean): Vector {
    val y = cosX * v.y - sinX * v.z
    val z = sinX * v.y + cosX * v.z
    return if (front) Vector(cosY * v.x + sinY * z, y, -sinY * v.x + cosY * z)
    else Vector(v.x.toDouble(), y, z)
  }
}
