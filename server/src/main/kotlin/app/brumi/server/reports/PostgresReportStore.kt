package app.brumi.server.reports

import app.brumi.server.BBox
import app.brumi.server.LatLon
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import javax.sql.DataSource

/** Reports in PostgreSQL with PostGIS. The schema comes from the Flyway migrations in `db/migration`. */
class PostgresReportStore(private val db: DataSource) : ReportStore {
    private fun <T> sql(block: (Connection) -> T): T = db.connection.use(block)

    private fun Connection.exec(query: String, vararg args: Any?): Int =
        prepareStatement(query).use { s ->
            s.bind(args)
            s.executeUpdate()
        }

    private fun <T> Connection.list(query: String, vararg args: Any?, row: (ResultSet) -> T): List<T> =
        prepareStatement(query).use { s ->
            s.bind(args)
            s.executeQuery().use { rs -> buildList { while (rs.next()) add(row(rs)) } }
        }

    private fun PreparedStatement.bind(args: Array<out Any?>) {
        args.forEachIndexed { i, a ->
            when (a) {
                null -> setNull(i + 1, Types.NULL)
                is Long -> setTimestamp(i + 1, Timestamp(a))
                else -> setObject(i + 1, a)
            }
        }
    }

    private val columns =
        "id, type, subtype, ST_Y(geom::geometry) AS lat, ST_X(geom::geometry) AS lon, heading, created_at, " +
            "expires_at, confirmations, denials, device_key, source"

    private fun report(rs: ResultSet) =
        StoredReport(
            id = rs.getString("id"),
            kind = ReportKind.fromKey(rs.getString("type")) ?: ReportKind.HAZARD,
            subtype = rs.getString("subtype"),
            position = LatLon(rs.getDouble("lat"), rs.getDouble("lon")),
            heading = rs.getDouble("heading").takeUnless { rs.wasNull() },
            createdAt = rs.getTimestamp("created_at").time,
            expiresAt = rs.getTimestamp("expires_at").time,
            confirmations = rs.getInt("confirmations"),
            denials = rs.getInt("denials"),
            deviceKey = rs.getString("device_key"),
            source = rs.getString("source"),
        )

    override fun insert(report: StoredReport) {
        sql {
            it.exec(
                "INSERT INTO reports (id, type, subtype, geom, heading, created_at, expires_at, confirmations, denials, " +
                    "device_key, source) VALUES (?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, ?, ?, ?, ?, ?, ?)",
                report.id,
                report.kind.key,
                report.subtype,
                report.position.lon,
                report.position.lat,
                report.heading,
                report.createdAt,
                report.expiresAt,
                report.confirmations,
                report.denials,
                report.deviceKey,
                report.source,
            )
        }
    }

    override fun get(id: String): StoredReport? = sql { it.list("SELECT $columns FROM reports WHERE id = ?", id, row = ::report).firstOrNull() }

    override fun update(report: StoredReport) {
        sql {
            it.exec(
                "UPDATE reports SET subtype = ?, confirmations = ?, denials = ?, expires_at = ? WHERE id = ?",
                report.subtype,
                report.confirmations,
                report.denials,
                report.expiresAt,
                report.id,
            )
        }
    }

    override fun delete(id: String) {
        sql { it.exec("DELETE FROM reports WHERE id = ?", id) }
    }

    override fun active(box: BBox, now: Long): List<StoredReport> =
        sql {
            it.list(
                "SELECT $columns FROM reports WHERE expires_at > ? AND " +
                    "ST_Intersects(geom, ST_MakeEnvelope(?, ?, ?, ?, 4326)::geography)",
                now,
                box.minLon,
                box.minLat,
                box.maxLon,
                box.maxLat,
                row = ::report,
            )
        }

    override fun all(limit: Int): List<StoredReport> =
        sql { it.list("SELECT $columns FROM reports ORDER BY created_at DESC LIMIT ?", limit, row = ::report) }

    override fun purge(now: Long, graceMillis: Long): Int = sql { it.exec("DELETE FROM reports WHERE expires_at < ?", now - graceMillis) }

    override fun countByDeviceSince(deviceKey: String, since: Long): Int =
        sql { it.list("SELECT count(*) FROM reports WHERE device_key = ? AND created_at >= ?", deviceKey, since) { rs -> rs.getInt(1) } }
            .first()

    override fun vote(reportId: String, deviceKey: String): Boolean =
        sql {
            it.exec(
                "INSERT INTO report_votes (report_id, device_key) VALUES (?, ?) ON CONFLICT DO NOTHING",
                reportId,
                deviceKey,
            ) == 1
        }

    override fun trust(deviceKey: String): Int =
        sql { it.list("SELECT score FROM device_trust WHERE device_key = ?", deviceKey) { rs -> rs.getInt(1) } }.firstOrNull() ?: 0

    override fun adjustTrust(deviceKey: String, delta: Int) {
        sql {
            it.exec(
                "INSERT INTO device_trust (device_key, score) VALUES (?, ?) " +
                    "ON CONFLICT (device_key) DO UPDATE SET score = device_trust.score + EXCLUDED.score, updated_at = now()",
                deviceKey,
                delta,
            )
        }
    }

    override fun replaceCameras(source: String, cameras: List<SpeedCamera>) {
        sql { c ->
            c.autoCommit = false
            try {
                c.exec("DELETE FROM speed_cameras WHERE source = ?", source)
                c
                    .prepareStatement(
                        "INSERT INTO speed_cameras (id, geom, heading, limit_kmh, kind, source, end_geom) " +
                            "VALUES (?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, ?, ?, ?, " +
                            "CASE WHEN ?::float8 IS NULL THEN NULL ELSE ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography END) " +
                            "ON CONFLICT (id) DO NOTHING",
                    ).use { s ->
                        cameras.forEach { cam ->
                            s.bind(
                                arrayOf<Any?>(
                                    cam.id,
                                    cam.position.lon,
                                    cam.position.lat,
                                    cam.heading,
                                    cam.limitKmh,
                                    cam.kind,
                                    cam.source,
                                    cam.end?.lon,
                                    cam.end?.lon,
                                    cam.end?.lat,
                                ),
                            )
                            s.addBatch()
                        }
                        s.executeBatch()
                    }
                c.commit()
            } catch (e: Exception) {
                c.rollback()
                throw e
            } finally {
                c.autoCommit = true
            }
        }
    }

    override fun cameras(box: BBox): List<SpeedCamera> =
        sql {
            it.list(
                "SELECT id, ST_Y(geom::geometry) AS lat, ST_X(geom::geometry) AS lon, heading, limit_kmh, kind, source, " +
                    "ST_Y(end_geom::geometry) AS end_lat, ST_X(end_geom::geometry) AS end_lon " +
                    "FROM speed_cameras WHERE ST_Intersects(geom, ST_MakeEnvelope(?, ?, ?, ?, 4326)::geography)",
                box.minLon,
                box.minLat,
                box.maxLon,
                box.maxLat,
            ) { rs ->
                SpeedCamera(
                    id = rs.getString("id"),
                    position = LatLon(rs.getDouble("lat"), rs.getDouble("lon")),
                    heading = rs.getDouble("heading").takeUnless { rs.wasNull() },
                    limitKmh = rs.getInt("limit_kmh").takeUnless { rs.wasNull() },
                    kind = rs.getString("kind"),
                    source = rs.getString("source"),
                    end =
                        rs.getDouble("end_lat").takeUnless { rs.wasNull() }?.let { lat ->
                            LatLon(lat, rs.getDouble("end_lon"))
                        },
                )
            }
        }
}
