package icu.oyasai.imageonmap

import com.github.luben.zstd.ZstdInputStream
import com.github.luben.zstd.ZstdOutputStream
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import javax.imageio.ImageIO
import org.bukkit.map.MapCanvas
import org.bukkit.map.MapPalette

internal sealed interface MapTile {
  fun draw(canvas: MapCanvas)

  data class Png(val image: BufferedImage) : MapTile {
    override fun draw(canvas: MapCanvas) = canvas.drawImage(0, 0, image)
  }

  data class Colors(val pixels: ByteArray) : MapTile {
    // 永続化済みのパレット色番号 ByteArray を直接描画するため、byte 版 setPixel を使用する（代替の非推奨外 byte 描画 API なし）
    @Suppress("DEPRECATION")
    override fun draw(canvas: MapCanvas) {
      for (index in pixels.indices) canvas.setPixel(index % 128, index / 128, pixels[index])
    }
  }

  companion object {
    const val PIXELS = 128 * 128
    private val PNG_SIGNATURE = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)

    // maps.png の旧 PNG・zlib、blobs.data の zstd (旧ローカル PNG も) を読む。
    // 両方空なら map_books.data の連結 zstd を maps.idx のタイル位置・順番から読む。
    fun fromStored(bytes: ByteArray): MapTile {
      if (
          bytes.size >= PNG_SIGNATURE.size &&
              bytes.copyOfRange(0, PNG_SIGNATURE.size).contentEquals(PNG_SIGNATURE)
      ) {
        val image = ImageIO.read(ByteArrayInputStream(bytes)) ?: error("PNG を読めません")
        require(image.width == 128 && image.height == 128) { "地図の寸法が不正です" }
        return Png(image)
      }
      val zstd =
          bytes.size >= 4 &&
              bytes[0] == 0x28.toByte() &&
              bytes[1] == 0xb5.toByte() &&
              bytes[2] == 0x2f.toByte() &&
              bytes[3] == 0xfd.toByte()
      val pixels =
          if (zstd) ZstdInputStream(ByteArrayInputStream(bytes)).use { it.readNBytes(PIXELS + 1) }
          else InflaterInputStream(ByteArrayInputStream(bytes)).use { it.readNBytes(PIXELS + 1) }
      require(pixels.size == PIXELS) { "地図の色番号の長さが不正です" }
      return Colors(pixels)
    }

    // CraftMapCanvas.drawImage も 128×128 の画像にこの変換を使う（Zstd 圧縮するパレット色番号 ByteArray を生成するため）
    @Suppress("DEPRECATION")
    fun colors(image: BufferedImage): ByteArray = MapPalette.imageToBytes(image)

    fun compress(pixels: ByteArray): ByteArray {
      require(pixels.size == PIXELS) { "地図の色番号の長さが不正です" }
      return ByteArrayOutputStream()
          .also { output -> DeflaterOutputStream(output).use { it.write(pixels) } }
          .toByteArray()
    }

    fun compressBlob(pixels: ByteArray): ByteArray {
      require(pixels.size == PIXELS) { "地図の色番号の長さが不正です" }
      return ByteArrayOutputStream()
          .also { output ->
            ZstdOutputStream(output, 19).setChecksum(true).use { it.write(pixels) }
          }
          .toByteArray()
    }

    fun compressBook(pixels: List<ByteArray>): ByteArray {
      require(pixels.isNotEmpty() && pixels.all { it.size == PIXELS })
      return ByteArrayOutputStream()
          .also { output ->
            ZstdOutputStream(output, 19).setChecksum(true).use { stream ->
              pixels.forEach(stream::write)
            }
          }
          .toByteArray()
    }

    // readNBytes は指定枚数で止まる。後続のコマを展開しない。
    fun fromBook(bytes: ByteArray, position: Int): MapTile {
      require(position >= 0)
      ZstdInputStream(ByteArrayInputStream(bytes)).use { stream ->
        for (i in 0..position) {
          val pixels = stream.readNBytes(PIXELS)
          require(pixels.size == PIXELS) { "地図の本が途中で終わりました" }
          if (i == position) return Colors(pixels)
        }
      }
      error("地図の本に位置がありません")
    }

    fun allFromBook(bytes: ByteArray, count: Int): List<MapTile> {
      require(count > 0)
      return ZstdInputStream(ByteArrayInputStream(bytes)).use { stream ->
        List(count) {
              val pixels = stream.readNBytes(PIXELS)
              require(pixels.size == PIXELS) { "地図の本が途中で終わりました" }
              Colors(pixels)
            }
            .also { require(stream.read() == -1) { "地図の本に余分なデータがあります" } }
      }
    }
  }
}

internal data class ColorBlob(val hash: ByteArray, val data: ByteArray) {
  companion object {
    fun fromColors(
        colors: ByteArray,
        compress: (ByteArray) -> ByteArray = MapTile::compressBlob,
    ): ColorBlob {
      require(colors.size == MapTile.PIXELS)
      val blob = ColorBlob(MessageDigest.getInstance("SHA-256").digest(colors), compress(colors))
      check((MapTile.fromStored(blob.data) as MapTile.Colors).pixels.contentEquals(colors)) {
        "圧縮後の地図の色番号が一致しません"
      }
      return blob
    }

    fun fromLegacy(
        data: ByteArray,
        compress: (ByteArray) -> ByteArray = MapTile::compressBlob,
    ): ColorBlob {
      val colors =
          when (val tile = MapTile.fromStored(data)) {
            is MapTile.Png -> MapTile.colors(tile.image)
            is MapTile.Colors -> tile.pixels
          }
      return fromColors(colors, compress)
    }
  }
}
