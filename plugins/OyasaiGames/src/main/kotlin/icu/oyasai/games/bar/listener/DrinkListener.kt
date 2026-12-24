package icu.oyasai.games.bar.listener

import icu.oyasai.games.bar.item.DrinkItems
import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.service.DrunkManager
import icu.oyasai.games.bar.service.ParticipationService
import icu.oyasai.games.bar.util.mini
import icu.oyasai.games.bar.util.mouthLocation
import icu.oyasai.games.bar.util.sendMini
import java.util.UUID
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask

/**
 * 酒瓶・水・牛乳を飲んだときの処理。
 *
 * 飲み終わりの判定はマインクラフト本来の仕組み（PlayerItemConsumeEvent）だけで行う。 飲んでいる間のモーションは見た目と音だけで、アイテムや魔力濃度は変えない。
 */
class DrinkListener(
    private val plugin: Plugin,
    private val drunkManager: DrunkManager,
    private val items: DrinkItems,
    private val participation: ParticipationService,
) : Listener {

  companion object {
    /** 飲酒モーションの間隔 tick (0.2秒) */
    private const val MOTION_INTERVAL_TICKS = 4L

    /** 飲み終わるまでのモーションの回数 */
    private const val MOTION_STEPS =
        (AlcoholType.CONSUME_SECONDS * 20 / MOTION_INTERVAL_TICKS - 1).toInt()
  }

  private val motions = HashMap<UUID, BukkitTask>()

  @EventHandler(priority = EventPriority.HIGH)
  fun onInteract(event: PlayerInteractEvent) {
    if (!event.action.isRightClick) return
    val hand = event.hand ?: return
    val player = event.player
    val alcohol = items.drinkOf(player.inventory.getItem(hand)) ?: return
    // しゃがんでいる間は「投げる」操作（SplashDrinkListener）。昏倒中は飲めない
    if (player.isSneaking || drunkManager.isIncapacitated(player)) return
    if (!participation.isParticipating(player)) return

    startMotion(player, alcohol)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onConsume(event: PlayerItemConsumeEvent) {
    val player = event.player
    val item = event.item

    if (item.type == Material.MILK_BUCKET) {
      drunkManager.drinkMilk(player)
      return
    }

    val alcohol = items.drinkOf(item)
    if (alcohol == null) {
      if (isWaterBottle(item)) drunkManager.drinkWaterBottle(player)
      return
    }

    stopMotion(player.uniqueId)
    if (drunkManager.isIncapacitated(player)) {
      event.isCancelled = true
      return
    }
    if (!participation.isParticipating(player)) {
      event.isCancelled = true
      player.sendMini("<gray>お酒の影響を受けない設定のため、飲めません。（<yellow>/bar on</yellow> で切り替え）")
      return
    }

    celebrate(player)
    // 空き瓶は、飲んだ手に1本だけ残す
    if (player.gameMode != GameMode.CREATIVE && item.amount == 1) {
      event.replacement = ItemStack(Material.GLASS_BOTTLE)
    }
    drunkManager.drink(player, alcohol)
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    stopMotion(event.player.uniqueId)
  }

  fun cleanup() {
    motions.values.forEach { it.cancel() }
    motions.clear()
  }

  /** 飲んでいる間、腕を振ってゴクゴク音としぶきを出す。ボタンを離すと止まる */
  private fun startMotion(player: Player, alcohol: AlcoholType) {
    val uuid = player.uniqueId
    stopMotion(uuid)

    val motion =
        object : BukkitRunnable() {
          private var step = 0

          override fun run() {
            val stillDrinking =
                player.isOnline &&
                    player.hasActiveItem() &&
                    items.drinkOf(player.activeItem) == alcohol
            if (!stillDrinking || step >= MOTION_STEPS) {
              stopMotion(uuid)
              return
            }
            step++
            showMotion(player, alcohol, step)
          }
        }
    // 右クリックの直後はまだ飲み始めていないため、少し待ってから始める
    motions[uuid] = motion.runTaskTimer(plugin, MOTION_INTERVAL_TICKS, MOTION_INTERVAL_TICKS)
  }

  private fun stopMotion(uuid: UUID) {
    motions.remove(uuid)?.cancel()
  }

  private fun showMotion(player: Player, alcohol: AlcoholType, step: Int) {
    player.activeItemHand.let { player.swingHand(it) }
    player.world.playSound(player.location, Sound.ENTITY_GENERIC_DRINK, 0.7f, 0.9f + step * 0.05f)

    val mouth = player.mouthLocation()
    val dust = Particle.DustOptions(alcohol.potionColor, 1.0f)
    player.world.spawnParticle(Particle.DUST, mouth, 3, 0.08, 0.08, 0.08, dust)
    player.world.spawnParticle(Particle.SPLASH, mouth, 2, 0.05, 0.05, 0.05, 0.05)

    val progress = "■".repeat(step) + "□".repeat(MOTION_STEPS - step)
    player.sendActionBar(
        mini(
            "<gold>🍹 ゴクゴク… <yellow>${alcohol.displayName}</yellow> <gray>[$progress]</gray></gold>"
        )
    )
  }

  /** 飲み干したときの「ぷはぁーっ！」 */
  private fun celebrate(player: Player) {
    player.world.playSound(player.location, Sound.ENTITY_PLAYER_BURP, 0.7f, 1.2f)
    player.world.playSound(player.location, Sound.ENTITY_PLAYER_BREATH, 0.8f, 0.9f)
    player.world.spawnParticle(
        Particle.HAPPY_VILLAGER,
        player.mouthLocation(),
        5,
        0.2,
        0.2,
        0.2,
        0.0,
    )
  }

  private fun isWaterBottle(item: ItemStack): Boolean =
      item.type == Material.POTION &&
          (item.itemMeta as? PotionMeta)?.basePotionType == PotionType.WATER
}
