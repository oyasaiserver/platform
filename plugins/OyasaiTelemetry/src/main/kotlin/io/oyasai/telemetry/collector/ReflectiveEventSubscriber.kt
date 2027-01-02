package io.oyasai.telemetry.collector

import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.plugin.EventExecutor
import org.bukkit.plugin.Plugin

/**
 * Registers Bukkit listeners for custom events solely by class name and Java Method reflection.
 * Avoids compile-time coupling and remains compatible with shaded/relocated Kotlin plugins.
 */
class ReflectiveEventSubscriber(
    private val plugin: Plugin,
    private val logger: Logger,
) : Listener {
  private val warnedClasses = ConcurrentHashMap.newKeySet<String>()

  @Suppress("UNCHECKED_CAST")
  fun subscribe(
      className: String,
      priority: EventPriority = EventPriority.MONITOR,
      ignoreCancelled: Boolean = true,
      handler: (Event) -> Unit,
  ): Boolean {
    val cls =
        try {
          Class.forName(className)
        } catch (_: ClassNotFoundException) {
          return false
        } catch (ex: Throwable) {
          logger.warning("OyasaiTelemetry could not load event $className: ${ex.message}")
          return false
        }
    if (!Event::class.java.isAssignableFrom(cls)) {
      logger.warning("OyasaiTelemetry skipped non-Event class: $className")
      return false
    }
    val eventClass = cls as Class<out Event>
    val executor = EventExecutor { _, event ->
      if (!eventClass.isInstance(event)) return@EventExecutor
      try {
        handler(event)
      } catch (ex: Throwable) {
        if (warnedClasses.add(className)) {
          logger.warning("OyasaiTelemetry handler failed for $className: ${ex.message}")
        }
      }
    }
    plugin.server.pluginManager.registerEvent(
        eventClass,
        this,
        priority,
        executor,
        plugin,
        ignoreCancelled,
    )
    logger.info("OyasaiTelemetry subscribed to $className")
    return true
  }

  /** Helper cache for zero-arg getter invocation via Java reflection. */
  companion object {
    private val methodCache = ConcurrentHashMap<String, Method?>()

    fun get(target: Any?, methodName: String): Any? {
      if (target == null) return null
      val key = "${target.javaClass.name}#$methodName"
      val method =
          methodCache.computeIfAbsent(key) {
            try {
              target.javaClass.getMethod(methodName)
            } catch (_: NoSuchMethodException) {
              null
            }
          } ?: return null
      return try {
        method.invoke(target)
      } catch (_: Throwable) {
        null
      }
    }

    fun getString(target: Any?, methodName: String): String? = get(target, methodName)?.toString()

    fun getInt(target: Any?, methodName: String): Int? =
        (get(target, methodName) as? Number)?.toInt()

    fun getLong(target: Any?, methodName: String): Long? =
        (get(target, methodName) as? Number)?.toLong()

    fun getDouble(target: Any?, methodName: String): Double? =
        (get(target, methodName) as? Number)?.toDouble()

    fun getBoolean(target: Any?, methodName: String): Boolean? = get(target, methodName) as? Boolean
  }
}
