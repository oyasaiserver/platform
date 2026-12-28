package com.github.sahyuya.oyasaiMenu.manager

import com.github.sahyuya.oyasaiMenu.manager.SellWhitelistManager.WhitelistEntry
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFileAttributeView
import java.util.Base64
import java.util.UUID
import org.bukkit.configuration.file.YamlConfiguration
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/** 復元した見本はここだけで保持し、コマンドには変更できない登録情報だけを返す。 */
internal class SellWhitelistStore<T : Any>(
    private val path: Path,
    private val warn: (String) -> Unit,
    private val restore: (ByteArray) -> T,
    private val matches: (T, T) -> Boolean,
    private val replace: (Path, Path) -> Unit = { temp, destination ->
      Files.move(
          temp,
          destination,
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING,
      )
    },
) {
  private class Row<T>(val entry: WhitelistEntry, val template: T?)

  @Volatile private var rows = emptyList<Row<T>>()
  // 読み込んだ原文と一致する場合だけ編集する。読込失敗・一部復元失敗は読み取り専用。
  private var original: String? = null

  fun entries(): List<WhitelistEntry> = rows.map { it.entry }

  fun price(item: T): Long? =
      rows
          .firstOrNull { row ->
            val template = row.template ?: return@firstOrNull false
            runCatching { matches(template, item) }.getOrDefault(false)
          }
          ?.entry
          ?.sellPrice

  @Synchronized
  fun load() {
    original = null
    try {
      if (Files.notExists(path) && rows.isEmpty()) {
        Files.createDirectories(path.parent)
        Files.writeString(path, INITIAL, java.nio.file.StandardOpenOption.CREATE_NEW)
      }
      val text = Files.readString(path)
      val options =
          LoaderOptions().apply {
            isAllowDuplicateKeys = false
            codePointLimit = text.length.coerceAtLeast(1)
          }
      val yaml = requireNotNull(Yaml(SafeConstructor(options)).load<Any>(text) as? Map<*, *>)
      val list = requireNotNull(yaml["entries"] as? List<*>)
      var valid = yaml.keys == setOf("entries")
      if (!valid) warn("sell-whitelist.yml: 未対応の項目があるため編集を停止します。")
      val loaded = mutableListOf<Row<T>>()
      list.forEachIndexed { index, raw ->
        val map = raw as? Map<*, *>
        val entry = map?.let(::parse)
        val template = entry?.let { runCatching { decode(it) }.getOrNull() }
        if (
            entry == null ||
                template == null ||
                map.any { (key, value) ->
                  key !is String || key !in FIELDS || (key != "sell_price" && value !is String)
                }
        ) {
          warn("sell-whitelist.yml: entries の ${index+1} 件目を完全に読み込めないため編集を停止します。")
          valid = false
        }
        if (entry != null) loaded += Row(entry, template)
      }
      rows = loaded
      if (valid) original = text
    } catch (e: Exception) {
      warn("sell-whitelist.yml 読み込み失敗 (${e.javaClass.simpleName})。直前の一覧を維持し編集を停止します。")
    }
  }

  private fun parse(map: Map<*, *>): WhitelistEntry? {
    val id = map["id"]?.toString() ?: return null
    val price = map["sell_price"]
    if (price !is Int && price !is Long) return null
    val data = map["item_data"]?.toString() ?: return null
    return WhitelistEntry(
        id,
        map["display_name"]?.toString().orEmpty(),
        map["material"]?.toString().orEmpty(),
        (price as Number).toLong(),
        data,
    )
  }

  private fun decode(entry: WhitelistEntry) = restore(Base64.getDecoder().decode(entry.itemDataB64))

  @Synchronized
  fun add(entry: WhitelistEntry): String? {
    if (original == null) return READ_ONLY
    val template = runCatching { decode(entry) }.getOrNull() ?: return "アイテムの復元に失敗しました。"
    return save(rows + Row(entry, template))
  }

  @Synchronized
  fun remove(index: Int): Result<String> {
    if (original == null) return Result.failure(IllegalStateException(READ_ONLY))
    if (index !in 1..rows.size)
        return Result.failure(IllegalArgumentException("番号が不正です。1〜${rows.size} で指定してください。"))
    val changed = rows.toMutableList()
    val removed = changed.removeAt(index - 1)
    val failure = save(changed)
    return if (failure == null) Result.success(removed.entry.displayName)
    else Result.failure(IllegalStateException(failure))
  }

  /** 書き込みと置換がともに成功した時点で一覧を切り替える。 */
  private fun save(next: List<Row<T>>): String? {
    try {
      val yaml = YamlConfiguration()
      yaml.set(
          "entries",
          next.map { row ->
            val e = row.entry
            linkedMapOf(
                "id" to e.id,
                "display_name" to e.displayName,
                "material" to e.materialName,
                "sell_price" to e.sellPrice,
                "item_data" to e.itemDataB64,
            )
          },
      )
      val text = yaml.saveToString()
      val temp = Files.createFile(path.resolveSibling("${path.fileName}.${UUID.randomUUID()}.tmp"))
      try {
        Files.getFileAttributeView(path, PosixFileAttributeView::class.java)?.let {
          Files.setPosixFilePermissions(temp, it.readAttributes().permissions())
        }
        Files.writeString(temp, text)
        if (Files.readString(path) != original) {
          original = null
          warn("sell-whitelist.yml が読み込み後に変更されたため保存を中止しました。")
          return READ_ONLY
        }
        replace(temp, path)
      } finally {
        Files.deleteIfExists(temp)
      }
      original = text
      rows = next
      return null
    } catch (e: Exception) {
      warn("sell-whitelist.yml 保存失敗: ${e.message}")
      return "売却ホワイトリストの保存に失敗しました。"
    }
  }

  companion object {
    private val FIELDS = setOf("id", "display_name", "material", "sell_price", "item_data")
    private const val READ_ONLY = "sell-whitelist.yml を確認して再読み込みしてください。変更は保存されていません。"
    private const val INITIAL =
        """# sell-whitelist.yml
# カスタム名付きアイテム・特殊アイテムの売却を許可するホワイトリスト。
# /menuedit whitelist add hand <売値> でインゲームから追加できます。
entries: []
"""
  }
}
