// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.read.EventReadResult;
import org.junit.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

import static li.intruvia.core.read.EventReadResult.Outcome.*;
import static org.junit.Assert.*;

public class AlertingWorkerTest {
	@Test
	public void startsAtCurrentHeadAndRetriesOnlyTheFailedSummaryAfterRestart() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200, 201, 503, 202)) {
			Instant start = Instant.parse("2026-01-01T00:00:00Z");
			var time = new AtomicReference<>(start);
			var reader = new FakeReader(2, 0);
			var configuration = configuration(http.endpoint(), true, true);
			var store = new AlertStateStore(directory.resolve("alerts.state"));
			var worker = worker(configuration, store, reader, http, clock(time));

			worker.pollOnce();
			assertEquals(2, worker.state().cursor());
			assertEquals(0, worker.state().summaryCount());
			assertTrue(http.messages.isEmpty());
			assertEquals(AlertFiles.FILE_PERMISSIONS, Files.getPosixFilePermissions(directory.resolve("alerts.state")));

			reader.add(event(3));
			time.set(start.plusSeconds(3600));
			worker.pollOnce();
			assertEquals(3, worker.state().cursor());
			assertEquals(1, worker.state().summaryCount());
			assertEquals(2, http.messages.size());
			assertEquals("Intruvia event", http.messages.get(0).get("title").getAsString());
			assertEquals(8, http.messages.get(0).get("priority").getAsInt());
			assertEquals("Intruvia summary", http.messages.get(1).get("title").getAsString());
			assertTrue(http.messages.get(1).get("message").getAsString().contains("Observed 1 security events"));
			assertFalse(http.messages.get(1).has("extras"));

			var restarted = worker(configuration, store, reader, http, clock(time));
			restarted.pollOnce();
			assertEquals(3, restarted.state().cursor());
			assertEquals(0, restarted.state().summaryCount());
			assertEquals(3, http.messages.size());
			assertTrue(http.messages.get(2).get("message").getAsString().contains("Observed 1 security events"));
			assertFalse(http.messages.get(2).has("extras"));
			AlertState persisted = store.load();
			assertNotNull(persisted);
			assertEquals(3, persisted.cursor());
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void eventFailureIsBestEffortAndCursorPreventsRetry() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(500)) {
			var reader = new FakeReader(0, 0);
			var worker = worker(configuration(http.endpoint(), true, false),
					new AlertStateStore(directory.resolve("alerts.state")), reader, http,
					Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
			worker.pollOnce();
			reader.add(event(1));
			worker.pollOnce();
			assertEquals(1, worker.state().cursor());
			worker.pollOnce();
			assertEquals(1, http.messages.size());
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void eventPushesAddEncodedLookupLinksAndEscapeDynamicMarkdown() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200)) {
			var reader = new FakeReader(0, 0);
			var worker = worker(configuration(http.endpoint(), true, false),
					new AlertStateStore(directory.resolve("alerts.state")), reader, http,
					Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
			worker.pollOnce();
			reader.add(event(1, "fail2ban", "198.51.100.8", "**sshd**"));
			reader.add(event(2, "crowdsec", "2001:db8::8", "**scenario**", "ban\n[spoof](https://evil.example)"));
			worker.pollOnce();
			assertEquals(2, http.messages.size());
			JsonObject ipv4 = http.messages.get(0);
			assertTrue(ipv4.get("message").getAsString().contains("\\*\\*sshd\\*\\*"));
			assertTrue(ipv4.get("message").getAsString().contains("https://app.crowdsec.net/cti/198.51.100.8"));
			assertTrue(ipv4.get("message").getAsString().contains("https://shodan.io/host/198.51.100.8"));
			assertEquals("text/markdown",
					ipv4.getAsJsonObject("extras").getAsJsonObject("client::display").get("contentType").getAsString());
			JsonObject ipv6 = http.messages.get(1);
			assertTrue(ipv6.get("message").getAsString().contains("\\*\\*scenario\\*\\*"));
			assertTrue(ipv6.get("message").getAsString().contains("\\[spoof\\]\\(https\\:\\/\\/evil\\.example\\)"));
			assertFalse(ipv6.get("message").getAsString().contains("\n[spoof]"));
			assertTrue(ipv6.get("message").getAsString().contains("https://app.crowdsec.net/cti/2001%3Adb8%3A%3A8"));
			assertTrue(ipv6.get("message").getAsString().contains("https://shodan.io/host/2001%3Adb8%3A%3A8"));
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void invalidEventIpKeepsPlainNotificationWithoutLookupLinksOrMarkdown() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200)) {
			var reader = new FakeReader(0, 0);
			var worker = worker(configuration(http.endpoint(), true, false),
					new AlertStateStore(directory.resolve("alerts.state")), reader, http,
					Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
			worker.pollOnce();
			reader.add(event(1, "fail2ban", "not-an-ip", "sshd"));
			worker.pollOnce();
			JsonObject message = http.messages.getFirst();
			assertTrue(message.get("message").getAsString().contains("subject not-an-ip"));
			assertFalse(message.get("message").getAsString().contains("Threat intelligence"));
			assertFalse(message.has("extras"));
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void retentionGapResynchronizesAndDiscardsIncompleteSummary() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200)) {
			Instant start = Instant.parse("2026-01-01T00:00:00Z");
			var store = new AlertStateStore(directory.resolve("alerts.state"));
			store.save(new AlertState(1, start, 5));
			var reader = new FakeReader(4, 3);
			reader.add(event(2));
			reader.add(event(3));
			reader.add(event(4));
			var worker = worker(configuration(http.endpoint(), true, true), store, reader, http,
					Clock.fixed(start.plusSeconds(3600), ZoneOffset.UTC));
			worker.pollOnce();
			assertEquals(4, worker.state().cursor());
			assertEquals(0, worker.state().summaryCount());
			assertTrue(http.messages.isEmpty());
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void summaryOnlyModeSendsAnEmptySummaryAtTheIntervalBoundary() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200)) {
			Instant start = Instant.parse("2026-01-01T00:00:00Z");
			var time = new AtomicReference<>(start);
			var reader = new FakeReader(0, 0);
			var worker = worker(configuration(http.endpoint(), false, true),
					new AlertStateStore(directory.resolve("alerts.state")), reader, http, clock(time));
			worker.pollOnce();
			time.set(start.plusSeconds(3600));
			worker.pollOnce();
			assertEquals(1, http.messages.size());
			JsonObject summary = http.messages.getFirst();
			assertEquals("Intruvia summary", summary.get("title").getAsString());
			assertTrue(summary.get("message").getAsString().contains("Observed 0 security events"));
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void databaseRestoreAheadOfCursorResynchronizesToHead() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200)) {
			var store = new AlertStateStore(directory.resolve("alerts.state"));
			store.save(new AlertState(9, Instant.parse("2026-01-01T00:00:00Z"), 2));
			var worker = worker(configuration(http.endpoint(), true, true), store, new FakeReader(4, 0), http,
					Clock.fixed(Instant.parse("2026-01-02T00:00:00Z"), ZoneOffset.UTC));
			worker.pollOnce();
			assertEquals(4, worker.state().cursor());
			assertEquals(0, worker.state().summaryCount());
			assertTrue(http.messages.isEmpty());
		} finally {
			deleteTree(directory);
		}
	}

	@Test
	public void corruptCursorResynchronizesToCurrentHead() throws Exception {
		Path directory = directory();
		try (var http = new HttpFixture(200)) {
			Path stateFile = directory.resolve("alerts.state");
			Files.writeString(stateFile, "corrupted-state\n");
			Files.setPosixFilePermissions(stateFile, AlertFiles.FILE_PERMISSIONS);
			var store = new AlertStateStore(stateFile);
			var worker = worker(configuration(http.endpoint(), true, true), store, new FakeReader(4, 0), http,
					Clock.fixed(Instant.parse("2026-01-02T00:00:00Z"), ZoneOffset.UTC));
			worker.pollOnce();
			assertEquals(4, worker.state().cursor());
			assertEquals(0, worker.state().summaryCount());
			AlertState persisted = store.load();
			assertNotNull(persisted);
			assertEquals(4, persisted.cursor());
			assertTrue(http.messages.isEmpty());
		} finally {
			deleteTree(directory);
		}
	}

	private static AlertingWorker worker(AlertingConfiguration configuration, AlertStateStore store, FakeReader reader,
			HttpFixture http, Clock clock) {
		return new AlertingWorker(configuration, store, reader::read, http::send, clock);
	}

	private static AlertingConfiguration configuration(URI endpoint, boolean push, boolean summary) {
		return new AlertingConfiguration(endpoint, "X-Gotify-Key", "test-application-token", push, "Intruvia event", 8,
				summary, "Intruvia summary", 4, 1, 1);
	}

	private static SecurityEvent event(long sequence) {
		return event(sequence, "fail2ban", "198.51.100.8", "sshd");
	}

	private static SecurityEvent event(long sequence, String sourceType, String ip, String details) {
		return event(sequence, sourceType, ip, details, "ban");
	}

	private static SecurityEvent event(long sequence, String sourceType, String ip, String details, String action) {
		String timestamp = "2026-01-01T00:00:00Z";
		SecurityEvent.Attributes attributes = sourceType.equals("crowdsec") ?
				new SecurityEvent.Attributes(new SecurityEvent.CrowdSec(12L, details)) :
				new SecurityEvent.Attributes(new SecurityEvent.Fail2ban(details, 2));
		return new SecurityEvent(1, UUID.randomUUID(), Long.toString(sequence),
				new SecurityEvent.Source(sourceType, "server-a", UUID.randomUUID()), "authentication", action,
				timestamp, timestamp, new SecurityEvent.Subject(ip), new SecurityEvent.Observer("intruvia"), attributes,
				new SecurityEvent.Geo(GeoStatus.NOT_FOUND, null, null, null, null, null, null, null, null, null, null,
						null));
	}

	private static Clock clock(AtomicReference<Instant> time) {
		return new Clock() {
			@Override
			public ZoneId getZone() {
				return ZoneOffset.UTC;
			}

			@Override
			public Clock withZone(ZoneId zone) {
				return this;
			}

			@Override
			public Instant instant() {
				return time.get();
			}
		};
	}

	private static Path directory() throws Exception {
		Path path = Files.createTempDirectory(Path.of("target"), "alert-state-");
		Files.setPosixFilePermissions(path, AlertFiles.DIRECTORY_PERMISSIONS);
		return path;
	}

	private static void deleteTree(Path directory) throws Exception {
		try (var paths = Files.walk(directory)) {
			for (Path path : paths.sorted(Comparator.reverseOrder()).toList())
				Files.deleteIfExists(path);
		}
	}

	private static final class FakeReader {
		private final List<SecurityEvent> events = new ArrayList<>();
		private long head;
		private final long minimum;

		private FakeReader(long head, long minimum) {
			this.head = head;
			this.minimum = minimum;
		}

		private void add(SecurityEvent event) {
			this.events.add(event);
			this.head = Math.max(this.head, Long.parseLong(event.sequence()));
		}

		private EventReadResult read(boolean snapshot, long after, Long through) {
			if (snapshot)
				return new EventReadResult(OK,
						new EventReadResult.Snapshot(List.of(), Long.toString(this.head), Long.toString(this.minimum),
								false));
			if (after < this.minimum)
				return new EventReadResult(EXPIRED, null);
			if (after > this.head || through != null && through > this.head)
				return new EventReadResult(INVALID, null);
			long high = through == null ? this.head : through;
			List<SecurityEvent> matches = this.events
					.stream()
					.filter(event -> Long.parseLong(event.sequence()) > after
							&& Long.parseLong(event.sequence()) <= high)
					.sorted(Comparator.comparingLong(event -> Long.parseLong(event.sequence())))
					.toList();
			boolean more = matches.size() > 1000;
			List<SecurityEvent> items = more ? matches.subList(0, 1000) : matches;
			String next = items.isEmpty() ? Long.toString(after) : items.getLast().sequence();
			return new EventReadResult(OK, new EventReadResult.Page(items, next, more, Long.toString(high)));
		}
	}

	private static final class HttpFixture implements AutoCloseable {
		private final HttpServer server;
		private final ConcurrentLinkedQueue<Integer> statuses = new ConcurrentLinkedQueue<>();
		private final int defaultStatus;
		private final List<JsonObject> messages = new java.util.concurrent.CopyOnWriteArrayList<>();

		private HttpFixture(int defaultStatus, int... statuses) throws Exception {
			this.defaultStatus = defaultStatus;
			for (int status : statuses)
				this.statuses.add(status);
			this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			this.server.createContext("/message", exchange -> {
				String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				this.messages.add(JsonParser.parseString(body).getAsJsonObject());
				Integer status = this.statuses.poll();
				exchange.sendResponseHeaders(status == null ? this.defaultStatus : status, -1);
				exchange.close();
			});
			this.server.start();
		}

		private URI endpoint() {
			return URI.create("http://127.0.0.1:" + this.server.getAddress().getPort() + "/message");
		}

		private int send(String title, String message, int priority, boolean markdown)
				throws IOException, InterruptedException {
			var configuration = AlertingWorkerTest.configuration(endpoint(), true, true);
			return new AlertHttpDispatcher(configuration).send(title, message, priority, markdown);
		}

		@Override
		public void close() {
			this.server.stop(0);
		}
	}
}
