// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class Fail2banSetupResourceTest {
	private static final String ASSET = "/li/intruvia/rest/ingest/fail2ban/setup.sh";

	@Test
	public void servesOnlyThePackagedCredentialFreeLauncher() throws Exception {
		byte[] expected = Files.readAllBytes(Path.of("../integrations/fail2ban/setup.sh"));
		try (InputStream input = getClass().getResourceAsStream(ASSET)) {
			assertNotNull(input);
			assertArrayEquals(expected, input.readAllBytes());
		}
		try (var response = new Fail2banSetupResource().download()) {
			assertEquals(200, response.getStatus());
			assertEquals("no-store", response.getHeaderString("Cache-Control"));
			assertEquals("nosniff", response.getHeaderString("X-Content-Type-Options"));
			assertTrue(response.getHeaderString("Content-Type").startsWith("text/x-shellscript"));
			String body = new String((byte[]) response.getEntity(), StandardCharsets.UTF_8);
			assertTrue(body.startsWith("#!/usr/bin/env bash"));
			assertFalse(body.contains("__INTRUVIA_"));
			assertFalse(body.contains("synthetic-secret"));
		}
	}

	@Test
	public void missingEmptyAndUnreadableLauncherFailClosed() {
		try (var response = new Fail2banSetupResource(() -> null).download()) {
			assertEquals(503, response.getStatus());
		}
		try (var response = new Fail2banSetupResource(Fail2banSetupResourceTest::emptyStream).download()) {
			assertEquals(503, response.getStatus());
		}
		try (var response = new Fail2banSetupResource(Fail2banSetupResourceTest::brokenStream).download()) {
			assertEquals(503, response.getStatus());
			assertFalse(response.getEntity().toString().contains("sensitive"));
		}
	}

	private static InputStream brokenStream() {
		return new InputStream() {
			@Override
			public int read() throws IOException {
				throw new IOException("sensitive");
			}
		};
	}

	private static InputStream emptyStream() {
		return new ByteArrayInputStream(new byte[0]);
	}
}