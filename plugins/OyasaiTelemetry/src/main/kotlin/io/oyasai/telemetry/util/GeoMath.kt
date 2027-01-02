package io.oyasai.telemetry.util

import java.util.UUID
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.floor
import kotlin.math.sqrt

object GeoMath {
  /** Quantizes yaw degrees to 16 bins (0..15, 22.5 deg each). */
  fun yawBin(yawDeg: Float): Int {
    val normalized = ((yawDeg % 360f) + 360f) % 360f
    return (floor(normalized / 22.5f).toInt()) and 0x0F
  }

  /** Coarse 256-block region coordinate. */
  fun regionCoord(blockCoord: Int): Int = Math.floorDiv(blockCoord, 256)

  /** Shortest angular difference between two angles in degrees (0..180). */
  fun angleDiffDeg(a: Float, b: Float): Float {
    val diff = abs(((a - b) % 360f + 540f) % 360f - 180f)
    return diff
  }

  /** Angle in degrees between normalized or unnormalized direction vectors (0..180). */
  fun vectorAngleDeg(
      ax: Double,
      ay: Double,
      az: Double,
      bx: Double,
      by: Double,
      bz: Double,
  ): Double {
    val normA = sqrt(ax * ax + ay * ay + az * az)
    val normB = sqrt(bx * bx + by * by + bz * bz)
    if (normA < 1e-9 || normB < 1e-9) return 180.0
    val cos = ((ax * bx + ay * by + az * bz) / (normA * normB)).coerceIn(-1.0, 1.0)
    return Math.toDegrees(acos(cos))
  }

  /** Picks the mode UUID with deterministic tie-breaking; returns null if empty. */
  fun pickMode(counts: Map<UUID, Int>): UUID? =
      counts.entries
          .maxWithOrNull(
              compareBy<Map.Entry<UUID, Int>> { it.value }.thenByDescending { it.key.toString() }
          )
          ?.key

  /** Clamps coordinates to MariaDB MEDIUMINT / SMALLINT ranges. */
  fun clampMediumInt(v: Int): Int = v.coerceIn(-8_388_608, 8_388_607)

  fun clampSmallInt(v: Int): Int = v.coerceIn(-32_768, 32_767)

  fun clampUnsignedSmallInt(v: Int): Int = v.coerceIn(0, 65_535)
}
