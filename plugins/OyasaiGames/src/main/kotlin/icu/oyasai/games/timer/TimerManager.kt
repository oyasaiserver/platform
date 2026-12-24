package icu.oyasai.games.timer

import icu.oyasai.games.timer.config.TimerConfig
import icu.oyasai.games.timer.display.DisplayManager
import icu.oyasai.games.timer.model.BarDirection
import icu.oyasai.games.timer.model.TimerName
import icu.oyasai.games.timer.model.TimerZone
import icu.oyasai.games.timer.notification.TimerNotifier
import icu.oyasai.games.timer.pomodoro.PomodoroPhase
import icu.oyasai.games.timer.pomodoro.PomodoroSession
import icu.oyasai.games.timer.render.VisualBarRenderer
import icu.oyasai.games.timer.util.Messages
import icu.oyasai.games.timer.util.sendMini
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/**
 * 1グループ分のタイマー。メンバー全員で同じカウントダウンを共有する。 自分1人だけのグループなら、自分専用のタイマーとして動く。
 *
 * @param memberIds このグループのメンバー（UUID）を返す関数。名簿は TimerGroupManager が管理する
 * @param viewerIds タイマーが見える人（UUID）を返す関数。ふだんはメンバーと同じで、全体表示中はサーバー全体に広がる
 */
class TimerManager(
    private val plugin: JavaPlugin,
    val config: TimerConfig,
    val groupId: UUID,
    private val memberIds: () -> Set<UUID>,
    private val viewerIds: () -> Set<UUID>,
) {
  private val renderer = VisualBarRenderer(config)
  private val notifier = TimerNotifier(config) { onlineViewers() }

  val displayManager = DisplayManager(plugin, config, { onlineViewers() }) { actionBarViewers() }

  /** 全体表示で見ているだけの人のうち、自分のタイマーが動いている人を判定する（TimerGroupManager が設定する） */
  var isBusyWithOwnTimer: (UUID) -> Boolean = { false }

  /** 設定が変わったときに呼ばれる（timer-data.yml への保存用） */
  var onSettingsChanged: (() -> Unit)? = null

  // ---- カウントダウンの状態 ----

  var totalSeconds: Long = 0L
    private set

  var remainingSeconds: Long = 0L
    private set

  var isRunning: Boolean = false
    private set

  var isPaused: Boolean = false
    private set

  var currentZone: TimerZone = TimerZone.ZONE_4
    private set

  /** ポモドーロ実行中ならその進行状況。通常のタイマーなら null。 */
  var pomodoroSession: PomodoroSession? = null
    private set

  /** ポモドーロの準備ができていて、スタートを待っているか。 */
  var isPomodoroReady: Boolean = false
    private set

  /** 開始前にセットしている時間（合算タイマー設定用）。 */
  var setupSeconds: Long = 0L
    private set

  // 表示まわりの設定はグループごとに持つ（初期値は config.yml の値）
  var barDirection: BarDirection = config.defaultBarDirection
  var blinkEnabled: Boolean = config.defaultBlinkEnabled

  /** このグループのタイマーの名前。付けていなければ null。 */
  var name: String? = null
    private set

  private var titlePrefix: String? = null
  private val adjustments = TimeAdjustments()
  private var lastNotifiedZone: TimerZone? = null
  private var isBlinkDark: Boolean = false
  private var destroyed = false

  private var tickTask: BukkitTask? = null
  private var blinkTask: BukkitTask? = null
  private var idleDisplayTask: BukkitTask? = null
  private var finishClearTask: BukkitTask? = null

  // ---- 見える人 ----

  fun members(): Set<UUID> = memberIds()

  fun viewers(): Set<UUID> = viewerIds()

  fun onlineMembers(): List<Player> = memberIds().mapNotNull { Bukkit.getPlayer(it) }

  fun onlineViewers(): List<Player> = viewerIds().mapNotNull { Bukkit.getPlayer(it) }

  private fun actionBarViewers(): List<Player> =
      onlineViewers().filterNot { isBusyWithOwnTimer(it.uniqueId) }

  /** グループのメンバー（オンラインの人）全員にメッセージを送る */
  fun broadcastMessage(message: String) = onlineMembers().sendMini(message)

  /**
   * タイマーに名前を付ける（空なら名前を消す）。
   *
   * @return 付いた名前。名前なしなら null
   */
  fun rename(raw: String): String? {
    name = TimerName.normalize(raw)
    updateDisplay()
    notifySettingsChanged()
    return name
  }

  /** 保存から読み込んだ名前をそのまま入れる（画面の更新や保存はしない）。 */
  fun restoreName(saved: String?) {
    name = saved?.let { TimerName.normalize(it) }
  }

  /** 表示やお知らせの頭に付ける「[名前] 」。名前がなければ空。 */
  private fun nameTag(): String = name?.let { "<yellow>[${Messages.escape(it)}]</yellow> " } ?: ""

  fun notifySettingsChanged() {
    onSettingsChanged?.invoke()
  }

  // ---- 操作 ----

  /** 指定した時間でカウントダウンを始める。 */
  fun start(seconds: Long) {
    isPomodoroReady = false
    setupSeconds = seconds.coerceAtLeast(1L)
    pomodoroSession = null
    titlePrefix = null
    startCountdown(seconds)
  }

  /** ポモドーロ（作業と休憩のくり返し）を始める。 */
  fun startPomodoro() {
    // stop() は設置型タイマーも撤去するので使わない（カウントダウンの処理は startCountdown が入れ替える）
    cancelIdleDisplayTask()
    isPomodoroReady = false
    setupSeconds = 0L
    val session = PomodoroSession(config)
    pomodoroSession = session
    startPomodoroPhase(session)
  }

  /**
   * ポモドーロの準備をする。最初の作業の時間を表示して、スタートを待つ。
   *
   * @return 準備できたら true。タイマーが動いている間は準備できない（false）
   */
  fun preparePomodoro(): Boolean {
    if (isRunning) return false
    cancelFinishClearTask()
    val session = PomodoroSession(config)
    isPomodoroReady = true
    pomodoroSession = null
    titlePrefix = session.displayPrefix
    setupSeconds = session.durationSeconds
    updateDisplay()
    return true
  }

  /** ポモドーロの準備を取り消す（時間を足し引きしたとき・クリアしたとき）。 */
  private fun cancelPomodoroReady() {
    if (!isPomodoroReady) return
    isPomodoroReady = false
    titlePrefix = null
  }

  /** 開始前にセットする時間を増減する。動いている最中なら、残り時間も同じだけ増減する。 */
  fun addSetupSeconds(delta: Long) {
    cancelFinishClearTask()
    if (!isRunning) cancelPomodoroReady()
    // ポモドーロは、引き算で残りがなくなったら次のフェーズへ進まず、全体を終了する
    if (isRunning && pomodoroSession != null && remainingSeconds + delta <= 0L) {
      notifier.announce(Messages.parse(POMODORO_CANCELLED_MESSAGE))
      stop()
      return
    }
    val before = currentSeconds()
    setupSeconds = (setupSeconds + delta).coerceAtLeast(0L)
    if (isRunning) {
      val newRemaining = (remainingSeconds + delta).coerceAtLeast(1L)
      totalSeconds = (totalSeconds + delta).coerceAtLeast(newRemaining)
      remainingSeconds = newRemaining
      adjustments.record(before, currentSeconds())
    }
    updateDisplay()
  }

  /** クリア。動いている最中に足し引きした時間があれば取り消して元に戻し、なければセット時間を 0 にする。 */
  fun clearSetupSeconds() {
    if (!isRunning) cancelPomodoroReady()
    if (isRunning && !adjustments.isEmpty) {
      val reverted = adjustments.revert(currentSeconds())
      totalSeconds = reverted.total
      remainingSeconds = reverted.remaining
      setupSeconds = reverted.setup
    } else {
      setupSeconds = 0L
    }
    updateDisplay()
  }

  private fun currentSeconds() = TimerSeconds(totalSeconds, remainingSeconds, setupSeconds)

  fun pause(): Boolean {
    if (!isRunning || isPaused) return false
    isPaused = true
    updateDisplay()
    return true
  }

  fun resume(): Boolean {
    if (!isRunning || !isPaused) return false
    isPaused = false
    updateDisplay()
    return true
  }

  /** 止めて、表示（設置型タイマーも）をすべて消す。 */
  fun stop() {
    stopTasks()
    cancelIdleDisplayTask()
    pomodoroSession = null
    isPomodoroReady = false
    titlePrefix = null
    setupSeconds = 0L
    currentZone = TimerZone.ZONE_4
    displayManager.clear()
    displayManager.world.remove()
  }

  /** 最初からやり直す。ポモドーロなら最初の作業から、通常のタイマーなら同じ時間で。 */
  fun reset() {
    when {
      isPomodoroReady -> preparePomodoro()
      pomodoroSession != null -> startPomodoro()
      totalSeconds > 0L -> start(totalSeconds)
      else -> stop()
    }
  }

  /** このグループのタイマーを完全に片付ける（メンバーがいなくなったとき・プラグイン停止時） */
  fun destroy() {
    destroyed = true
    stop()
    displayManager.clear()
  }

  // ---- カウントダウン ----

  private fun startCountdown(seconds: Long) {
    stopTasks()

    totalSeconds = seconds.coerceAtLeast(1L)
    remainingSeconds = totalSeconds
    isRunning = true
    isPaused = false
    isBlinkDark = false

    currentZone = TimerZone.fromRatio(1.0)
    lastNotifiedZone = currentZone
    notifier.playZoneSound(currentZone)

    tickTask = scheduleRepeating(TICKS_PER_SECOND, TICKS_PER_SECOND, ::tick)
    blinkTask = scheduleRepeating(config.blinkIntervalTicks, config.blinkIntervalTicks, ::blink)
    updateDisplay()
  }

  private fun stopTasks() {
    isRunning = false
    isPaused = false
    tickTask?.cancel()
    tickTask = null
    blinkTask?.cancel()
    blinkTask = null
    isBlinkDark = false
    lastNotifiedZone = null
    adjustments.clear()
    cancelFinishClearTask()
  }

  /** 1秒ごとの処理。 */
  private fun tick() {
    if (!isRunning) return
    if (isPaused) {
      updateDisplay() // ActionBar は送り続けないと消えるため
      return
    }

    remainingSeconds--
    updateZone()

    if (remainingSeconds <= 0L) {
      remainingSeconds = 0L
      currentZone = TimerZone.FINISHED
      isBlinkDark = false
      updateDisplay()
      finish()
      return
    }
    updateDisplay()
  }

  /** 残り割合からゾーンを決め、変わった瞬間に効果音を鳴らす。 */
  private fun updateZone() {
    val ratio = (remainingSeconds.toDouble() / totalSeconds.toDouble()).coerceIn(0.0, 1.0)
    val newZone = TimerZone.fromRatio(ratio)
    if (newZone != lastNotifiedZone) {
      if (newZone != TimerZone.FINISHED) notifier.playZoneSound(newZone)
      lastNotifiedZone = newZone
    }
    currentZone = newZone
  }

  /** 赤ゾーンの点滅演出。 */
  private fun blink() {
    if (!isRunning || currentZone != TimerZone.ZONE_1 || !blinkEnabled) return
    isBlinkDark = !isBlinkDark
    updateDisplay()
  }

  // ---- 終了 ----

  /** カウントが 0 になったとき。ポモドーロなら次のフェーズへ、そうでなければ終了のお知らせ。 */
  private fun finish() {
    val session = pomodoroSession
    if (session != null && session.advance() != null) {
      startPomodoroPhase(session)
      return
    }

    stopTasks()
    notifier.announce(
        Messages.parse(
            nameTag() + if (session != null) POMODORO_DONE_MESSAGE else TIMER_DONE_MESSAGE
        )
    )
    notifier.playFinishSound()
    scheduleClearAfterFinish()
  }

  private fun startPomodoroPhase(session: PomodoroSession) {
    titlePrefix = session.displayPrefix
    val seconds = session.durationSeconds

    val phase = session.currentPhase
    val cycleInfo =
        if (phase != PomodoroPhase.LONG_BREAK) {
          " (${session.currentCycle}/${session.totalCycles}セット目)"
        } else {
          ""
        }
    notifier.announce(
        Messages.parse(
            "<gold>[Pomodoro]</gold> <yellow><bold>${phase.icon} ${phase.label}$cycleInfo</bold></yellow>" +
                " が始まりました！ (${seconds / 60}分)"
        )
    )
    startCountdown(seconds)
  }

  /** 終了のあと、少し見せてから、表示を消す。 */
  private fun scheduleClearAfterFinish() {
    finishClearTask =
        Bukkit.getScheduler()
            .runTaskLater(
                plugin,
                Runnable {
                  finishClearTask = null
                  if (!isRunning && !destroyed) {
                    currentZone = TimerZone.ZONE_4
                    displayManager.fadeOutAndClear(FADE_OUT_TICKS)
                  }
                },
                SHOW_BEFORE_FADE_TICKS,
            )
  }

  private fun cancelFinishClearTask() {
    finishClearTask?.cancel()
    finishClearTask = null
  }

  // ---- 表示 ----

  /** 今の状態を画面に反映する。 */
  fun updateDisplay() {
    val seconds = if (isRunning) remainingSeconds else setupSeconds
    val total = if (isRunning) totalSeconds else setupSeconds
    val zone =
        when {
          isRunning -> currentZone
          currentZone == TimerZone.FINISHED -> TimerZone.FINISHED
          else -> TimerZone.ZONE_4
        }
    val prefix = nameTag() + (titlePrefix ?: "")
    val component =
        renderer.render(
            seconds,
            total,
            zone,
            isBlinkDark,
            prefix.ifBlank { null },
            barDirection,
            blinkEnabled,
        )
    val shouldDisplay = isRunning || currentZone == TimerZone.FINISHED || setupSeconds > 0L
    displayManager.update(component, shouldDisplay)
    checkIdleDisplay()
  }

  /**
   * 時間未設定（setupSeconds <= 0）のままワールド設置型タイマーが放置されている場合、
   * アクションバーと同じタイミング（約2秒表示後、1秒かけてスーッとフェードアウト）で非表示にする。
   */
  private fun checkIdleDisplay() {
    if (!isIdle() || !displayManager.world.isActive()) {
      cancelIdleDisplayTask()
      return
    }
    if (idleDisplayTask != null) return

    idleDisplayTask =
        Bukkit.getScheduler()
            .runTaskLater(
                plugin,
                Runnable {
                  idleDisplayTask = null
                  if (isIdle()) displayManager.fadeOutAndClear(FADE_OUT_TICKS)
                },
                SHOW_BEFORE_FADE_TICKS,
            )
  }

  private fun isIdle() = !isRunning && setupSeconds <= 0L && currentZone != TimerZone.FINISHED

  private fun cancelIdleDisplayTask() {
    idleDisplayTask?.cancel()
    idleDisplayTask = null
  }

  private fun scheduleRepeating(delay: Long, period: Long, action: () -> Unit): BukkitTask =
      Bukkit.getScheduler().runTaskTimer(plugin, Runnable { action() }, delay, period)

  private companion object {
    const val TICKS_PER_SECOND = 20L

    /** アクションバーが消え始めるまでの時間（2秒）。これに合わせて設置型タイマーも消す */
    const val SHOW_BEFORE_FADE_TICKS = 40L
    const val FADE_OUT_TICKS = 20L

    const val TIMER_DONE_MESSAGE = "<gold>[Timer]</gold> <red><bold>時間になりました！ (00:00)</bold></red>"
    const val POMODORO_CANCELLED_MESSAGE =
        "<gold>[Pomodoro]</gold> <yellow>残り時間が 0 になったので、ポモドーロを終了しました。</yellow>"
    const val POMODORO_DONE_MESSAGE =
        "<gold><bold>[Pomodoro]</bold> お疲れ様でした！ポモドーロ全セットが完了しました！🎉</gold>"
  }
}
