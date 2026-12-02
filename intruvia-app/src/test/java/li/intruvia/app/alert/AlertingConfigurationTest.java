// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.Assert.*;

public class AlertingConfigurationTest {
	@Test
	public void missingConfigurationDisablesAlerting() throws Exception {
		Path directory = directory();
		try {
			var configuration = AlertingConfiguration.load(directory.resolve("alerts.properties"));
			assertFalse(configuration.enabled());
			assertFalse(configuration.pushEnabled());
			assertFalse(configuration.summaryEnabled());
			assertEquals(24, configuration.summaryIntervalHours());
		} finally {
			Files.deleteIfExists(directory);
		}
	}

	@Test
	public void validatesBothModesAndIntervalBoundaries() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		try {
			write(file, "endpoint=https://gotify.example.org/message\n"
					+ "authentication.header.name=X-Gotify-Key\n"
					+ "authentication.header.value=app-token\n"
					+ "push.enabled=true\nsummary.enabled=true\nsummary.intervalHours=1\npollIntervalSeconds=1\n");
			var minimum = AlertingConfiguration.load(file);
			assertTrue(minimum.pushEnabled());
			assertTrue(minimum.summaryEnabled());
			assertEquals(1, minimum.summaryIntervalHours());
			assertEquals("X-Gotify-Key", minimum.authenticationHeaderName());
			assertFalse(minimum.toString().contains("app-token"));
			assertFalse(minimum.toString().contains("gotify.example.org"));

			write(file,
					"endpoint=https://gotify.example.org/message\nsummary.enabled=true\nsummary.intervalHours=720\n");
			assertEquals(720, AlertingConfiguration.load(file).summaryIntervalHours());
		} finally {
			cleanup(directory, file);
		}
	}

	@Test
	public void rejectsInvalidEndpointIntervalsAndAuthenticationHeaders() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		try {
			for (String invalid : new String[]{"push.enabled=true\n",
					"endpoint=ftp://gotify.example.org/message\npush.enabled=true\n",
					"endpoint=https://user:pass@gotify.example.org/message\npush.enabled=true\n",
					"endpoint=https://gotify.example.org/message#token\npush.enabled=true\n",
					"endpoint=https://gotify.example.org/message\nsummary.enabled=true\nsummary.intervalHours=0\n",
					"endpoint=https://gotify.example.org/message\nsummary.enabled=true\nsummary.intervalHours=721\n",
					"endpoint=https://gotify.example.org/message\npush.enabled=true\nauthentication.header.name=X-Key\n",
					"endpoint=https://gotify.example.org/message\npush.enabled=true\nauthentication.header.name=Host\n"
							+ "authentication.header.value=secret\n",
					"endpoint=https://gotify.example.org/message\npush.enabled=true\nauthentication.header.name=X-Key\n"
							+ "authentication.header.value=token\\nInjected: yes\n",
					"endpoint=https://gotify.example.org/message\npush.enabled=true\npush.priority=11\n"}) {
				write(file, invalid);
				assertThrows(IllegalArgumentException.class, () -> AlertingConfiguration.load(file));
			}
		} finally {
			cleanup(directory, file);
		}
	}

	@Test
	public void rejectsConfigurationWithGroupReadablePermissions() throws Exception {
		Path directory = directory();
		Path file = directory.resolve("alerts.properties");
		try {
			Files.writeString(file, "push.enabled=false\n");
			Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r-----"));
			assertThrows(IOException.class, () -> AlertingConfiguration.load(file));
		} finally {
			cleanup(directory, file);
		}
	}

	private static Path directory() throws IOException {
		Path path = Files.createTempDirectory(Path.of("target"), "alert-config-");
		Files.setPosixFilePermissions(path, AlertFiles.DIRECTORY_PERMISSIONS);
		return path;
	}

	private static void write(Path path, String content) throws IOException {
		Files.writeString(path, content);
		Files.setPosixFilePermissions(path, AlertFiles.FILE_PERMISSIONS);
	}

	private static void cleanup(Path directory, Path file) throws IOException {
		Files.deleteIfExists(file);
		Files.deleteIfExists(directory);
	}
}
