// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import li.intruvia.core.ingest.Fail2banEvent;
import li.intruvia.core.model.EventStreamState;
import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class AlertingIT {
	@Test(timeout = 60000)
	public void endpointsCanBeTestedManagedAndDeliveredIndependently() throws Exception {
		try (var database = ViewerSessionIT.database("https://intruvia.example.org")) {
			ViewerSessionIT.addAdministrator(database);
			var receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			var testBody = new AtomicReference<String>();
			var testAuthentication = new AtomicReference<String>();
			var firstBody = new AtomicReference<String>();
			var firstAuthentication = new AtomicReference<String>();
			var secondBody = new AtomicReference<String>();
			var secondAuthentication = new AtomicReference<String>();
			var firstDeliveries = new AtomicInteger();
			var secondDeliveries = new AtomicInteger();
			var firstDelivered = new CountDownLatch(1);
			var secondFirstEventDelivered = new CountDownLatch(1);
			var secondSecondEventDelivered = new CountDownLatch(1);
			var secondRestartEventDelivered = new CountDownLatch(1);
			receiver.createContext("/test", exchange -> {
				testBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				testAuthentication.set(exchange.getRequestHeaders().getFirst("X-Gotify-Key"));
				exchange.sendResponseHeaders(201, -1);
				exchange.close();
			});
			receiver.createContext("/reject", exchange -> {
				exchange.getRequestBody().readAllBytes();
				exchange.sendResponseHeaders(401, -1);
				exchange.close();
			});
			receiver.createContext("/one", exchange -> {
				firstBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				firstAuthentication.set(exchange.getRequestHeaders().getFirst("X-Gotify-Key"));
				firstDeliveries.incrementAndGet();
				exchange.sendResponseHeaders(201, -1);
				exchange.close();
				firstDelivered.countDown();
			});
			receiver.createContext("/two", exchange -> {
				secondBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				secondAuthentication.set(exchange.getRequestHeaders().getFirst("Authorization"));
				int count = secondDeliveries.incrementAndGet();
				exchange.sendResponseHeaders(201, -1);
				exchange.close();
				if (count == 1)
					secondFirstEventDelivered.countDown();
				if (count == 2)
					secondSecondEventDelivered.countDown();
				if (count == 3)
					secondRestartEventDelivered.countDown();
			});
			var configDirectory = database.runtime.resolve("config");
			var dataDirectory = database.runtime.resolve("data");
			Files.setPosixFilePermissions(configDirectory, PosixFilePermissions.fromString("rwx------"));
			Files.setPosixFilePermissions(dataDirectory, PosixFilePermissions.fromString("rwx------"));
			receiver.start();
			String firstId;
			String secondId;

			try {
				try (var client = java.net.http.HttpClient.newHttpClient();
				     var app = new IntruviaApplication(database.runtime, 0)) {
					app.start();
					ViewerSessionIT.check(
							ViewerSessionIT.adminSend(client, app, "GET", "/admin/alerts", "", java.util.Map.of()),
							401);
					String viewerCookie = ViewerSessionIT.cookie(ViewerSessionIT.check(
							ViewerSessionIT.send(client, app, "POST",
									"{\"username\":\"viewer\",\"password\":\"viewer-test-password\"}",
									ViewerSessionIT.headers()), 200));
					ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "GET", "/admin/alerts", "",
							ViewerSessionIT.headers("Cookie", viewerCookie)), 403);
					String adminCookie = ViewerSessionIT.cookie(ViewerSessionIT.check(
							ViewerSessionIT.send(client, app, "POST",
									"{\"username\":\"admin\",\"password\":\"admin-test-password\"}",
									ViewerSessionIT.headers()), 200));
					String base = "http://127.0.0.1:" + receiver.getAddress().getPort();
					String testEndpoint = base + "/test";
					String firstEndpoint = base + "/one";
					String secondEndpoint = base + "/two";
					String firstSettings = settings(firstEndpoint, "X-Gotify-Key", "first-token", true);
					String secondSettings = settings(secondEndpoint, "Authorization", "Bearer second-token", true);
					var headers = ViewerSessionIT.headers("Cookie", adminCookie);

					var test = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts/test",
											settings(testEndpoint, "X-Gotify-Key", "test-token", false), headers), 200)
									.body())
							.getAsJsonObject();
					assertTrue(test.get("delivered").getAsBoolean());
					assertEquals("test-token", testAuthentication.get());
					assertTrue(testBody.get().contains("Intruvia test notification"));
					var unsaved = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, app, "GET", "/admin/alerts", "", headers),
											200)
									.body())
							.getAsJsonObject();
					assertEquals(0, unsaved.getAsJsonArray("endpoints").size());

					var rejected = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts/test",
													settings(base + "/reject", "X-Gotify-Key", "secret-token", false), headers),
											200)
									.body())
							.getAsJsonObject();
					assertFalse(rejected.get("delivered").getAsBoolean());
					assertTrue(rejected.get("message").getAsString().contains("authentication header and token"));
					assertFalse(rejected.get("message").getAsString().contains("secret-token"));
					assertFalse(rejected.get("message").getAsString().contains(base));

					var invalid = ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts",
							settings("file:///tmp/not-http", "", "", false), headers), 400);
					String validation = JsonParser
							.parseString(invalid.body())
							.getAsJsonObject()
							.getAsJsonObject("error")
							.get("message")
							.getAsString();
					assertTrue("save failure should explain how to fix the endpoint", validation.contains("HTTP(S)"));
					var invalidBoolean = ViewerSessionIT.check(
							ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts",
									settings(firstEndpoint, "", "", false).replace("\"pushEnabled\":false",
											"\"pushEnabled\":\"maybe\""), headers), 400);
					String booleanValidation = JsonParser
							.parseString(invalidBoolean.body())
							.getAsJsonObject()
							.getAsJsonObject("error")
							.get("message")
							.getAsString();
					assertTrue("invalid checkbox values should explain the expected boolean",
							booleanValidation.contains("pushEnabled must be true or false"));

					var noCsrf = java.util.Map.of("Cookie", adminCookie, "Content-Type", "application/json");
					ViewerSessionIT.check(
							ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts", firstSettings, noCsrf),
							403);
					var first = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts",
											firstSettings, headers), 201)
									.body())
							.getAsJsonObject();
					var second = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, app, "POST", "/admin/alerts",
											secondSettings, headers), 201)
									.body())
							.getAsJsonObject();
					firstId = first.get("id").getAsString();
					secondId = second.get("id").getAsString();
					assertFalse(first.toString().contains("first-token"));
					assertFalse(second.toString().contains("second-token"));
					var list = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, app, "GET", "/admin/alerts", "", headers),
											200)
									.body())
							.getAsJsonObject()
							.getAsJsonArray("endpoints");
					assertEquals(2, list.size());
					assertTrue(list.get(0).getAsJsonObject().get("authenticationConfigured").getAsBoolean());
					assertTrue(list.get(1).getAsJsonObject().get("authenticationConfigured").getAsBoolean());
					assertFalse(list.toString().contains("first-token"));
					assertFalse(list.toString().contains("second-token"));

					seedEvent(app, 1);
					assertTrue("first endpoint did not receive committed event",
							firstDelivered.await(15, TimeUnit.SECONDS));
					assertTrue("second endpoint did not receive committed event",
							secondFirstEventDelivered.await(15, TimeUnit.SECONDS));
					assertEquals("first-token", firstAuthentication.get());
					assertEquals("Bearer second-token", secondAuthentication.get());
					assertTrue(JsonParser
							.parseString(firstBody.get())
							.getAsJsonObject()
							.get("message")
							.getAsString()
							.contains("Security event 1"));
					assertTrue(JsonParser
							.parseString(secondBody.get())
							.getAsJsonObject()
							.get("message")
							.getAsString()
							.contains("Security event 1"));

					ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "PUT", "/admin/alerts/" + firstId,
							settings(firstEndpoint, "", "", false), headers), 200);
					seedEvent(app, 2);
					assertTrue("second endpoint did not continue after first was disabled",
							secondSecondEventDelivered.await(15, TimeUnit.SECONDS));
					assertEquals(1, firstDeliveries.get());
					assertEquals(2, secondDeliveries.get());

					app.close();
					assertTrue("alert worker survived application shutdown", Thread
							.getAllStackTraces()
							.keySet()
							.stream()
							.noneMatch(thread -> thread.isAlive() && thread.getName().equals("intruvia-alerting")));
				}
				try (var client = java.net.http.HttpClient.newHttpClient();
				     var restarted = new IntruviaApplication(database.runtime, 0)) {
					restarted.start();
					String adminCookie = ViewerSessionIT.cookie(ViewerSessionIT.check(
							ViewerSessionIT.send(client, restarted, "POST",
									"{\"username\":\"admin\",\"password\":\"admin-test-password\"}",
									ViewerSessionIT.headers()), 200));
					var headers = ViewerSessionIT.headers("Cookie", adminCookie);
					var settings = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, restarted, "GET", "/admin/alerts", "",
											headers), 200)
									.body())
							.getAsJsonObject()
							.getAsJsonArray("endpoints");
					assertEquals(2, settings.size());
					assertFalse(endpointById(settings, firstId).get("pushEnabled").getAsBoolean());
					assertTrue(endpointById(settings, secondId).get("pushEnabled").getAsBoolean());
					seedEvent(restarted, 3);
					assertTrue("second endpoint did not resume after restart",
							secondRestartEventDelivered.await(15, TimeUnit.SECONDS));
					ViewerSessionIT.check(
							ViewerSessionIT.adminSend(client, restarted, "DELETE", "/admin/alerts/" + secondId, "",
									headers), 200);
					var remaining = JsonParser
							.parseString(ViewerSessionIT
									.check(ViewerSessionIT.adminSend(client, restarted, "GET", "/admin/alerts", "",
											headers), 200)
									.body())
							.getAsJsonObject()
							.getAsJsonArray("endpoints");
					assertEquals(1, remaining.size());
					assertEquals(firstId, remaining.get(0).getAsJsonObject().get("id").getAsString());
				}
			} finally {
				receiver.stop(0);
				Files.deleteIfExists(configDirectory.resolve("alerts.properties"));
			}
		}
	}

	private static String settings(String endpoint, String headerName, String headerValue, boolean pushEnabled) {
		return """
				{"endpoint":"%s","authenticationHeaderName":"%s","authenticationHeaderValue":"%s",
				"clearAuthentication":false,"pushEnabled":%s,"pushTitle":"Intruvia event","pushPriority":5,
				"summaryEnabled":false,"summaryTitle":"Intruvia summary","summaryPriority":5,
				"summaryIntervalHours":24,"pollIntervalSeconds":1}
				""".formatted(endpoint, headerName, headerValue, pushEnabled).replace("\n", "");
	}

	private static com.google.gson.JsonObject endpointById(com.google.gson.JsonArray endpoints, String id) {
		for (var endpoint : endpoints) {
			var object = endpoint.getAsJsonObject();
			if (id.equals(object.get("id").getAsString()))
				return object;
		}
		throw new AssertionError("Notification endpoint was not returned after restart");
	}

	private static void seedEvent(IntruviaApplication app, long sequence) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "AlertFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var now = Instant.now();
				var payload = new Fail2banEvent(UUID.randomUUID(), now, "198.51.100.22", "sshd",
						Math.toIntExact(sequence));
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				repository.addEvent(tx, payload.toEvent("alert-test", UUID.randomUUID(), sequence, now, geo));
				repository.updateStreamState(tx, new EventStreamState(Long.toString(sequence), "0"));
				tx.commitOnClose();
			}
		});
	}
}