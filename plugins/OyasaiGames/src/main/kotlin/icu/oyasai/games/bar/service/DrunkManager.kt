package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.model.DrunkLevel
import icu.oyasai.games.bar.model.DrunkPlayer
import icu.oyasai.games.bar.util.removeDrunkPotionEffects
import icu.oyasai.games.bar.util.sendMini
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.entity.Pose

/** プレイヤーの酔い状態を持ち、飲む・冷ます・リセットで魔力濃度を変える */
class DrunkManager(
    private val settings: BarSettings,
    private val glow: GlowService,
    private val levelEffects: LevelChangeEffects,
) {

  companion object {
    /** 投げた酒瓶を浴びて上がる魔力濃度の上限 (%) */
    const val SPLASH_BAC_LIMIT = 99.0

    /** 青・臨界猶予中に、完全に中和するために必要な牛乳の数 */
    private const val MILK_CUPS_IN_DANGER = 2
  }

  private val drunkPlayers = ConcurrentHashMap<UUID, DrunkPlayer>()

  fun getDrunkPlayer(uuid: UUID): DrunkPlayer =
      drunkPlayers.computeIfAbsent(uuid) { DrunkPlayer(it) }

  /** 昏倒・就寝中か。調べるだけで、記録は作らない（移動イベントなど、頻繁な確認用） */
  fun isIncapacitated(player: Player): Boolean =
      drunkPlayers[player.uniqueId]?.isIncapacitated == true

  /** 酔いや昏倒など、何か影響が残っているか（記録は作らない） */
  fun hasEffects(player: Player): Boolean = drunkPlayers[player.uniqueId]?.hasEffects == true

  fun drink(player: Player, alcohol: AlcoholType) =
      changeBac(player) { drunk ->
        if (alcohol.bacIncrease >= 0) {
          drunk.addBac(alcohol.bacIncrease)
          player.sendMini(
              "<gold>🍹 <yellow>${alcohol.displayName}</yellow> を飲み干した！ <gray>(マナ濃度: ${alcohol.abv}%, 魔力チャージ: <red>+${alcohol.bacIncrease.toInt()}%</red>)</gray>"
          )
          player.playSound(player.location, Sound.ENTITY_GENERIC_DRINK, 1.0f, 1.0f)
        } else {
          // 過熱冷却・中和
          drunk.reduceBac(-alcohol.bacIncrease)
          player.sendMini(
              "<aqua>🌿 <white>${alcohol.displayName}</white> を飲んで過剰な魔力が少し冷却された… <gray>(魔力濃度: <green>${alcohol.bacIncrease.toInt()}%</green>)</gray>"
          )
          player.playSound(player.location, Sound.ENTITY_GENERIC_DRINK, 1.0f, 1.2f)
        }
      }

  /** 投げた酒瓶を浴びた場合（飲んだ場合より弱い効果） */
  fun splash(player: Player, alcohol: AlcoholType) {
    if (isIncapacitated(player)) return
    changeBac(player) { drunk ->
      val amount = alcohol.bacIncrease * AlcoholType.SPLASH_EFFECT_RATE
      if (amount >= 0) {
        // いたずら対策: 浴びた分だけでは臨界（100%）にならない
        drunk.addBac(amount.coerceAtMost((SPLASH_BAC_LIMIT - drunk.bac).coerceAtLeast(0.0)))
      } else {
        drunk.reduceBac(-amount)
      }
      player.sendMini("<light_purple>💦 <yellow>${alcohol.displayName}</yellow> を浴びてしまった！")
    }
  }

  /** バニラの水入り瓶を飲んだ場合の魔力冷却 */
  fun drinkWaterBottle(player: Player) {
    val current = getDrunkPlayer(player.uniqueId)
    if (current.isIncapacitated || current.bac <= 0.0) return
    changeBac(player) { drunk ->
      val amount = settings.waterBottleBacReduction
      drunk.reduceBac(amount)
      player.sendMini(
          "<aqua>💧 <white>冷たい水を飲み干し、体内の魔力熱が冷却された… <gray>(魔力濃度: <green>-${amount.toInt()}%</green>)</gray></white></aqua>"
      )
      player.playSound(player.location, Sound.ENTITY_GENERIC_DRINK, 1.0f, 1.2f)
    }
  }

  /** 牛乳を飲んだ場合。青・臨界猶予中は2杯、それ以外は1杯で平穏に戻る */
  fun drinkMilk(player: Player) {
    val drunk = getDrunkPlayer(player.uniqueId)

    // 昏倒中は牛乳が効かない
    if (drunk.isIncapacitated) {
      player.sendMini(
          "<red><bold>【効果なし】</bold> <gray>体内の魔力が完全に暴走しているため、牛乳を飲んでも中和できない…！（妖精に介抱されるのを待つしかない）</gray></red>"
      )
      player.playSound(player.location, Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f)
      return
    }

    if (drunk.level == DrunkLevel.VERY_DRUNK || drunk.isWhiteWarning) {
      if (drunk.countMilkInDanger() < MILK_CUPS_IN_DANGER) {
        // 1杯目: 魔力熱が少し和らぐが、まだ過熱が残る
        drunk.overwriteBac(settings.milkFirstCureBac)
        levelEffects.apply(player, drunk, DrunkLevel.VERY_DRUNK)
        player.sendMini(
            "<aqua>🥛 <bold>1杯目の牛乳を飲んだ！</bold> <gray>魔力熱が少し和らいだが、まだ回路が過熱している…！もう1杯飲めば完全に中和できそうだ！ <yellow>(あと1杯必要)</yellow></gray></aqua>"
        )
        player.playSound(player.location, Sound.ENTITY_GENERIC_DRINK, 1.0f, 1.2f)
      } else {
        cureWithMilk(
            player,
            "<green>🥛 <bold>牛乳を2杯飲み干した！</bold> 体内の過剰な魔力が完全に中和され、すっきりと平穏に戻りました！</green>",
        )
      }
      return
    }

    if (drunk.bac > 0.0) {
      cureWithMilk(player, "<aqua>🥛 冷たい牛乳を飲み干し、過剰な魔力が綺麗に中和された！すっきりと平穏に戻りました。</aqua>")
    }
  }

  private fun cureWithMilk(player: Player, message: String) {
    reset(player)
    player.sendMini(message)
    player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f)
  }

  fun setBac(player: Player, bac: Double) = changeBac(player) { it.overwriteBac(bac) }

  fun reset(player: Player) {
    getDrunkPlayer(player.uniqueId).reset()
    glow.clear(player)
    player.unsetFixedPose()
    if (player.isInsideVehicle) player.leaveVehicle()

    if (!player.isDead) {
      if (player.isSleeping) player.wakeup(true)
      player.pose = Pose.STANDING
      player.teleport(player.location.clone().add(0.0, 0.2, 0.0))
      player.removeDrunkPotionEffects()
      player.sendMini("<green>✨ 過剰な魔力が完全に中和され、すっきりと平穏な状態に戻りました。")
    }
  }

  /** 自然代謝（デトックス）処理 - スケジューラから定期実行 */
  fun tickMetabolism() {
    for (player in Bukkit.getOnlinePlayers()) {
      val drunk = drunkPlayers[player.uniqueId] ?: continue
      if (drunk.bac <= 0.0) continue
      // 臨界（白）以上や昏倒・就寝中は時間経過で自然浄化されない
      if (drunk.isIncapacitated || drunk.level == DrunkLevel.BLACKOUT) continue

      val oldLevel = drunk.level
      drunk.reduceBac(settings.decayAmount)
      levelEffects.apply(player, drunk, oldLevel)
    }
  }

  /** ログアウトしたら酔いの記憶は消す（ポーション効果などは本人のデータに残るため、戻しておく） */
  fun forget(player: Player) {
    glow.clear(player)
    val drunk = drunkPlayers.remove(player.uniqueId) ?: return
    if (drunk.hasEffects) restoreBody(player)
  }

  private fun restoreBody(player: Player) {
    player.unsetFixedPose()
    if (player.isSleeping) player.wakeup(true)
    player.removeDrunkPotionEffects()
  }

  /** プラグイン停止時に、プレイヤーに付けた状態をすべて戻す */
  fun cleanup() {
    for (player in Bukkit.getOnlinePlayers()) {
      glow.clear(player)
      // 酔っていない人の効果（別の仕組みで付いたもの）は消さない
      if (drunkPlayers[player.uniqueId]?.hasEffects == true) restoreBody(player)
    }
    glow.unregisterTeams()
    drunkPlayers.clear()
  }

  /** 魔力濃度を変え、段階が変わっていれば演出する */
  private fun changeBac(player: Player, change: (DrunkPlayer) -> Unit) {
    val drunk = getDrunkPlayer(player.uniqueId)
    val oldLevel = drunk.level
    change(drunk)
    drunk.resetMilkCount()
    levelEffects.apply(player, drunk, oldLevel)
  }
}
