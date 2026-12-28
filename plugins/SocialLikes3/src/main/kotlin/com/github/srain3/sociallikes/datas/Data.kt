package com.github.srain3.sociallikes.datas

import com.github.srain3.sociallikes.CustomYaml
import com.github.srain3.sociallikes.CustomYamlFile
import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.WorldLocationListener
import com.github.srain3.sociallikes.command.VacantTeleport
import com.github.srain3.sociallikes.gui.AllBuild
import com.github.srain3.sociallikes.gui.SLRankUp
import com.github.srain3.sociallikes.gui.UserBuild
import com.google.gson.Gson
import java.io.File
import java.lang.Exception
import java.time.LocalDateTime
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.logging.Level
import kotlin.math.floor
import kotlin.math.max
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player

object Data {

  private val gson = Gson()
  @Volatile private var activeReadSource = ReadSource.YAML

  /** Persists to the selected primary store; the other store remains a best-effort mirror. */
  fun save(data: SLData, actorUuid: UUID? = null) {
    saveWithCompletion(data, actorUuid) {}
  }

  internal fun saveWithCompletion(data: SLData, actorUuid: UUID?, onSuccess: () -> Unit) {
    val saved = {
      Bukkit.getScheduler().runTask(Tools.plugin, Runnable { onSuccess() })
      Unit
    }
    // 1. メモリ (キャッシュ) を先行更新
    if (data.deletedAt != null) {
      removeFromCache(data)
    } else {
      addToCacheInMemory(data)
      SLRankUp.plusBuildTask(data.owner)
    }

    if (activeReadSource == ReadSource.SQLITE) {
      SLDatabase.saveBuildWithCompletion(
          data,
          {
            DirtyBuildManager.markDirty(data.id)
            notifyPlayerFailure(actorUuid, "この看板のデータを保存できませんでした。運営に報告してください（ID: ${data.id}）")
          },
          saved,
      )
      saveYamlAsync(data)
    } else {
      // Before the explicit offline migration, YAML is authoritative. SQLite failures must not
      // reject a YAML-backed write; reconciliation records the shadow write for later repair.
      saveYamlWithCompletion(data) { success ->
        if (success) saved()
        else notifyPlayerFailure(actorUuid, "この看板のデータを保存できませんでした。運営に報告してください（ID: ${data.id}）")
      }
      SLDatabase.saveBuild(data) { DirtyBuildManager.markDirty(data.id) }
    }
  }

  /** IDから[SLData]を取得する、ない場合nullを返す。呼び出し側は新IDを渡すこと。 */
  fun getSLData(id: Int): SLData? {
    val dirName = getDirName(id)
    val list = dataMap[dirName] ?: return null
    return list.firstOrNull { it.id == id && it.deletedAt == null }
  }

  /** IDからキャッシュ上の[SLData]を取得する (削除済みフラグにかかわらず取得)。 */
  fun getSLDataDirect(id: Int): SLData? {
    val dirName = getDirName(id)
    return dataMap[dirName]?.firstOrNull { it.id == id }
  }

  /** YAMLファイルから指定IDの[SLData]を読み込む */
  fun loadSLDataFromYaml(id: Int): SLData? {
    val dirName = getDirName(id)
    val file = File(Tools.plugin.dataFolder, "data/$dirName/$id.yml")
    if (!file.exists() || !file.isFile) return null
    val yml = CustomYamlFile(file)
    return parseSLDataFromYaml(yml, id)
  }

  /** 最新の[SLData]を取得する (preferYamlがtrueならYAML優先、falseならメモリ優先) */
  fun getLatestSLData(id: Int, preferYaml: Boolean = false): SLData? {
    return if (preferYaml) {
      loadSLDataFromYaml(id) ?: getSLDataDirect(id)
    } else {
      getSLDataDirect(id) ?: loadSLDataFromYaml(id)
    }
  }

  /** リコンシリエーションで取得・復元した[SLData]をメモリキャッシュに反映する (メインスレッド専用) */
  fun applyReconciledData(data: SLData) {
    val dirName = getDirName(data.id)
    val oldData = dataMap[dirName]?.firstOrNull { it.id == data.id }

    if (data.deletedAt != null) {
      removeFromCache(data)
      try {
        AllBuild.deleteSLSignData(data)
        UserBuild.deleteSLSignData(data)
      } catch (e: Exception) {
        Tools.plugin.logger.warning(
            "[SL3] Failed to delete sign GUI items during reconciliation: ${e.message}"
        )
      }
      if (oldData != null && oldData.deletedAt == null) {
        changeUserLikesInt(data.owner, -oldData.likes.size)
        try {
          SLRankUp.minusBuildTask(data.owner)
        } catch (e: Exception) {
          Tools.plugin.logger.warning(
              "[SL3] Failed to update SLRankUp minus during reconciliation: ${e.message}"
          )
        }
      }
    } else {
      addToCacheInMemory(data)
      lastID = max(lastID, data.id)
      val oldLikes = if (oldData != null && oldData.deletedAt == null) oldData.likes.size else 0
      val diff = data.likes.size - oldLikes
      if (diff != 0) {
        changeUserLikesInt(data.owner, diff)
      }
      if (oldData == null || oldData.deletedAt != null) {
        try {
          SLRankUp.plusBuildTask(data.owner)
        } catch (e: Exception) {
          Tools.plugin.logger.warning(
              "[SL3] Failed to update SLRankUp plus during reconciliation: ${e.message}"
          )
        }
      }
      try {
        AllBuild.updateSLSignData(data)
        UserBuild.updateSLSignData(data)
      } catch (e: Exception) {
        Tools.plugin.logger.warning(
            "[SL3] Failed to update sign GUI items during reconciliation: ${e.message}"
        )
      }
    }
  }

  /** [SLData]を元にデータをソフトデリートする */
  fun delID(slData: SLData, deletedBy: UUID? = null) {
    val now = LocalDateTime.now(BuildTimestamps.ZONE_JST)

    val beforeJson =
        gson.toJson(
            mapOf(
                "id" to slData.id,
                "title" to slData.title,
                "world" to slData.worldName,
                "x" to slData.loc.x,
                "y" to slData.loc.y,
                "z" to slData.loc.z,
            )
        )

    // 1. メモリ (キャッシュ) を先行更新
    slData.deletedAt = now
    slData.deletedBy = deletedBy

    AllBuild.deleteSLSignData(slData)
    UserBuild.deleteSLSignData(slData)

    removeFromCache(slData)

    SLRankUp.minusBuildTask(slData.owner)

    if (activeReadSource == ReadSource.SQLITE) {
      SLDatabase.softDeleteBuild(slData.id, deletedBy, now) {
        DirtyBuildManager.markDirty(slData.id)
        notifyPlayerFailure(deletedBy, "データの削除に失敗しました。")
      }
    } else {
      SLDatabase.softDeleteBuild(slData.id, deletedBy, now) {
        DirtyBuildManager.markDirty(slData.id)
      }
    }

    // イベントログを記録
    val afterJson =
        gson.toJson(
            mapOf(
                "deleted_at" to BuildTimestamps.toStored(now),
                "deleted_by" to deletedBy?.toString(),
            )
        )
    SLDatabase.recordEvent(slData.id, "deleted", deletedBy, beforeJson, afterJson, now)

    // 3. YAML へ非同期反映 (削除フラグを立てて保存)
    saveYamlAsync(slData)
  }

  private fun notifyPlayerFailure(playerUuid: UUID?, message: String) {
    if (playerUuid == null) return
    try {
      Bukkit.getScheduler()
          .runTask(
              Tools.plugin,
              Runnable {
                val player = Bukkit.getPlayer(playerUuid) ?: return@Runnable
                player.sendMessage(Tools.socialLikesLOGO + " &c$message".color())
              },
          )
    } catch (e: Exception) {
      Tools.plugin.logger.log(
          Level.WARNING,
          "[SL3] Failed to schedule failure notification to $playerUuid",
          e,
      )
    }
  }

  /** [SLData]を50区切り別のフォルダ名と紐付けて保存しているCache */
  // Both levels are shared with readers during startup: a concurrent outer map alone is not
  // enough. Bucket lists use snapshot iterators, including while builds are added or removed.
  private val dataMap = ConcurrentHashMap<String, MutableList<SLData>>()

  /** SLDataをすべて返す (現役のみ) */
  fun getSLDataAll(): MutableSet<SLData> {
    val set = mutableSetOf<SLData>()
    dataMap.forEach { (_, list) -> set.addAll(list.filter { it.deletedAt == null }) }
    return set
  }

  /** SLDataをすべて返す (ソフトデリート済みを含む) */
  fun getSLDataAllIncludingDeleted(): MutableSet<SLData> {
    val set = mutableSetOf<SLData>()
    dataMap.forEach { (_, list) -> set.addAll(list) }
    return set
  }

  /** データを元に制作者ごとのLike数を保存 */
  val userLikesInt: MutableMap<UUID, Int> = ConcurrentHashMap()

  /** userLikes数を変更する */
  fun changeUserLikesInt(owner: UUID, changeInt: Int) {
    userLikesInt.merge(owner, changeInt, Int::plus)
  }

  /** 建築総数を返す */
  fun getBuildingInt(): Int {
    var i = 0
    dataMap.values.forEach { list -> i += list.count { it.deletedAt == null } }
    return i
  }

  /** ファイルで存在する一番大きいID */
  @Volatile var lastID = 0

  /** 次の新規IDを発行する (ID再利用は廃止、常に最大ID+1) */
  fun getNextID(): Int {
    synchronized(this) {
      lastID += 1
      return lastID
    }
  }

  /** true = 操作可能（ロード完了）、false = ロード中。名前と初期値は既存APIのため維持。 */
  @Volatile var loading = true

  /** ファイルからCacheを作成する(別スレッドにして鯖のロードを止めないようにしてる) */
  fun loadFileToDataCache() {
    val loadStartedAt = System.nanoTime()
    clearForLoad()
    // SocialLikes3/data/ココのディレクトリ全てのlist
    val readSource = getReadSource()
    activeReadSource = readSource
    val dir = if (readSource == ReadSource.YAML) Tools.getFolderToFolder("data") ?: return else null
    Bukkit.getLogger().info("[SL3] ${readSource.logName} Loading...")
    loading = false
    Thread(
            {
              val ids = mutableSetOf<Int>()
              val sourceLoadStartedAt = System.nanoTime()
              when (readSource) {
                ReadSource.YAML -> {
                  dir?.forEach dir@{
                    // SocialLikes3/data/???-???(dir)/ココのファイル全てのlist
                    val files = Tools.getFolderToFile(it) ?: return@dir
                    files.forEach file@{ file ->
                      // ID.ymlを読み込む
                      val yml = CustomYamlFile(file)
                      val slData = parseSLDataFromYaml(yml) ?: return@file

                      if (slData.id > 0) {
                        lastID = max(lastID, slData.id)
                        ids.add(slData.id)
                      }

                      addToCache(slData, it.name, ids)
                    }
                  }
                }
                ReadSource.SQLITE -> {
                  SLDatabase.loadBuildsBlocking().forEach { slData ->
                    addToCache(slData, getDirName(slData.id), ids)
                  }
                  SLDatabase.getMaxBuildIdBlocking()?.let { maxId -> lastID = max(lastID, maxId) }
                }
              }
              Tools.plugin.logger.info(
                  "[SL3] timing ${readSource.configValue}Load=${(System.nanoTime() - sourceLoadStartedAt) / 1_000_000}ms"
              )

              try {
                AllBuild.createItem(dataMap.toMap())
              } catch (_: Exception) {
                Tools.plugin.logger.severe("AllBuild.createItemにエラー")
              }

              if (lastID < 0) {
                lastID = 0
              }

              try {
                slNearLoadTask()
              } catch (e: Exception) {
                Tools.plugin.logger.severe("slNearLoadTaskにエラー: ${e.toString()}")
              }

              val rankUpStartedAt = System.nanoTime()
              try {
                SLRankUp.createDataTask()
              } catch (e: Exception) {
                Tools.plugin.logger.severe("SLRankUp.createDataTaskにエラー: ${e.toString()}")
              } finally {
                Tools.plugin.logger.info(
                    "[SL3] timing slRankUpCreateData=${(System.nanoTime() - rankUpStartedAt) / 1_000_000}ms"
                )
              }

              if (readSource == ReadSource.YAML) {
                try {
                  SLDatabase.syncBuilds(getSLDataAllIncludingDeleted())
                } catch (e: Exception) {
                  Tools.plugin.logger.warning("[SL3] SQLite shadow syncBuilds failed: ${e.message}")
                }
              }

              try {
                DirtyBuildManager.reconcile(preferYaml = true, timingName = "startupReconcile")
              } catch (e: Exception) {
                Tools.plugin.logger.warning(
                    "[SL3] Startup dirty builds reconciliation failed: ${e.message}"
                )
              }

              if (!Tools.plugin.isEnabled) return@Thread
              Bukkit.getScheduler()
                  .runTask(
                      Tools.plugin,
                      Runnable {
                        WorldLocationListener.resolveLoadedWorldLocations()
                        loading = true
                        Bukkit.getLogger()
                            .info(
                                "[SL3] Load completion! source=${readSource.configValue}, builds=${getBuildingInt()}"
                            )
                        Tools.plugin.logger.info(
                            "[SL3] timing loadFileToDataCache=${(System.nanoTime() - loadStartedAt) / 1_000_000}ms"
                        )
                      },
                  )
            },
            "SL3-loadFileToDataCache",
        )
        .start()
  }

  private val yamlWrites = mutableMapOf<Int, CompletableFuture<Void>>()

  fun saveYamlAsync(data: SLData) {
    saveYamlWithCompletion(data) {}
  }

  private fun saveYamlWithCompletion(data: SLData, onComplete: (Boolean) -> Unit) {
    val snapshot =
        data.copy(
            loc = data.loc.clone(),
            likes = data.likes.toMutableList(),
            likesWithTimestamp = data.likesWithTimestamp.toMutableMap(),
        )
    synchronized(yamlWrites) {
      val previous = yamlWrites[data.id] ?: CompletableFuture.completedFuture(null)
      val write =
          previous.thenRunAsync(
              Runnable {
                val data = snapshot
                var saved = false
                try {
                  val dirName = getDirName(data.id)
                  val yml = CustomYaml("data/" + dirName + "/${data.id}.yml")
                  val likesStr = data.likes.map { it.toString() }
                  val likesWithTimestampStr = mutableMapOf<String, Long>()
                  data.likesWithTimestamp.forEach { (uuid, ts) ->
                    likesWithTimestampStr[uuid.toString()] = ts
                  }

                  yml.apply {
                    set("id", data.id)
                    set("loc.world", data.worldName)
                    set("loc.x", data.loc.x)
                    set("loc.y", data.loc.y)
                    set("loc.z", data.loc.z)
                    // Build creation time is immutable. Keep a legacy value intact when an existing
                    // YAML record is saved for another reason; only new records start as epoch ms.
                    set("time", yml.getString("time") ?: BuildTimestamps.toStored(data.time))
                    set("owner", data.owner.toString())
                    set("title", data.title)
                    set("likes", likesStr)
                    set("likesWithTimestamp", likesWithTimestampStr)
                    set("check", data.check)
                    set("comment", data.comment)
                    set("DiscordTextID", data.discordTextID)
                    set("deleted", data.deletedAt != null)
                    set("deleted_at", data.deletedAt?.let(BuildTimestamps::toStored))
                    set("deleted_by", data.deletedBy?.toString())
                    set("sign_material", data.signMaterial)
                  }
                  yml.save(File(Tools.plugin.dataFolder, "data/$dirName/${data.id}.yml"))
                  saved = true
                } catch (e: Exception) {
                  Tools.plugin.logger.warning(
                      "[SL3] YAML fallback save failed for ID ${data.id}: ${e.message}"
                  )
                }
                onComplete(saved)
              },
              { task -> Bukkit.getScheduler().runTaskAsynchronously(Tools.plugin, task) },
          )
      yamlWrites[data.id] = write
      write.whenComplete { _, _ ->
        synchronized(yamlWrites) { if (yamlWrites[data.id] === write) yamlWrites.remove(data.id) }
      }
    }
  }

  // Keep the actual bucket: callers can mutate the location before saving or deleting.
  private val nearBucketById = mutableMapOf<Int, MutableList<SLData>>()
  private var changedDuringLoad: MutableSet<Int>? = null

  @Synchronized
  private fun clearForLoad() {
    dataMap.clear()
    userLikesInt.clear()
    lastID = 0
    slNearData.clear()
    nearBucketById.clear()
    changedDuringLoad = mutableSetOf()
  }

  @Synchronized
  fun removeFromCache(data: SLData) {
    changedDuringLoad?.add(data.id)
    dataMap[getDirName(data.id)]?.removeIf { it.id == data.id }
    nearBucketById.remove(data.id)?.removeIf { it.id == data.id }
  }

  @Synchronized
  private fun addToCacheInMemory(data: SLData) {
    changedDuringLoad?.add(data.id)
    val list = dataMap.computeIfAbsent(getDirName(data.id)) { CopyOnWriteArrayList() }
    val index = list.indexOfFirst { it.id == data.id }
    if (index >= 0) list[index] = data else list.add(data)
    indexNear(data)
  }

  private fun indexNear(data: SLData) {
    nearBucketById.remove(data.id)?.removeIf { it.id == data.id }
    val world = slNearData.computeIfAbsent(data.worldName) { ConcurrentHashMap() }
    val x = world.computeIfAbsent(data.loc.blockX shr 4) { ConcurrentHashMap() }
    val bucket = x.computeIfAbsent(data.loc.blockZ shr 4) { CopyOnWriteArrayList() }
    bucket.add(data)
    nearBucketById[data.id] = bucket
  }

  private enum class ReadSource(val configValue: String, val logName: String) {
    YAML("yaml", "File"),
    SQLITE("sqlite", "SQLite"),
  }

  private fun getReadSource(): ReadSource {
    val value = Tools.plugin.config.getString("readSource", ReadSource.YAML.configValue)
    val requested =
        ReadSource.values().firstOrNull { it.configValue == value?.lowercase(Locale.ROOT) }
            ?: run {
              Tools.plugin.logger.warning(
                  "[SL3] Unknown readSource '$value'. Falling back to yaml."
              )
              ReadSource.YAML
            }
    if (requested != ReadSource.SQLITE) return requested

    val readiness = SLDatabase.migrationReadiness()
    if (readiness.sqlitePrimaryReady) return ReadSource.SQLITE

    val detail =
        if (readiness.negativeBuildCount > 0) {
          "${readiness.negativeBuildCount} negative build IDs remain"
        } else {
          "the offline ID migration completion marker is absent"
        }
    Tools.plugin.logger.warning(
        "[SL3] readSource=sqlite was requested but $detail; using yaml until migration is completed."
    )
    return ReadSource.YAML
  }

  fun getDirName(id: Int): String {
    val fPage = (id / 50.0).toInt()
    return if (id in -49..-1) {
      "-1--49"
    } else if (fPage < 0) {
      "${fPage*50}-${(fPage-1)*50+1}"
    } else {
      "${fPage*50}-${(fPage+1)*50-1}"
    }
  }

  /** YAMLConfigurationから[SLData]をパースする */
  fun parseSLDataFromYaml(yml: YamlConfiguration, fileId: Int? = null): SLData? {
    val id = if (fileId != null && fileId > 0) fileId else yml.getInt("id", -1)
    val worldStr = yml.getString("loc.world") ?: return null
    val x = yml.getDouble("loc.x")
    val y = yml.getDouble("loc.y")
    val z = yml.getDouble("loc.z")
    val timeStr = yml.getString("time") ?: return null
    val time =
        try {
          BuildTimestamps.parseStored(timeStr) ?: return null
        } catch (_: Exception) {
          return null
        }
    val ownerStr = yml.getString("owner") ?: return null
    val owner =
        try {
          UUID.fromString(ownerStr)
        } catch (_: Exception) {
          return null
        }
    val title = yml.getString("title") ?: return null
    val likesStr = yml.getStringList("likes")
    val check = yml.getBoolean("check", false)
    val comment = yml.getString("comment") ?: "No comment"
    val textID = yml.getLong("DiscordTextID", 0)

    val deleted = yml.getBoolean("deleted", false)
    val deletedAtStr = yml.getString("deleted_at")
    val deletedAt = deletedAtStr?.let(BuildTimestamps::parseStored) ?: if (deleted) time else null
    val deletedByStr = yml.getString("deleted_by")
    val deletedBy = deletedByStr?.let { s ->
      try {
        UUID.fromString(s)
      } catch (_: Exception) {
        null
      }
    }
    val signMaterial = yml.getString("sign_material")

    val world =
        Bukkit.getServer().getWorld(worldStr)
            ?: run {
              Tools.plugin.logger.warning("ID:$id world $worldStr does not exist!")
              null
            }
    val loc = Location(world, x, y, z)

    val likes: MutableList<UUID> = mutableListOf()
    likesStr.forEach { uuidStr ->
      try {
        likes.add(UUID.fromString(uuidStr))
      } catch (_: Exception) {}
    }

    val likesWithTimestamp = loadLikesWithTimestamp(yml)

    return SLData(
        id = id,
        loc = loc,
        time = time,
        owner = owner,
        title = title,
        likes = likes,
        likesWithTimestamp = likesWithTimestamp,
        check = check,
        comment = comment,
        worldName = worldStr,
        discordTextID = textID,
        deletedAt = deletedAt,
        deletedBy = deletedBy,
        signMaterial = signMaterial,
    )
  }

  @Synchronized
  private fun addToCache(slData: SLData, dirName: String, ids: MutableSet<Int>) {
    lastID = max(lastID, slData.id)
    ids.add(slData.id)

    if (changedDuringLoad?.contains(slData.id) == true) return
    dataMap.computeIfAbsent(dirName) { CopyOnWriteArrayList() }.add(slData)

    if (slData.deletedAt == null) {
      changeUserLikesInt(slData.owner, slData.likes.count())
    }
  }

  private fun loadLikesWithTimestamp(yml: YamlConfiguration): MutableMap<UUID, Long> {
    val likesWithTimestamp: MutableMap<UUID, Long> = mutableMapOf()
    val section = yml.getConfigurationSection("likesWithTimestamp")

    if (section != null) {
      section.getKeys(false).forEach { uuidStr ->
        putLikeTimestamp(likesWithTimestamp, uuidStr, section.get(uuidStr))
      }
      return likesWithTimestamp
    }

    val rawLikesWithTimestamp = yml.get("likesWithTimestamp")
    if (rawLikesWithTimestamp is Map<*, *>) {
      rawLikesWithTimestamp.forEach { (uuid, timestamp) ->
        putLikeTimestamp(likesWithTimestamp, uuid as? String, timestamp)
      }
    } else if (rawLikesWithTimestamp is ConfigurationSection) {
      rawLikesWithTimestamp.getKeys(false).forEach { uuidStr ->
        putLikeTimestamp(likesWithTimestamp, uuidStr, rawLikesWithTimestamp.get(uuidStr))
      }
    }

    return likesWithTimestamp
  }

  private fun putLikeTimestamp(
      likesWithTimestamp: MutableMap<UUID, Long>,
      uuidStr: String?,
      timestamp: Any?,
  ) {
    try {
      val uuid = UUID.fromString(uuidStr ?: return)
      val ts = (timestamp as? Number)?.toLong() ?: timestamp?.toString()?.toLongOrNull() ?: return
      likesWithTimestamp[uuid] = ts
    } catch (_: Exception) {}
  }

  /** WorldNameとchunk別のslDataMap */
  private val slNearData =
      ConcurrentHashMap<String, MutableMap<Int, MutableMap<Int, MutableList<SLData>>>>()

  /** locから近いslDataを順に返す(距離付き) */
  fun getSLNearToSLDataMap(loc: Location): List<Pair<Double, SLData>> {
    val locWorld = loc.world.name
    val locCX = loc.chunk.x
    val locCZ = loc.chunk.z
    val locVec = loc.toVector()

    val dataList = mutableSetOf<SLData>()

    val nearWorld = slNearData[locWorld] ?: return listOf()
    for (x in locCX - 12..locCX + 12) {
      for (z in locCZ - 12..locCZ + 12) {
        val slDataSet = nearWorld[x]?.get(z) ?: continue
        dataList.addAll(slDataSet)
      }
    }

    val list = mutableListOf<Pair<Double, SLData>>()

    dataList.forEach { slData ->
      val distance = slData.loc.toVector().distance(locVec)
      if (distance.isNaN()) return@forEach
      list.add(Pair(distance, slData))
    }

    return list.sortedBy { it.first }
  }

  /** load時作成用(slnear用) */
  private fun slNearLoadTask() {
    // Lock one build at a time. A concurrent edit already indexed its replacement.
    dataMap.values.forEach { bucket ->
      bucket.forEach { data ->
        synchronized(this) {
          if (data.deletedAt == null && data.id !in nearBucketById && bucket.any { it === data })
              indexNear(data)
        }
      }
    }
    synchronized(this) { changedDuringLoad = null }
  }

  /** worldborder.yml からボーダー情報を読む */
  private fun getBorderChunkRange(loc: Location): IntArray? {
    val file = File(Tools.plugin.dataFolder, "worldborder.yml")
    if (!file.exists()) return null

    val yml = CustomYamlFile(file)
    val base = loc.world.name

    val cx = yml.getDouble("$base.centerX", Double.NaN)
    val cz = yml.getDouble("$base.centerZ", Double.NaN)
    val rx = yml.getDouble("$base.radiusX", Double.NaN)
    val rz = yml.getDouble("$base.radiusZ", Double.NaN)

    if (cx.isNaN() || cz.isNaN() || rx.isNaN() || rz.isNaN() || rx <= 0.0 || rz <= 0.0) return null

    val minCX = floor((cx - rx) / 16.0).toInt()
    val maxCX = floor((cx + rx) / 16.0).toInt()
    val minCZ = floor((cz - rz) / 16.0).toInt()
    val maxCZ = floor((cz + rz) / 16.0).toInt()

    return intArrayOf(minCX, maxCX, minCZ, maxCZ)
  }

  private const val MAX_VACANT_TP_RADIUS = 64
  private val activeVacantTpPlayers = ConcurrentHashMap.newKeySet<UUID>()

  fun vacantTPTask(player: Player, radius: Int, maxCount: Int, biomeStr: String?) {
    val loc = player.location.clone()
    val data = slNearData[loc.world.name]?.toMap() ?: return
    val biome = biomeStr?.let(VacantTeleport::parseBiome)

    val chunkRange =
        getBorderChunkRange(loc)
            ?: run {
              player.sendMessage(Tools.socialLikesLOGO + "&eコンフィグにWorldBorderが設定されていません。".color())
              return
            }
    val minCX = chunkRange[0]
    val maxCX = chunkRange[1]
    val minCZ = chunkRange[2]
    val maxCZ = chunkRange[3]
    if (minCX > maxCX || minCZ > maxCZ) {
      player.sendMessage(Tools.socialLikesLOGO + "&eコンフィグのWorldBorder範囲が不正です。".color())
      return
    }

    if (!activeVacantTpPlayers.add(player.uniqueId)) {
      player.sendMessage(Tools.socialLikesLOGO + "&e現在空き地を検索中です。しばらくお待ちください。".color())
      return
    }

    val bounds = ChunkBounds(minCX, maxCX, minCZ, maxCZ)
    val r = radius.coerceIn(1, MAX_VACANT_TP_RADIUS)
    val c = maxCount.coerceAtLeast(0)

    player.sendMessage(Tools.socialLikesLOGO + "&f空き地を探しています...".color())

    Thread {
          try {
            val outcome =
                searchVacantSpot(
                    bounds = bounds,
                    radius = r,
                    maxCount = c,
                    hasBiomeFilter = biome != null,
                    signData = data,
                    randomChunk = { (minCX..maxCX).random() to (minCZ..maxCZ).random() },
                    locateBiomeNear = { originX, originZ, searchRadius ->
                      val targetBiome = biome ?: return@searchVacantSpot null
                      val result =
                          Bukkit.getScheduler()
                              .callSyncMethod(Tools.plugin) {
                                loc.world.locateNearestBiome(
                                    Location(
                                        loc.world,
                                        originX.toDouble(),
                                        64.0,
                                        originZ.toDouble(),
                                    ),
                                    searchRadius,
                                    BIOME_SEARCH_HORIZONTAL_STEP,
                                    BIOME_SEARCH_VERTICAL_STEP,
                                    targetBiome,
                                )
                              }
                              .get()
                      result?.location?.let { CandidateCoord(it.blockX, it.blockZ) }
                    },
                    resolveLandingY = { x, z ->
                      Bukkit.getScheduler()
                          .callSyncMethod(Tools.plugin) { findLandingY(loc.world, x, z) }
                          .get()
                    },
                    matchesTargetBiomeAt = { x, y, z ->
                      val targetBiome = biome ?: return@searchVacantSpot true
                      Bukkit.getScheduler()
                          .callSyncMethod(Tools.plugin) {
                            loc.world.getBiome(x, y, z).key == targetBiome.key
                          }
                          .get()
                    },
                )

            Bukkit.getScheduler()
                .runTask(
                    Tools.plugin,
                    Runnable {
                      try {
                        when (outcome) {
                          is VacantTpOutcome.Found -> {
                            if (player.isOnline && player.world == loc.world) {
                              Bukkit.dispatchCommand(
                                  Bukkit.getConsoleSender(),
                                  "tp ${player.name} ${outcome.x} ${outcome.y} ${outcome.z}",
                              )
                            }
                          }
                          VacantTpOutcome.BiomeNotFound ->
                              player.sendMessage(
                                  Tools.socialLikesLOGO + "&eバイオームが見つかりませんでした。".color()
                              )
                          VacantTpOutcome.VacantSpotNotFound ->
                              player.sendMessage(
                                  Tools.socialLikesLOGO + "&e空き地が見つかりませんでした。".color()
                              )
                          VacantTpOutcome.NoFoothold ->
                              player.sendMessage(
                                  Tools.socialLikesLOGO + "&e足場が無いためテレポートできませんでした".color()
                              )
                        }
                      } catch (e: Exception) {
                        reportVacantTpFailure(player, e)
                      }
                    },
                )
          } catch (e: Exception) {
            if (e is InterruptedException) Thread.currentThread().interrupt()
            reportVacantTpFailure(player, e)
          } finally {
            activeVacantTpPlayers.remove(player.uniqueId)
          }
        }
        .start()
  }

  private fun findLandingY(world: World, x: Int, z: Int): Int? {
    val startY = world.maxHeight - 1
    val minY = world.minHeight
    for (y in startY downTo minY) {
      val block = world.getBlockAt(x, y, z)
      if (!block.isPassable) continue
      val down = block.getRelative(BlockFace.DOWN)
      if (!down.isPassable || down.blockData.material == Material.WATER) {
        return y
      }
    }
    return null
  }

  private fun reportVacantTpFailure(player: Player, exception: Exception) {
    Tools.plugin.logger.log(Level.WARNING, "[SL3] Vacant teleport search failed", exception)
    Bukkit.getScheduler()
        .runTask(
            Tools.plugin,
            Runnable {
              player.sendMessage(Tools.socialLikesLOGO + "&c空き地の検索に失敗しました。運営に報告してください。".color())
            },
        )
  }
}
