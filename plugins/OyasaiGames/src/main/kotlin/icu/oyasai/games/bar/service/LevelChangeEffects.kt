package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.model.DrunkLevel
import icu.oyasai.games.bar.model.DrunkPlayer
import icu.oyasai.games.bar.util.addHiddenEffect
import icu.oyasai.games.bar.util.removeShakeEffects
import icu.oyasai.games.bar.util.sendMini
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffectType

/** 酔いの段階が変わった瞬間のメッセージ・音・効果 */
class LevelChangeEffects(
    private val glow: GlowService,
    private val blackout: BlackoutService,
) {

  fun apply(player: Player, drunk: DrunkPlayer, oldLevel: DrunkLevel) {
    val level = drunk.level
    if (level == oldLevel && drunk.isBlackout == (level == DrunkLevel.BLACKOUT)) return

    glow.update(player, level)

    if (level.minBac < oldLevel.minBac) {
      onFall(player, drunk, level)
    } else {
      onRise(player, drunk, level)
    }
  }

  /** 魔力が抜けて段階が下がったとき */
  private fun onFall(player: Player, drunk: DrunkPlayer, level: DrunkLevel) {
    if (drunk.isWhiteWarning && level != DrunkLevel.BLACKOUT) {
      drunk.clearWhiteWarning()
      player.sendMini(
          "<green><bold>【危機一髪！】</bold> 冷水を飲み干し、体内の魔力熱が冷却された！魔力暴走を回避した！ <gray>(魔力濃度: ${drunk.bac.toInt()}%)</gray></green>"
      )
      player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.8f)
    }

    when (level) {
      DrunkLevel.SOBER -> {
        player.removeShakeEffects()
        player.sendMini("<green>🍵 体内の魔力が完全に安定し、すっきり平穏な状態に戻った！")
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f)
      }
      DrunkLevel.TIPSY -> {
        player.removeShakeEffects()
        player.sendMini("<light_purple>🌸 魔力熱が引いてきた…少し温かい程度だ。<gray>(ほんのり状態に回復)</gray>")
        player.playSound(player.location, Sound.ENTITY_PLAYER_BREATH, 0.7f, 1.2f)
      }
      DrunkLevel.ECSTASY -> {
        player.removeShakeEffects()
        player.sendMini("<gold>✨ 魔力の過熱がおさまり、心地よいキラキラ覚醒気分になってきた…<gray>(キラキラ状態へ)</gray>")
      }
      DrunkLevel.DRUNK -> {
        player.removeShakeEffects()
        // 過熱の時: 青の半分くらい画面を揺らす（NAUSEA Lv.1）
        player.addHiddenEffect(PotionEffectType.NAUSEA, 100)
        player.sendMini("<red>🔥 吐き気と過負荷がおさまり、魔力熱だけが残っている。<gray>(過熱状態へ落ち着く)</gray>")
      }
      DrunkLevel.VERY_DRUNK -> {
        player.sendMini("<blue>🤢 意識を取り戻したが、まだ魔力過負荷で気分が悪い…")
      }
      DrunkLevel.BLACKOUT -> {}
    }
  }

  /** 飲酒などで段階が上がったとき */
  private fun onRise(player: Player, drunk: DrunkPlayer, level: DrunkLevel) {
    when (level) {
      DrunkLevel.SOBER -> {}
      DrunkLevel.TIPSY -> {
        player.sendMini("<light_purple>🌸 少し体がポカポカして魔力がみなぎってきた… <gray>(ほんのり)</gray>")
        player.playSound(player.location, Sound.ENTITY_PLAYER_BURP, 0.6f, 1.4f)
      }
      DrunkLevel.ECSTASY -> {
        player.sendMini("<gold>✨🌟 なんだか視界がキラキラ光って最高にハイだぜぇぇ！！ <gray>(キラキラ覚醒)</gray>")
        // キラキラ突入時: ちょっとだけ画面揺れ
        player.addHiddenEffect(PotionEffectType.NAUSEA, 40)
        player.playSound(player.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.5f)
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.8f)
      }
      DrunkLevel.DRUNK -> {
        player.sendMini("<red>🔥 体内がカッカと熱くなってきた！魔力が過熱している… <gray>(過熱)</gray>")
        // 過熱突入時: 青の半分くらい画面を揺らす（NAUSEA Lv.1）
        player.addHiddenEffect(PotionEffectType.NAUSEA, 100)
        player.playSound(player.location, Sound.ENTITY_PLAYER_BURP, 0.8f, 1.0f)
      }
      DrunkLevel.VERY_DRUNK -> {
        player.sendMini("<blue>🤢 うっ…魔力過負荷で回路が限界だ…気持ち悪い… <gray>(魔力過負荷・限界)</gray>")
        // 激しい揺れ（NAUSEA Lv.2 ＆ SLOWNESS）
        player.addHiddenEffect(PotionEffectType.NAUSEA, 200, 1)
        player.addHiddenEffect(PotionEffectType.SLOWNESS, 200, 1)
        player.playSound(player.location, Sound.ENTITY_DONKEY_HURT, 0.8f, 0.7f)
      }
      DrunkLevel.BLACKOUT -> blackout.startWarning(player, drunk)
    }
  }
}
