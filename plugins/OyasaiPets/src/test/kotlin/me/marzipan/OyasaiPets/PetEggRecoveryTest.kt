package me.marzipan.OyasaiPets

import java.io.File
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class PetEggRecoveryTest {
  @TempDir lateinit var folder: File
  private val owner = UUID.randomUUID()

  @BeforeTest
  fun setUp() {
    val plugin = mock(JavaPlugin::class.java)
    `when`(plugin.dataFolder).thenReturn(folder)
    PetDataManager.initialize(plugin)
    // eggUndelivered が無い、以前の版の保存形式。
    File(folder, "players/$owner").mkdirs()
    File(folder, "players/$owner/001_WOLF.json")
        .writeText(
            """{"petId":"pet","petNumber":1,"type":"WOLF","purchasedAt":"","status":"STORED",
            "stats":{},"skillType":0,"skillUnlockedLevel":0,"foodLevel":7,"recoverVersion":2}"""
        )
  }

  @Test
  fun `以前のデータの再取得は有料のまま`() {
    assertEquals(BigWolfConfig.recoverCost, storedPet().recoverCost())
  }

  @Test
  fun `渡せなかったエッグは入り直した後も無料で再取得できる`() {
    PetDataManager.markEggUndelivered(owner, "pet")
    // 退出時と同じく、キャッシュを消してファイルから読み直す。
    PetDataManager.clearPlayerCache(owner)

    val pet = storedPet()
    assertEquals(0, pet.recoverCost())
    assertEquals(7, pet.foodLevel)
    assertEquals(2, pet.recoverVersion)
  }

  private fun storedPet() = assertNotNull(PetDataManager.getStoredPetForRecover(owner, 1))
}
