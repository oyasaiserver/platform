package icu.oyasai.citiesskymine.tree

/**
 * Python の `random.Random(seed)` と同じ数列を返す乱数。
 *
 * 樹形の試作は Python で行っているため、同じシードから同じ木を得るには Mersenne Twister の初期化から値の取り出し方まで揃える必要がある。
 */
internal class PythonRandom(seed: Int) {
  private val state = IntArray(N)
  private var index = N

  init {
    require(seed >= 0) { "seed must not be negative" }
    state[0] = 19650218
    for (i in 1 until N) state[i] = 1812433253 * mixed(i) + i
    var i = 1
    repeat(N) {
      state[i] = (state[i] xor (mixed(i) * 1664525)) + seed
      if (++i == N) {
        state[0] = state[N - 1]
        i = 1
      }
    }
    repeat(N - 1) {
      state[i] = (state[i] xor (mixed(i) * 1566083941)) - i
      if (++i == N) {
        state[0] = state[N - 1]
        i = 1
      }
    }
    state[0] = Int.MIN_VALUE
  }

  /** [0, 1) の53bit乱数。 */
  fun random(): Double {
    val high = (next() ushr 5).toLong()
    val low = (next() ushr 6).toLong()
    return (high * 67108864.0 + low) / 9007199254740992.0
  }

  fun uniform(from: Double, to: Double): Double = from + (to - from) * random()

  /** 両端を含む整数乱数。 */
  fun randint(from: Int, to: Int): Int = from + below(to - from + 1)

  fun <T> choice(values: List<T>): T = values[below(values.size)]

  private fun below(bound: Int): Int {
    require(bound > 0)
    val shift = Integer.numberOfLeadingZeros(bound)
    while (true) {
      val value = next() ushr shift
      if (value < bound) return value
    }
  }

  private fun mixed(i: Int): Int = state[i - 1] xor (state[i - 1] ushr 30)

  private fun next(): Int {
    if (index == N) {
      for (k in 0 until N) {
        val y = (state[k] and Int.MIN_VALUE) or (state[(k + 1) % N] and Int.MAX_VALUE)
        val twist = if (y and 1 != 0) MATRIX else 0
        state[k] = state[(k + M) % N] xor (y ushr 1) xor twist
      }
      index = 0
    }
    var y = state[index++]
    y = y xor (y ushr 11)
    y = y xor ((y shl 7) and TEMPER_B)
    y = y xor ((y shl 15) and TEMPER_C)
    return y xor (y ushr 18)
  }

  private companion object {
    const val N = 624
    const val M = 397
    const val MATRIX = 0x9908B0DF.toInt()
    const val TEMPER_B = 0x9D2C5680.toInt()
    const val TEMPER_C = 0xEFC60000.toInt()
  }
}
