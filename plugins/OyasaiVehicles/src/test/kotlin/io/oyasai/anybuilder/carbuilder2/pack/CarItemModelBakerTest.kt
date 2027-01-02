package io.oyasai.anybuilder.carbuilder2.pack

import com.google.gson.JsonParser
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseDataType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CarItemModelBakerTest {
  @Test
  fun vanillaBlockTexturesResolvesCommonShapesAndFlipsEastWest() {
    val cube = VanillaBlockTextures.resolve("minecraft:white_concrete")
    assertNotNull(cube)
    assertEquals(BlockShapeKind.CUBE, cube.kind)
    assertTrue(cube.isOpaqueFullCube)
    assertFalse(cube.translucent)

    val glass = VanillaBlockTextures.resolve("minecraft:light_gray_stained_glass")
    assertNotNull(glass)
    assertEquals(BlockShapeKind.TRANSLUCENT, glass.kind)
    assertFalse(glass.isOpaqueFullCube)
    assertTrue(glass.translucent)

    val stairs =
        VanillaBlockTextures.resolve("minecraft:polished_blackstone_stairs[facing=east,half=top]")
    assertNotNull(stairs)
    assertEquals("east", stairs.facing)
    assertEquals("top", stairs.half)

    val flippedStairs =
        VanillaBlockTextures.resolve(
            "minecraft:polished_blackstone_stairs[facing=east,half=top]",
            flipX = true,
        )
    assertNotNull(flippedStairs)
    assertEquals("west", flippedStairs.facing)

    val wall =
        VanillaBlockTextures.resolve(
            "minecraft:andesite_wall[up=true,west=tall,east=none,north=low]",
            flipX = true,
        )
    assertNotNull(wall)
    assertEquals(BlockShapeKind.WALL, wall.kind)
    assertEquals("none", wall.west)
    assertEquals("tall", wall.east)

    val pane =
        VanillaBlockTextures.resolve("minecraft:yellow_stained_glass_pane[north=true,south=true]")
    assertNotNull(pane)
    assertEquals(BlockShapeKind.PANE, pane.kind)
    assertTrue(pane.translucent)

    assertNull(VanillaBlockTextures.resolve("minecraft:lever[face=wall]"))
    assertFalse(VanillaBlockTextures.isSupported("minecraft:lever[face=wall]"))
    assertTrue(VanillaBlockTextures.isSupported("minecraft:light[level=15]"))
  }

  @Test
  fun bakerCullsInteriorFacesAndSplitsLightBrakeAndWinkerLayers() {
    // 4x2x2 car chunk: solid white concrete with a hidden interior, plus light, brake, and
    // left/right winkers
    val w = 4
    val h = 2
    val l = 2
    val palette =
        arrayOf(
            null,
            "minecraft:white_concrete",
            "minecraft:pearlescent_froglight",
            "minecraft:redstone_block",
            "minecraft:orange_terracotta",
            "minecraft:light_gray_stained_glass",
            "minecraft:lever[face=floor]",
        )
    val grid = IntArray(w * h * l)
    fun set(x: Int, y: Int, z: Int, p: Int) {
      grid[(y * w + x) * l + z] = p
    }
    for (y in 0 until h) for (x in 0 until w) for (z in 0 until l) set(x, y, z, 1)
    set(0, 1, 0, 4) // x - centerX = 0 - 2 = -2 < 0 -> WINKER_RIGHT
    set(3, 1, 0, 4) // x - centerX = 3 - 2 = +1 >= 0 -> WINKER_LEFT
    set(1, 1, 0, 2) // LIGHT
    set(2, 1, 1, 3) // BRAKE
    set(1, 1, 1, 5) // TRANSLUCENT glass
    set(0, 0, 1, 6) // UNBAKED fallback (lever)

    val baked =
        CarItemModelBaker.bakePart(
            namespace = CarResourcePackBuilder.NAMESPACE,
            partKeyPrefix = "car/testcar/body",
            width = w,
            height = h,
            length = l,
            grid = grid,
            palette = palette,
            centerX = w / 2.0,
            centerY = h / 2.0,
            centerZ = l / 2.0,
            isBody = true,
            flipX = false,
        )

    assertEquals(1, baked.unbakedVoxelCount)
    assertTrue(CarPackLayer.BASE in baked.layers)
    assertTrue(CarPackLayer.LIGHT in baked.layers)
    assertTrue(CarPackLayer.BRAKE in baked.layers)
    assertTrue(CarPackLayer.WINKER_LEFT in baked.layers)
    assertTrue(CarPackLayer.WINKER_RIGHT in baked.layers)

    // Verify all emitted JSONs parse cleanly and stay within Minecraft 26.3 [-16, 32] element
    // bounds.
    for ((layer, model) in baked.layers) {
      val root = JsonParser.parseString(model.modelJson).asJsonObject
      val textures = root.getAsJsonObject("textures")
      assertTrue(textures.has("particle"), "Layer $layer should declare particle texture")
      val elems = root.getAsJsonArray("elements")
      assertTrue(elems.size() > 0, "Layer $layer should have elements")
      for (el in elems) {
        val obj = el.asJsonObject
        for (key in listOf("from", "to")) {
          val arr = obj.getAsJsonArray(key)
          assertEquals(3, arr.size())
          for (i in 0 until 3) {
            val v = arr[i].asDouble
            assertTrue(v in -16.0..32.0, "Coord $v out of [-16, 32] in layer $layer")
          }
        }
      }
      if (layer == CarPackLayer.BASE) {
        assertTrue(
            model.modelJson.contains("\"force_translucent\":true"),
            "Translucent glass should declare force_translucent",
        )
      }
      val itemRoot = JsonParser.parseString(model.itemJson).asJsonObject
      val modelDef = itemRoot.getAsJsonObject("model")
      assertEquals("minecraft:model", modelDef.get("type").asString)
      assertEquals("oyasaivehicles:${model.modelPath}", modelDef.get("model").asString)
    }
  }

  @Test
  fun greedyMesherMergesHollowSolidCubeToSixQuads() {
    // 5x5x5 solid cube -> interior 3x3x3 completely culled, 6 faces merged to exactly 6 quads!
    val n = 5
    val grid = IntArray(n * n * n) { 1 }
    val palette = arrayOf(null, "minecraft:gray_concrete")
    val baked =
        CarItemModelBaker.bakePart(
            namespace = CarResourcePackBuilder.NAMESPACE,
            partKeyPrefix = "car/cube/body",
            width = n,
            height = n,
            length = n,
            grid = grid,
            palette = palette,
            centerX = n / 2.0,
            centerY = n / 2.0,
            centerZ = n / 2.0,
            isBody = true,
        )
    assertEquals(1, baked.layers.size)
    assertEquals(6, baked.totalQuadCount)
  }

  @Test
  fun resourcePackBuilderProducesValid263ZipAndReusesDiskCache() {
    val tmpRoot = Files.createTempDirectory("carpack-test").toFile()
    try {
      val carsDir = File(tmpRoot, "CarBuilder2")
      val cacheDir = File(tmpRoot, "pack-cache")
      val carDir = File(carsDir, "TestCar_01")
      carDir.mkdirs()

      File(carDir, "TestCar_01.yml")
          .writeText(
              """
              Body:
                Size: 3.0
              Wheel:
                Size: 1.0
                Offset:
                  0:
                    x: 1.0
                    y: 0.0
                    z: 1.5
                  1:
                    x: -1.0
                    y: 0.0
                    z: 1.5
              """
                  .trimIndent()
          )
      writeMinimalSpongeV3Schem(
          File(carDir, "TestCar_01_body.schem"),
          2,
          2,
          2,
          "minecraft:white_concrete",
      )
      writeMinimalSpongeV3Schem(
          File(carDir, "TestCar_01_wheel.schem"),
          1,
          1,
          1,
          "minecraft:black_concrete",
      )

      val snap1 = CarResourcePackBuilder.buildPack(carsDir, cacheDir)
      assertEquals(1, snap1.carSpecs.size)
      assertEquals(1, snap1.bakedCarCount)
      assertEquals(0, snap1.cachedCarCount)
      val spec = assertNotNull(snap1.carSpecs["TestCar_01"])
      assertNotNull(spec.partSpec(CarBuilder2BaseDataType.Body, flipped = false))
      assertNotNull(spec.partSpec(CarBuilder2BaseDataType.Wheel, flipped = false))
      assertNotNull(spec.partSpec(CarBuilder2BaseDataType.Wheel, flipped = true))

      // Inspect ZIP contents for 26.3 pack.mcmeta and model/item entries
      val entries = LinkedHashMap<String, String>()
      ZipInputStream(ByteArrayInputStream(snap1.zipBytes)).use { zis ->
        while (true) {
          val e = zis.nextEntry ?: break
          entries[e.name] = zis.readBytes().toString(Charsets.UTF_8)
          zis.closeEntry()
        }
      }
      val mcmeta = assertNotNull(entries["pack.mcmeta"])
      val packObj = JsonParser.parseString(mcmeta).asJsonObject.getAsJsonObject("pack")
      assertEquals(97, packObj.getAsJsonArray("min_format")[0].asInt)
      assertTrue(
          entries.keys.any { it.startsWith("assets/oyasaivehicles/models/car/testcar_01/body/") }
      )
      assertTrue(
          entries.keys.any {
            it.startsWith("assets/oyasaivehicles/items/car/testcar_01/wheel_flip/")
          }
      )

      // Second build should hit disk cache with identical deterministic SHA-1
      val snap2 = CarResourcePackBuilder.buildPack(carsDir, cacheDir)
      assertEquals(0, snap2.bakedCarCount)
      assertEquals(1, snap2.cachedCarCount)
      assertEquals(snap1.sha1Hex, snap2.sha1Hex)
    } finally {
      tmpRoot.deleteRecursively()
    }
  }

  @Test
  fun configReloadTriggersPackBuildWhenNewlyEnabledOrMissingSnapshot() {
    assertFalse(
        CarResourcePackManager.shouldRebuildAfterConfigReload(
            wasEnabled = false,
            nowEnabled = false,
            hasSnapshot = false,
            includeCarsChanged = false,
            forceTrigger = false,
        )
    )
    assertTrue(
        CarResourcePackManager.shouldRebuildAfterConfigReload(
            wasEnabled = false,
            nowEnabled = true,
            hasSnapshot = false,
            includeCarsChanged = false,
            forceTrigger = false,
        )
    )
    assertTrue(
        CarResourcePackManager.shouldRebuildAfterConfigReload(
            wasEnabled = true,
            nowEnabled = true,
            hasSnapshot = false,
            includeCarsChanged = false,
            forceTrigger = false,
        )
    )
    assertTrue(
        CarResourcePackManager.shouldRebuildAfterConfigReload(
            wasEnabled = true,
            nowEnabled = true,
            hasSnapshot = true,
            includeCarsChanged = true,
            forceTrigger = false,
        )
    )
    assertFalse(
        CarResourcePackManager.shouldRebuildAfterConfigReload(
            wasEnabled = true,
            nowEnabled = true,
            hasSnapshot = true,
            includeCarsChanged = false,
            forceTrigger = false,
        )
    )
  }

  @Test
  fun fallbackDisplaysDespawnOnlyWhenPackActiveAndNoNonPackViewersRemain() {
    assertFalse(
        io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData.shouldDespawnFallback(
            fallbackSpawned = true,
            hasPackItems = true,
            packEnabledForCar = true,
            hasNonPackViewer = true,
            idleChecks = 10,
        )
    )
    assertFalse(
        io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData.shouldDespawnFallback(
            fallbackSpawned = true,
            hasPackItems = false,
            packEnabledForCar = true,
            hasNonPackViewer = false,
            idleChecks = 10,
        )
    )
    assertFalse(
        io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData.shouldDespawnFallback(
            fallbackSpawned = true,
            hasPackItems = true,
            packEnabledForCar = false,
            hasNonPackViewer = false,
            idleChecks = 10,
        )
    )
    assertFalse(
        io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData.shouldDespawnFallback(
            fallbackSpawned = true,
            hasPackItems = true,
            packEnabledForCar = true,
            hasNonPackViewer = false,
            idleChecks = 2,
        )
    )
    assertTrue(
        io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData.shouldDespawnFallback(
            fallbackSpawned = true,
            hasPackItems = true,
            packEnabledForCar = true,
            hasNonPackViewer = false,
            idleChecks = 3,
        )
    )
  }

  @Test
  fun resourcePackBuilderIncludesAircraftAsSingleMergedBaseModel() {
    val tmpRoot = Files.createTempDirectory("aircraftpack-test").toFile()
    try {
      val carsDir = File(tmpRoot, "CarBuilder2").apply { mkdirs() }
      val acDir = File(tmpRoot, "AircraftBuilder")
      val jetDir = File(acDir, "Jet_01").apply { mkdirs() }
      val cacheDir = File(tmpRoot, "pack-cache")
      writeMinimalSpongeV3Schem(
          File(jetDir, "Jet_01.schem"),
          3,
          2,
          4,
          "minecraft:smooth_quartz",
      )

      val snap1 =
          CarResourcePackBuilder.buildPack(
              carBuilderRoot = carsDir,
              cacheDir = cacheDir,
              aircraftBuilderRoot = acDir,
          )
      assertEquals(1, snap1.aircraftSpecs.size)
      assertEquals(1, snap1.bakedAircraftCount)
      assertEquals(0, snap1.cachedAircraftCount)
      val acSpec = assertNotNull(snap1.aircraftSpecs["Jet_01"])
      assertEquals(1, acSpec.body.layers.size)
      assertEquals(CarPackLayer.BASE, acSpec.body.layers.single().layer)

      val entries = LinkedHashSet<String>()
      ZipInputStream(ByteArrayInputStream(snap1.zipBytes)).use { zis ->
        while (true) {
          val e = zis.nextEntry ?: break
          entries.add(e.name)
          zis.closeEntry()
        }
      }
      assertTrue("assets/oyasaivehicles/models/aircraft/jet_01/body/base.json" in entries)
      assertTrue("assets/oyasaivehicles/items/aircraft/jet_01/body/base.json" in entries)

      val snap2 =
          CarResourcePackBuilder.buildPack(
              carBuilderRoot = carsDir,
              cacheDir = cacheDir,
              aircraftBuilderRoot = acDir,
          )
      assertEquals(0, snap2.bakedAircraftCount)
      assertEquals(1, snap2.cachedAircraftCount)
      assertEquals(snap1.sha1Hex, snap2.sha1Hex)
    } finally {
      tmpRoot.deleteRecursively()
    }
  }

  private fun writeMinimalSpongeV3Schem(file: File, w: Int, h: Int, l: Int, blockState: String) {
    val baos = ByteArrayOutputStream()
    DataOutputStream(GZIPOutputStream(baos)).use { dos ->
      // Root compound ""
      dos.writeByte(10)
      dos.writeUTF("")
      // Child compound "Schematic"
      dos.writeByte(10)
      dos.writeUTF("Schematic")
      // Short Width, Height, Length
      dos.writeByte(2)
      dos.writeUTF("Width")
      dos.writeShort(w)
      dos.writeByte(2)
      dos.writeUTF("Height")
      dos.writeShort(h)
      dos.writeByte(2)
      dos.writeUTF("Length")
      dos.writeShort(l)
      // Compound Blocks
      dos.writeByte(10)
      dos.writeUTF("Blocks")
      // Compound Palette
      dos.writeByte(10)
      dos.writeUTF("Palette")
      dos.writeByte(3)
      dos.writeUTF(blockState)
      dos.writeInt(0)
      dos.writeByte(0) // end Palette
      // ByteArray Data (all 0s -> blockState)
      val count = w * h * l
      dos.writeByte(7)
      dos.writeUTF("Data")
      dos.writeInt(count)
      dos.write(ByteArray(count))
      dos.writeByte(0) // end Blocks
      dos.writeByte(0) // end Schematic
      dos.writeByte(0) // end Root
    }
    file.writeBytes(baos.toByteArray())
  }
}
