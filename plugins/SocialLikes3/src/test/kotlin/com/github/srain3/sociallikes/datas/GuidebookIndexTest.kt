package com.github.srain3.sociallikes.datas

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.exposed.v1.jdbc.Database

class GuidebookIndexTest {
  @Test
  fun publishedBooksFollowEditsInIdAndPositionOrder() {
    val path = Files.createTempFile("guides", ".db")
    val url = "jdbc:sqlite:$path"
    val reader = Executors.newSingleThreadExecutor()
    val writer = Executors.newSingleThreadExecutor()
    val original = mutableMapOf<java.lang.reflect.Field, Any?>()
    fun replace(name: String, value: Any) {
      val field = SLDatabase::class.java.getDeclaredField(name).apply { isAccessible = true }
      original[field] = field.get(null)
      field.set(null, value)
    }
    try {
      replace("database", Database.connect(url, driver = "org.sqlite.JDBC"))
      replace("initLatch", CountDownLatch(0))
      replace("readExecutor", reader)
      replace("writeExecutor", writer)
      java.sql.DriverManager.getConnection(url).use { conn ->
        conn.createStatement().use { s ->
          s.execute(
              "CREATE TABLE guidebooks(id INTEGER PRIMARY KEY,type TEXT,creator_uuid TEXT,title TEXT,description TEXT,published INTEGER,created_at INTEGER,edited_since_announce INTEGER)"
          )
          s.execute(
              "CREATE TABLE guidebook_entries(guidebook_id INTEGER,build_id INTEGER,position INTEGER)"
          )
          for (id in 1..4) {
            s.execute(
                "INSERT INTO guidebooks VALUES ($id,'OFFICIAL','00000000-0000-0000-0000-000000000001','book$id','',1,0,0)"
            )
            for (i in 1..20) s.execute("INSERT INTO guidebook_entries VALUES ($id,$i,$i)")
          }
        }
        conn.createStatement().use { s ->
          s.execute("INSERT INTO guidebooks VALUES (9,'OFFICIAL','broken','bad','',1,0,0)")
          s.execute("INSERT INTO guidebook_entries VALUES (9,2,1)")
        }
        val warnings = mutableListOf<String>()
        replace("guideIndex", SLDatabase.loadGuideIndex(conn, warnings::add))
        assertEquals(1, warnings.size)
      }
      fun books() = SLDatabase.publishedGuidesForLike(2).map { it.book.title to it.ids }
      assertEquals((1..4).map { "book$it" to (1..20).toList() }, books())
      check(SLDatabase.setGuidebookPublishedBlocking(1, false))
      check(SLDatabase.setGuidebookPublishedBlocking(1, true))
      check(SLDatabase.addGuidebookEntryBlocking(1, 21, 30))
      assertEquals(listOf(1, 2, 3, 4), SLDatabase.publishedGuidesForLike(2).map { it.book.id })
      assertEquals(1, SLDatabase.publishedGuidesForLike(21).single().book.id)
      check(SLDatabase.setGuidebookPublishedBlocking(2, false))
      check(SLDatabase.deleteGuidebookBlocking(3))
      check(SLDatabase.removeGuidebookEntryBlocking(1, 2))
      check(SLDatabase.setGuidebookTitleBlocking(4, "new"))
      check(SLDatabase.moveGuidebookEntryBlocking(4, 2, -1))
      assertEquals(listOf("new" to (listOf(2, 1) + (3..20))), books())
    } finally {
      reader.shutdownNow()
      writer.shutdownNow()
      original.forEach { (field, value) -> field.set(null, value) }
      Files.deleteIfExists(path)
    }
  }
}
