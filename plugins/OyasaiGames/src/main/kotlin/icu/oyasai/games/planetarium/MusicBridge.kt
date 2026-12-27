package icu.oyasai.games.planetarium

import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import org.bukkit.entity.Player
import org.bukkit.plugin.ServicesManager

/**
 * OyasaiMusic の同期再生。
 *
 * OyasaiMusic がなくても動くよう、サービスを名前で探して呼ぶ。曲を流せないときは、理由をログに残して無音で上映を続ける。
 */
class MusicBridge(
    private val logger: Logger,
    private val services: () -> ServicesManager,
) {
  /** [type] から探したメソッド。OyasaiMusic が読み直されると [type] は別のクラスになる。 */
  internal class Api(val type: Class<*>) {
    val start: Method = start(Int::class.javaPrimitiveType!!)

    /** 曲の中身を渡して流す。OyasaiMusic が古いと、ない。 */
    val startScore: Method? =
        try {
          start(ByteArray::class.java)
        } catch (_: NoSuchMethodException) {
          null
        }
    private val session: Class<*> = start.returnType
    val isActive: Method = session.getMethod("isActive")
    val add: Method = session.getMethod("addListener", Player::class.java)
    val remove: Method = session.getMethod("removeListener", Player::class.java)
    val stop: Method = session.getMethod("stop")

    private fun start(source: Class<*>) =
        type.getMethod(
            "startGroupPlayback",
            source,
            Collection::class.java,
            Boolean::class.javaPrimitiveType,
        )
  }

  private var api: Api? = null

  /** OyasaiMusic に登録された曲 [songId] を [audience] へ流し始める。流せなければ null。 */
  fun start(songId: Int, audience: Collection<Player>, loop: Boolean) =
      start(songId, audience, loop, Api::start)

  /** `.oyasai` の中身 [score] を [audience] へ流し始める。流せなければ null。 */
  fun start(score: ByteArray, audience: Collection<Player>, loop: Boolean) =
      start(score, audience, loop) {
        checkNotNull(it.startScore) { "OyasaiMusic が古く、.oyasai を直接流せません" }
      }

  private fun start(
      source: Any,
      audience: Collection<Player>,
      loop: Boolean,
      method: (Api) -> Method,
  ): Playback? = attempt {
    val services = services()
    val type = services.knownServices.firstOrNull { it.name == API } ?: return@attempt null
    val provider = services.load(type) ?: return@attempt null
    val api = api?.takeIf { it.type === type } ?: Api(type).also { this.api = it }
    val listeners = audience.toList()
    method(api).invoke(provider, source, listeners, loop)?.let { Playback(api, it, listeners) }
  }

  /** 1回の上映で流している曲。終わったら必ず [stop] する。 */
  inner class Playback
  internal constructor(
      private val api: Api,
      private val session: Any,
      audience: Collection<Player>,
  ) {
    private val listeners = audience.associateByTo(HashMap(), Player::getUniqueId)

    /** 聞いている人を [audience] にそろえる。入り直した人は、同じ人でも加え直す。 */
    fun sync(audience: Collection<Player>) {
      val present: Map<UUID, Player> = audience.associateBy(Player::getUniqueId)
      if (listeners == present) return
      attempt {
        if (api.isActive.invoke(session) != true) return@attempt
        for ((id, player) in listeners) {
          if (present[id] !== player) api.remove.invoke(session, player)
        }
        for ((id, player) in present) {
          if (listeners[id] !== player) api.add.invoke(session, player)
        }
      }
      listeners.clear()
      listeners += present
    }

    fun stop() {
      attempt { api.stop.invoke(session) }
    }
  }

  private fun <T> attempt(action: () -> T): T? =
      try {
        action()
      } catch (e: InvocationTargetException) {
        silent(e.targetException)
      } catch (e: ReflectiveOperationException) {
        silent(e)
      } catch (e: RuntimeException) {
        silent(e)
      } catch (e: LinkageError) {
        silent(e)
      }

  private fun silent(cause: Throwable): Nothing? {
    logger.log(Level.WARNING, "プラネタリウムの曲を操作できません。無音で続けます", cause)
    return null
  }

  private companion object {
    const val API = "com.github.sahyuya.oyasaiMusic.api.OyasaiMusicApi"
  }
}
