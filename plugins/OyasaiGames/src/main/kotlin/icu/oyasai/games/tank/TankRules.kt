package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/** 装甲の厚さ（mm）。frontSlope は車体前面の傾き（垂直から、度）。 */
class Armor(
    val front: Double,
    val frontSlope: Double,
    val side: Double,
    val rear: Double,
    val top: Double,
)

/**
 * 実車の諸元。寸法は m、速度は km/h、弾速は m/s、貫通力は垂直の均質圧延鋼板（RHA）に対する mm。 出典は docs/Projects/oyasai-games/PROJECT.md
 * の戦車の節。「推定」と書いた値は資料で確かめられなかったもの。
 */
data class TankSpec(
    val key: String,
    val label: String,
    val model: String,
    val length: Double,
    val width: Double,
    val height: Double,
    val gunLength: Double,
    val tonnes: Double,
    val horsepower: Double,
    val maxSpeedKmh: Double,
    /** 超信地旋回・信地旋回の速さ（度/秒）。推定。 */
    val hullTurnDegPerSec: Double,
    val turretTraverseDegPerSec: Double,
    val gunName: String,
    val caliberMm: Double,
    val muzzleVelocity: Double,
    val pen100m: Double,
    val pen1000m: Double,
    val reloadSeconds: Double,
    val ammo: Int,
    val gunElevation: Double,
    val gunDepression: Double,
    val mgName: String,
    val mgRoundsPerMinute: Double,
    val armor: Armor,
    /** 履帯 1 本の幅（m）。被弾・衝突の箱に使う。 */
    val trackWidth: Double,
    /** 砲塔の外形の幅・長さ（m）。被弾の箱に使う。 */
    val turretWidth: Double,
    val turretLength: Double,
    val turretArmor: Armor,
    /** 貫通したときに減る耐久（ゲーム上の値）。 */
    val damage: Double,
)

/**
 * 被弾・衝突の箱。中心 [x]・[y]・[z] は、車体の箱と履帯の箱は車体の原点（地面の中心、前が +z）から、砲塔の箱（[turret]）は砲塔の回転中心から測る（m）。
 * 砲塔の箱は砲塔の向きに、それ以外は車体の向きに回す。
 */
class HitBox(
    val label: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val width: Double,
    val height: Double,
    val length: Double,
    val armor: Armor,
    val turret: Boolean = false,
)

enum class ArmorFace(val label: String) {
  FRONT("正面"),
  SIDE("側面"),
  REAR("背面"),
  TOP("上面"),
}

/** 1 ブロック = 1 m、1 秒 = 20 tick で換算する。角度は Minecraft の yaw / pitch（yaw は右回りに増え、pitch は下向きが正）。 */
object TankRules {
  const val MAX_HP = 100.0
  const val SHELL_LIFE_TICKS = 200
  /** 弧が目に見えるよう、実物の 10 倍にしたゲーム上の値（1 tick あたりの速度の変化）。 */
  const val GRAVITY = 10 * 9.81 / 400.0
  const val MG_RANGE = 400.0
  /** 最高速のときの転輪の毎分回転数の既定。パンターの転輪（直径 860 mm）が 46 km/h で回る速さ。 */
  const val WHEEL_RPM = 280.0

  /** 速さ [speed]（ブロック/tick）のときに、転輪と軸が 1 tick に回る角度（ラジアン）。最高速で [rpm]、速さに比例。 */
  fun spinStep(spec: TankSpec, speed: Double, rpm: Double): Float =
      (speed / maxSpeed(spec) * rpm * 2 * Math.PI / 1200).toFloat()

  /** クロスヘアの先を探す距離。これより遠くを狙うと、この距離の点へ向けて撃つ。 */
  const val AIM_RANGE = 400.0
  const val MG_DAMAGE = 4.0
  /** これより浅い角度（面の法線から 70 度超）で当たると跳弾する。ゲーム上の値。 */
  const val RICOCHET_COS = 0.342

  val SPECS: List<TankSpec> = TankSpecs.all

  fun spec(key: String?): TankSpec? = SPECS.firstOrNull { it.key == (key ?: "medium") }

  fun maxSpeed(spec: TankSpec): Double = spec.maxSpeedKmh / 3.6 / 20.0

  /** 後退の最高速は前進の 1/4（推定）。 */
  fun maxReverse(spec: TankSpec): Double = maxSpeed(spec) / 4.0

  /** 加速度は出力重量比に比例させる（0.1 m/s² × hp/t、ゲーム上の近似）。 */
  fun accel(spec: TankSpec): Double = 0.1 * spec.horsepower / spec.tonnes / 400.0

  fun forwardX(yaw: Double): Double = -sin(Math.toRadians(yaw))

  fun forwardZ(yaw: Double): Double = cos(Math.toRadians(yaw))

  fun wrapYaw(yaw: Double): Double = ((yaw + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

  fun nextSpeed(spec: TankSpec, speed: Double, forward: Boolean, backward: Boolean): Double {
    val accel = accel(spec)
    val brake = accel * 3.0
    val coast = accel * 0.5
    return when {
      forward && !backward ->
          if (speed < 0.0) min(0.0, speed + brake) else min(maxSpeed(spec), speed + accel)
      backward && !forward ->
          if (speed > 0.0) max(0.0, speed - brake) else max(-maxReverse(spec), speed - accel)
      abs(speed) <= coast -> 0.0
      else -> speed - sign(speed) * coast
    }
  }

  fun nextYaw(spec: TankSpec, yaw: Double, left: Boolean, right: Boolean): Double {
    val step = spec.hullTurnDegPerSec / 20.0
    return when {
      right && !left -> wrapYaw(yaw + step)
      left && !right -> wrapYaw(yaw - step)
      else -> yaw
    }
  }

  /** 砲塔を [target] へ、1 tick に旋回できる分だけ近い向きから回す。 */
  fun traverse(spec: TankSpec, current: Double, target: Double): Double {
    val diff = wrapYaw(target - current)
    val step = spec.turretTraverseDegPerSec / 20.0
    return wrapYaw(current + diff.coerceIn(-step, step))
  }

  fun clampGunPitch(spec: TankSpec, pitch: Double): Double =
      pitch.coerceIn(-spec.gunElevation, spec.gunDepression)

  /** 着弾の爆発の強さ（バニラの爆発の power、TNT は 4）。口径に比例し、75mm で 2。ゲーム上の値。 */
  fun splashPower(caliberMm: Double): Float = (caliberMm / 37.5).toFloat()

  /** 距離（m）での貫通力。100m と 1000m の値を直線でつなぎ、100m より近いと 100m の値。 */
  fun penetration(spec: TankSpec, distance: Double): Double {
    val d = max(distance, 100.0)
    return max(0.0, spec.pen100m + (spec.pen1000m - spec.pen100m) * (d - 100.0) / 900.0)
  }

  /** 面の法線（車体の向き基準。前が +z）。前面は frontSlope だけ上へ傾ける。向きの符号は [impactCos] で消える。 */
  /**
   * 車体 1・履帯 左右 2・砲塔 1 の箱。[deck] は車体の上面（砲塔の回転中心）の高さ。車体は上面まで、履帯は上面の 7 割の高さまで（ゲーム上の値）。
   * 履帯の装甲は車体の側面と同じにする。
   */
  fun hitBoxes(spec: TankSpec, deck: Double): List<HitBox> {
    val track = spec.trackWidth
    val trackHeight = deck * 0.7
    val trackArmor = Armor(spec.armor.side, 0.0, spec.armor.side, spec.armor.side, spec.armor.top)
    val turretHeight = maxOf(spec.height - deck, 0.5)
    fun trackBox(side: Double) =
        HitBox(
            "履帯",
            side * (spec.width - track) / 2,
            trackHeight / 2,
            0.0,
            track,
            trackHeight,
            spec.length,
            trackArmor,
        )
    return listOf(
        HitBox("車体", 0.0, deck / 2, 0.0, spec.width - 2 * track, deck, spec.length, spec.armor),
        trackBox(-1.0),
        trackBox(1.0),
        HitBox(
            "砲塔",
            0.0,
            turretHeight / 2,
            0.0,
            spec.turretWidth,
            turretHeight,
            spec.turretLength,
            spec.turretArmor,
            turret = true,
        ),
    )
  }

  /**
   * 縦軸まわりに [yaw]（ラジアン、Bukkit の rotateAroundY(-yaw) と同じ向き）だけ回した長方形（中心 [cx]・[cz]、半幅 [halfWidth]、半長
   * [halfLength]）と、 軸に平行な長方形が重なるか。分離軸判定で、軸は両方の辺の向きの 4 本。接しているだけなら重ならない。
   */
  fun overlapsXZ(
      cx: Double,
      cz: Double,
      halfWidth: Double,
      halfLength: Double,
      yaw: Double,
      minX: Double,
      minZ: Double,
      maxX: Double,
      maxZ: Double,
  ): Boolean {
    val c = cos(yaw)
    val s = sin(yaw)
    val bx = (minX + maxX) / 2
    val bz = (minZ + maxZ) / 2
    val bhx = (maxX - minX) / 2
    val bhz = (maxZ - minZ) / 2
    for ((ax, az) in listOf(1.0 to 0.0, 0.0 to 1.0, c to s, -s to c)) {
      val rect = halfWidth * abs(c * ax + s * az) + halfLength * abs(-s * ax + c * az)
      val block = bhx * abs(ax) + bhz * abs(az)
      if (abs((cx - bx) * ax + (cz - bz) * az) >= rect + block - 1.0e-9) return false
    }
    return true
  }

  fun normal(armor: Armor, face: ArmorFace): DoubleArray {
    val slope = Math.toRadians(armor.frontSlope)
    return when (face) {
      ArmorFace.FRONT -> doubleArrayOf(0.0, sin(slope), cos(slope))
      ArmorFace.REAR -> doubleArrayOf(0.0, 0.0, -1.0)
      ArmorFace.SIDE -> doubleArrayOf(1.0, 0.0, 0.0)
      ArmorFace.TOP -> doubleArrayOf(0.0, 1.0, 0.0)
    }
  }

  fun thickness(armor: Armor, face: ArmorFace): Double =
      when (face) {
        ArmorFace.FRONT -> armor.front
        ArmorFace.SIDE -> armor.side
        ArmorFace.REAR -> armor.rear
        ArmorFace.TOP -> armor.top
      }

  /** 砲弾の向き（車体の向き基準）と面の法線のなす角の cos。 */
  fun impactCos(dx: Double, dy: Double, dz: Double, normal: DoubleArray): Double {
    val length = sqrt(dx * dx + dy * dy + dz * dz)
    if (length < 1.0e-9) return 1.0
    return abs(dx * normal[0] + dy * normal[1] + dz * normal[2]) / length
  }
}
