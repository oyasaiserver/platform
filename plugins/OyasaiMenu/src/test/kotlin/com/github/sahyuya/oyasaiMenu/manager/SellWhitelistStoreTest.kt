package com.github.sahyuya.oyasaiMenu.manager

import com.github.sahyuya.oyasaiMenu.manager.SellWhitelistManager.WhitelistEntry
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.io.TempDir

class SellWhitelistStoreTest {
  @TempDir lateinit var dir: Path
  private val file
    get() = dir.resolve("sell-whitelist.yml")

  private val logs = mutableListOf<String>()
  private var restores = 0

  private fun restore(bytes: ByteArray): String {
    restores++
    val item = bytes.decodeToString()
    require(item != "invalid")
    return item
  }

  private fun store() = SellWhitelistStore(file, logs::add, ::restore, String::equals)

  private fun entry(id: String, value: String = id, price: Long = 30L) =
      WhitelistEntry(
          id,
          "名前 $id",
          "STONE",
          price,
          Base64.getEncoder().encodeToString(value.toByteArray()),
      )

  private fun assertReadOnly(store: SellWhitelistStore<String>, text: String) {
    val before = store.entries()
    assertNotNull(store.add(entry("new")))
    assertTrue(store.remove(1).isFailure)
    assertEquals(before, store.entries())
    assertEquals(text, Files.readString(file))
    assertTrue(logs.isNotEmpty())
  }

  @Test
  fun `broken syntax wrong structure and duplicate keys leave the file intact`() {
    for (broken in
        listOf(
            "entries: [",
            "",
            "other: []",
            "entries: abc",
            "entries: []\nentries: []",
            "entries:\n- id: first\n  id: second\n  sell_price: 3\n  item_data: YQ==",
        )) {
      Files.writeString(file, broken)
      logs.clear()
      val store = store()
      store.load()
      assertReadOnly(store, broken)
    }
  }

  @Test
  fun `an incomplete row or unreadable item blocks edits but preserves other prices`() {
    for (bad in
        listOf(
            "name",
            "{id: missing}",
            "{id: bad, sell_price: x, item_data: YQ==}",
            "{id: bad, sell_price: 1, item_data: '!!!!'}",
            "{id: bad, sell_price: 1, item_data: aW52YWxpZA==}",
            "{id: other, sell_price: 1, item_data: Yw==, future: x}",
        )) {
      val text =
          """entries:
- {id: first, sell_price: 11, item_data: YQ==}
- $bad
- {id: second, sell_price: 42, item_data: Yg==}
"""
      Files.writeString(file, text)
      logs.clear()
      val store = store()
      store.load()
      assertEquals(11L, store.price("a"))
      assertEquals(42L, store.price("b"))
      assertNull(store.price("invalid"))
      assertTrue(logs.any { "2 件目" in it })
      assertReadOnly(store, text)
    }
  }

  @Test
  fun `reload keeps last good cache on failure and allows edits after repair`() {
    val store = store()
    store.load()
    assertNull(store.add(entry("first")))
    val good = Files.readString(file)
    Files.writeString(file, "entries: [")
    store.load()
    assertEquals(30L, store.price("first"))
    assertReadOnly(store, "entries: [")
    Files.writeString(file, good.replace("sell_price: 30", "sell_price: 365"))
    store.load()
    assertEquals(365L, store.price("first"))
    assertEquals("名前 first", store.remove(1).getOrThrow())
    assertNull(store.price("first"))
    store.load()
    assertTrue(store.entries().isEmpty())
  }

  @Test
  fun `failed file replacement rolls back additions and removals and cleans up the temporary file`() {
    val initial = store()
    initial.load()
    assertNull(initial.add(entry("kept")))
    val original = Files.readString(file)
    var attempts = 0
    val store =
        SellWhitelistStore(file, logs::add, ::restore, String::equals) { temp, dest ->
          assertEquals(dir, temp.parent)
          assertEquals(file, dest)
          assertTrue(Files.size(temp) > 0)
          attempts++
          throw IOException("replace failed")
        }
    store.load()
    assertNotNull(store.add(entry("new")))
    assertTrue(store.remove(1).isFailure)
    assertEquals(2, attempts)
    assertEquals(30L, store.price("kept"))
    assertNull(store.price("new"))
    assertEquals(listOf(entry("kept")), store.entries())
    assertEquals(original, Files.readString(file))
    assertEquals(listOf(file.toFile()), dir.toFile().listFiles()?.toList())
  }

  @Test
  fun `first match wins and only loading and adding restore templates`() {
    val store = store()
    store.load()
    val entries =
        listOf(entry("one", "a", 20), entry("two", "a", 5_000_000_000), entry("three", "b"))
    entries.forEach { assertNull(store.add(it)) }
    assertEquals(3, restores)
    val yaml = YamlConfiguration()
    yaml.loadFromString(Files.readString(file))
    assertEquals(listOf("one", "two", "three"), yaml.getMapList("entries").map { it["id"] })
    store.load()
    assertEquals(entries, store.entries())
    repeat(45) {
      assertEquals(20L, store.price("a"))
      assertNull(store.price("missing"))
    }
    assertTrue(store.remove(0).isFailure)
    assertTrue(store.remove(4).isFailure)
    assertEquals("名前 one", store.remove(1).getOrThrow())
    assertEquals(5_000_000_000L, store.price("a"))
    assertEquals(6, restores)
    assertNotNull(store.add(entry("broken", "invalid")))
    assertEquals(entries.drop(1), store.entries())
    store.load()
    assertEquals(entries.drop(1), store.entries())
  }

  @Test
  fun `external changes between load and edit are not overwritten`() {
    val store = store()
    store.load()
    assertNull(store.add(entry("kept")))
    val external = "entries: []\n# edit\n"
    Files.writeString(file, external)
    assertReadOnly(store, external)
    store.load()
    assertNull(store.price("kept"))
    assertNull(store.add(entry("new")))
    assertEquals(30L, store.price("new"))
  }
}
