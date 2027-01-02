package icu.oyasai.games.kimodameshi

import java.util.UUID
import org.bukkit.configuration.file.YamlConfiguration

internal fun KimodameshiSession.loadRuntime() {
  val text = store.runtime() ?: return
  applyRuntime(YamlConfiguration().apply { loadFromString(text) })
}

internal fun KimodameshiSession.applyRuntime(data: YamlConfiguration) {
  joined.values.forEach { it.clear() }
  participants.clear()
  teams.clear()
  discovery.clear()
  kills.clear()
  missions.clear()
  state = data.getString("state", "waiting")!!
  inventoryCheckpointed = data.getBoolean("inventory-checkpointed")
  timer = data.getInt("timer")
  pending = data.getInt("preparation_pending")
  failed = data.getBoolean("preparation_failed")
  for (role in joined.keys) joined
      .getValue(role)
      .addAll(data.getStringList("joined.$role").map(UUID::fromString))
  participants.addAll(data.getStringList("participants").map(UUID::fromString))
  data.getConfigurationSection("team")?.getKeys(false)?.forEach {
    teams[UUID.fromString(it)] = data.getString("team.$it")!!
  }
  data.getConfigurationSection("discovery")?.getKeys(false)?.forEach {
    discovery[UUID.fromString(it)] = data.getDouble("discovery.$it")
  }
  data.getConfigurationSection("kills")?.getKeys(false)?.forEach {
    kills[UUID.fromString(it)] = data.getDouble("kills.$it")
  }
  for (index in data.getConfigurationSection("missions")?.getKeys(false).orEmpty()) data
      .getItemStack("missions.$index")
      ?.let { missions.add(it) }
  mechanics.loadRuntime(data)
  runtimeDirty = false
}

// 参加者以外に設定されたチーム・編集済みポイントは次の試合にも残す。
internal fun KimodameshiSession.waitingRuntime(): YamlConfiguration {
  val data = YamlConfiguration()
  data.set("state", "waiting")
  (teams - participants).forEach { (id, role) -> data.set("team.$id", role) }
  (discovery - participants).forEach { (id, points) -> data.set("discovery.$id", points) }
  (kills - participants).forEach { (id, points) -> data.set("kills.$id", points) }
  return data
}

internal fun KimodameshiSession.persistRuntime() {
  runtimeDirty = true
  val data = YamlConfiguration()
  data.set("state", state)
  data.set("inventory-checkpointed", inventoryCheckpointed)
  data.set("timer", timer)
  data.set("preparation_pending", pending)
  data.set("preparation_failed", failed)
  joined.forEach { (role, ids) -> data.set("joined.$role", ids.map(UUID::toString)) }
  data.set("participants", participants.map(UUID::toString))
  teams.forEach { (id, role) -> data.set("team.$id", role) }
  discovery.forEach { (id, points) -> data.set("discovery.$id", points) }
  kills.forEach { (id, points) -> data.set("kills.$id", points) }
  missions.forEachIndexed { i, item -> data.set("missions.$i", item) }
  mechanics.saveRuntime(data)
  store.saveRuntime(data.saveToString())
  runtimeDirty = false
}
