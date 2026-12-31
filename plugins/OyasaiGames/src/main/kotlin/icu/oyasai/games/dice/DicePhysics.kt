package icu.oyasai.games.dice

import icu.oyasai.games.dice.DiceInstance.Companion.AIR_RESISTANCE_XZ
import icu.oyasai.games.dice.DiceInstance.Companion.BOUNCE_DAMPING_THRESHOLD
import icu.oyasai.games.dice.DiceInstance.Companion.DICE_SCALE
import icu.oyasai.games.dice.DiceInstance.Companion.DICE_Y_OFFSET
import icu.oyasai.games.dice.DiceInstance.Companion.FLOOR_BOUNCE_RESTITUTION
import icu.oyasai.games.dice.DiceInstance.Companion.FLOOR_FRICTION_XZ
import icu.oyasai.games.dice.DiceInstance.Companion.GRAVITY_ACCELERATION
import icu.oyasai.games.dice.DiceInstance.Companion.GROUND_CHECK_OFFSET_Y
import icu.oyasai.games.dice.DiceInstance.Companion.GROUND_CHECK_RAY_DISTANCE
import icu.oyasai.games.dice.DiceInstance.Companion.MIN_ROTATION_SPEED
import icu.oyasai.games.dice.DiceInstance.Companion.PHYSICS_TIMEOUT_TICKS
import icu.oyasai.games.dice.DiceInstance.Companion.REQUIRED_REST_TICKS
import icu.oyasai.games.dice.DiceInstance.Companion.REST_VELOCITY_SQ_THRESHOLD
import icu.oyasai.games.dice.DiceInstance.Companion.TIMEOUT_DROP_RAY_DISTANCE
import icu.oyasai.games.dice.DiceInstance.Companion.WALL_BOUNCE_RESTITUTION
import kotlin.random.Random
import org.bukkit.FluidCollisionMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

internal fun DiceInstance.startPhysicsLoop() {
  physicsTask =
      object : BukkitRunnable() {
            var tickCount = 0

            override fun run() {
              tickCount++
              val display = itemDisplay
              if (display == null || !display.isValid) {
                settle()
                cancel()
                return
              }

              val world = currentLocation.world
              if (world == null) {
                settle()
                cancel()
                return
              }

              // フェールセーフ: 奈落または溶岩
              if (currentLocation.y < -64 || currentLocation.block.type == Material.LAVA) {
                settleEmergency()
                cancel()
                return
              }

              // タイムアウト保護（一定時間以上転がり続けた場合強制停止・確定）
              if (tickCount > PHYSICS_TIMEOUT_TICKS) {
                // 高く投げて空中にいる場合に備え、真下の地面へ降ろしてから確定する
                if (!dropToGround(world)) {
                  settleEmergency()
                } else {
                  settle()
                }
                cancel()
                return
              }

              // 重力と空気抵抗
              velocity.y -= GRAVITY_ACCELERATION
              velocity.x *= AIR_RESISTANCE_XZ
              velocity.z *= AIR_RESISTANCE_XZ

              val speed = velocity.length()
              if (speed > 0.001) {
                val dir = velocity.clone().normalize()
                val ray =
                    world.rayTraceBlocks(
                        currentLocation,
                        dir,
                        speed,
                        FluidCollisionMode.NEVER,
                        true,
                    )

                if (ray != null) {
                  // 衝突手前まで移動
                  currentLocation.set(ray.hitPosition.x, ray.hitPosition.y, ray.hitPosition.z)

                  val normal = ray.hitBlockFace?.direction ?: Vector(0.0, 1.0, 0.0)
                  // 反射ベクトル: v' = v - 2 * (v . n) * n
                  val dot = velocity.dot(normal)
                  val reflection = velocity.clone().subtract(normal.clone().multiply(2.0 * dot))

                  if (normal.y > 0.4) {
                    // 床面衝突: バウンド＆摩擦（微小反発は0に収束させて速やかに静止）
                    val bounceY = Math.abs(reflection.y) * FLOOR_BOUNCE_RESTITUTION
                    reflection.y =
                        if (Math.abs(bounceY) < BOUNCE_DAMPING_THRESHOLD) 0.0 else bounceY
                    reflection.x *= FLOOR_FRICTION_XZ
                    reflection.z *= FLOOR_FRICTION_XZ
                  } else {
                    // 壁面衝突
                    reflection.multiply(WALL_BOUNCE_RESTITUTION)
                  }

                  // 衝突音
                  playBounceSound(speed)

                  velocity.x = reflection.x
                  velocity.y = reflection.y
                  velocity.z = reflection.z
                } else {
                  currentLocation.add(velocity)
                }
              }

              // 接地・足元衝突判定（PLAYER_HEAD, SLAB, ANVIL 等の非フルブロックも正確に判定）
              val blockAtLoc = currentLocation.block
              val blockBelow =
                  currentLocation.clone().subtract(0.0, GROUND_CHECK_OFFSET_Y, 0.0).block

              // 通り抜け不可ブロック判定 (isPassable == false: ヘッド、スラブ、金床、チェスト等を含む)
              val isGroundBlock =
                  (!blockBelow.type.isAir && !blockBelow.isPassable) ||
                      (!blockAtLoc.type.isAir && !blockAtLoc.isPassable)

              // 真下方向への短いレイキャスト衝突判定（ヘッドやスラブ等の表面を確実に検知）
              val hasCollisionBelow =
                  isGroundBlock ||
                      (world.rayTraceBlocks(
                          currentLocation,
                          Vector(0.0, -1.0, 0.0),
                          GROUND_CHECK_RAY_DISTANCE,
                          FluidCollisionMode.NEVER,
                          true,
                      ) != null)

              val isOnGround = hasCollisionBelow

              if (isOnGround && velocity.lengthSquared() < REST_VELOCITY_SQ_THRESHOLD) {
                velocity.zero()
                restTickCount++
                if (restTickCount >= REQUIRED_REST_TICKS) {
                  settle()
                  cancel()
                  return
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
              bedrockItem?.let { bItem ->
                if (bItem.isValid) {
                  bItem.teleport(currentLocation)
                  bItem.velocity = Vector(0.0, 0.0, 0.0)
                }
              }
              val rotQuat =
                  Quaternionf()
                      .rotateY(Math.toRadians(rotYaw.toDouble()).toFloat())
                      .rotateX(Math.toRadians(rotPitch.toDouble()).toFloat())
                      .rotateZ(Math.toRadians(rotRoll.toDouble()).toFloat())

              display.transformation =
                  Transformation(
                      Vector3f(0f, DICE_Y_OFFSET, 0f),
                      rotQuat,
                      Vector3f(DICE_SCALE, DICE_SCALE, DICE_SCALE),
                      Quaternionf(),
                  )
            }
          }
          .runTaskTimer(plugin, 1L, 1L)
}

internal fun DiceInstance.playBounceSound(speed: Double) {
  val world = currentLocation.world ?: return
  val volume = (speed * 1.5).toFloat().coerceIn(0.2f, 0.85f)
  val pitch = 1.1f + Random.nextFloat() * 0.3f

  // 骨ブロック（コトッ）とアメジスト（カチャッ）のリアルなダイス着地音
  world.playSound(currentLocation, Sound.BLOCK_BONE_BLOCK_HIT, volume, pitch)
  world.playSound(currentLocation, Sound.BLOCK_AMETHYST_BLOCK_HIT, volume * 0.5f, pitch + 0.2f)
}

/** 現在位置の真下にある地面へ移動する。地面が見つからなければ false を返す。 */
internal fun DiceInstance.dropToGround(world: org.bukkit.World): Boolean {
  val ray =
      world.rayTraceBlocks(
          currentLocation,
          Vector(0.0, -1.0, 0.0),
          TIMEOUT_DROP_RAY_DISTANCE,
          FluidCollisionMode.NEVER,
          true,
      ) ?: return false
  currentLocation.set(ray.hitPosition.x, ray.hitPosition.y, ray.hitPosition.z)
  return true
}

internal fun DiceInstance.settleEmergency() {
  val player = plugin.server.getPlayer(ownerUuid)
  if (player != null && player.isOnline) {
    currentLocation.set(player.location.x, player.location.y, player.location.z)
  } else {
    currentLocation.y = startLoc.y
  }
  settle()
}
