package icu.oyasai.games.tank

import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.ItemStack
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f

internal fun prepare(display: Display) {
  display.isPersistent = false
  display.viewRange = 4.0f
  display.teleportDuration = 2
  display.interpolationDuration = 2
  display.interpolationDelay = 0
}

private fun rotation(yaw: Double, pitch: Double) =
    Quaternionf().rotationYXZ(Math.toRadians(-yaw).toFloat(), Math.toRadians(pitch).toFloat(), 0f)

/** 砲塔の旋回と砲身の仰俯角は予告中も出撃中も同じ座標系で計算する。 */
internal class TankPose(
    model: TankModel,
    hullYaw: Double,
    turretYaw: Double,
    pitch: Double,
    private val spin: Float,
) {
  private val hull = rotation(hullYaw, 0.0)
  private val turret = rotation(turretYaw, 0.0)
  private val pivot = Vector3f(model.pivot).rotate(hull)
  private val root = Vector3f(model.gunRoot).rotate(turret).add(pivot)
  private val down = (-model.seatY).toFloat()
  private val groups =
      mapOf(
          Group.HULL to Matrix4f().translation(0f, down, 0f).rotate(hull),
          Group.TURRET to Matrix4f().translation(pivot.x, pivot.y + down, pivot.z).rotate(turret),
          Group.BARREL to
              Matrix4f()
                  .translation(root.x, root.y + down, root.z)
                  .rotate(rotation(turretYaw, pitch)),
      )

  fun transform(part: ModelPart): Matrix4f {
    val next = Matrix4f(groups.getValue(part.group))
    part.axle?.let { next.translate(it).rotateX(spin).translate(-it.x, -it.y, -it.z) }
    next.mul(part.local)
    if (part.axle != null) next.translate(0.5f, 0.5f, 0.5f)
    return next
  }
}

/** 予告中は外観だけを組む。全パーツを取り付けてから Tank に引き渡す。 */
internal class TankVisuals(val model: TankModel, spawn: Location) {
  private val world = requireNotNull(spawn.world)
  private val at = Location(world, spawn.x, spawn.y + model.seatY, spawn.z)
  val seat = world.spawn(at, ItemDisplay::class.java, ::prepare)
  private val initial = TankPose(model, spawn.yaw.toDouble(), spawn.yaw.toDouble(), 0.0, 0f)
  private val displays = mutableListOf<Display>()
  private val sent = mutableListOf<Matrix4f>()
  private var mounted = false

  val remaining: Int
    get() = model.parts.size - displays.size

  val valid: Boolean
    get() = seat.isValid && displays.all { it.isValid }

  fun build(limit: Int) {
    repeat(minOf(remaining, limit)) {
      val part = model.parts[displays.size]
      val matrix = initial.transform(part)
      fun setup(display: Display) {
        prepare(display)
        display.setTransformationMatrix(matrix)
      }
      val display =
          if (part.block != null && part.axle == null)
              world.spawn(at, BlockDisplay::class.java) {
                it.block = Bukkit.createBlockData(part.block)
                setup(it)
              }
          else
              world.spawn(at, ItemDisplay::class.java) {
                it.setItemStack(part.item ?: blockItem(part.block!!))
                setup(it)
              }
      displays.add(display)
      sent.add(matrix)
    }
  }

  // 乗客一覧を毎 tick 送り直さないよう、全ての表示がそろった時だけ土台に乗せる。
  fun mount() {
    if (mounted) return
    check(remaining == 0)
    displays.forEach { check(seat.addPassenger(it)) }
    mounted = true
  }

  private fun blockItem(block: String): ItemStack =
      ItemStack(Material.matchMaterial(block.substringBefore('[')) ?: error("unknown block $block"))

  fun render(pose: TankPose) {
    displays.forEachIndexed { index, display ->
      val next = pose.transform(model.parts[index])
      // interpolationDelay は同じ値を送っても補間をやり直す。静止時の揺れを防ぐ。
      if (next != sent[index]) {
        display.setTransformationMatrix(next)
        display.interpolationDelay = 0
        sent[index] = next
      }
    }
  }

  fun remove() {
    seat.remove()
    displays.forEach { it.remove() }
  }
}
