package icu.oyasai.games.bar.util

import java.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.title.Title
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/** MiniMessage 形式の文字列を表示用の Component にする */
fun mini(text: String): Component = MiniMessage.miniMessage().deserialize(text)

fun Player.sendMini(text: String) = sendMessage(mini(text))

/** 画面に粒子もアイコンも出さないポーション効果を付ける */
fun Player.addHiddenEffect(type: PotionEffectType, ticks: Int, amplifier: Int = 0) {
  addPotionEffect(PotionEffect(type, ticks, amplifier, false, false, false))
}

/** 画面の揺れと鈍足を解除する */
fun Player.removeShakeEffects() {
  removePotionEffect(PotionEffectType.NAUSEA)
  removePotionEffect(PotionEffectType.SLOWNESS)
}

/** このプラグインが付けるポーション効果をすべて解除する */
fun Player.removeDrunkPotionEffects() {
  removeShakeEffects()
  removePotionEffect(PotionEffectType.BLINDNESS)
  removePotionEffect(PotionEffectType.DARKNESS)
  removePotionEffect(PotionEffectType.JUMP_BOOST)
}

fun Player.showTimedTitle(
    title: String,
    subtitle: String,
    fadeInMs: Long,
    stayMs: Long,
    fadeOutMs: Long,
) {
  showTitle(
      Title.title(
          mini(title),
          mini(subtitle),
          Title.Times.times(
              Duration.ofMillis(fadeInMs),
              Duration.ofMillis(stayMs),
              Duration.ofMillis(fadeOutMs),
          ),
      )
  )
}

/** 持ち物に入れる。入りきらなければ足元に落とす */
fun Player.giveOrDrop(item: ItemStack) {
  inventory.addItem(item).values.forEach { world.dropItemNaturally(location, it) }
}

/** 立っている状態の口元座標（目の高さから少し下、前寄り） */
fun Player.mouthLocation(): Location {
  val eye = eyeLocation
  val forward = eye.direction.normalize().multiply(0.25)
  return eye.subtract(0.0, 0.22, 0.0).add(forward)
}
