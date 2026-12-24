package icu.oyasai.games.timer.gui

import icu.oyasai.games.timer.TimerManager
import icu.oyasai.games.timer.TimerPermissions
import icu.oyasai.games.timer.display.DisplayManager
import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.listener.timerHolder
import icu.oyasai.games.timer.model.TimerName
import icu.oyasai.games.timer.util.Messages
import icu.oyasai.games.timer.util.sendMini
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory

/**
 * コントロールパネル。操作は、開いた人が所属するグループのタイマーに対して行われる。
 *
 * 見た目は [TimerPanelRenderer]、メンバー追加画面は [TimerMemberGui] が担当する。
 */
class TimerGui(private val groupManager: TimerGroupManager) {
  private val panel = TimerPanelRenderer(groupManager)

  // 名前をチャットで入力するのを待っている人（チャットは別スレッドで届くので、安全な集合を使う）
  private val namePrompts: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

  /** メンバー追加画面（プレイヤーの頭アイコンの一覧） */
  val memberGui = TimerMemberGui(groupManager, this)

  fun open(player: Player) {
    val holder = TimerGuiHolder()
    val title = Messages.parse("<gold><bold>おやさいタイマー コントロールパネル</bold></gold>")
    val inv = Bukkit.createInventory(holder, TimerSlots.SIZE, title)
    holder.setInventory(inv)

    panel.render(inv, player)
    player.openInventory(inv)
  }

  /** 開いているコントロールパネルを全員分、最新の状態に描き直す（誰かが操作したときに使う）。 */
  fun refreshOpenGuis() {
    for (viewer in Bukkit.getOnlinePlayers()) {
      val top: Inventory = viewer.openInventory.topInventory
      if (top.timerHolder() is TimerGuiHolder) {
        panel.render(top, viewer)
      }
    }
  }

  fun handleClick(player: Player, slot: Int, isRightClick: Boolean) {
    player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.5f, 1.0f)
    val timer = groupManager.groupFor(player.uniqueId)

    // タイマーを動かす操作のたびに、設置型タイマーを（なければ）目の前に置く
    if (TimeButtons.at(slot) != null || slot == TimerSlots.POMODORO || slot == TimerSlots.START) {
      timer.displayManager.ensureWorld(DisplayManager.frontOf(player))
    }

    val timeButton = TimeButtons.at(slot)
    if (timeButton != null) {
      timer.addSetupSeconds(if (isRightClick) -timeButton.seconds else timeButton.seconds)
    } else {
      when (slot) {
        TimerSlots.CLEAR -> timer.clearSetupSeconds()
        TimerSlots.POMODORO -> preparePomodoro(player, timer)
        TimerSlots.START -> startFromSetup(player, timer)
        TimerSlots.PAUSE_RESUME -> togglePause(timer)
        TimerSlots.STOP -> timer.stop()
        TimerSlots.RESET -> timer.reset()
        TimerSlots.BAR_DIRECTION -> changeSetting(timer) { barDirection = barDirection.toggle() }
        TimerSlots.BLINK_EFFECT -> changeSetting(timer) { blinkEnabled = !blinkEnabled }
        TimerSlots.WORLD_TIMER -> switchDisplayMode(player, timer)
        TimerSlots.LEAVE -> leaveGroup(player)
        TimerSlots.GLOBAL -> if (isRightClick) toggleGlobalHidden(player) else toggleGlobal(player)
        TimerSlots.NAME -> {
          startNamePrompt(player)
          return
        }
        TimerSlots.GROUP -> {
          memberGui.open(player)
          return
        }
        TimerSlots.CLOSE -> {
          player.closeInventory()
          return
        }
      }
    }

    // 同じグループの人のパネルも、最新の状態に描き直す
    refreshOpenGuis()
  }

  /** 名前の入力を始める。次にチャットへ書いた文字が、名前になる。 */
  private fun startNamePrompt(player: Player) {
    player.closeInventory()
    namePrompts.add(player.uniqueId)
    player.sendMini(
        "<gold>[Timer]</gold> <yellow>タイマーの名前をチャットに入力してください。</yellow>" +
            "<gray>（${TimerName.MAX_LENGTH}文字まで／「なし」で名前を消す／「キャンセル」でやめる）</gray>"
    )
  }

  /** 名前の入力待ちだった人なら、待ちを終わらせて true を返す（チャットを名前として使うため）。 */
  fun consumeNamePrompt(player: UUID): Boolean = namePrompts.remove(player)

  /** ログアウトしたときなどに、名前の入力待ちをやめる。 */
  fun cancelNamePrompt(player: UUID) {
    namePrompts.remove(player)
  }

  /** チャットで入力された文字を、名前として使う。「キャンセル」ならやめる。 */
  fun applyNameInput(player: Player, text: String) {
    if (text.trim().lowercase() in CANCEL_WORDS) {
      player.sendMini("<gray>名前の入力をやめました。</gray>")
      return
    }
    setName(player, text)
  }

  /** 自分のグループのタイマーに名前を付ける。「なし」か空なら、名前を消す。 */
  fun setName(player: Player, raw: String) {
    val timer = groupManager.groupFor(player.uniqueId)
    val named = timer.rename(if (raw.trim().lowercase() in CLEAR_WORDS) "" else raw)
    if (named != null) {
      timer.broadcastMessage(
          "<gold>[Timer]</gold> <yellow>${player.name} さんが、タイマーの名前を" +
              "「${Messages.escape(named)}」にしました。</yellow>"
      )
    } else {
      timer.broadcastMessage("<gold>[Timer]</gold> <yellow>タイマーの名前を消しました。</yellow>")
    }
    refreshOpenGuis()
  }

  /** `/timer name` 用。名前があれば付け、なければ今の名前を教える。 */
  fun nameCommand(player: Player, raw: String) {
    if (raw.isBlank()) {
      val current = groupManager.groupFor(player.uniqueId).name
      val shown = current?.let { "「${Messages.escape(it)}」" } ?: "なし"
      player.sendMini("<gray>タイマーの名前: $shown　（付けるには /timer name 名前、消すには /timer name なし）</gray>")
      return
    }
    setName(player, raw)
  }

  /** 自分のグループの全体表示を切り替える。OP（oyasaigames.timer.admin）だけが実行できる。 */
  fun toggleGlobal(player: Player) {
    if (!player.hasPermission(TimerPermissions.ADMIN)) {
      player.sendMini("<red>全体表示の切り替えは OP だけが操作できます。</red>")
      return
    }
    val timer = groupManager.groupFor(player.uniqueId)
    if (groupManager.toggleGlobal(timer)) {
      timer
          .onlineViewers()
          .sendMini(
              "<gold>[Timer]</gold> <yellow>${player.name} さんのタイマーが全体表示になりました。</yellow>" +
                  "<gray> 自分の画面で消すには /timer hide</gray>"
          )
    } else {
      player.sendMini("<yellow>全体表示をオフにしました。</yellow>")
    }
  }

  /** 自分の画面だけ、全体表示のタイマーを隠す／戻す。グループのメンバーには影響しない。 */
  fun toggleGlobalHidden(player: Player) {
    if (groupManager.toggleGlobalHidden(player.uniqueId)) {
      player.sendMini("<yellow>全体表示のタイマーを、自分の画面では非表示にしました。（自分のグループのタイマーは表示されます）</yellow>")
    } else {
      player.sendMini("<green>全体表示のタイマーを、自分の画面に表示します。</green>")
    }
  }

  /** グループから抜ける。抜けた本人と、残ったメンバーに知らせる。 */
  fun leaveGroup(player: Player) {
    val oldGroup = groupManager.findGroup(player.uniqueId)
    if (oldGroup == null || !groupManager.leave(player)) {
      player.sendMini("<gray>いまは自分1人だけなので、抜けるグループがありません。</gray>")
      return
    }
    player.sendMini("<yellow>グループから抜けました。これからは自分専用のタイマーです。</yellow>")
    oldGroup.broadcastMessage("<yellow>${player.name} さんがグループから抜けました。</yellow>")
  }

  private fun startFromSetup(player: Player, timer: TimerManager) {
    when {
      timer.isPomodoroReady -> timer.startPomodoro()
      timer.setupSeconds <= 0L -> player.sendMini("<red>上のボタン（1時間/10分/1分/1秒）で時間をセットしてください！</red>")
      else -> timer.start(timer.setupSeconds)
    }
  }

  /** ポモドーロの準備をする。始まるのは、スタートを押したとき。 */
  private fun preparePomodoro(player: Player, timer: TimerManager) {
    if (timer.preparePomodoro()) {
      player.sendMini("<green>ポモドーロの準備ができました。スタートを押すと始まります。</green>")
    } else {
      player.sendMini("<red>タイマーが動いている間は準備できません。先に「終了」を押してください。</red>")
    }
  }

  private companion object {
    val CANCEL_WORDS = setOf("キャンセル", "cancel")
    val CLEAR_WORDS = setOf("なし", "clear")
  }

  private fun togglePause(timer: TimerManager) {
    if (timer.isPaused) timer.resume() else timer.pause()
  }

  /** グループの表示設定を変えて、画面と保存に反映する。 */
  private fun changeSetting(timer: TimerManager, change: TimerManager.() -> Unit) {
    timer.change()
    timer.updateDisplay()
    timer.notifySettingsChanged()
  }

  /** 表示する場所を、ホットバーの上 → ワールド設置型 → 両方 の順に切り替える。 */
  private fun switchDisplayMode(player: Player, timer: TimerManager) {
    val mode = timer.displayManager.mode.next()
    timer.displayManager.switchMode(mode, DisplayManager.frontOf(player))
    timer.updateDisplay()
    player.sendMini("<green>タイマーの表示場所を「${mode.displayName}」にしました。</green>")
  }
}
