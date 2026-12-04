// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

/**
 * SQL is used only to provision/drop a unique test database, never for application persistence.
 */
final class DatabaseFixture implements AutoCloseable {
	final Path runtime;
	final String url;
	private final String database = "intruvia_test_" + UUID.randomUUID().toString().replace("-", "");
	private final String adminUrl = required("INTRUVIA_TEST_DB_URL");
	private final String username = required("INTRUVIA_TEST_DB_USERNAME");
	private final String password = required("INTRUVIA_TEST_DB_PASSWORD");

	DatabaseFixture() throws Exception {
		if (!this.adminUrl.matches("jdbc:postgresql://[^/?]+/[^/?]+"))
			throw new IllegalArgumentException("Test DB URL must be a simple PostgreSQL URL without query parameters");
		this.url = this.adminUrl.substring(0, this.adminUrl.lastIndexOf('/') + 1) + this.database;
		this.runtime = Files.createTempDirectory(Path.of("target"), "database-runtime-").toAbsolutePath();
		Files.createDirectories(this.runtime.resolve("config"));
		Files.createDirectories(this.runtime.resolve("data"));
		String config = Files
				.readString(Path.of("src/main/runtime/config/StrolchConfiguration.xml"))
				.replace("<db.useEnv>true</db.useEnv>",
						"<db.useEnv>false</db.useEnv>"
								+ "<db.url>"
								+ xml(this.url)
								+ "</db.url><db.username>"
								+ xml(this.username)
								+ "</db.username><db.password>"
								+ xml(this.password)
								+ "</db.password>"
								+ "<db.pool.maximumPoolSize>2</db.pool.maximumPoolSize>")
				.replace("<allowSchemaCreation>false", "<allowSchemaCreation>true")
				// Never read or update an operator's database from the runtime template during tests.
				.replaceAll("<databasePath>[^<]*</databasePath>",
						"<databasePath>" + xml(this.runtime.resolve("missing.mmdb").toString()) + "</databasePath>");
		Files.writeString(this.runtime.resolve("config/StrolchConfiguration.xml"), config);
		for (String name : new String[]{"PrivilegeConfig.xml", "PrivilegeRoles.xml", "PrivilegeUsers.xml"})
			Files.copy(Path.of("src/test/resources/privilege", name), this.runtime.resolve("config").resolve(name));
		var privilege = this.runtime.resolve("config/PrivilegeConfig.xml");
		Files.writeString(privilege, Files.readString(privilege).replace("CHANGE-ME", "synthetic-runtime-test-secret"));
		try (Connection connection = admin(); var statement = connection.createStatement()) {
			statement.executeUpdate("CREATE DATABASE " + this.database);
		}
	}

	java.util.Map<String, String> productionEnvironment() throws Exception {
		var path = this.runtime.resolve("config/StrolchConfiguration.xml");
		Files.writeString(path,
				Files.readString(path).replace("<db.useEnv>false</db.useEnv>", "<db.useEnv>true</db.useEnv>"));
		return java.util.Map.of("DB_URL", this.url, "DB_USERNAME", this.username, "DB_PASSWORD", this.password);
	}

	Connection faultConnection() throws SQLException {
		return DriverManager.getConnection(this.url, this.username, this.password);
	}

	void available(boolean available) throws SQLException {
		try (var connection = admin(); var statement = connection.createStatement()) {
			statement.executeUpdate("ALTER DATABASE " + this.database + " ALLOW_CONNECTIONS " + available);
			if (!available)
				statement.execute("SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '"
						+ this.database
						+ "'");
		}
	}

	boolean hasBlockedWrite() throws SQLException {
		try (var connection = admin(); var statement = connection.createStatement(); var rows = statement.executeQuery(
				"SELECT count(*) FROM pg_stat_activity WHERE datname = '"
						+ this.database
						+ "' AND wait_event_type = 'Lock' AND state = 'active'")) {
			rows.next();
			return rows.getInt(1) > 0;
		}
	}

	void rejectRollbackFixture() throws SQLException {
		try (var connection = DriverManager.getConnection(this.url, this.username, this.password);
			 var statement = connection.createStatement()) {
			statement.executeUpdate("ALTER TABLE resources ADD CONSTRAINT fixture_failure CHECK (id <> 'rolled-back')");
		}
	}

	void rejectReceipt(String id) throws SQLException {
		try (var connection = DriverManager.getConnection(this.url, this.username, this.password);
			 var statement = connection.createStatement()) {
			statement.executeUpdate("ALTER TABLE resources ADD CONSTRAINT ingest_failure CHECK (id <> '"
					+ id.replace("'", "''")
					+ "')");
		}
	}

	void allowReceipt() throws SQLException {
		try (var connection = DriverManager.getConnection(this.url, this.username, this.password);
			 var statement = connection.createStatement()) {
			statement.executeUpdate("ALTER TABLE resources DROP CONSTRAINT ingest_failure");
		}
	}

	private static String xml(String value) {
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static String required(String key) {
		String value = System.getenv(key);
		if (value == null || value.isBlank())
			throw new IllegalStateException("Missing " + key + "; run scripts/verify-postgresql.sh");
		return value;
	}

	private Connection admin() throws SQLException {
		if (!org.postgresql.Driver.isRegistered())
			org.postgresql.Driver.register();
		return DriverManager.getConnection(this.adminUrl, this.username, this.password);
	}

	@Override
	public void close() throws Exception {
		try (Connection connection = admin(); var statement = connection.createStatement()) {
			statement.executeUpdate("DROP DATABASE " + this.database + " WITH (FORCE)");
		}
		// Do not leave even test credentials in the retained runtime artifacts.
		Files.deleteIfExists(this.runtime.resolve("config/StrolchConfiguration.xml"));
	}
}
