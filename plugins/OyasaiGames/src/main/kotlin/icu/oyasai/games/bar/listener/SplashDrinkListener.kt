package icu.oyasai.games.bar.listener

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.effect.MobDrunkEffect
import icu.oyasai.games.bar.item.DrinkItems
import icu.oyasai.games.bar.service.DrunkManager
import icu.oyasai.games.bar.service.ParticipationService
import icu.oyasai.games.bar.util.sendMini
import java.util.UUID
import kotlin.math.abs
import org.bukkit.GameMode
import org.bukkit.Sound
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.SplashPotion
import org.bukkit.entity.ThrownPotion
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent

/** 酒瓶を投げる操作と、割れた場所のまわりへの効果 */
class SplashDrinkListener(
    private val drunkManager: DrunkManager,
    private val items: DrinkItems,
    private val mobDrunkEffect: MobDrunkEffect,
    private val settings: BarSettings,
    private val participation: ParticipationService,
) : Listener {

  companion object {
    /** 投げた酒瓶の効果が届く横の半径（マス） */
    private const val SPLASH_RADIUS = 3.0

    /** 投げた酒瓶の効果が届く縦の距離（着弾地点から上下それぞれ、マス） */
    private const val SPLASH_HEIGHT = 3.0

    /** 続けて投げられる間隔（ミリ秒） */
    private const val THROW_COOLDOWN_MS = 600L

    /** 1回で酔わせられるモブの数の上限（近い順） */
    private const val MAX_MOBS_PER_SPLASH = 15
  }

  private val lastThrown = HashMap<UUID, Long>()

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    lastThrown.remove(event.player.uniqueId)
  }

  // しゃがみながら右クリックすると、持っている酒瓶を投げる（しゃがまなければ飲む）
  // 空中クリックは最初から「キャンセル扱い」になるため、ignoreCancelled は使わない
  @EventHandler
  fun onThrow(event: PlayerInteractEvent) {
    val player = event.player
    if (!event.action.isRightClick || !player.isSneaking) return
    if (event.useItemInHand() == Event.Result.DENY) return
    val hand = event.hand ?: return
    val alcohol = items.drinkOf(event.item) ?: return
    if (drunkManager.isIncapacitated(player)) return
    event.isCancelled = true
    if (!participation.isParticipating(player)) {
      player.sendMini("<gray>お酒の影響を受けない設定のため、投げられません。（<yellow>/bar on</yellow> で切り替え）")
      return
    }

    val now = System.currentTimeMillis()
    if (now - (lastThrown[player.uniqueId] ?: 0L) < THROW_COOLDOWN_MS) return
    lastThrown[player.uniqueId] = now

    player.launchProjectile(SplashPotion::class.java, null) {
      it.item = items.createThrown(alcohol)
    }
    player.world.playSound(player.location, Sound.ENTITY_SPLASH_POTION_THROW, 0.5f, 0.8f)
    player.swingHand(hand)
    if (player.gameMode != GameMode.CREATIVE) {
      player.inventory.getItem(hand).subtract()
    }
  }

  // 水ポーションがベースのため、効果がなくても必ず呼ばれる着弾イベントで判定する
  @EventHandler(ignoreCancelled = true)
  fun onSplash(event: ProjectileHitEvent) {
    val potion = event.entity as? ThrownPotion ?: return
    val alcohol = items.thrownOf(potion.item) ?: return

    // 着弾地点から横の半径 SPLASH_RADIUS、上下 SPLASH_HEIGHT マス以内にいる相手が浴びる（円柱形）
    val center = potion.location
    val targets =
        potion.getNearbyEntities(SPLASH_RADIUS, SPLASH_HEIGHT, SPLASH_RADIUS).filter {
          val dx = it.location.x - center.x
          val dz = it.location.z - center.z
          dx * dx + dz * dz <= SPLASH_RADIUS * SPLASH_RADIUS &&
              abs(it.location.y - center.y) <= SPLASH_HEIGHT
        }

    targets
        .filterIsInstance<Player>()
        .filter { it.gameMode != GameMode.SPECTATOR && participation.isParticipating(it) }
        .forEach { drunkManager.splash(it, alcohol) }
    // モブは見た目だけ酔う（設定で止められる）
    if (!settings.splashAffectsMobs) return
    targets
        .filterIsInstance<Mob>()
        .sortedBy { it.location.distanceSquared(center) }
        .take(MAX_MOBS_PER_SPLASH)
        .forEach { mobDrunkEffect.apply(it, alcohol) }
  }
}
