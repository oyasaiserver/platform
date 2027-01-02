package io.oyasai.oyasaiAdminTools.worldborder

import io.oyasai.oyasaiAdminTools.storage.AdminDb
import java.sql.Connection
import java.util.UUID

internal data class BorderExpansion(
    val world: String,
    val payer: UUID,
    val actor: UUID,
    val points: Long,
    val before: WorldBorderData,
    val id: UUID = UUID.randomUUID(),
) {
  init {
    require(points > 0 && points % 100 == 0L)
  }

  val increase = points / 100 * 50
  val after =
      before.copy(
          radiusX = Math.toIntExact(before.radiusX + increase),
          radiusZ = Math.toIntExact(before.radiusZ + increase),
      )

  init {
    require(after.radiusX > 0 && after.radiusZ > 0)
  }
}

/** Only CHECK_PAYMENT and PAID can be resumed. Neither state permits a second withdrawal. */
internal class BorderExpansionStore(private val db: AdminDb) {
  init {
    db.ensureFeature(
        "expansion",
        1,
        listOf(
            """CREATE TABLE expansion_orders(
                id TEXT PRIMARY KEY, world TEXT NOT NULL, payer TEXT NOT NULL, actor TEXT NOT NULL,
                points INTEGER NOT NULL, created_at INTEGER NOT NULL,
                x REAL NOT NULL, z REAL NOT NULL, radius_x INTEGER NOT NULL, radius_z INTEGER NOT NULL,
                shape_round INTEGER, state TEXT NOT NULL
                CHECK(state IN ('CHECK_PAYMENT','PAID','APPLIED','REJECTED')))"""
        ),
    )
    db.writeFeature { conn ->
      conn.createStatement().use {
        it.execute(
            """CREATE UNIQUE INDEX IF NOT EXISTS expansion_pending ON expansion_orders(world)
               WHERE state IN ('CHECK_PAYMENT','PAID')"""
        )
      }
    }
  }

  fun pending(): List<Pair<BorderExpansion, Boolean>> = db.readFeature { conn ->
    conn.createStatement().use { st ->
      st.executeQuery("SELECT * FROM expansion_orders WHERE state IN ('CHECK_PAYMENT','PAID')")
          .use { row ->
            buildList {
              while (row.next()) {
                val before =
                    WorldBorderData(
                        row.getDouble("x"),
                        row.getDouble("z"),
                        row.getInt("radius_x"),
                        row.getInt("radius_z"),
                        row.getInt("shape_round").let { if (row.wasNull()) null else it != 0 },
                    )
                val order =
                    BorderExpansion(
                        row.getString("world"),
                        UUID.fromString(row.getString("payer")),
                        UUID.fromString(row.getString("actor")),
                        row.getLong("points"),
                        before,
                        UUID.fromString(row.getString("id")),
                    )
                add(order to (row.getString("state") == "PAID"))
              }
            }
          }
    }
  }

  /** Snapshot only a border which actually survived any earlier queued /wb edits. */
  fun prepare(order: BorderExpansion) = db.writeFeatureAsync { conn ->
    check(matches(conn, order.world, order.before)) { "Border differs from storage" }
    conn
        .prepareStatement(
            """INSERT INTO expansion_orders(id,world,payer,actor,points,created_at,x,z,radius_x,radius_z,shape_round,state)
           SELECT ?,?,?,?,?,?,x,z,radius_x,radius_z,shape_round,'CHECK_PAYMENT'
           FROM worldborder_borders WHERE world=?"""
        )
        .use {
          it.setString(1, order.id.toString())
          it.setString(2, order.world)
          it.setString(3, order.payer.toString())
          it.setString(4, order.actor.toString())
          it.setLong(5, order.points)
          it.setLong(6, System.currentTimeMillis())
          it.setString(7, order.world)
          check(it.executeUpdate() == 1)
        }
  }

  fun payment(order: BorderExpansion, paid: Boolean) = db.writeFeatureAsync { conn ->
    transition(conn, order, "CHECK_PAYMENT", if (paid) "PAID" else "REJECTED")
  }

  /** The absolute radii and final state commit together, or both roll back to PAID. */
  fun applyPaid(order: BorderExpansion) = db.writeFeatureAsync { conn ->
    transition(conn, order, "PAID", "APPLIED")
    check(matches(conn, order.world, order.before)) { "Original border no longer matches" }
    conn
        .prepareStatement("UPDATE worldborder_borders SET radius_x=?, radius_z=? WHERE world=?")
        .use {
          it.setInt(1, order.after.radiusX)
          it.setInt(2, order.after.radiusZ)
          it.setString(3, order.world)
          check(it.executeUpdate() == 1)
        }
    check(matches(conn, order.world, order.after)) { "Unexpected saved border" }
  }

  private fun transition(conn: Connection, order: BorderExpansion, from: String, to: String) {
    conn
        .prepareStatement("UPDATE expansion_orders SET state=? WHERE id=? AND world=? AND state=?")
        .use {
          it.setString(1, to)
          it.setString(2, order.id.toString())
          it.setString(3, order.world)
          it.setString(4, from)
          check(it.executeUpdate() == 1) { "Expected $from for expansion ${order.id}" }
        }
  }

  private fun matches(conn: Connection, world: String, data: WorldBorderData): Boolean =
      conn
          .prepareStatement(
              """SELECT 1 FROM worldborder_borders
             WHERE world=? AND x=? AND z=? AND radius_x=? AND radius_z=? AND shape_round IS ?"""
          )
          .use {
            it.setString(1, world)
            it.setDouble(2, data.x)
            it.setDouble(3, data.z)
            it.setInt(4, data.radiusX)
            it.setInt(5, data.radiusZ)
            it.setObject(6, data.shapeRound?.let { round -> if (round) 1 else 0 })
            it.executeQuery().use { rows -> rows.next() }
          }
}
