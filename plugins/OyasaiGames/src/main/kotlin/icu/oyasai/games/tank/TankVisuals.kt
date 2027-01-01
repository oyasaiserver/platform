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

private const val VIEW_RANGE = 4.0f

internal fun prepare(display: Display) {
  display.isPersistent = false
  display.viewRange = VIEW_RANGE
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
    if (part.spin) next.translate(0.5f, 0.5f, 0.5f)
    return next
  }
}

/** 予告中は外観だけを組む。全パーツを取り付けてから Tank に引き渡す。 */
internal class TankVisuals(
    val model: TankModel,
    spawn: Location,
    private val pack: TankPack,
    packed: List<ModelPart>?,
) {
  private val world = requireNotNull(spawn.world)
  private val at = Location(world, spawn.x, spawn.y + model.seatY, spawn.z)
  val seat = world.spawn(at, ItemDisplay::class.java, ::prepare)
  private val initial = TankPose(model, spawn.yaw.toDouble(), spawn.yaw.toDouble(), 0.0, 0f)
  // 通常版の乗客一覧もパック利用者へ流れないよう、方式ごとに土台を分ける。
  private val parts = if (packed == null) model.parts else packed + model.parts
  private val packedCount = packed?.size ?: 0

  private fun carrier(light: Boolean) =
      world.spawn(at, ItemDisplay::class.java) {
        prepare(it)
        pack.register(it, light)
      }

  private val normal = if (packed == null) seat else carrier(false)
  private val compact = if (packed == null) null else carrier(true)
  private val displays = mutableListOf<Display>()
  private val sent = mutableListOf<Matrix4f>()
  private var mounted = false

  val remaining: Int
    get() = parts.size - displays.size

  val valid: Boolean
    get() =
        seat.isValid && normal.isValid && compact?.isValid != false && displays.all { it.isValid }

  private var hidden = false

  /** 追跡を切ると再表示時に全部が再送される。出直し中は描画距離だけをゼロにする。 */
  fun build(limit: Int, concealed: Boolean = false) {
    if (concealed && !hidden) {
      hidden = true
      seat.teleportDuration = 0
    }
    repeat(minOf(remaining, limit)) {
      val part = parts[displays.size]
      val matrix = initial.transform(part)
      fun setup(display: Display) {
        prepare(display)
        if (hidden) display.viewRange = 0f
        display.setTransformationMatrix(matrix)
        if (compact != null) pack.register(display, displays.size < packedCount)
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
    if (compact != null) {
      check(seat.addPassenger(normal))
      check(seat.addPassenger(compact))
    }
    displays.forEachIndexed { index, display ->
      val carrier = if (index < packedCount) checkNotNull(compact) else normal
      check(carrier.addPassenger(display))
    }
    mounted = true
  }

  private fun blockItem(block: String): ItemStack =
      ItemStack(Material.matchMaterial(block.substringBefore('[')) ?: error("unknown block $block"))

  fun render(pose: TankPose) {
    displays.forEachIndexed { index, display ->
      val next = pose.transform(parts[index])
      // interpolationDelay は同じ値を送っても補間をやり直す。静止時の揺れを防ぐ。
      if (next != sent[index]) {
        display.setTransformationMatrix(next)
        display.interpolationDelay = 0
        sent[index] = next
      }
    }
  }

  /** 座席を出撃地点へ移し、全パーツの向きを合わせてから表示を戻す。 */
  fun reveal() {
    if (!hidden) return
    check(mounted)
    displays.forEach { it.viewRange = VIEW_RANGE }
    hidden = false
  }

  fun remove() {
    seat.remove()
    if (compact != null) {
      pack.unregister(normal)
      pack.unregister(compact)
      normal.remove()
      compact.remove()
    }
    displays.forEach {
      if (compact != null) pack.unregister(it)
      it.remove()
    }
  }
}
