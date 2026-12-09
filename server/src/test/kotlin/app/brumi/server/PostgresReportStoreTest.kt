package app.brumi.server

import app.brumi.server.reports.ReportStore
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.testcontainers.DockerClientFactory
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * Runs all report rules against PostgreSQL with PostGIS. Needs Docker; skipped when it is not running
 * (CI has it).
 */
class PostgresReportStoreTest : ReportServiceTest() {
    override fun store(): ReportStore {
        assumeTrue(docker, "Docker is not running")
        val store = shared
        truncate(container)
        return store
    }

    private fun truncate(db: PostgreSQLContainer<*>) {
        java.sql.DriverManager.getConnection(db.jdbcUrl, db.username, db.password).use {
            it.createStatement().execute("TRUNCATE reports, report_votes, device_trust, speed_cameras")
        }
    }

    companion object {
        private val docker by lazy { runCatching { DockerClientFactory.instance().isDockerAvailable }.getOrDefault(false) }
        private val container by lazy {
            PostgreSQLContainer(DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres")).also { it.start() }
        }

        /** One pool for all tests; each test starts with empty tables. */
        private val shared by lazy {
            postgresStore(ServerConfig(databaseUrl = container.jdbcUrl, databaseUser = container.username, databasePassword = container.password))
        }
    }
}
