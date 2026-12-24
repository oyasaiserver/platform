package icu.oyasai.games.bar.effect

import java.util.UUID
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.cos
import kotlin.math.sin
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.util.Vector

/** 酔いの深さに応じて勝手にふらふら歩かせる（スニーク中は踏ん張って止まれる） */
class StaggerEffect {

  private val directions = HashMap<UUID, Vector>()

  fun tick(player: Player, stagger: Stagger, run: Long) {
    val phase = run % stagger.intervalRuns
    if (phase >= stagger.stepRuns) return
    if (phase == 0L) {
      val angle = ThreadLocalRandom.current().nextDouble() * 2 * Math.PI
      directions[player.uniqueId] = Vector(cos(angle), 0.0, sin(angle))
    }
    val direction = directions[player.uniqueId] ?: return

    @Suppress("DEPRECATION") val onGround = player.isOnGround
    if (!onGround || player.isSneaking || player.isFlying || player.isInsideVehicle) return

    // 踏み出しと止まり際はゆっくりにする
    val strength = stagger.speed * sin(Math.PI * (phase + 1) / (stagger.stepRuns + 1))
    player.velocity = Vector(direction.x * strength, player.velocity.y, direction.z * strength)
  }

  fun forgetOffline() {
    directions.keys.removeIf { Bukkit.getPlayer(it) == null }
  }
}
