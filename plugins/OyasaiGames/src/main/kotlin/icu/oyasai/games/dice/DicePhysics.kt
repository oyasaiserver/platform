package icu.oyasai.games.dice

import kotlin.random.Random
import org.bukkit.FluidCollisionMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector
import org.joml.Quaternionf

// --- 物理シミュレーション定数 ---
/** 毎tick加算される重力加速度 (ブロック/tick^2) */
private const val GRAVITY_ACCELERATION = 0.04

/** 水平方向(X/Z)の毎tick空気抵抗減衰率 */
private const val AIR_RESISTANCE_XZ = 0.985

/** 床面衝突時の垂直(Y)反発係数 */
private const val FLOOR_BOUNCE_RESTITUTION = 0.42

/** 床面衝突時の水平(X/Z)摩擦減衰率 */
private const val FLOOR_FRICTION_XZ = 0.75

/** 壁面衝突時の反発・速度減衰率 */
private const val WALL_BOUNCE_RESTITUTION = 0.55

/** 床面での微小バウンドを0に収束させて速やかに静止させる速度閾値 */
private const val BOUNCE_DAMPING_THRESHOLD = 0.035

/** 足元ブロック判定で下方を探索するYオフセット */
private const val GROUND_CHECK_OFFSET_Y = 0.15

/** 足元衝突検知レイキャストの最大探索距離 */
private const val GROUND_CHECK_RAY_DISTANCE = 0.25

/** 静止判定（停止カウンター加算）に入る速度の二乗閾値 */
private const val REST_VELOCITY_SQ_THRESHOLD = 0.005

/** 静止確定（出目確定）に必要な連続接地静止tick数 */
private const val REQUIRED_REST_TICKS = 4

/** 万が一斜面等で転がり続けた場合の強制停止タイムアウト（100tick = 5秒） */
private const val PHYSICS_TIMEOUT_TICKS = 100

/** タイムアウト時に空中のサイコロを真下の地面へ降ろすための探索距離 */
private const val TIMEOUT_DROP_RAY_DISTANCE = 384.0

/** 回転アニメーションを適用する最低移動速度 */
private const val MIN_ROTATION_SPEED = 0.02

internal fun DiceInstance.startPhysicsLoop() {
  physicsTask =
      object : BukkitRunnable() {
            var tickCount = 0

            override fun run() {
              tickCount++
              if (advance(tickCount)) cancel()
            }
          }
          .runTaskTimer(plugin, 1L, 1L)
}

/** 1 tick 分転がす。出目が確定して、これ以上動かす必要がなければ true を返す。 */
private fun DiceInstance.advance(tickCount: Int): Boolean {
  val display = itemDisplay
  val world = if (display?.isValid == true) currentLocation.world else null
  if (display == null || world == null) {
    settle()
    return true
  }

  // フェールセーフ: 奈落または溶岩
  if (currentLocation.y < -64 || currentLocation.block.type == Material.LAVA) {
    settleEmergency()
    return true
  }

  // タイムアウト保護（一定時間以上転がり続けた場合強制停止・確定）
  if (tickCount > PHYSICS_TIMEOUT_TICKS) {
    // 高く投げて空中にいる場合に備え、真下の地面へ降ろしてから確定する
    if (dropToGround(world)) settle() else settleEmergency()
    return true
  }

  val speed = move(world)

  if (isOnGround(world) && velocity.lengthSquared() < REST_VELOCITY_SQ_THRESHOLD) {
    velocity.zero()
    restTickCount++
    if (restTickCount >= REQUIRED_REST_TICKS) {
      settle()
      return true
    }
  } else {
    restTickCount = 0
  }

  // 回転更新
  if (speed > MIN_ROTATION_SPEED) {
    rotYaw += (velocity.x * 60).toFloat()
    rotPitch += (velocity.z * 60).toFloat()
    rotRoll += (speed * 40).toFloat()
  }

  // Entity位置更新
  display.teleport(currentLocation)
  holdBedrockItem()
  display.transformation =
      cubeTransformation(
          Quaternionf()
              .rotateY(Math.toRadians(rotYaw.toDouble()).toFloat())
              .rotateX(Math.toRadians(rotPitch.toDouble()).toFloat())
              .rotateZ(Math.toRadians(rotRoll.toDouble()).toFloat())
      )
  return false
}

/** 重力と空気抵抗をかけて進め、衝突すれば跳ね返す。衝突前の速さを返す。 */
private fun DiceInstance.move(world: World): Double {
  velocity.y -= GRAVITY_ACCELERATION
  velocity.x *= AIR_RESISTANCE_XZ
  velocity.z *= AIR_RESISTANCE_XZ

  val speed = velocity.length()
  if (speed <= 0.001) return speed

  val dir = velocity.clone().normalize()
  val ray = world.rayTraceBlocks(currentLocation, dir, speed, FluidCollisionMode.NEVER, true)
  if (ray == null) {
    currentLocation.add(velocity)
    return speed
  }

  // 衝突手前まで移動
  currentLocation.set(ray.hitPosition.x, ray.hitPosition.y, ray.hitPosition.z)
  val reflection = reflect(ray.hitBlockFace?.direction ?: Vector(0.0, 1.0, 0.0))
  // 衝突音
  playBounceSound(speed)
  velocity.x = reflection.x
  velocity.y = reflection.y
  velocity.z = reflection.z
  return speed
}

private fun DiceInstance.reflect(normal: Vector): Vector {
  // 反射ベクトル: v' = v - 2 * (v . n) * n
  val dot = velocity.dot(normal)
  val reflection = velocity.clone().subtract(normal.clone().multiply(2.0 * dot))

  if (normal.y > 0.4) {
    // 床面衝突: バウンド＆摩擦（微小反発は0に収束させて速やかに静止）
    val bounceY = Math.abs(reflection.y) * FLOOR_BOUNCE_RESTITUTION
    reflection.y = if (Math.abs(bounceY) < BOUNCE_DAMPING_THRESHOLD) 0.0 else bounceY
    reflection.x *= FLOOR_FRICTION_XZ
    reflection.z *= FLOOR_FRICTION_XZ
  } else {
    // 壁面衝突
    reflection.multiply(WALL_BOUNCE_RESTITUTION)
  }
  return reflection
}

/** 接地・足元衝突判定（PLAYER_HEAD, SLAB, ANVIL 等の非フルブロックも正確に判定） */
private fun DiceInstance.isOnGround(world: World): Boolean {
  val blockAtLoc = currentLocation.block
  val blockBelow = currentLocation.clone().subtract(0.0, GROUND_CHECK_OFFSET_Y, 0.0).block

  // 通り抜け不可ブロック判定 (isPassable == false: ヘッド、スラブ、金床、チェスト等を含む)
  val isGroundBlock =
      (!blockBelow.type.isAir && !blockBelow.isPassable) ||
          (!blockAtLoc.type.isAir && !blockAtLoc.isPassable)

  // 真下方向への短いレイキャスト衝突判定（ヘッドやスラブ等の表面を確実に検知）
  return isGroundBlock || groundBelow(world, GROUND_CHECK_RAY_DISTANCE) != null
}

private fun DiceInstance.groundBelow(world: World, distance: Double): RayTraceResult? =
    world.rayTraceBlocks(
        currentLocation,
        Vector(0.0, -1.0, 0.0),
        distance,
        FluidCollisionMode.NEVER,
        true,
    )

private fun DiceInstance.playBounceSound(speed: Double) {
  val world = currentLocation.world ?: return
  val volume = (speed * 1.5).toFloat().coerceIn(0.2f, 0.85f)
  val pitch = 1.1f + Random.nextFloat() * 0.3f

  // 骨ブロック（コトッ）とアメジスト（カチャッ）のリアルなダイス着地音
  world.playSound(currentLocation, Sound.BLOCK_BONE_BLOCK_HIT, volume, pitch)
  world.playSound(currentLocation, Sound.BLOCK_AMETHYST_BLOCK_HIT, volume * 0.5f, pitch + 0.2f)
}

/** 現在位置の真下にある地面へ移動する。地面が見つからなければ false を返す。 */
private fun DiceInstance.dropToGround(world: World): Boolean {
  val ray = groundBelow(world, TIMEOUT_DROP_RAY_DISTANCE) ?: return false
  currentLocation.set(ray.hitPosition.x, ray.hitPosition.y, ray.hitPosition.z)
  return true
}

private fun DiceInstance.settleEmergency() {
  val player = plugin.server.getPlayer(ownerUuid)
  if (player != null && player.isOnline) {
    currentLocation.set(player.location.x, player.location.y, player.location.z)
  } else {
    currentLocation.y = startLoc.y
  }
  settle()
}
