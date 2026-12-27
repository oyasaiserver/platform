package icu.oyasai.games.weapons

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import org.bukkit.util.Vector

internal fun automaticShotTick(shot: Int, rate: Int): Int =
    ceil(shot * 1200.0 / (240 + 60 * rate.coerceIn(1, 16))).toInt()

internal fun reloadTransfer(
    needed: Int,
    available: Int,
    magazine: Boolean,
    individual: Boolean,
): Int =
    if (needed <= 0 || available <= 0) 0
    else if (magazine) needed else min(if (individual) 1 else needed, available)

/** Oriented cuboid against a victim bounding box, returning distance along the beam. */
internal fun energyIntersection(
    center: Vector,
    half: Vector,
    direction: Vector,
    radius: Double,
    range: Double,
): Double? {
  val up = if (kotlin.math.abs(direction.y) > .99) Vector(1.0, 0.0, 0.0) else Vector(0.0, 1.0, 0.0)
  val horizontal = direction.clone().crossProduct(up).normalize()
  val vertical = horizontal.clone().crossProduct(direction).normalize()
  fun bound(axis: Vector) =
      kotlin.math.abs(axis.x) * half.x +
          kotlin.math.abs(axis.y) * half.y +
          kotlin.math.abs(axis.z) * half.z
  val along = center.dot(direction)
  return if (
      along + bound(direction) < 0 ||
          along - bound(direction) > range ||
          kotlin.math.abs(center.dot(horizontal)) > radius + bound(horizontal) ||
          kotlin.math.abs(center.dot(vertical)) > radius + bound(vertical)
  )
      null
  else max(0.0, along - bound(direction))
}

internal fun firearmShotDelay(
    action: String,
    delay: Int,
    open: Int,
    close: Int,
    after: Int,
    ignoreAction: Boolean,
): Int =
    if (!ignoreAction && action.lowercase(Locale.ROOT) in setOf("bolt", "pump", "lever"))
        open + close + after
    else delay

internal fun requiresInventoryAmmo(
    enabled: Boolean,
    reload: Boolean,
    takeOnReload: Boolean,
): Boolean = enabled && (!reload || !takeOnReload)

// Fireballs explode on terrain too; ordinary bullets require the configured impact-anything flag.
internal fun projectileImpactTriggers(kind: String, livingHit: Boolean): Boolean =
    livingHit || kind.equals("fireball", true)

/** Pump reloads insert shells without opening or closing the chamber. */
internal fun reloadActionType(action: String): String =
    if (action.equals("pump", true)) "" else action.lowercase(Locale.ROOT)

/** The generation distinguishes switching away and back to the same weapon in the same slot. */
internal fun sameFiringSequence(
    startedGeneration: Int,
    currentGeneration: Int,
    startedSlot: Int,
    currentSlot: Int,
): Boolean = startedGeneration == currentGeneration && startedSlot == currentSlot

internal fun reloadOpenSymbol(action: String, current: String): String =
    when (action.lowercase(Locale.ROOT)) {
      "break",
      "revolver" -> "▫"
      "bolt",
      "lever" -> "_"
      else -> current
    }

internal fun weaponAmmoName(
    name: String,
    action: String?,
    count: Int,
    left: Int? = null,
    right: Int = count,
    reloading: Boolean = false,
): String =
    name +
        (if (left == null) (if (action == null) "" else " $action") + " «$count»"
        else " «$left | $right»") +
        if (reloading) "ᴿ" else ""
