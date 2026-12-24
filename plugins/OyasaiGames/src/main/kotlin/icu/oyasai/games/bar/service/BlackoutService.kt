package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.model.DrunkPlayer
import icu.oyasai.games.bar.util.addHiddenEffect
import icu.oyasai.games.bar.util.sendMini
import icu.oyasai.games.bar.util.showTimedTitle
import java.util.concurrent.ThreadLocalRandom
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.entity.Pose
import org.bukkit.potion.PotionEffectType

/** 魔力暴走の流れ: 臨界の警告 → 昏倒 → 死亡 または 自宅へ送還 → 起床 */
class BlackoutService(
    private val settings: BarSettings,
    private val economy: BarEconomy,
    private val glow: GlowService,
) {

  /** 臨界（100%）に達したときの警告。猶予中に水を飲めば回避できる */
  fun startWarning(player: Player, drunk: DrunkPlayer) {
    if (drunk.isBlackout || drunk.isWhiteWarning) return
    drunk.startWhiteWarning()

    val seconds = settings.whiteWarningDurationMs / 1000
    player.showTimedTitle(
        "<red><bold>⚠️ 魔力臨界！ ⚠️</bold></red>",
        "<yellow>${seconds}秒以内に水を飲んで冷ませ！</yellow>",
        fadeInMs = 200,
        stayMs = 2500,
        fadeOutMs = 800,
    )
    player.sendMini(
        "<red><bold>【⚠️ 魔力臨界警告】</bold> <yellow>体内の魔力が臨界（100%）に達した！<red>${seconds}秒後</red>に魔力暴走で倒れてしまう！急いで水を飲んで熱を冷ませ！</yellow></red>"
    )
    player.playSound(player.location, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 2.0f)
    player.playSound(player.location, Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.8f)
  }

  /** 猶予時間が経過し、水を飲めなかった場合に正式に倒れる */
  fun collapse(player: Player, drunk: DrunkPlayer) {
    if (drunk.isBlackout) return

    // 乗り物・ペットに騎乗していた場合は安全に下馬（ペット巻き込み・位置固定すり抜けバグ防止）
    if (player.isInsideVehicle) player.leaveVehicle()

    // 死亡するかどうかは倒れた時点で決める
    drunk.startBlackout(ThreadLocalRandom.current().nextDouble() < settings.deathChance)
    // 倒れた後に死亡する場合も、落とすのはこの1回だけ
    economy.dropMoney(player)

    player.sendMini(settings.messageCollapse)
    player.playSound(player.location, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.8f)
    player.playSound(player.location, Sound.ENTITY_WITCH_CELEBRATE, 1.0f, 0.5f)
    player.unsetFixedPose()
  }

  /** 昏倒してから一定時間が経ったら、死亡させるかリスポーン地点へ送還する */
  fun resolveIfDue(player: Player, drunk: DrunkPlayer) {
    if (!settings.teleportEnabled || !drunk.isBlackout) return
    if (drunk.hasTeleportedHome || drunk.isSleepingAtHome) return
    val elapsed = System.currentTimeMillis() - drunk.blackoutStartTime
    if (elapsed < settings.teleportDelaySeconds * 1000L) return

    if (player.isInsideVehicle) player.leaveVehicle()

    if (drunk.willDieOfAlcoholPoisoning) {
      die(player, drunk)
    } else {
      sendHome(player, drunk)
    }
  }

  private fun die(player: Player, drunk: DrunkPlayer) {
    drunk.startDying()
    player.unsetFixedPose()

    val from = player.location
    val world = player.world
    world.spawnParticle(Particle.SOUL, from, 40, 0.5, 0.5, 0.5, 0.08)
    world.spawnParticle(Particle.DAMAGE_INDICATOR, from, 25, 0.5, 0.5, 0.5, 0.15)
    world.spawnParticle(Particle.LARGE_SMOKE, from, 30, 0.5, 0.5, 0.5, 0.05)
    world.playSound(from, Sound.ENTITY_WITHER_SPAWN, 0.7f, 1.6f)
    world.playSound(from, Sound.ENTITY_PLAYER_DEATH, 1.0f, 0.8f)
    player.showTimedTitle(
        "<red><bold>☠ 魔力回路ショート ☠</bold></red>",
        "<gray>許容量を超える高純度マナの暴走により、力尽きてしまった…</gray>",
        fadeInMs = 200,
        stayMs = 3000,
        fadeOutMs = 1000,
    )

    player.health = 0.0
  }

  private fun sendHome(player: Player, drunk: DrunkPlayer) {
    drunk.startBedSleep()

    // 送還元演出: エンダーマンテレポート音とポータル粒子
    val from = player.location
    val world = player.world
    world.spawnParticle(Particle.PORTAL, from, 30, 0.5, 0.5, 0.5, 0.5)
    world.playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f)

    // 暗転（画面が真っ暗になり、寝落ちする演出）
    player.removePotionEffect(PotionEffectType.DARKNESS)
    player.addHiddenEffect(PotionEffectType.BLINDNESS, 120, 1)
    player.addHiddenEffect(PotionEffectType.SLOWNESS, 120, 255)
    player.showTimedTitle(
        "<dark_gray>Z z z ...</dark_gray>",
        "<gray>意識が途切れ、深い眠りに落ちていった…</gray>",
        fadeInMs = 300,
        stayMs = 2500,
        fadeOutMs = 1000,
    )

    // リスポーン地点（ベッド / リスポーンアンカー / ワールドスポーン）
    player.teleport(respawnStandLocation(player) ?: standOn(world.spawnLocation))
    trySleep(player)
  }

  /** しばらくベッドで寝た後の覚醒・起床処理 */
  fun finishBedSleep(player: Player, drunk: DrunkPlayer) {
    // 状態更新を最初に行う（PlayerBedLeaveEventなどの自リスナーによるキャンセルを防止）
    drunk.finishBedSleep(settings.postTeleportBac)

    player.removePotionEffect(PotionEffectType.BLINDNESS)
    player.removePotionEffect(PotionEffectType.DARKNESS)
    player.removePotionEffect(PotionEffectType.SLOWNESS)
    player.removePotionEffect(PotionEffectType.JUMP_BOOST)

    // 起床と固定ポーズ解除
    player.unsetFixedPose()
    if (player.isSleeping) player.wakeup(true)
    player.pose = Pose.STANDING

    // ベッドブロックへのめり込み・スタックを防ぐため、安全な立ち位置へ少し押し上げテレポート
    player.teleport(respawnStandLocation(player) ?: player.location.clone().add(0.0, 0.5, 0.0))

    // 覚醒演出
    val loc = player.location
    loc.world.spawnParticle(Particle.FLASH, loc, 1, Color.WHITE)
    loc.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 25, 0.5, 0.5, 0.5, 0.1)
    loc.world.playSound(loc, Sound.ITEM_CHORUS_FRUIT_TELEPORT, 1.0f, 1.2f)
    loc.world.playSound(loc, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.5f)
    loc.world.playSound(loc, Sound.ENTITY_PLAYER_BREATH, 1.0f, 0.9f)

    player.showTimedTitle(
        settings.teleportTitle,
        settings.teleportSubtitle,
        fadeInMs = 500,
        stayMs = 2500,
        fadeOutMs = 1000,
    )
    player.sendMini(settings.teleportMessage)

    glow.update(player, drunk.level)
  }

  /** 近くにベッドがあればベッド睡眠を試みる */
  fun trySleep(player: Player) {
    if (player.isSleeping) return
    val bed = findNearbyBed(player.location) ?: return
    try {
      player.sleep(bed.location, true)
    } catch (_: Exception) {
      // 寝かせられない場合は、立ったままにする
    }
  }

  private fun findNearbyBed(loc: Location): Block? {
    val center = loc.block
    if (isBed(center)) return center
    for (x in -1..1) {
      for (y in -1..1) {
        for (z in -1..1) {
          val block = center.getRelative(x, y, z)
          if (isBed(block)) return block
        }
      }
    }
    return null
  }

  private fun isBed(block: Block): Boolean = block.type.name.endsWith("_BED")

  private fun respawnStandLocation(player: Player): Location? =
      player.respawnLocation?.let { standOn(it) }

  private fun standOn(loc: Location): Location = loc.clone().add(0.5, 0.1, 0.5)
}
