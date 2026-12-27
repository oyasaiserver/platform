package io.oyasai.anybuilder.schematic

import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir

class BuilderSchematicTest {
  @TempDir lateinit var folder: File

  @Test
  fun `書き込みに失敗しても前の車両データを残す`() {
    val file = File(folder, "car_body.schem").apply { writeText("before") }

    assertFailsWith<IOException> {
      BuilderSchematic.replaceFile(file) {
        it.write("half".toByteArray())
        throw IOException("disk full")
      }
    }

    assertEquals("before", file.readText())
    assertEquals(listOf(file), folder.listFiles()?.toList())
  }

  @Test
  fun `書き終えたら新しい内容に置き換える`() {
    val file = File(folder, "car_body.schem").apply { writeText("before") }

    BuilderSchematic.replaceFile(file) { it.write("after".toByteArray()) }

    assertEquals("after", file.readText())
    assertEquals(listOf(file), folder.listFiles()?.toList())
  }
}
