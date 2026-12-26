package icu.oyasai.games.planetarium

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.logging.Logger
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.configuration.file.YamlConfiguration

/** 登録した1か所のドーム。([x], [y], [z]) は床の中心ブロック。 */
data class Theater(
    val id: String,
    val name: String,
    val world: String,
    val x: Int,
    val y: Int,
    val z: Int,
    val entrance: Entrance,
    /** 標準のドームを建ててあるか。 */
    val built: Boolean = false,
    /** 押すと操作パネルが開くブロック。 */
    val controls: Set<Cell> = emptySet(),
) {
  /** 投影の中心（床に立った人の目の高さ）。 */
  fun center(w: World) = Location(w, x + .5, y + 2.62, z + .5)

  fun bukkitWorld(): World? = Bukkit.getWorld(world)

  fun absolute(c: Cell) = Cell(x + c.x, y + c.y, z + c.z)

  /** 押されたブロックが操作用か。標準のドームなら投影機とボタンも含む。 */
  fun isControl(world: String, at: Cell) =
      world == this.world &&
          (at in controls || built && DomePlan.controls(entrance).any { absolute(it) == at })

  /** 標準のドームどうしが重ならない距離か。 */
  fun overlaps(world: String, x: Int, y: Int, z: Int) =
      world == this.world &&
          kotlin.math.abs(x - this.x) <= DomePlan.REACH * 2 &&
          kotlin.math.abs(z - this.z) <= DomePlan.REACH * 2 &&
          kotlin.math.abs(y - this.y) <= DomePlan.HEIGHT

  companion object {
    private val ID = Regex("[a-z0-9_-]{1,32}")

    fun validId(id: String) = ID.matches(id)
  }
}

/** 登録したドームの保存先（theaters.yml）。 */
class TheaterStore(private val file: File, private val logger: Logger) {
  private val theaters = LinkedHashMap<String, Theater>()

  val all: Collection<Theater>
    get() = theaters.values

  operator fun get(id: String) = theaters[id]

  /** 読めない登録があれば、上書きで失わないよう例外にする。 */
  fun load() {
    theaters.clear()
    if (!file.exists()) return
    val yaml = YamlConfiguration().apply { load(file) }
    for (id in yaml.getKeys(false)) {
      val s = checkNotNull(yaml.getConfigurationSection(id)) { "$id を読めません" }
      check(Theater.validId(id)) { "ID が正しくありません: $id" }
      theaters[id] =
          Theater(
              id,
              s.getString("name") ?: id,
              checkNotNull(s.getString("world")) { "$id に world がありません" },
              s.getInt("x"),
              s.getInt("y"),
              s.getInt("z"),
              Entrance.valueOf(s.getString("entrance", "EAST")!!),
              s.getBoolean("built"),
              s.getStringList("controls").map(::cell).toSet(),
          )
    }
    logger.info("ドームを ${theaters.size} か所読み込みました")
  }

  fun put(t: Theater) {
    theaters[t.id] = t
    save()
  }

  fun remove(id: String) {
    theaters.remove(id)
    save()
  }

  private fun save() {
    val yaml = YamlConfiguration()
    for (t in all) {
      val s = yaml.createSection(t.id)
      s["name"] = t.name
      s["world"] = t.world
      s["x"] = t.x
      s["y"] = t.y
      s["z"] = t.z
      s["entrance"] = t.entrance.name
      s["built"] = t.built
      s["controls"] = t.controls.map { "${it.x},${it.y},${it.z}" }
    }
    yaml.replace(file)
  }

  private fun cell(s: String): Cell {
    val (x, y, z) = s.split(",").map(String::toInt)
    return Cell(x, y, z)
  }
}

/** 書いている途中で落ちても元の内容が残るよう、別名で書いてから置き換える。 */
internal fun YamlConfiguration.replace(file: File) {
  val temporary = File(file.path + ".tmp")
  save(temporary)
  Files.move(
      temporary.toPath(),
      file.toPath(),
      StandardCopyOption.REPLACE_EXISTING,
      StandardCopyOption.ATOMIC_MOVE,
  )
}
