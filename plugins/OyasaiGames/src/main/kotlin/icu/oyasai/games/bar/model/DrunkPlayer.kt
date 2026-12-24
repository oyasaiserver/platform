package icu.oyasai.games.bar.model

import java.util.UUID

/** プレイヤーごとの酔い状態管理クラス */
data class DrunkPlayer(
    val uuid: UUID,
    var bac: Double = 0.0,
    var isBlackout: Boolean = false,
    var blackoutStartTime: Long = 0L,
    var hasTeleportedHome: Boolean = false,
    var milkCountInBlue: Int = 0,
    var isSleepingAtHome: Boolean = false,
    var sleepAtHomeStartTime: Long = 0L,
    var willDieOfAlcoholPoisoning: Boolean = false,
    var isDyingOfAlcoholPoisoning: Boolean = false,
    var isWhiteWarning: Boolean = false,
    var whiteWarningStartTime: Long = 0L,
) {
  val level: DrunkLevel
    get() = DrunkLevel.fromBac(bac)

  /** 魔力濃度・猶予・昏倒など、プレイヤーに何か演出が掛かっている */
  val hasEffects: Boolean
    get() = bac > 0.0 || isIncapacitated || isWhiteWarning

  /** 昏倒中または自宅で就寝中（何も操作できない） */
  val isIncapacitated: Boolean
    get() = isBlackout || isSleepingAtHome

  /** 倒れたあと、死亡する運命（これから死ぬ・死亡演出中） */
  val isDoomed: Boolean
    get() = isDyingOfAlcoholPoisoning || (isBlackout && willDieOfAlcoholPoisoning)

  /** 魔力濃度を直接決める（0〜100 に収める） */
  fun overwriteBac(value: Double) {
    bac = value.coerceIn(0.0, 100.0)
  }

  fun addBac(amount: Double) {
    bac = (bac + amount).coerceIn(0.0, 100.0)
  }

  fun reduceBac(amount: Double) {
    bac = (bac - amount).coerceAtLeast(0.0)
  }

  /** 全ての状態・フラグを初期平穏状態にリセット */
  fun reset() {
    bac = 0.0
    isWhiteWarning = false
    whiteWarningStartTime = 0L
    isBlackout = false
    blackoutStartTime = 0L
    hasTeleportedHome = false
    milkCountInBlue = 0
    isSleepingAtHome = false
    sleepAtHomeStartTime = 0L
    willDieOfAlcoholPoisoning = false
    isDyingOfAlcoholPoisoning = false
  }

  /** 白突入後の猶予カウントダウン開始 */
  fun startWhiteWarning(time: Long = System.currentTimeMillis()) {
    isWhiteWarning = true
    whiteWarningStartTime = time
  }

  /** 危険な状態で牛乳を飲んだ回数を1つ増やし、現在の回数を返す */
  fun countMilkInDanger(): Int = ++milkCountInBlue

  fun resetMilkCount() {
    milkCountInBlue = 0
  }

  /** 死亡演出の開始（昏倒・就寝は終わる） */
  fun startDying() {
    isDyingOfAlcoholPoisoning = true
    isBlackout = false
    isSleepingAtHome = false
  }

  /** 白猶予の解除（水を飲んで回避成功時） */
  fun clearWhiteWarning() {
    isWhiteWarning = false
    whiteWarningStartTime = 0L
  }

  /** 魔力暴走による昏倒開始 */
  fun startBlackout(willDie: Boolean, time: Long = System.currentTimeMillis()) {
    clearWhiteWarning()
    isBlackout = true
    blackoutStartTime = time
    hasTeleportedHome = false
    willDieOfAlcoholPoisoning = willDie
    isDyingOfAlcoholPoisoning = false
  }

  /** 自宅ベッドでの睡眠開始 */
  fun startBedSleep(time: Long = System.currentTimeMillis()) {
    hasTeleportedHome = true
    isSleepingAtHome = true
    sleepAtHomeStartTime = time
  }

  /** 自宅ベッド睡眠終了・起床 */
  fun finishBedSleep(postBac: Double) {
    isBlackout = false
    isSleepingAtHome = false
    bac = postBac
  }
}
