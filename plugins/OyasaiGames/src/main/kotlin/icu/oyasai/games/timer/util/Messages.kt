package icu.oyasai.games.timer.util

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage

/** MiniMessage 形式の文字列（`<red>…</red>` など）を、画面に出せる文章に変換する。 */
object Messages {
  private val miniMessage = MiniMessage.miniMessage()

  fun parse(text: String): Component = miniMessage.deserialize(text)

  /** プレイヤーが入力した文字を、MiniMessage のタグとして読まれないようにする。 */
  fun escape(text: String): String = miniMessage.escapeTags(text)
}

/** MiniMessage 形式の文字列を、この相手（プレイヤーやコンソール）に送る。 */
fun Audience.sendMini(text: String) = sendMessage(Messages.parse(text))

/** MiniMessage 形式の文字列を、全員に送る。 */
fun Iterable<Audience>.sendMini(text: String) {
  val message = Messages.parse(text)
  for (audience in this) {
    audience.sendMessage(message)
  }
}
