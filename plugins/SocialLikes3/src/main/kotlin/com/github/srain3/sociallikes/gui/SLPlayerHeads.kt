package com.github.srain3.sociallikes.gui

import com.destroystokyo.paper.profile.ProfileProperty
import com.github.srain3.sociallikes.Tools
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URI
import java.util.Base64
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta

object SLPlayerHeads {
  data class ProfileData(val name: String, val textureValue: String?)

  fun isFloodgatePseudoUUID(uuid: UUID): Boolean {
    return uuid.toString().startsWith("00000000-0000-0000-0009-") || isFloodgateId(uuid)
  }

  fun resolveName(uuid: UUID): String? {
    return Bukkit.getPlayer(uuid)?.name
        ?: resolveFloodgateName(uuid)
        ?: try {
          Bukkit.getOfflinePlayer(uuid).name
        } catch (_: Exception) {
          null
        }
  }

  fun createHead(uuid: UUID, profileData: ProfileData): ItemStack {
    return createHead(uuid, profileData.name, profileData.textureValue)
  }

  fun createHead(uuid: UUID, name: String, textureValue: String? = null): ItemStack {
    if (textureValue == null && isFloodgatePseudoUUID(uuid)) {
      return createBedrockFallbackItem(name)
    }

    val item = ItemStack(Material.PLAYER_HEAD)
    val meta = item.itemMeta as SkullMeta
    val onlinePlayer = Bukkit.getPlayer(uuid)

    if (textureValue != null) {
      val profile = Bukkit.createProfile(uuid, profileName(name))
      profile.setProperty(ProfileProperty("textures", textureValue))
      meta.playerProfile = profile
    } else if (onlinePlayer != null) {
      meta.playerProfile = onlinePlayer.playerProfile
    } else {
      try {
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid))
      } catch (_: Exception) {
        val profile = Bukkit.createProfile(uuid, profileName(name))
        meta.playerProfile = profile
      }
    }

    meta.displayName(Tools.guiItemComponent("§f${name} の頭"))
    item.itemMeta = meta
    Tools.hidePlayerHeadTooltip(item)
    return item
  }

  fun createOnlineHead(player: Player): ItemStack {
    val item = ItemStack(Material.PLAYER_HEAD)
    val meta = item.itemMeta as SkullMeta
    meta.playerProfile = player.playerProfile
    meta.displayName(Tools.guiItemComponent("§f${player.name} の頭"))
    item.itemMeta = meta
    Tools.hidePlayerHeadTooltip(item)
    return item
  }

  fun createUnknownItem(): ItemStack {
    return ItemStack(Material.PLAYER_HEAD).apply {
      itemMeta = itemMeta?.apply {
        displayName(Tools.guiItemComponent("§cUnknown Player"))
      }
      Tools.hidePlayerHeadTooltip(this)
    }
  }

  fun createBedrockFallbackItem(name: String? = null): ItemStack {
    return ItemStack(Material.PLAYER_HEAD).apply {
      itemMeta = itemMeta?.apply {
        displayName(Tools.guiItemComponent("§7${name ?: "Bedrock Player"}"))
        lore(
            listOf(
                Tools.guiItemComponent("§7統合版プレイヤー"),
                Tools.guiItemComponent("§7スキン情報を取得できませんでした"),
            )
        )
      }
      Tools.hidePlayerHeadTooltip(this)
    }
  }

  fun fetchFromPlayerDB(uuid: UUID): ProfileData? {
    return try {
      val cleanUuid = uuid.toString().replace("-", "")
      val url = URI.create("https://playerdb.co/api/player/minecraft/$cleanUuid").toURL()
      val conn = url.openConnection() as HttpURLConnection
      conn.requestMethod = "GET"
      conn.connectTimeout = 3000
      conn.readTimeout = 3000
      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Minecraft Server / SocialLikes Plugin)")
      conn.setRequestProperty("Accept", "application/json")
      conn.instanceFollowRedirects = true

      if (conn.responseCode != 200) return null

      val response = conn.inputStream.bufferedReader().use { it.readText() }
      val json = JsonParser.parseString(response).asJsonObject

      if (json.get("code")?.asString != "player.found") return null

      val playerObj = json.getAsJsonObject("data").getAsJsonObject("player")
      val username = playerObj.get("username")?.asString ?: return null
      val skinTexture = playerObj.get("skin_texture")?.asString

      ProfileData(username, skinTexture?.let { textureValue(it) })
    } catch (_: Exception) {
      null
    }
  }

  private fun textureValue(texture: String): String {
    if (!texture.startsWith("http://") && !texture.startsWith("https://")) {
      return texture
    }
    val textureJson = """{"textures":{"SKIN":{"url":"$texture"}}}"""
    return Base64.getEncoder().encodeToString(textureJson.toByteArray(Charsets.UTF_8))
  }

  private fun profileName(name: String): String {
    return name.take(16).ifBlank { "Player" }
  }

  private fun isFloodgateId(uuid: UUID): Boolean {
    return try {
      val apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi")
      val api = apiClass.getMethod("getInstance").invoke(null)
      api.javaClass.getMethod("isFloodgateId", UUID::class.java).invoke(api, uuid) as? Boolean
          ?: false
    } catch (_: Throwable) {
      false
    }
  }

  private fun resolveFloodgateName(uuid: UUID): String? {
    return try {
      val apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi")
      val api = apiClass.getMethod("getInstance").invoke(null)
      val isFloodgatePlayer =
          api.javaClass.getMethod("isFloodgatePlayer", UUID::class.java).invoke(api, uuid)
              as? Boolean ?: false
      if (!isFloodgatePlayer) return null
      val player = api.javaClass.getMethod("getPlayer", UUID::class.java).invoke(api, uuid)
      val correctName = player.javaClass.getMethod("getCorrectUsername").invoke(player) as? String
      correctName ?: player.javaClass.getMethod("getUsername").invoke(player) as? String
    } catch (_: Throwable) {
      null
    }
  }
}
