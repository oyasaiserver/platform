package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.model.DrunkLevel
import icu.oyasai.games.bar.util.addHiddenEffect
import icu.oyasai.games.bar.util.mini
import icu.oyasai.games.bar.util.mouthLocation
import java.util.concurrent.ThreadLocalRandom
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Particle.DustOptions
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffectType

/** 起きて動いている間の、段階ごとの継続演出 */
class LevelVisuals {

  companion object {
    /** 1回の吐き出しが続く回数 (2.5秒) */
    private const val BURST_DURATION_RUNS = 25L

    /** 1回の描画で、流れに沿って置く点の数 */
    private const val BURST_POINTS = 12

    /** 吐き出しが届く距離（マス） */
    private const val BURST_REACH = 2.4

    /** 吐き出す汚いブロックの欠片 */
    private val DIRTY_BLOCKS =
        listOf(Material.MUD, Material.SLIME_BLOCK, Material.PODZOL, Material.MOSS_BLOCK)

    /** 吐き出すキラキラの色 */
    private val SPARKLE_COLORS =
        listOf(
            Color.fromRGB(255, 220, 80),
            Color.fromRGB(255, 130, 200),
            Color.fromRGB(100, 220, 255),
            Color.fromRGB(150, 255, 150),
        )
  }

  private val stagger = StaggerEffect()

  fun tick(player: Player, level: DrunkLevel, run: Long) {
    val profile = LevelProfile.of(level) ?: return

    spawnAura(player, profile.aura)
    profile.shake?.let { shake(player, it, run) }
    profile.slowness?.let { slow(player, it, run) }
    when (level) {
      DrunkLevel.ECSTASY -> sparkle(player, run)
      DrunkLevel.VERY_DRUNK -> retch(player, run)
      else -> {}
    }
    stagger.tick(player, profile.stagger, run)
    profile.burstIntervalRuns?.let { burst(player, it, run) }
  }

  fun forgetOffline() = stagger.forgetOffline()

  private fun spawnAura(player: Player, aura: Aura) {
    val point = player.location.around(aura.spread, aura.height, aura.heightSpread)
    player.world.spawnParticle(Particle.DUST, point, aura.count, aura.dust)
  }

  private fun shake(player: Player, shake: Shake, run: Long) {
    if (run % shake.intervalRuns != 0L) return
    player.addHiddenEffect(PotionEffectType.NAUSEA, shake.durationTicks)
  }

  private fun slow(player: Player, amplifier: Int, run: Long) {
    if (run % 10 != 0L) return
    player.addHiddenEffect(PotionEffectType.SLOWNESS, 40, amplifier)
  }

  /** キラキラ覚醒: 星・エンチャント・花火の粒と鈴の音 */
  private fun sparkle(player: Player, run: Long) {
    val loc = player.location
    loc.around(0.6, 1.25, 0.75).puff(Particle.HAPPY_VILLAGER, 2, 0.1, 0.0)
    loc.around(0.5, 1.2, 0.4).puff(Particle.ENCHANT, 3, 0.2, 0.5)
    loc.around(0.5, 1.0, 0.5).puff(Particle.FIREWORK, 1, 0.02, 0.01)
    if (run % 25 == 0L) {
      player.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.5f, 1.6f)
    }
  }

  /** 魔力過負荷: たまにえずく（口元から緑色の粒子） */
  private fun retch(player: Player, run: Long) {
    if (run % 40 != 0L) return
    player.mouthLocation().puff(Particle.ITEM_SLIME, 3, 0.05, 0.02)
    player.playSound(player.location, Sound.ENTITY_LLAMA_SPIT, 0.4f, 0.8f)
  }

  /** 口から汚いブロックの欠片とキラキラを放物線状に吐き出す（粒子のみで地形は変化しない） */
  private fun burst(player: Player, intervalRuns: Long, run: Long) {
    val phase = run % intervalRuns
    if (phase >= BURST_DURATION_RUNS) return

    val world = player.world
    val mouth = player.mouthLocation()
    val forward = player.eyeLocation.direction.normalize()
    if (phase == 0L) {
      world.playSound(mouth, Sound.ENTITY_LLAMA_SPIT, 1.0f, 0.5f)
      world.playSound(mouth, Sound.ENTITY_PLAYER_BURP, 1.0f, 0.5f)
      player.sendActionBar(mini("<green><bold>🤮 オロロロロロ……！！</bold></green>"))
    }
    // 出ている間、びちゃびちゃと音を立て続ける
    if (phase % 5 == 0L) {
      world.playSound(mouth, Sound.ENTITY_SLIME_SQUISH, 0.9f, 0.6f)
    }

    repeat(BURST_POINTS) {
      // 口から離れるほど下に落ち、横にも広がる
      val distance = ThreadLocalRandom.current().nextDouble() * BURST_REACH
      val point =
          mouth
              .clone()
              .add(forward.clone().multiply(distance))
              .subtract(0.0, distance * distance * 0.3, 0.0)
      val spread = 0.04 + distance * 0.08
      world.spawnParticle(
          Particle.BLOCK,
          point,
          5,
          spread,
          spread,
          spread,
          DIRTY_BLOCKS.random().createBlockData(),
      )
      world.spawnParticle(Particle.DUST, point, 2, DustOptions(SPARKLE_COLORS.random(), 1.4f))
    }
    // 落ちた先で飛び散る
    val landing =
        mouth
            .clone()
            .add(forward.clone().multiply(BURST_REACH))
            .subtract(0.0, BURST_REACH * BURST_REACH * 0.3, 0.0)
    landing.puff(Particle.ITEM_SLIME, 6, 0.3, 0.1)
    mouth.clone().add(forward).puff(Particle.END_ROD, 3, 0.3, 0.05)
  }
}
