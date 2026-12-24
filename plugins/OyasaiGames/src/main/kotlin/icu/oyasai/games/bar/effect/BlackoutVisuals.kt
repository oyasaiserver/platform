package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.model.DrunkPlayer
import icu.oyasai.games.bar.service.BlackoutService
import icu.oyasai.games.bar.util.addHiddenEffect
import icu.oyasai.games.bar.util.mouthLocation
import java.util.Locale
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.Particle.DustOptions
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffectType

/** 臨界の猶予・昏倒・自宅で就寝中の演出と、時間切れによる次の段階への進行 */
class BlackoutVisuals(
    private val settings: BarSettings,
    private val blackout: BlackoutService,
    private val statusBars: StatusBars,
) {

  /** 臨界の猶予中（水を飲んで回避可能）: カウントダウン・警告音・白い粒子 */
  fun tickWarning(player: Player, drunk: DrunkPlayer, run: Long) {
    val total = settings.whiteWarningDurationMs
    val elapsed = System.currentTimeMillis() - drunk.whiteWarningStartTime
    if (elapsed >= total) {
      blackout.collapse(player, drunk)
      return
    }

    val remainingSec = (total - elapsed) / 1000.0
    if (run % 2 == 0L) {
      val seconds = String.format(Locale.US, "%.1f", remainingSec.coerceAtLeast(0.0))
      statusBars.show(
          player,
          "<red><bold>⚠️ 魔力暴走まで: <white>${seconds}秒</white> ⚠️</bold> <yellow>水を飲め！</yellow></red>",
          remainingSec * 1000.0 / total,
          BossBar.Color.RED,
      )
    }

    // 白いパチパチ警告粒子（全身から漏れ出るマナの閃光）
    val loc = player.location
    val dust = DustOptions(Color.fromRGB(255, 255, 255), 1.2f)
    player.world.spawnParticle(Particle.DUST, loc.around(0.4, 1.1, 0.6), 2, dust)
    if (run % 4 == 0L) {
      loc.around(0.3, 1.0, 0.5).puff(Particle.ELECTRIC_SPARK, 1, 0.02, 0.05)
    }
    // ピッ、ピッという警告音
    if (run % 10 == 0L) {
      val pitch = if (remainingSec <= 2.0) 2.0f else 1.6f
      player.playSound(loc, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, pitch)
    }
    // 画面の激しい揺れにより危機感を演出
    if (run % 20 == 0L) {
      player.addHiddenEffect(PotionEffectType.NAUSEA, 60, 1)
    }
  }

  /** 昏倒中と、その後の自宅での就寝中 */
  fun tickBlackout(player: Player, drunk: DrunkPlayer, run: Long) {
    if (drunk.isSleepingAtHome) {
      tickBedSleep(player, drunk, run)
      return
    }

    blackout.resolveIfDue(player, drunk)
    if (!drunk.isBlackout || drunk.isSleepingAtHome) return

    // 激しい揺れは解除し、完全拘束＋薄暗い演出へ
    player.removePotionEffect(PotionEffectType.NAUSEA)
    restrain(player)
    // 周囲が暗くなりすぎないよう、BLINDNESSではなくDARKNESS（薄暗い演出）に抑える
    player.addHiddenEffect(PotionEffectType.DARKNESS, 40)

    if (run % 10 == 0L) showBlackoutBar(player, drunk)
    spawnSteam(player, run)
  }

  private fun showBlackoutBar(player: Player, drunk: DrunkPlayer) {
    val elapsedSec = (System.currentTimeMillis() - drunk.blackoutStartTime) / 1000L
    val remainingSec = (settings.teleportDelaySeconds - elapsedSec).coerceAtLeast(1)
    val message =
        if (drunk.willDieOfAlcoholPoisoning) {
          "<red>☠ 激しく魔力蒸気を放出し、回路が限界を迎えている…！ <yellow>(あと${remainingSec}秒)</yellow></red>"
        } else {
          "<gray>💫 魔力暴走により意識を失っている… <yellow>(まもなく妖精の救護 / あと${remainingSec}秒)</yellow></gray>"
        }
    statusBars.show(
        player,
        message,
        remainingSec.toDouble() / settings.teleportDelaySeconds,
        BossBar.Color.WHITE,
    )
  }

  /** 全身を包む蒸気と、口元の光と泡 */
  private fun spawnSteam(player: Player, run: Long) {
    val world = player.world
    val loc = player.location
    val body = DustOptions(Color.fromRGB(255, 255, 255), 1.5f)
    world.spawnParticle(Particle.DUST, loc.around(0.4, 1.05, 0.65), 2, body)
    if (run % 4 == 0L) {
      loc.around(0.3, 1.0, 0.5).puff(Particle.CLOUD, 1, 0.02, 0.01)
    }

    val mouth = player.mouthLocation()
    mouth.puff(Particle.GLOW, 2, 0.05, 0.0)
    mouth.puff(Particle.END_ROD, 1, 0.02, 0.01)
    world.spawnParticle(Particle.DUST, mouth, 1, DustOptions(Color.fromRGB(255, 255, 240), 0.8f))
    world.spawnParticle(Particle.BUBBLE_POP, mouth, 2, 0.05, 0.08, 0.05, 0.02)
    world.spawnParticle(Particle.BUBBLE, mouth, 3, 0.04, 0.06, 0.04, 0.03)
    if (run % 15 == 0L) {
      world.playSound(mouth, Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 0.4f, 1.4f)
      world.playSound(mouth, Sound.ENTITY_PLAYER_HURT_DROWN, 0.2f, 1.5f)
    }
  }

  /** 自宅ベッドでしばらく寝ている演出（暗転＋寝息） */
  private fun tickBedSleep(player: Player, drunk: DrunkPlayer, run: Long) {
    val duration = settings.bedSleepSeconds * 1000L
    val elapsed = System.currentTimeMillis() - drunk.sleepAtHomeStartTime
    if (elapsed >= duration) {
      blackout.finishBedSleep(player, drunk)
      return
    }

    player.addHiddenEffect(PotionEffectType.BLINDNESS, 40, 1)
    restrain(player)
    if (!player.isSleeping && !player.hasFixedPose()) {
      blackout.trySleep(player)
    }
    if (run % 25 == 0L) {
      player.playSound(player.location, Sound.ENTITY_PLAYER_BREATH, 0.7f, 0.7f)
    }
    if (run % 10 == 0L) {
      val remainingSec = (duration - elapsed) / 1000L + 1
      statusBars.show(
          player,
          "<gray>💤 自宅のベッドで深い眠りについている… <yellow>(あと${remainingSec}秒で起床)</yellow></gray>",
          remainingSec.toDouble() / settings.bedSleepSeconds,
          BossBar.Color.PURPLE,
      )
    }
  }

  /** 歩けず、跳べないようにする */
  private fun restrain(player: Player) {
    player.addHiddenEffect(PotionEffectType.SLOWNESS, 40, 255)
    player.addHiddenEffect(PotionEffectType.JUMP_BOOST, 40, 128)
  }
}
