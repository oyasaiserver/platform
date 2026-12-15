package icu.oyasai.games.timer.config

import icu.oyasai.games.timer.model.BarDirection
import icu.oyasai.games.timer.model.TimerZone
import org.bukkit.Sound
import org.bukkit.configuration.ConfigurationSection

data class ZoneSoundConfig(
    val enabled: Boolean,
    val sound: Sound,
    val volume: Float,
    val pitch: Float,
)

data class ZoneVisualConfig(
    val colorHex: String,
    val soundConfig: ZoneSoundConfig,
)

/** config.yml の `timer:` の内容。足りない項目や不正な値は、既定値で補う。 */
class TimerConfig(private var config: ConfigurationSection) {
  var totalBlocks: Int = DEFAULT_TOTAL_BLOCKS
    private set

  var activeSymbol: String = DEFAULT_ACTIVE_SYMBOL
    private set

  var inactiveSymbol: String = DEFAULT_INACTIVE_SYMBOL
    private set

  /** 新しく作られるグループの、目盛りの減る向きの初期値（グループごとに変更できる） */
  var defaultBarDirection: BarDirection = BarDirection.RIGHT_TO_LEFT
    private set

  /** 新しく作られるグループの、赤ゾーン点滅の初期値（グループごとに変更できる） */
  var defaultBlinkEnabled: Boolean = true
    private set

  var blinkIntervalTicks: Long = DEFAULT_BLINK_INTERVAL_TICKS
    private set

  var worldScale: Float = DEFAULT_WORLD_SCALE
    private set

  var pomodoroWorkMinutes: Int = 25
    private set

  var pomodoroShortBreakMinutes: Int = 5
    private set

  var pomodoroLongBreakMinutes: Int = 20
    private set

  var pomodoroTotalCycles: Int = 4
    private set

  var finishSoundConfig: ZoneSoundConfig = FINISH_SOUND_DEFAULT
    private set

  private val zoneConfigs = mutableMapOf<TimerZone, ZoneVisualConfig>()

  init {
    load()
  }

  fun load() {
    totalBlocks = config.getInt("bar.total-blocks", DEFAULT_TOTAL_BLOCKS).coerceAtLeast(4)
    activeSymbol = config.getString("bar.active-symbol") ?: DEFAULT_ACTIVE_SYMBOL
    inactiveSymbol = config.getString("bar.inactive-symbol") ?: DEFAULT_INACTIVE_SYMBOL
    defaultBarDirection =
        config.getString("bar.direction")?.let { BarDirection.parse(it) }
            ?: BarDirection.RIGHT_TO_LEFT

    defaultBlinkEnabled = config.getBoolean("blink.enabled", true)
    blinkIntervalTicks =
        config.getLong("blink.interval-ticks", DEFAULT_BLINK_INTERVAL_TICKS).coerceAtLeast(1L)

    worldScale = config.getDouble("display.world-scale", DEFAULT_WORLD_SCALE.toDouble()).toFloat()

    pomodoroWorkMinutes = config.getInt("pomodoro.work-minutes", 25).coerceAtLeast(1)
    pomodoroShortBreakMinutes = config.getInt("pomodoro.short-break-minutes", 5).coerceAtLeast(1)
    pomodoroLongBreakMinutes = config.getInt("pomodoro.long-break-minutes", 20).coerceAtLeast(1)
    pomodoroTotalCycles = config.getInt("pomodoro.total-cycles", 4).coerceAtLeast(1)

    for ((zone, defaults) in ZONE_DEFAULTS) {
      zoneConfigs[zone] = loadZone(zone, defaults)
    }
    finishSoundConfig =
        loadSound(config.getConfigurationSection("zones.finish.sound"), FINISH_SOUND_DEFAULT)
  }

  /** 読み直した設定に差し替える。動いているタイマーは止めない。 */
  fun reload(section: ConfigurationSection) {
    config = section
    load()
  }

  fun getZoneConfig(zone: TimerZone): ZoneVisualConfig? = zoneConfigs[zone]

  private fun loadZone(zone: TimerZone, defaults: ZoneDefaults): ZoneVisualConfig {
    val section = config.getConfigurationSection("zones.${defaults.key}")
    return ZoneVisualConfig(
        colorHex = section?.getString("color") ?: defaults.colorHex,
        soundConfig = loadSound(section?.getConfigurationSection("sound"), defaults.sound),
    )
  }

  /** `enabled` / `name` / `volume` / `pitch` の4項目から効果音の設定を読む。 */
  private fun loadSound(section: ConfigurationSection?, defaults: ZoneSoundConfig) =
      ZoneSoundConfig(
          enabled = section?.getBoolean("enabled", defaults.enabled) ?: defaults.enabled,
          sound = section?.getString("name")?.let { soundOrNull(it) } ?: defaults.sound,
          volume =
              section?.getDouble("volume", defaults.volume.toDouble())?.toFloat()
                  ?: defaults.volume,
          pitch =
              section?.getDouble("pitch", defaults.pitch.toDouble())?.toFloat() ?: defaults.pitch,
      )

  /** 設定に書かれた効果音の名前（例: BLOCK_NOTE_BLOCK_CHIME）を探す。見つからなければ null。 */
  @Suppress("DEPRECATION") // 設定ファイルの旧来の書き方（大文字の名前）に対応するため
  private fun soundOrNull(name: String): Sound? =
      runCatching { Sound.valueOf(name.uppercase()) }.getOrNull()

  private class ZoneDefaults(val key: String, val colorHex: String, val sound: ZoneSoundConfig)

  private companion object {
    const val DEFAULT_TOTAL_BLOCKS = 20
    const val DEFAULT_ACTIVE_SYMBOL = "■"
    const val DEFAULT_INACTIVE_SYMBOL = "□"
    const val DEFAULT_BLINK_INTERVAL_TICKS = 10L
    const val DEFAULT_WORLD_SCALE = 2.5f

    // 同梱の config.yml（zones.finish.sound.enabled: true）と同じ値にそろえる。
    // 古い config.yml に timer: の項目がないサーバーでも、既定どおり鳴らすため。
    val FINISH_SOUND_DEFAULT = ZoneSoundConfig(true, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f)

    val ZONE_DEFAULTS =
        mapOf(
            TimerZone.ZONE_4 to
                ZoneDefaults(
                    "zone4",
                    "#55FF55",
                    ZoneSoundConfig(true, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.0f),
                ),
            TimerZone.ZONE_3 to
                ZoneDefaults(
                    "zone3",
                    "#FFFF55",
                    ZoneSoundConfig(true, Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 1.2f),
                ),
            TimerZone.ZONE_2 to
                ZoneDefaults(
                    "zone2",
                    "#FFAA00",
                    ZoneSoundConfig(true, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f),
                ),
            TimerZone.ZONE_1 to
                ZoneDefaults(
                    "zone1",
                    "#FF5555",
                    ZoneSoundConfig(true, Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.8f),
                ),
        )
  }
}
