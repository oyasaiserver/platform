package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.audio.CircuitDirection.Companion.HORIZONTAL_FACES
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.util.PriorityQueue
import kotlin.math.roundToInt

internal object CircuitSimulation {

  /**
   * [isStrong] は「この位置の不透過ブロックが強動力を受けている」ことを表す。 強動力は周囲のダストを起動でき、ダストによる弱動力はブロックを起動しても
   * そこから周囲のダストへ再伝播しない。
   */
  private data class Signal(
      val pos: CircuitPos,
      val timeMs: Int,
      val power: Int,
      val isStrong: Boolean = false,
  ) : Comparable<Signal> {
    override fun compareTo(other: Signal): Int {
      if (timeMs != other.timeMs) return timeMs.compareTo(other.timeMs)
      if (power != other.power) return other.power.compareTo(power)
      return other.isStrong.compareTo(isStrong)
    }
  }

  /** リピーター本体の出力時処理と、正面の強動力出力を同じ時刻へ予約する。 */
  private data class RepeaterOutput(
      val repeaterPos: CircuitPos,
      val output: CircuitPos,
      val delayMs: Int,
  )

  private data class RawNote(val timeMs: Double, val note: CircuitBlock.Note)

  private const val MAX_SIGNAL_TIME_MS = 10 * 60 * 1000
  private const val MAX_REDSTONE_POWER = 15
  private const val MAX_STRUCTURAL_SIGNALS = 100_000

  private val ADJACENT_6 =
      listOf(
          Triple(1, 0, 0),
          Triple(-1, 0, 0),
          Triple(0, 1, 0),
          Triple(0, -1, 0),
          Triple(0, 0, 1),
          Triple(0, 0, -1),
      )

  fun record(snapshot: CircuitSnapshot): List<NoteEvent> {
    val (region, blocks) = snapshot
    val sources = mutableListOf<CircuitPos>()
    val wires = HashSet<CircuitPos>()
    val repeaters = mutableListOf<Pair<CircuitPos, CircuitBlock.Repeater>>()

    for ((pos, data) in blocks) {
      when {
        data is CircuitBlock.Source -> sources += pos
        data.isWire -> wires += pos
        data is CircuitBlock.Repeater -> repeaters += pos to data
      }
    }
    if (sources.isEmpty()) return emptyList()

    // リピーターは背面の同じ高さにある入力だけを受け、正面へ設定値ぶん遅れて出力する。
    // ダストが背面にある場合と、背面ブロックが直接通電した場合の両方をこの入力点へ集約する。
    val repeaterInputs = HashMap<CircuitPos, MutableList<RepeaterOutput>>()
    repeaters.forEach { (pos, repeater) ->
      val input = pos.offset(repeater.facing.opposite)
      val output = pos.offset(repeater.facing)
      val edge = RepeaterOutput(pos, output, repeater.delay * 100)
      if (region.contains(input)) repeaterInputs.getOrPut(input) { mutableListOf() } += edge
    }

    val queue = PriorityQueue<Signal>()
    // 同じ座標でもリピーター遅延後に再び通電するため、時刻ごとに最強の信号を保持する。
    val bestSignals = HashMap<Pair<CircuitPos, Int>, Signal>()
    fun enqueue(pos: CircuitPos, timeMs: Int, power: Int, isStrong: Boolean = false) {
      if (!region.contains(pos) || timeMs > MAX_SIGNAL_TIME_MS || power <= 0) return
      val signal = Signal(pos, timeMs, power, isStrong)
      val key = pos to timeMs
      val previous = bestSignals[key]
      if (
          previous != null &&
              (previous.power > power ||
                  previous.power == power && (previous.isStrong || !isStrong))
      )
          return
      bestSignals[key] = signal
      queue += signal
    }

    // ボタン・レバーは部品本体と設置先のブロックを通電する。トーチの支持ブロックは
    // 通電させない（支持ブロックを信号へ含めるとNOT回路等で誤った経路を作るため）。
    sources.forEach { source ->
      val sourceData = blocks[source] as? CircuitBlock.Source ?: return@forEach
      sourcePowerAnchors(source, sourceData).forEach { anchor ->
        enqueue(anchor, 0, MAX_REDSTONE_POWER, isStrong = true)
      }
    }

    val notes = mutableListOf<RawNote>()
    val firedNotes = HashSet<Pair<CircuitPos, Int>>()
    fun recordNote(pos: CircuitPos, data: CircuitBlock.Note, timeMs: Int) {
      if (!firedNotes.add(pos to timeMs)) return
      notes += toRawNote(data, timeMs)
    }

    fun enqueueWireOnTopOf(anchor: CircuitPos, timeMs: Int, power: Int) {
      val dust = anchor.add(0, 1, 0)
      if (dust in wires) enqueue(dust, timeMs, power)
    }

    fun enqueueDustNextToSource(source: CircuitPos, timeMs: Int, power: Int) {
      HORIZONTAL_FACES.forEach { face ->
        val dust = source.offset(face)
        if (dust in wires) enqueue(dust, timeMs, power)
      }
    }

    /**
     * リピーターの遅延完了時に、本体と正面の両方を処理する。 正面にある不透過ブロックは強動力となる一方、本体側はノートブロック等を
     * 直接起動するための部品出力として扱う。これにより、リピーターの上・側面に配置された音ブロックも遅延後の時刻で記録できる。
     */
    fun fireRepeaters(input: CircuitPos, inputTimeMs: Int) {
      repeaterInputs[input]?.forEach { edge ->
        val fireTimeMs = inputTimeMs + edge.delayMs
        enqueue(edge.repeaterPos, fireTimeMs, MAX_REDSTONE_POWER)
        enqueue(edge.output, fireTimeMs, MAX_REDSTONE_POWER, isStrong = true)
      }
    }

    while (queue.isNotEmpty()) {
      val signal = queue.poll()
      if (bestSignals[signal.pos to signal.timeMs] != signal) continue
      val data = blocks[signal.pos]

      if (data is CircuitBlock.Wire) {
        // ダストは接続面に従うダストだけへ伝播する。直下の導体は弱く通電するが、
        // その導体から別の導体へは伝播させない（ダストそのものを万能な導線にしない）。
        connectedWireNeighbors(signal.pos, data, blocks).forEach { neighbor ->
          enqueue(neighbor, signal.timeMs, signal.power - 1)
        }
        // ダストは直下だけでなく、実際に接続している向きの不透過ブロックにも
        // 弱動力を与える。接続面が失われている場合は全方向を候補にする。
        // 弱動力なので、到達先はさらにダストを拡散させない。
        enqueue(signal.pos.add(0, -1, 0), signal.timeMs, signal.power)
        val hasConnectionInfo = data.hasConnectionInfo
        HORIZONTAL_FACES.forEach { face ->
          if (!hasConnectionInfo || data.getFace(face) != WireConnection.NONE) {
            enqueue(signal.pos.offset(face), signal.timeMs, signal.power)
          }
        }
        recordAdjacentNotes(signal.pos, signal.timeMs, blocks, ::recordNote)
        fireRepeaters(signal.pos, signal.timeMs)
      } else {
        // 通電したブロックは隣接ノートと上面ダストを起動できる。固体ブロック同士へは
        // 伝播しないため、回路に無関係な床・壁を経路に含めない。
        if (data is CircuitBlock.Note) recordNote(signal.pos, data, signal.timeMs)
        recordAdjacentNotes(signal.pos, signal.timeMs, blocks, ::recordNote)
        enqueueWireOnTopOf(signal.pos, signal.timeMs, signal.power)
        fireRepeaters(signal.pos, signal.timeMs)

        // リピーター等の出力で強動力を受けた不透過ブロックは、全方向の隣接ダストを
        // 起動できる。本体がボタン等の非不透過部品である場合はこの規則を適用しない。
        if (signal.isStrong && data?.isOccluding == true) {
          ADJACENT_6.forEach { (x, y, z) ->
            val dust = signal.pos.add(x, y, z)
            if (dust in wires) enqueue(dust, signal.timeMs, signal.power)
          }
        }

        // ボタン・レバー本体は、横に接続されたダストも直接起動できる。
        if (data is CircuitBlock.Source) {
          enqueueDustNextToSource(signal.pos, signal.timeMs, signal.power)
        }
      }
    }

    // 接続面の欠落で読めた音が総数の半分未満なら、座標構造を使う救済経路も試す。
    val noteBlockCount = blocks.values.count { it is CircuitBlock.Note }
    val rescueNotes =
        if (notes.isEmpty() || notes.size * 2 < noteBlockCount)
            structuralFallback(
                sources = sources,
                blocks = blocks,
                wires = wires,
                repeaters = repeaters,
                repeaterInputs = repeaterInputs,
            )
        else emptyList()
    // 同数なら通常経路を優先する。
    val recordedNotes = if (rescueNotes.size > notes.size) rescueNotes else notes

    val firstTime = recordedNotes.minOfOrNull { it.timeMs } ?: return emptyList()
    return recordedNotes
        .sortedBy { it.timeMs }
        .map { (timeMs, note) ->
          NoteEvent(
              timeMs = (timeMs - firstTime).roundToInt().coerceAtLeast(0),
              instrument = note.instrument,
              pitch = note.pitch,
              volume = note.volume,
              pan = note.pan,
              customSound = note.customSound,
              customSoundSeed = note.customSoundSeed,
          )
        }
  }

  /** 接続面が失われた回路用の救済経路。 同じ水平面または一段差にあるダストを候補にし、リピーターだけは必ず背面入力から 正面出力へ遷移させる。 */
  private fun structuralFallback(
      sources: Collection<CircuitPos>,
      blocks: Map<CircuitPos, CircuitBlock>,
      wires: Set<CircuitPos>,
      repeaters: List<Pair<CircuitPos, CircuitBlock.Repeater>>,
      repeaterInputs: Map<CircuitPos, List<RepeaterOutput>>,
  ): List<RawNote> {
    val queue = PriorityQueue<Signal>()
    val bestSignals = HashMap<Pair<CircuitPos, Int>, Signal>()
    fun enqueue(pos: CircuitPos, timeMs: Int, power: Int) {
      if (timeMs > MAX_SIGNAL_TIME_MS || power <= 0) return
      if (pos !in blocks && pos !in repeaterInputs) return
      val signal = Signal(pos, timeMs, power)
      val key = pos to timeMs
      val previous = bestSignals[key]
      if (previous != null && previous.power >= power) return
      bestSignals[key] = signal
      queue += signal
    }

    fun enqueueNearbyWires(pos: CircuitPos, timeMs: Int, power: Int) {
      if (pos in wires) enqueue(pos, timeMs, power)
      HORIZONTAL_FACES.forEach { face ->
        (-1..1).forEach { yOffset ->
          val candidate = pos.offset(face).add(0, yOffset, 0)
          if (candidate in wires) enqueue(candidate, timeMs, power)
        }
      }
      listOf(pos.add(0, 1, 0), pos.add(0, -1, 0)).forEach { candidate ->
        if (candidate in wires) enqueue(candidate, timeMs, power)
      }
    }

    // 方向情報が失われたリピーターにも対応するため、構造追跡時だけは
    // 水平に接する入力候補を持たせる。出力先と遅延は元のリピーター設定を維持する。
    val permissiveRepeaterInputs = HashMap<CircuitPos, MutableList<RepeaterOutput>>()
    repeaters.forEach { (repeaterPos, repeater) ->
      val output = repeaterPos.offset(repeater.facing)
      val edge = RepeaterOutput(repeaterPos, output, repeater.delay * 100)
      HORIZONTAL_FACES.forEach { face ->
        permissiveRepeaterInputs.getOrPut(repeaterPos.offset(face)) { mutableListOf() } += edge
      }
    }

    fun enqueueStructuralNeighbors(pos: CircuitPos, timeMs: Int, power: Int) {
      HORIZONTAL_FACES.forEach { face ->
        val neighbor = pos.offset(face)
        val data = blocks[neighbor] ?: return@forEach
        if (data !is CircuitBlock.Repeater && isStructuralConductor(data)) {
          enqueue(neighbor, timeMs, power)
        }
      }
    }

    sources.forEach { source ->
      val sourceData = blocks[source] as? CircuitBlock.Source ?: return@forEach
      sourcePowerAnchors(source, sourceData).forEach { anchor ->
        enqueue(anchor, 0, MAX_REDSTONE_POWER)
        enqueueNearbyWires(anchor, 0, MAX_REDSTONE_POWER)
      }
    }

    val notes = mutableListOf<RawNote>()
    val firedNotes = HashSet<Pair<CircuitPos, Int>>()
    fun record(pos: CircuitPos, data: CircuitBlock.Note, timeMs: Int) {
      if (firedNotes.add(pos to timeMs)) notes += toRawNote(data, timeMs)
    }
    fun recordAtAndAdjacent(pos: CircuitPos, timeMs: Int) {
      (blocks[pos] as? CircuitBlock.Note)?.let { record(pos, it, timeMs) }
      recordAdjacentNotes(pos, timeMs, blocks, ::record)
    }

    var processedSignals = 0
    while (queue.isNotEmpty() && processedSignals++ < MAX_STRUCTURAL_SIGNALS) {
      val signal = queue.poll()
      if (bestSignals[signal.pos to signal.timeMs] != signal) continue
      recordAtAndAdjacent(signal.pos, signal.timeMs)

      if (blocks[signal.pos] is CircuitBlock.Wire) {
        enqueueNearbyWires(signal.pos, signal.timeMs, signal.power - 1)
        // 接続情報のないコピーでも、ダストは直下・横のブロックを弱動力で
        // 起動できる。ここで背面の不透過ブロックがキューに入るため、
        // 「不透過ブロック → リピーター → 音ブロック」の直列回路も復元できる。
        enqueue(signal.pos.add(0, -1, 0), signal.timeMs, signal.power)
        HORIZONTAL_FACES.forEach { face ->
          enqueue(signal.pos.offset(face), signal.timeMs, signal.power)
        }
      } else {
        enqueueNearbyWires(signal.pos, signal.timeMs, signal.power)
      }
      enqueueStructuralNeighbors(signal.pos, signal.timeMs, signal.power)
      repeaterInputs[signal.pos]?.forEach { edge ->
        enqueue(edge.repeaterPos, signal.timeMs + edge.delayMs, MAX_REDSTONE_POWER)
        enqueue(edge.output, signal.timeMs + edge.delayMs, MAX_REDSTONE_POWER)
      }
      permissiveRepeaterInputs[signal.pos]?.forEach { edge ->
        enqueue(edge.repeaterPos, signal.timeMs + edge.delayMs, MAX_REDSTONE_POWER)
        enqueue(edge.output, signal.timeMs + edge.delayMs, MAX_REDSTONE_POWER)
      }
    }
    return notes
  }

  private fun toRawNote(data: CircuitBlock.Note, timeMs: Int) = RawNote(timeMs + data.delayMs, data)

  /** ボタン・レバーの設置先を、部品本体と同じ電源として返す。 */
  private fun sourcePowerAnchors(pos: CircuitPos, data: CircuitBlock.Source): Set<CircuitPos> =
      buildSet {
        add(pos)
        data.support?.let(::add)
      }

  /** ダストの接続面をそのまま使い、同じ高さ・上り坂・下り坂のダストだけを返す。 下り坂は低い側のダストがUP接続を持つため、その逆向きの面を確認する。 */
  private fun connectedWireNeighbors(
      pos: CircuitPos,
      wire: CircuitBlock.Wire,
      blocks: Map<CircuitPos, CircuitBlock>,
  ): Set<CircuitPos> = buildSet {
    val hasConnectionInfo = wire.hasConnectionInfo
    HORIZONTAL_FACES.forEach { face ->
      if (hasConnectionInfo) {
        when (wire.getFace(face)) {
          WireConnection.SIDE -> add(pos.offset(face))
          WireConnection.UP -> add(pos.offset(face).add(0, 1, 0))
          WireConnection.NONE -> Unit
        }
      } else {
        // コピーでは接続状態が全NONEになることがある。
        // この場合だけ、同じ高さまたは一段上の隣接ダストを接続候補にする。
        val adjacent = pos.offset(face)
        if (blocks[adjacent]?.isWire == true) add(adjacent)
        val upper = adjacent.add(0, 1, 0)
        if (blocks[upper]?.isWire == true) add(upper)
      }

      val lower = pos.offset(face).add(0, -1, 0)
      val lowerWire = blocks[lower] as? CircuitBlock.Wire
      if (
          lowerWire != null &&
              (!hasConnectionInfo || lowerWire.getFace(face.opposite) == WireConnection.UP)
      ) {
        add(lower)
      }
    }
    removeIf { blocks[it]?.isWire != true }
  }

  /** 接続情報が失われた場合に、音楽回路の中継材としてたどれるブロック種別。 */
  private fun isStructuralConductor(data: CircuitBlock): Boolean =
      data is CircuitBlock.Wire || data is CircuitBlock.Note || data.isOccluding

  private fun recordAdjacentNotes(
      pos: CircuitPos,
      timeMs: Int,
      blocks: Map<CircuitPos, CircuitBlock>,
      record: (CircuitPos, CircuitBlock.Note, Int) -> Unit,
  ) {
    // 通電した不透過ブロック／音ブロックの横に連なる音ブロックは、同じ動力で
    // 同時に鳴る構成として扱う。最初の隣接音ブロックから水平連結だけをたどるため、
    // 上下の別レイヤーまで誤って連鎖させない。
    val noteQueue = ArrayDeque<CircuitPos>()
    val visited = HashSet<CircuitPos>()
    ADJACENT_6.forEach { (x, y, z) ->
      val notePos = pos.add(x, y, z)
      val note = blocks[notePos] as? CircuitBlock.Note ?: return@forEach
      if (!visited.add(notePos)) return@forEach
      record(notePos, note, timeMs)
      noteQueue += notePos
    }
    while (noteQueue.isNotEmpty()) {
      val notePos = noteQueue.removeFirst()
      HORIZONTAL_FACES.forEach { face ->
        val nextPos = notePos.offset(face)
        val nextNote = blocks[nextPos] as? CircuitBlock.Note ?: return@forEach
        if (visited.add(nextPos)) {
          record(nextPos, nextNote, timeMs)
          noteQueue += nextPos
        }
      }
    }
  }
}
