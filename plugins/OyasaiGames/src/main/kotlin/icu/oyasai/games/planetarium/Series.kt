package icu.oyasai.games.planetarium

import kotlin.random.Random

/** ドームごとの上映順。幕間に予告した演目は、実際に始めるまで先頭に残す。 */
class Series(
    val category: Category?,
    courses: List<Course>,
    private val random: Random = Random.Default,
) {
  private var last: String? = null
  private var shows = emptyList<Course>()
  private val queue = ArrayDeque<Course>()

  init {
    reload(courses)
  }

  val next: Course?
    get() = queue.firstOrNull()

  fun reload(courses: List<Course>) {
    shows = candidates(category?.filter(courses) ?: courses)
    shuffle()
  }

  private fun shuffle() {
    queue.clear()
    queue.addAll(shows)
    queue.shuffle(random)
    if (next?.id == last && queue.isNotEmpty()) {
      // 1本なら繰り返さない。2本以上なら先頭だけをほかの位置と入れ替える。
      val repeated = queue.removeFirst()
      if (queue.isNotEmpty()) queue.add(random.nextInt(1, queue.size + 1), repeated)
    }
  }

  fun take(): Course? {
    val chosen = queue.removeFirstOrNull() ?: return null
    last = chosen.id
    if (queue.isEmpty()) shuffle()
    return chosen
  }

  companion object {
    fun candidates(courses: List<Course>) = courses.filter {
      !it.players && it.category != Category.RELAX && it.seconds in 120..210
    }
  }
}
