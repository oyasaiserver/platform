package icu.oyasai.games.bar.listener

import icu.oyasai.games.bar.chat.SlurDictionary
import icu.oyasai.games.bar.chat.SlurStyle
import icu.oyasai.games.bar.model.DrunkLevel
import icu.oyasai.games.bar.service.DrunkManager
import icu.oyasai.games.bar.util.sendMini
import io.papermc.paper.event.player.AsyncChatEvent
import java.util.concurrent.ThreadLocalRandom
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

class DrunkChatListener(private val drunkManager: DrunkManager) : Listener {

  companion object {
    /** 後ろに「〜」が伸びることがある文字 */
    private const val STRETCHABLE_CHARS = "あいうえおかさたなは"
    private const val STRETCH_CHANCE = 0.25

    private val JAPANESE_SCRIPTS =
        setOf(
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HAN,
        )
  }

  @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
  fun onChat(event: AsyncChatEvent) {
    val player = event.player
    val drunk = drunkManager.getDrunkPlayer(player.uniqueId)

    if (drunk.isBlackout) {
      // 昏倒中は声が出ない
      event.isCancelled = true
      player.sendMini("<red>（魔力暴走で意識を失っているため、声が出ない…！）")
      return
    }

    val style = SlurDictionary.styleOf(drunk.level)
    // 臨界（猶予中）は語尾を付けず、文字が伸びるだけ
    if (style == null && drunk.level != DrunkLevel.BLACKOUT) return

    val plain = PlainTextComponentSerializer.plainText().serialize(event.message())
    val ending = style?.let { ending(plain, it) } ?: ""
    event.message(Component.text(stretch(plain) + ending))
  }

  /** ところどころの文字を伸ばす */
  private fun stretch(text: String): String = buildString {
    for (char in text) {
      append(char)
      if (char in STRETCHABLE_CHARS && chance(STRETCH_CHANCE)) append("〜")
    }
  }

  private fun ending(original: String, style: SlurStyle): String {
    if (!chance(style.chance)) return ""
    return (if (isEnglish(original)) style.english else style.japanese).random()
  }

  /** アルファベットを含み、ひらがな・カタカナ・漢字を含まない発言を英語とみなす */
  private fun isEnglish(text: String): Boolean =
      text.any { it in 'a'..'z' || it in 'A'..'Z' } &&
          text.none { Character.UnicodeScript.of(it.code) in JAPANESE_SCRIPTS }

  private fun chance(probability: Double): Boolean =
      ThreadLocalRandom.current().nextDouble() < probability
}
