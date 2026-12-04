// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import com.sun.net.httpserver.HttpServer;
import li.intruvia.rest.session.AlertingSettingsService;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class AlertingSettingsManagerTest {
	@Test
	public void savesMultipleProtectedEndpointsAndPreservesOrClearsSecretsIndependently() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		var manager = manager(file);
		try {
			var first = manager.create(
					update("https://gotify.example.org/message", "X-Gotify-Key", "private-token", false));
			var second = manager.create(
					update("https://other.example.org/notify", "Authorization", "other-secret", false));
			Path firstFile = directory.resolve("alerts.d").resolve(first.id() + ".properties");
			Path secondFile = directory.resolve("alerts.d").resolve(second.id() + ".properties");
			assertEquals(2, manager.snapshots().size());
			assertTrue(first.authenticationConfigured());
			assertFalse(first.toString().contains("private-token"));
			assertEquals(AlertFiles.FILE_PERMISSIONS, Files.getPosixFilePermissions(firstFile));
			assertEquals("private-token", properties(firstFile).getProperty("authentication.header.value"));

			var preserved = manager.update(first.id(),
					update("https://gotify.example.org/message", "X-Gotify-Key", "", false));
			assertTrue(preserved.authenticationConfigured());
			assertEquals("private-token", properties(firstFile).getProperty("authentication.header.value"));

			var cleared = manager.update(first.id(), update("https://gotify.example.org/message", "", "", true));
			assertFalse(cleared.authenticationConfigured());
			assertNull(properties(firstFile).getProperty("authentication.header.value"));
			assertEquals("other-secret", properties(secondFile).getProperty("authentication.header.value"));
			manager.delete(second.id());
			assertEquals(List.of(first.id()),
					manager.snapshots().stream().map(AlertingSettingsService.Snapshot::id).toList());
		} finally {
			manager.close();
			deleteTree(directory);
		}
	}

	@Test
	public void loadsExistingLegacyEndpointAndAdditionalEndpointsAfterRestart() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		write(file, "endpoint=https://legacy.example.org/message\npush.enabled=false\nsummary.enabled=false\n");
		byte[] legacyBytes = Files.readAllBytes(file);
		String additionalId;
		var manager = new AlertingSettingsManager(file, directory.resolve("alerts.state"), null,
				AlertingConfiguration.load(file), Clock.systemUTC());
		try {
			manager.start();
			assertEquals("legacy", manager.snapshots().getFirst().id());
			additionalId = manager.create(update("https://additional.example.org/message", "", "", false)).id();
			assertArrayEquals(legacyBytes, Files.readAllBytes(file));
		} finally {
			manager.close();
		}
		var restarted = new AlertingSettingsManager(file, directory.resolve("alerts.state"), null,
				AlertingConfiguration.load(file), Clock.systemUTC());
		try {
			restarted.start();
			assertEquals(List.of("legacy", additionalId),
					restarted.snapshots().stream().map(AlertingSettingsService.Snapshot::id).toList());
		} finally {
			restarted.close();
			deleteTree(directory);
		}
	}

	@Test
	public void invalidUpdateKeepsConfigurationAndEndpointListUnchanged() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		var manager = manager(file);
		try {
			var endpoint = manager.create(update("https://gotify.example.org/message", "", "", false));
			Path savedFile = directory.resolve("alerts.d").resolve(endpoint.id() + ".properties");
			byte[] saved = Files.readAllBytes(savedFile);
			var snapshot = manager.snapshots();
			assertThrows(IllegalArgumentException.class,
					() -> manager.update(endpoint.id(), update("file:///tmp/invalid", "", "", false)));
			assertEquals(snapshot, manager.snapshots());
			assertArrayEquals(saved, Files.readAllBytes(savedFile));
			Path temporary = savedFile.resolveSibling(savedFile.getFileName() + ".new");
			Files.createSymbolicLink(temporary, savedFile);
			assertThrows(java.io.IOException.class,
					() -> manager.update(endpoint.id(), update("https://changed.example.org/message", "", "", false)));
			assertEquals(snapshot, manager.snapshots());
			assertArrayEquals(saved, Files.readAllBytes(savedFile));
			assertThrows(IllegalArgumentException.class, () -> manager.update(endpoint.id(),
					new AlertingSettingsService.Update("", true, "Event", 5, false, "Summary", 5, 24, 5, "", "",
							false)));
			assertArrayEquals(saved, Files.readAllBytes(savedFile));
		} finally {
			manager.close();
			deleteTree(directory);
		}
	}

	@Test
	public void testNotificationUsesProposedAuthenticationWithoutPersistingEndpoint() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		try {
			var body = new AtomicReference<String>();
			var token = new AtomicReference<String>();
			server.createContext("/ok", exchange -> {
				body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				token.set(exchange.getRequestHeaders().getFirst("X-Gotify-Key"));
				exchange.sendResponseHeaders(204, -1);
				exchange.close();
			});
			server.start();
			var manager = manager(file);
			try {
				String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/ok";
				var result = manager.test(null, update(endpoint, "X-Gotify-Key", "test-token", false));
				assertTrue(result.delivered());
				assertEquals("Test notification delivered successfully.", result.message());
				assertEquals("test-token", token.get());
				assertTrue(body.get().contains("Intruvia test notification"));
				assertTrue(manager.snapshots().isEmpty());
				assertFalse(Files.exists(directory.resolve("alerts.d")));
				assertFalse(Files.exists(directory.resolve("alerts.state")));
			} finally {
				manager.close();
			}
		} finally {
			server.stop(0);
			deleteTree(directory);
		}
	}

	private static AlertingSettingsManager manager(Path file) {
		return new AlertingSettingsManager(file, file.resolveSibling("alerts.state"), null,
				AlertingConfiguration.fromProperties(new Properties()), Clock.systemUTC());
	}

	private static AlertingSettingsService.Update update(String endpoint, String header, String secret, boolean clear) {
		return new AlertingSettingsService.Update(endpoint, false, "Intruvia event", 5, false, "Intruvia summary", 5,
				24, 5, header, secret, clear);
	}

	private static Properties properties(Path file) throws Exception {
		var properties = new Properties();
		try (var input = Files.newInputStream(file)) {
			properties.load(input);
		}
		return properties;
	}

	private static void write(Path file, String content) throws Exception {
		Files.writeString(file, content);
		Files.setPosixFilePermissions(file, AlertFiles.FILE_PERMISSIONS);
	}

	private static void deleteTree(Path directory) throws Exception {
		if (Files.exists(directory.resolve("alerts.d"))) {
			try (var files = Files.list(directory.resolve("alerts.d"))) {
				for (Path file : files.toList())
					Files.deleteIfExists(file);
			}
			Files.deleteIfExists(directory.resolve("alerts.d"));
		}
		Files.deleteIfExists(directory.resolve("alerts.state"));
		Files.deleteIfExists(directory.resolve("alerts-legacy.state"));
		Files.deleteIfExists(directory.resolve("alerts.properties.new"));
		Files.deleteIfExists(directory.resolve("alerts.properties"));
		Files.deleteIfExists(directory);
	}

	private static Path directory() throws Exception {
		Path path = Files.createTempDirectory(Path.of("target"), "alert-settings-");
		Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwx------"));
		return path;
	}
}
