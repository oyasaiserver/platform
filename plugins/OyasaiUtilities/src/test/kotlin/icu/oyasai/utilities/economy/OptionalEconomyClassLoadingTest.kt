package icu.oyasai.utilities.economy

import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OptionalEconomyClassLoadingTest {
  @Test
  fun `OreReappears and RedBullFeature reflect without OyasaiEconomyApi`() {
    val parent = javaClass.classLoader
    val urls =
        buildList {
              parent.getResources("icu/oyasai/utilities").asIterator().forEach { url ->
                val path = url.path
                val root =
                    when {
                      url.protocol == "jar" -> java.net.URI(path.substringBefore("!")).toURL()
                      url.protocol == "file" ->
                          java.io.File(path.removeSuffix("/icu/oyasai/utilities")).toURI().toURL()
                      else -> null
                    }
                if (root != null) add(root)
              }
            }
            .distinct()
            .toTypedArray()

    val loader =
        object : URLClassLoader(urls, parent) {
          override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name.startsWith("io.oyasai.economy.")) {
              throw ClassNotFoundException("Blocked for test: $name")
            }
            if (name.startsWith("icu.oyasai.utilities.")) {
              synchronized(getClassLoadingLock(name)) {
                val loaded = findLoadedClass(name) ?: findClass(name)
                if (resolve) resolveClass(loaded)
                return loaded
              }
            }
            return super.loadClass(name, resolve)
          }
        }

    loader.use { isolated ->
      assertFailsWith<ClassNotFoundException> {
        Class.forName("io.oyasai.economy.api.OyasaiEconomyApi", false, isolated)
      }

      val oreReappears =
          Class.forName("icu.oyasai.utilities.ore_reappears.OreReappears", true, isolated)
      assertTrue(oreReappears.declaredMethods.isNotEmpty(), "OreReappears methods")
      oreReappears.declaredConstructors
      oreReappears.declaredFields

      val redBull = Class.forName("icu.oyasai.utilities.redbull.RedBullFeature", false, isolated)
      assertTrue(redBull.declaredMethods.isNotEmpty(), "RedBullFeature methods")
      redBull.declaredConstructors
      redBull.declaredFields
    }
  }
}
