package icu.oyasai.games.bar.effect

import java.util.concurrent.ThreadLocalRandom
import org.bukkit.Location
import org.bukkit.Particle

/** -range 〜 +range のランダムな値 */
fun randomOffset(range: Double): Double =
    (ThreadLocalRandom.current().nextDouble() - 0.5) * 2 * range

/** この位置を中心に、横 ±spread・高さ height±heightSpread の範囲のランダムな位置 */
fun Location.around(spread: Double, height: Double, heightSpread: Double): Location =
    clone().add(randomOffset(spread), height + randomOffset(heightSpread), randomOffset(spread))

/** ばらつき spread（全方向同じ）と速さ speed を指定して粒子を出す */
fun Location.puff(particle: Particle, count: Int, spread: Double, speed: Double) {
  world.spawnParticle(particle, this, count, spread, spread, spread, speed)
}
