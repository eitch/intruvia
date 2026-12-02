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
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AlertingIT {
	@Test(timeout = 60000)
	public void committedEventIsDeliveredAndWorkerStopsBeforeApplicationShutdown() throws Exception {
		try (var database = ViewerSessionIT.database("http://127.0.0.1")) {
			var receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			var received = new AtomicReference<String>();
			var authentication = new AtomicReference<String>();
			var delivered = new CountDownLatch(1);
			receiver.createContext("/message", exchange -> {
				received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				authentication.set(exchange.getRequestHeaders().getFirst("X-Gotify-Key"));
				exchange.sendResponseHeaders(201, -1);
				exchange.close();
				delivered.countDown();
			});
			var configDirectory = database.runtime.resolve("config");
			var dataDirectory = database.runtime.resolve("data");
			var alertConfig = configDirectory.resolve("alerts.properties");
			var state = dataDirectory.resolve("alerts.state");
			Files.setPosixFilePermissions(configDirectory, PosixFilePermissions.fromString("rwx------"));
			Files.setPosixFilePermissions(dataDirectory, PosixFilePermissions.fromString("rwx------"));
			Files.writeString(alertConfig, "endpoint=http://127.0.0.1:"
					+ receiver.getAddress().getPort()
					+ "/message\n"
					+ "authentication.header.name=X-Gotify-Key\nauthentication.header.value=integration-token\n"
					+ "push.enabled=true\nsummary.enabled=false\npollIntervalSeconds=1\n");
			Files.setPosixFilePermissions(alertConfig, PosixFilePermissions.fromString("rw-------"));
			receiver.start();

			try {
				try (var app = new IntruviaApplication(database.runtime, 0)) {
					app.start();
					long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
					while (!Files.exists(state) && System.nanoTime() < deadline)
						Thread.sleep(20);
					assertTrue("alert worker did not initialize its cursor", Files.exists(state));
					seedEvent(app);
					assertTrue("committed event was not delivered", delivered.await(15, TimeUnit.SECONDS));
					assertEquals("integration-token", authentication.get());
					var json = JsonParser.parseString(received.get()).getAsJsonObject();
					assertEquals("Intruvia event", json.get("title").getAsString());
					assertTrue(json.get("message").getAsString().contains("Security event 1"));
					assertEquals(5, json.get("priority").getAsInt());

					app.close();
					assertTrue("alert worker survived application shutdown", Thread
							.getAllStackTraces()
							.keySet()
							.stream()
							.noneMatch(thread -> thread.isAlive() && thread.getName().equals("intruvia-alerting")));
				}
			} finally {
				receiver.stop(0);
				Files.deleteIfExists(alertConfig);
				Files.deleteIfExists(state);
				Files.deleteIfExists(dataDirectory.resolve("alerts.state.new"));
			}
		}
	}

	private static void seedEvent(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "AlertFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var now = Instant.now();
				var payload = new Fail2banEvent(UUID.randomUUID(), now, "198.51.100.22", "sshd", 1);
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				repository.addEvent(tx, payload.toEvent("alert-test", UUID.randomUUID(), 1, now, geo));
				repository.updateStreamState(tx, new EventStreamState("1", "0"));
				tx.commitOnClose();
			}
		});
	}
}