package io.oyasai.anybuilder.carbuilder2.pack

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2BaseDataType
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Runtime metadata for one baked layer of a CarBuilder2 part. */
data class BakedLayerSpec(
    val layer: CarPackLayer,
    /** Namespaced item model key path (namespace is always `CarResourcePackBuilder.NAMESPACE`). */
    val itemKeyPath: String,
    /** Multiply by part `fixWidth` to obtain the exact ItemDisplay scale. */
    val displayScaleFactor: Float,
    val quadCount: Int,
)

/** Runtime metadata for one baked part variant (normal or X-mirrored). */
data class BakedPartSpec(
    val layers: List<BakedLayerSpec>,
    val unbakedVoxelCount: Int,
    val totalQuadCount: Int,
)

/** Runtime metadata for one baked CarBuilder2 vehicle. */
data class BakedCarSpec(
    val carName: String,
    val modelHash: String,
    val parts: Map<CarBuilder2BaseDataType, BakedPartSpec>,
    val flippedParts: Map<CarBuilder2BaseDataType, BakedPartSpec>,
) {
  fun partSpec(type: CarBuilder2BaseDataType, flipped: Boolean): BakedPartSpec? =
      if (flipped) flippedParts[type] else parts[type]

  val totalLayerModels: Int
    get() = parts.values.sumOf { it.layers.size } + flippedParts.values.sumOf { it.layers.size }
}

/** Runtime metadata for one baked AircraftBuilder vehicle (single merged BASE model). */
data class BakedAircraftSpec(
    val aircraftName: String,
    val modelHash: String,
    val body: BakedPartSpec,
)

/** Immutable published snapshot of the built vehicle resource pack. */
data class CarPackSnapshot(
    val sha1Hex: String,
    val packUuid: UUID,
    val zipBytes: ByteArray,
    val carSpecs: Map<String, BakedCarSpec>,
    val carModelHashes: Map<String, String>,
    val buildTimeMs: Long,
    val bakedCarCount: Int,
    val cachedCarCount: Int,
    val aircraftSpecs: Map<String, BakedAircraftSpec> = emptyMap(),
    val aircraftModelHashes: Map<String, String> = emptyMap(),
    val bakedAircraftCount: Int = 0,
    val cachedAircraftCount: Int = 0,
)

/**
 * Pure, server-independent CarBuilder2 resource-pack builder with per-car incremental disk cache.
 *
 * Produces a valid Minecraft 26.3 resource pack ZIP (`min_format: [97, 0]`, `max_format: [97, 99]`)
 * containing `assets/oyasaivehicles/models/...` and `assets/oyasaivehicles/items/...` for every
 * valid car directory under `CarBuilder2/`.
 */
object CarResourcePackBuilder {
  const val NAMESPACE = "oyasaivehicles"
  private const val CACHE_FORMAT_VERSION = 3
  const val PACK_MCMETA =
      "{\"pack\":{\"description\":\"OyasaiVehicles car models\",\"min_format\":[97,0],\"max_format\":[97,99]}}"

  private data class CachedEntry(
      val relativePath: String,
      val content: ByteArray,
  )

  private data class BakedCarBundle(
      val spec: BakedCarSpec,
      val files: List<CachedEntry>,
  )

  private data class BakedAircraftBundle(
      val spec: BakedAircraftSpec,
      val files: List<CachedEntry>,
  )

  /**
   * Builds the full resource pack ZIP from `carBuilderRoot` (and optionally `aircraftBuilderRoot`).
   * Unchanged vehicles whose SHA-256 input fingerprint matches `cacheDir` are reused without
   * re-baking.
   */
  fun buildPack(
      carBuilderRoot: File,
      cacheDir: File?,
      includeCars: Set<String> = emptySet(),
      aircraftBuilderRoot: File? = null,
  ): CarPackSnapshot {
    val startNs = System.nanoTime()
    cacheDir?.mkdirs()

    val carDirs =
        carBuilderRoot
            .listFiles { f -> f.isDirectory }
            ?.sortedBy { it.name }
            ?.filter { includeCars.isEmpty() || it.name in includeCars } ?: emptyList()

    val carSpecs = LinkedHashMap<String, BakedCarSpec>(carDirs.size)
    val carHashes = LinkedHashMap<String, String>(carDirs.size)
    val allZipEntries = ArrayList<CachedEntry>(carDirs.size * 12)
    var bakedCount = 0
    var cachedCount = 0

    for (dir in carDirs) {
      val carName = dir.name
      val sanitizedId = sanitizeKey(carName)
      if (sanitizedId.isEmpty()) continue

      val flipFlags = parsePartOffsetSigns(File(dir, "$carName.yml"))
      val fingerprint = computeCarFingerprint(dir, carName, flipFlags) ?: continue

      val cacheFile = cacheDir?.let { File(it, "$sanitizedId.bin") }
      val cached = cacheFile?.let { readCarCache(it, carName, fingerprint) }
      val bundle =
          if (cached != null) {
            cachedCount++
            cached
          } else {
            val fresh = bakeCar(dir, carName, sanitizedId, fingerprint, flipFlags) ?: continue
            bakedCount++
            if (cacheFile != null) {
              writeCarCache(cacheFile, fresh)
            }
            fresh
          }

      carSpecs[carName] = bundle.spec
      carHashes[carName] = bundle.spec.modelHash
      allZipEntries.addAll(bundle.files)
    }

    val aircraftSpecs = LinkedHashMap<String, BakedAircraftSpec>()
    val aircraftHashes = LinkedHashMap<String, String>()
    var bakedAircraft = 0
    var cachedAircraft = 0
    if (aircraftBuilderRoot != null && aircraftBuilderRoot.isDirectory) {
      val acDirs =
          aircraftBuilderRoot.listFiles { f -> f.isDirectory }?.sortedBy { it.name } ?: emptyList()
      for (dir in acDirs) {
        val acName = dir.name
        val sanitizedId = sanitizeKey(acName)
        if (sanitizedId.isEmpty()) continue
        val schemFile = File(dir, "$acName.schem")
        if (!schemFile.isFile) continue
        val fingerprint = computeAircraftFingerprint(acName, schemFile)
        val cacheFile = cacheDir?.let { File(it, "aircraft_$sanitizedId.bin") }
        val cached = cacheFile?.let { readAircraftCache(it, acName, fingerprint) }
        val bundle =
            if (cached != null) {
              cachedAircraft++
              cached
            } else {
              val fresh = bakeAircraft(schemFile, acName, sanitizedId, fingerprint) ?: continue
              bakedAircraft++
              if (cacheFile != null) writeAircraftCache(cacheFile, fresh)
              fresh
            }
        aircraftSpecs[acName] = bundle.spec
        aircraftHashes[acName] = bundle.spec.modelHash
        allZipEntries.addAll(bundle.files)
      }
    }

    val zipBytes = assembleZip(allZipEntries)
    val sha1Hex = sha1Hex(zipBytes)
    val packUuid =
        UUID.nameUUIDFromBytes(
            "oyasaivehicles-carpack:$sha1Hex".toByteArray(StandardCharsets.UTF_8)
        )
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

    return CarPackSnapshot(
        sha1Hex = sha1Hex,
        packUuid = packUuid,
        zipBytes = zipBytes,
        carSpecs = carSpecs,
        carModelHashes = carHashes,
        buildTimeMs = elapsedMs,
        bakedCarCount = bakedCount,
        cachedCarCount = cachedCount,
        aircraftSpecs = aircraftSpecs,
        aircraftModelHashes = aircraftHashes,
        bakedAircraftCount = bakedAircraft,
        cachedAircraftCount = cachedAircraft,
    )
  }

  internal fun sanitizeKey(name: String): String =
      name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._-]"), "_")

  internal data class OffsetSigns(val hasPos: Boolean, val hasNeg: Boolean)

  /**
   * Lightweight YAML parser extracting whether each part type has any `x >= 0` or `x < 0` offset
   * entries so we only bake the flipped model variant when actually needed.
   */
  internal fun parsePartOffsetSigns(ymlFile: File): Map<CarBuilder2BaseDataType, OffsetSigns> {
    val result = HashMap<CarBuilder2BaseDataType, OffsetSigns>()
    result[CarBuilder2BaseDataType.Body] = OffsetSigns(hasPos = true, hasNeg = false)
    if (!ymlFile.isFile) return result

    val posCount = HashMap<String, Int>()
    val negCount = HashMap<String, Int>()
    var section: String? = null
    var inOffset = false

    try {
      ymlFile.forEachLine(StandardCharsets.UTF_8) { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachLine
        val indent = line.length - line.trimStart().length
        if (indent == 0 && trimmed.endsWith(":")) {
          section = trimmed.substring(0, trimmed.length - 1)
          inOffset = false
        } else if (indent == 2 && trimmed == "Offset:") {
          inOffset = true
        } else if (indent <= 2) {
          inOffset = false
        } else if (inOffset && indent == 6 && trimmed.startsWith("x:")) {
          val xVal = trimmed.substring(2).trim().toDoubleOrNull() ?: 0.0
          val sec = section ?: return@forEachLine
          if (xVal >= 0.0) {
            posCount[sec] = (posCount[sec] ?: 0) + 1
          } else {
            negCount[sec] = (negCount[sec] ?: 0) + 1
          }
        }
      }
    } catch (_: Exception) {
      // Fall back to baking both variants if YAML cannot be scanned.
    }

    for (type in CarBuilder2BaseDataType.entries) {
      if (type == CarBuilder2BaseDataType.Body) continue
      val sec = type.configName
      val p = (posCount[sec] ?: 0) > 0
      val n = (negCount[sec] ?: 0) > 0
      if (p || n) {
        result[type] = OffsetSigns(hasPos = p, hasNeg = n)
      }
    }
    return result
  }

  private fun computeCarFingerprint(
      dir: File,
      carName: String,
      flipFlags: Map<CarBuilder2BaseDataType, OffsetSigns>,
  ): String? {
    val md = MessageDigest.getInstance("SHA-256")
    md.update("v$CACHE_FORMAT_VERSION:$carName:".toByteArray(StandardCharsets.UTF_8))
    var anySchem = false
    for (type in CarBuilder2BaseDataType.entries) {
      val f = File(dir, "${carName}_${type.configName.lowercase(Locale.ROOT)}.schem")
      val signs = flipFlags[type]
      md.update(
          "${type.configName}:${signs?.hasPos}:${signs?.hasNeg}:"
              .toByteArray(StandardCharsets.UTF_8)
      )
      if (f.isFile) {
        anySchem = true
        md.update(f.readBytes())
      }
      md.update(0)
    }
    if (!anySchem) return null
    return md.digest().take(8).joinToString("") { "%02x".format(it) }
  }

  private fun bakeCar(
      dir: File,
      carName: String,
      sanitizedId: String,
      modelHash: String,
      flipFlags: Map<CarBuilder2BaseDataType, OffsetSigns>,
  ): BakedCarBundle? {
    val parts = LinkedHashMap<CarBuilder2BaseDataType, BakedPartSpec>()
    val flippedParts = LinkedHashMap<CarBuilder2BaseDataType, BakedPartSpec>()
    val files = ArrayList<CachedEntry>()

    for (type in CarBuilder2BaseDataType.entries) {
      val signs = flipFlags[type] ?: continue
      val schemFile = File(dir, "${carName}_${type.configName.lowercase(Locale.ROOT)}.schem")
      val grid =
          SpongeSchematicReader.read(
              schemFile,
              stripHeadMarkers = type == CarBuilder2BaseDataType.Body,
          ) ?: continue

      val centerX = grid.width / 2.0
      val centerY = grid.height / 2.0
      val centerZ = grid.length / 2.0
      val extraY = if (type == CarBuilder2BaseDataType.HeadLight) centerY else 0.0
      val extraZ = if (type == CarBuilder2BaseDataType.HeadLight) centerZ else 0.0
      val partName = type.configName.lowercase(Locale.ROOT)
      val isBody = type == CarBuilder2BaseDataType.Body

      if (signs.hasPos) {
        val baked =
            CarItemModelBaker.bakePart(
                namespace = NAMESPACE,
                partKeyPrefix = "car/$sanitizedId/$partName",
                width = grid.width,
                height = grid.height,
                length = grid.length,
                grid = grid.grid,
                palette = grid.palette,
                centerX = centerX,
                centerY = centerY,
                centerZ = centerZ,
                extraOffsetY = extraY,
                extraOffsetZ = extraZ,
                isBody = isBody,
                flipX = false,
            )
        if (baked.layers.isNotEmpty()) {
          parts[type] = collectBakedPart(baked, files)
        }
      }
      if (signs.hasNeg) {
        val baked =
            CarItemModelBaker.bakePart(
                namespace = NAMESPACE,
                partKeyPrefix = "car/$sanitizedId/${partName}_flip",
                width = grid.width,
                height = grid.height,
                length = grid.length,
                grid = grid.grid,
                palette = grid.palette,
                centerX = centerX,
                centerY = centerY,
                centerZ = centerZ,
                extraOffsetY = extraY,
                extraOffsetZ = extraZ,
                isBody = isBody,
                flipX = true,
            )
        if (baked.layers.isNotEmpty()) {
          flippedParts[type] = collectBakedPart(baked, files)
        }
      }
    }

    if (parts.isEmpty() && flippedParts.isEmpty()) return null
    val spec =
        BakedCarSpec(
            carName = carName,
            modelHash = modelHash,
            parts = parts,
            flippedParts = flippedParts,
        )
    return BakedCarBundle(spec, files)
  }

  private fun collectBakedPart(
      baked: BakedPartResult,
      outFiles: MutableList<CachedEntry>,
  ): BakedPartSpec {
    val layerSpecs = ArrayList<BakedLayerSpec>(baked.layers.size)
    for ((layer, model) in baked.layers) {
      layerSpecs.add(
          BakedLayerSpec(
              layer = layer,
              itemKeyPath = model.itemId,
              displayScaleFactor = model.displayScaleFactor,
              quadCount = model.quadCount,
          )
      )
      outFiles.add(
          CachedEntry(
              "assets/$NAMESPACE/models/${model.modelPath}.json",
              model.modelJson.toByteArray(StandardCharsets.UTF_8),
          )
      )
      outFiles.add(
          CachedEntry(
              "assets/$NAMESPACE/items/${model.itemId}.json",
              model.itemJson.toByteArray(StandardCharsets.UTF_8),
          )
      )
    }
    return BakedPartSpec(
        layers = layerSpecs,
        unbakedVoxelCount = baked.unbakedVoxelCount,
        totalQuadCount = baked.totalQuadCount,
    )
  }

  private fun assembleZip(entries: List<CachedEntry>): ByteArray {
    val baos = ByteArrayOutputStream(maxOf(4096, entries.size * 4096))
    ZipOutputStream(baos).use { zos ->
      zos.setLevel(Deflater.DEFAULT_COMPRESSION)
      writeZipEntry(zos, "pack.mcmeta", PACK_MCMETA.toByteArray(StandardCharsets.UTF_8))
      val seen = HashSet<String>(entries.size * 2)
      for (entry in entries) {
        if (seen.add(entry.relativePath)) {
          writeZipEntry(zos, entry.relativePath, entry.content)
        }
      }
    }
    return baos.toByteArray()
  }

  private fun writeZipEntry(zos: ZipOutputStream, path: String, content: ByteArray) {
    val ze = ZipEntry(path)
    ze.time = 0L // deterministic ZIP bytes & SHA-1 across rebuilds!
    zos.putNextEntry(ze)
    zos.write(content)
    zos.closeEntry()
  }

  private fun sha1Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }

  private fun writeCarCache(file: File, bundle: BakedCarBundle) {
    val tmp = File(file.parentFile, "${file.name}.tmp")
    try {
      DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
        out.writeInt(CACHE_FORMAT_VERSION)
        out.writeUTF(bundle.spec.carName)
        out.writeUTF(bundle.spec.modelHash)
        writePartMap(out, bundle.spec.parts)
        writePartMap(out, bundle.spec.flippedParts)
        out.writeInt(bundle.files.size)
        for (entry in bundle.files) {
          out.writeUTF(entry.relativePath)
          out.writeInt(entry.content.size)
          out.write(entry.content)
        }
      }
      if (!tmp.renameTo(file)) {
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
      }
    } catch (_: Exception) {
      tmp.delete()
    }
  }

  private fun writePartMap(
      out: DataOutputStream,
      map: Map<CarBuilder2BaseDataType, BakedPartSpec>,
  ) {
    out.writeInt(map.size)
    for ((type, part) in map) {
      out.writeInt(type.ordinal)
      out.writeInt(part.unbakedVoxelCount)
      out.writeInt(part.totalQuadCount)
      out.writeInt(part.layers.size)
      for (l in part.layers) {
        out.writeInt(l.layer.ordinal)
        out.writeUTF(l.itemKeyPath)
        out.writeFloat(l.displayScaleFactor)
        out.writeInt(l.quadCount)
      }
    }
  }

  private fun readCarCache(
      file: File,
      expectedCarName: String,
      expectedHash: String,
  ): BakedCarBundle? {
    if (!file.isFile) return null
    return try {
      DataInputStream(BufferedInputStream(FileInputStream(file))).use { inp ->
        val ver = inp.readInt()
        if (ver != CACHE_FORMAT_VERSION) return null
        val carName = inp.readUTF()
        val hash = inp.readUTF()
        if (carName != expectedCarName || hash != expectedHash) return null
        val parts = readPartMap(inp)
        val flippedParts = readPartMap(inp)
        val fileCount = inp.readInt()
        val files = ArrayList<CachedEntry>(fileCount)
        for (i in 0 until fileCount) {
          val path = inp.readUTF()
          val len = inp.readInt()
          val bytes = ByteArray(len)
          inp.readFully(bytes)
          files.add(CachedEntry(path, bytes))
        }
        BakedCarBundle(
            spec = BakedCarSpec(carName, hash, parts, flippedParts),
            files = files,
        )
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun readPartMap(inp: DataInputStream): Map<CarBuilder2BaseDataType, BakedPartSpec> {
    val count = inp.readInt()
    val map = LinkedHashMap<CarBuilder2BaseDataType, BakedPartSpec>(count)
    val types = CarBuilder2BaseDataType.entries
    val layersEnum = CarPackLayer.entries
    for (i in 0 until count) {
      val type = types[inp.readInt()]
      val unbaked = inp.readInt()
      val totalQuads = inp.readInt()
      val layerCount = inp.readInt()
      val layers = ArrayList<BakedLayerSpec>(layerCount)
      for (j in 0 until layerCount) {
        val layer = layersEnum[inp.readInt()]
        val keyPath = inp.readUTF()
        val scale = inp.readFloat()
        val quads = inp.readInt()
        layers.add(BakedLayerSpec(layer, keyPath, scale, quads))
      }
      map[type] = BakedPartSpec(layers, unbaked, totalQuads)
    }
    return map
  }

  private fun computeAircraftFingerprint(aircraftName: String, schemFile: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    md.update("v$CACHE_FORMAT_VERSION:aircraft:$aircraftName:".toByteArray(StandardCharsets.UTF_8))
    md.update(schemFile.readBytes())
    return md.digest().take(8).joinToString("") { "%02x".format(it) }
  }

  private fun bakeAircraft(
      schemFile: File,
      aircraftName: String,
      sanitizedId: String,
      modelHash: String,
  ): BakedAircraftBundle? {
    val grid = SpongeSchematicReader.read(schemFile, stripHeadMarkers = false) ?: return null
    val files = ArrayList<CachedEntry>()
    val baked =
        CarItemModelBaker.bakePart(
            namespace = NAMESPACE,
            partKeyPrefix = "aircraft/$sanitizedId/body",
            width = grid.width,
            height = grid.height,
            length = grid.length,
            grid = grid.grid,
            palette = grid.palette,
            centerX = grid.width / 2.0,
            centerY = grid.height / 2.0,
            centerZ = grid.length / 2.0,
            isBody = false,
            flipX = false,
            splitLayers = false,
        )
    if (baked.layers.isEmpty()) return null
    val bodySpec = collectBakedPart(baked, files)
    return BakedAircraftBundle(
        spec = BakedAircraftSpec(aircraftName, modelHash, bodySpec),
        files = files,
    )
  }

  private fun writeAircraftCache(file: File, bundle: BakedAircraftBundle) {
    val tmp = File(file.parentFile, "${file.name}.tmp")
    try {
      DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
        out.writeInt(CACHE_FORMAT_VERSION)
        out.writeUTF(bundle.spec.aircraftName)
        out.writeUTF(bundle.spec.modelHash)
        writePartMap(out, mapOf(CarBuilder2BaseDataType.Body to bundle.spec.body))
        out.writeInt(bundle.files.size)
        for (entry in bundle.files) {
          out.writeUTF(entry.relativePath)
          out.writeInt(entry.content.size)
          out.write(entry.content)
        }
      }
      if (!tmp.renameTo(file)) {
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
      }
    } catch (_: Exception) {
      tmp.delete()
    }
  }

  private fun readAircraftCache(
      file: File,
      expectedName: String,
      expectedHash: String,
  ): BakedAircraftBundle? {
    if (!file.isFile) return null
    return try {
      DataInputStream(BufferedInputStream(FileInputStream(file))).use { inp ->
        if (inp.readInt() != CACHE_FORMAT_VERSION) return null
        val name = inp.readUTF()
        val hash = inp.readUTF()
        if (name != expectedName || hash != expectedHash) return null
        val body = readPartMap(inp)[CarBuilder2BaseDataType.Body] ?: return null
        val fileCount = inp.readInt()
        val files = ArrayList<CachedEntry>(fileCount)
        for (i in 0 until fileCount) {
          val path = inp.readUTF()
          val len = inp.readInt()
          val bytes = ByteArray(len)
          inp.readFully(bytes)
          files.add(CachedEntry(path, bytes))
        }
        BakedAircraftBundle(BakedAircraftSpec(name, hash, body), files)
      }
    } catch (_: Exception) {
      null
    }
  }
}
