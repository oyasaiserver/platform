package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.model.AlcoholType
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Mob
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask

/** 酒瓶を浴びたモブを「見た目だけ」酔わせる。ダメージ・状態異常・移動の変化は与えない */
class MobDrunkEffect(private val plugin: Plugin) {

  companion object {
    private const val INTERVAL_TICKS = 4L

    /** 酔って見える時間（INTERVAL_TICKS ごとの回数。100回 = 20秒） */
    private const val DURATION_RUNS = 100

    /** 同時に酔わせておけるモブの数の上限 */
    private const val MAX_ACTIVE = 60
  }

  private val tasks = HashMap<UUID, BukkitTask>()

  fun cleanup() {
    tasks.values.forEach { it.cancel() }
    tasks.clear()
  }

  fun apply(mob: Mob, alcohol: AlcoholType) {
    tasks.remove(mob.uniqueId)?.cancel()
    // ミント水（魔力中和）を浴びると酔いがさめる
    if (alcohol.bacIncrease <= 0) return
    if (tasks.size >= MAX_ACTIVE) return

    val uuid = mob.uniqueId
    val dust = Particle.DustOptions(alcohol.potionColor, 1.0f)
    val task =
        object : BukkitRunnable() {
          private var run = 0
          private var lastSway = 0.0f

          override fun run() {
            if (run >= DURATION_RUNS || !mob.isValid) {
              cancel()
              tasks.remove(uuid)
              return
            }
            run++

            // 首と体を左右にゆらゆらさせる（前回との差分だけ回すので、向きはずれていかない）
            val sway = sin(run * 0.6).toFloat() * 30.0f
            mob.setRotation(mob.location.yaw + sway - lastSway, mob.location.pitch)
            lastSway = sway

            // 頭の上をくるくる回る酔いの粒
            val angle = run * 0.7
            val head = mob.eyeLocation.add(0.0, 0.5, 0.0)
            mob.world.spawnParticle(
                Particle.DUST,
                head.clone().add(cos(angle) * 0.4, 0.0, sin(angle) * 0.4),
                2,
                dust,
            )
            if (run % 5 == 0) {
              mob.world.spawnParticle(Particle.HAPPY_VILLAGER, head, 2, 0.3, 0.2, 0.3, 0.0)
            }

            // ときどき「ヒック」と口から汚れとキラキラを出す
            if (run % 25 == 0) {
              val mouth = mob.eyeLocation.add(mob.location.direction.multiply(0.5))
              mob.world.spawnParticle(
                  Particle.BLOCK,
                  mouth,
                  15,
                  0.1,
                  0.1,
                  0.1,
                  Material.SLIME_BLOCK.createBlockData(),
              )
              mob.world.spawnParticle(Particle.END_ROD, mouth, 5, 0.1, 0.1, 0.1, 0.05)
              mob.world.playSound(mob.location, Sound.ENTITY_PLAYER_BURP, 0.5f, 1.4f)
            }
          }
        }

    tasks[uuid] = task.runTaskTimer(plugin, 0L, INTERVAL_TICKS)
  }
}
