package icu.oyasai.games.bar.config

import icu.oyasai.games.bar.model.AlcoholType
import org.bukkit.configuration.ConfigurationSection

/** config.yml の games.bar の内容。読み込みと初期値はこのファイルにまとめる */
data class BarSettings(
    /** 自然浄化の間隔（秒）と、1回で下がる魔力濃度 (%) */
    val decayIntervalSeconds: Long,
    val decayAmount: Double,
    /** バニラ水瓶飲用時の魔力冷却量 (%) */
    val waterBottleBacReduction: Double,
    /** 青・白猶予時の牛乳1杯目摂取後の魔力低減先 (%) */
    val milkFirstCureBac: Double,
    /** 白状態突入後の猶予時間（ミリ秒） */
    val whiteWarningDurationMs: Long,
    val messageCollapse: String,
    val teleportEnabled: Boolean,
    val teleportDelaySeconds: Long,
    val bedSleepSeconds: Long,
    val postTeleportBac: Double,
    val deathChance: Double,
    val deathMessage: String,
    val teleportTitle: String,
    val teleportSubtitle: String,
    val teleportMessage: String,
    /** true なら、投げた酒瓶がモブにも効く（見た目だけ酔う）。標準は false */
    val splashAffectsMobs: Boolean,
    /** まだ選んでいないプレイヤーが、お酒の影響を受けるか */
    val defaultParticipation: Boolean,
    /** false ならドリンクは無料で、お金も落とさない */
    val economyEnabled: Boolean,
    /** 倒れたときに落とす所持金の割合 */
    val moneyDropRate: Double,
    private val prices: Map<AlcoholType, Long>,
) {
  fun price(alcohol: AlcoholType): Long = if (economyEnabled) prices.getValue(alcohol) else 0L

  companion object {
    fun load(config: ConfigurationSection): BarSettings {
      fun text(path: String, default: String): String = config.getString(path, default) ?: default

      return BarSettings(
          decayIntervalSeconds = config.getLong("metabolism.decay-interval-seconds", 64),
          decayAmount = config.getDouble("metabolism.decay-amount", 1.0),
          waterBottleBacReduction = config.getDouble("cooling.water-bottle-reduction", 10.0),
          milkFirstCureBac = config.getDouble("cooling.milk-first-cure-bac", 65.0),
          whiteWarningDurationMs =
              (config.getDouble("blackout.white-warning-seconds", 10.0) * 1000)
                  .toLong()
                  .coerceAtLeast(0L),
          messageCollapse =
              text(
                  "blackout.message-collapse",
                  "<red><bold>【魔力暴走】</bold> <gray>許容量を超えた魔力が暴走し、全身から蒸気を噴き出して意識を失ってしまった！",
              ),
          teleportEnabled = config.getBoolean("respawn-teleport.enabled", true),
          teleportDelaySeconds = config.getLong("respawn-teleport.delay-seconds", 6),
          bedSleepSeconds = config.getLong("respawn-teleport.bed-sleep-seconds", 6),
          postTeleportBac = config.getDouble("respawn-teleport.post-teleport-bac", 25.0),
          deathChance = config.getDouble("respawn-teleport.death-chance", 0.20),
          deathMessage =
              text(
                  "respawn-teleport.death-message",
                  "<red>☠ <white><player></white> は魔力回路ショートにより力尽きてしまった…！ <gray>(暴走状態で1/5の確率)</gray></red>",
              ),
          teleportTitle = text("respawn-teleport.title", "<gold><bold>🌅 目が覚めた！</bold></gold>"),
          teleportSubtitle =
              text("respawn-teleport.subtitle", "<gray>気がつくと見慣れた天井… しばらくベッドで寝ていたようだ</gray>"),
          teleportMessage =
              text(
                  "respawn-teleport.message",
                  "<gold>🧚 <gray>魔力暴走で倒れていたところを森の妖精に介抱され、自宅のベッドへ運ばれました… (ほんのり状態に回復)</gray>",
              ),
          splashAffectsMobs = config.getBoolean("splash.affect-mobs", false),
          defaultParticipation = config.getBoolean("default-participation", false),
          economyEnabled = config.getBoolean("economy.enabled", true),
          moneyDropRate = config.getDouble("economy.drop-rate", 0.01).coerceIn(0.0, 1.0),
          prices =
              AlcoholType.entries.associateWith {
                config.getLong("economy.prices.${it.id}", it.price).coerceAtLeast(0L)
              },
      )
    }
  }
}
