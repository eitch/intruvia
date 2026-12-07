// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.*;
import li.intruvia.core.model.EventStreamState;
import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import li.intruvia.core.read.EventReadArgument;
import li.intruvia.core.read.EventReadResult;
import li.intruvia.core.read.EventReadSearch;
import li.strolch.privilege.base.AccessDeniedException;
import li.strolch.service.api.ServiceHandler;
import org.junit.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static li.intruvia.core.model.ModelConstants.*;
import static org.junit.Assert.*;

public class EventReadIT {
	private static final String ORIGIN = "https://intruvia.example.org";

	@Test(timeout = 60000)
	public void boundedSnapshotsPaginationAndCursorValidation() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			String cookie = login(client, app, "viewer");
			JsonObject empty = get(client, app, cookie, "/events/snapshot", 200);
			assertEquals(0, empty.getAsJsonArray("items").size());
			assertString(empty, "cursor", "0");
			assertString(empty, "minAfter", "0");
			assertFalse(empty.get("truncated").getAsBoolean());
			JsonObject emptyPage = get(client, app, cookie, "/events?after=0", 200);
			assertString(emptyPage, "nextAfter", "0");
			assertString(emptyPage, "through", "0");
			assertFalse(emptyPage.get("hasMore").getAsBoolean());
			seed(app, 1, 1005, 0);
			JsonObject snapshot = get(client, app, cookie, "/events/snapshot", 200);
			assertEquals(Set.of("items", "cursor", "minAfter", "truncated"), snapshot.keySet());
			assertEquals(1000, snapshot.getAsJsonArray("items").size());
			assertSequences(snapshot, 6, 1005);
			assertString(snapshot, "cursor", "1005");
			assertTrue(snapshot.get("truncated").getAsBoolean());
			assertSequences(get(client, app, cookie, "/events/snapshot?limit=1", 200), 1005, 1005);
			JsonObject first = get(client, app, cookie, "/events?after=0", 200);
			assertEquals(Set.of("items", "nextAfter", "hasMore", "through"), first.keySet());
			assertSequences(first, 1, 500);
			assertString(first, "through", "1005");
			seed(app, 1006, 1010, 0);
			JsonObject second = get(client, app, cookie, "/events?after=500&through=1005", 200);
			assertSequences(second, 501, 1000);
			assertTrue(second.get("hasMore").getAsBoolean());
			JsonObject third = get(client, app, cookie, "/events?after=1000&through=1005", 200);
			assertSequences(third, 1001, 1005);
			assertFalse(third.get("hasMore").getAsBoolean());
			JsonObject end = get(client, app, cookie, "/events?after=1005&through=1005", 200);
			assertString(end, "nextAfter", "1005");
			assertEquals(0, end.getAsJsonArray("items").size());
			assertSequences(get(client, app, cookie, "/events?after=1005", 200), 1006, 1010);
			assertSequences(get(client, app, cookie, "/events?after=0&limit=1000", 200), 1, 1000);
			for (String value : List.of("", "-1", "01", "+1", "1.0", "abc", "9223372036854775808",
					"999999999999999999999")) {
				get(client, app, cookie, "/events?after=" + value, 400);
				get(client, app, cookie, "/events?after=0&through=" + value, 400);
			}
			for (String limit : List.of("0", "1001", "-1", "", "1.5", "2147483648")) {
				get(client, app, cookie, "/events?after=0&limit=" + limit, 400);
				get(client, app, cookie, "/events/snapshot?limit=" + limit, 400);
			}
			for (String path : List.of("/events", "/events?after=1011", "/events?after=0&through=1011",
					"/events?after=3&through=2", "/events?after=0&after=1", "/events?after=0&limit=1&limit=2",
					"/events?after=0&through=1&through=2", "/events/snapshot?after=0", "/events?after=0&offset=1"))
				get(client, app, cookie, path, 400);
			prune(app, 500);
			assertEquals("resync_required", get(client, app, cookie, "/events?after=499", 410)
					.getAsJsonObject("error")
					.get("code")
					.getAsString());
			get(client, app, cookie, "/events?after=0&through=1005", 410);
			assertSequences(get(client, app, cookie, "/events?after=500&limit=1", 200), 501, 501);
			JsonObject retained = get(client, app, cookie, "/events/snapshot", 200);
			assertSequences(retained, 501, 1010);
			assertString(retained, "minAfter", "500");
			assertFalse(retained.get("truncated").getAsBoolean());
			var handler = app.agent().getPrivilegeHandler().getPrivilegeHandler();
			var denied = handler.authenticate("denied", "viewer-test-password".toCharArray(), "intruvia-viewer",
					li.strolch.privilege.model.Usage.ANY, false);
			assertThrows(AccessDeniedException.class,
					() -> readResult(app, denied, new EventReadArgument(false, -1, null, 1)));
			assertThrows(AccessDeniedException.class,
					() -> readResult(app, denied, new EventReadArgument(false, 499, 1005L, 1)));
			prune(app, 1010);
			JsonObject removed = get(client, app, cookie, "/events/snapshot", 200);
			assertString(removed, "cursor", "1010");
			assertString(removed, "minAfter", "1010");
			assertEquals(0, removed.getAsJsonArray("items").size());
			get(client, app, cookie, "/events?after=1009", 410);
			get(client, app, cookie, "/events?after=1010", 200);
		}
	}

	@Test(timeout = 60000)
	public void occurrenceBoundHistoryPagesAllMatchingEventsThroughFixedHead() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			seedOccurrenceWindow(app, 1, 1505);
			String cookie = login(client, app, "viewer");
			String since = "2026-12-01T00:00:00Z";
			String query = "&since=" + since + "&limit=1000";

			JsonObject first = get(client, app, cookie, "/events?after=0&through=1505" + query, 200);
			assertEquals(1000, first.getAsJsonArray("items").size());
			assertTrue(first.get("hasMore").getAsBoolean());
			assertString(first, "through", "1505");
			assertOccurrenceBound(first, Instant.parse(since));
			String nextAfter = first.get("nextAfter").getAsString();

			seed(app, 1506, 1506, 0);
			JsonObject second = get(client, app, cookie,
					"/events?after=" + nextAfter + "&through=1505" + query, 200);
			assertEquals(204, second.getAsJsonArray("items").size());
			assertFalse(second.get("hasMore").getAsBoolean());
			assertString(second, "through", "1505");
			assertString(second, "nextAfter", "1504");
			assertOccurrenceBound(second, Instant.parse(since));

			for (String invalid : List.of("", "not-a-time", "2026-12-01T00:00:00+00:00", "2026-02-30T00:00:00Z"))
				get(client, app, cookie, "/events?after=0&through=1505&since=" + invalid, 400);
			get(client, app, cookie, "/events?after=0&through=1505&since=" + since + "&since=" + since, 400);
			get(client, app, cookie, "/events/snapshot?since=" + since, 400);

			prune(app, 1504);
			get(client, app, cookie, "/events?after=" + nextAfter + "&through=1505" + query, 410);
		}
	}

	@Test(timeout = 60000)
	public void exactIpSearchUsesRetainedHistoryStableHeadAndRetentionExpiry() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			seedIpSearch(app);
			String cookie = login(client, app, "viewer");
			JsonObject snapshot = get(client, app, cookie, "/events/snapshot", 200);
			assertEquals(1000, snapshot.getAsJsonArray("items").size());
			assertString(snapshot.getAsJsonArray("items").get(0).getAsJsonObject(), "sequence", "6");
			assertString(snapshot.getAsJsonArray("items").get(999).getAsJsonObject(), "sequence", "1005");

			JsonObject first = get(client, app, cookie, "/events/search?ip=2001%3A0db8%3A0%3A0%3A0%3A0%3A0%3A1&limit=1",
					200);
			assertSequences(first, 2, 2);
			assertString(first, "through", "1005");
			assertTrue(first.get("hasMore").getAsBoolean());

			seed(app, 1006, 1006, 0);
			JsonObject second = get(client, app, cookie,
					"/events/search?ip=2001%3Adb8%3A%3A1&after=2&through=1005&limit=1", 200);
			assertSequences(second, 600, 600);
			assertTrue(second.get("hasMore").getAsBoolean());
			JsonObject third = get(client, app, cookie,
					"/events/search?ip=2001%3Adb8%3A%3A1&after=600&through=1005&limit=1", 200);
			assertSequences(third, 1004, 1004);
			assertString(third, "through", "1005");
			assertFalse(third.get("hasMore").getAsBoolean());

			JsonObject ipv4 = get(client, app, cookie, "/events/search?ip=198.51.100.1", 200);
			assertString(ipv4.getAsJsonArray("items").get(0).getAsJsonObject(), "sequence", "1");
			assertString(ipv4.getAsJsonArray("items").get(0).getAsJsonObject().getAsJsonObject("subject"), "ip",
					"198.51.100.1");
			JsonObject exact = get(client, app, cookie, "/events/search?ip=2001%3Adb8%3A%3A10", 200);
			assertEquals(1, exact.getAsJsonArray("items").size());
			assertString(exact.getAsJsonArray("items").get(0).getAsJsonObject(), "sequence", "3");
			JsonObject empty = get(client, app, cookie, "/events/search?ip=203.0.113.1", 200);
			assertEquals(0, empty.getAsJsonArray("items").size());
			assertFalse(empty.get("hasMore").getAsBoolean());

			for (String path : List.of("/events/search", "/events/search?ip=", "/events/search?ip=localhost",
					"/events/search?ip=198.51.100.1%2F24", "/events/search?ip=198.51.100.1&ip=198.51.100.1",
					"/events/search?ip=198.51.100.1&offset=1", "/events/search?ip=198.51.100.1&after=0",
					"/events/search?ip=198.51.100.1&through=1005",
					"/events/search?ip=198.51.100.1&after=01&through=1005",
					"/events/search?ip=198.51.100.1&after=0&through=1005&limit=1001"))
				get(client, app, cookie, path, 400);

			var unauthenticated = HttpRequest
					.newBuilder(uri(app, "/events/search?ip=198.51.100.1"))
					.timeout(Duration.ofSeconds(10))
					.GET()
					.build();
			assertEquals(401, client.send(unauthenticated, HttpResponse.BodyHandlers.ofString()).statusCode());

			prune(app, 601);
			assertEquals("resync_required",
					get(client, app, cookie, "/events/search?ip=2001%3Adb8%3A%3A1&after=600&through=1005", 410)
							.getAsJsonObject("error")
							.get("code")
							.getAsString());
			JsonObject afterPruning = get(client, app, cookie, "/events/search?ip=203.0.113.1", 200);
			assertString(afterPruning, "nextAfter", "601");
			assertString(afterPruning, "through", "1006");
			JsonObject freshSearch = get(client, app, cookie, "/events/search?ip=2001%3Adb8%3A%3A1", 200);
			assertEquals(2, freshSearch.getAsJsonArray("items").size());
			assertString(freshSearch.getAsJsonArray("items").get(0).getAsJsonObject(), "sequence", "1004");
			assertString(freshSearch.getAsJsonArray("items").get(1).getAsJsonObject(), "sequence", "1006");
			assertString(freshSearch, "nextAfter", "1006");
			assertString(freshSearch, "through", "1006");
		}
	}

	@Test(timeout = 60000)
	public void newestFirstSearchUsesOccurrenceCursorFixedHeadAndRetentionFloor() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			seedNewestSearchEvents(app);
			String cookie = login(client, app, "viewer");

			String ipSearch = "/events/search?ip=198.51.100.77&order=occurred-desc&limit=2";
			JsonObject firstIpPage = get(client, app, cookie, ipSearch, 200);
			assertEventSequencesInOrder(firstIpPage, 3, 2);
			assertTrue(firstIpPage.get("hasMore").getAsBoolean());
			String ipCursor = firstIpPage.get("nextCursor").getAsString();

			seedNewestSearchEvent(app, 5, "2026-12-01T13:00:00Z");
			JsonObject secondIpPage = get(client, app, cookie,
					"/events/search?ip=198.51.100.77&order=occurred-desc&limit=2&cursor=" + ipCursor, 200);
			assertEventSequencesInOrder(secondIpPage, 4, 1);
			assertFalse(secondIpPage.get("hasMore").getAsBoolean());

			String machineSearch = "/events/search?machine=edge-newest&order=occurred-desc&limit=2";
			JsonObject firstMachinePage = get(client, app, cookie, machineSearch, 200);
			assertEventSequencesInOrder(firstMachinePage, 5, 3);
			String machineCursor = firstMachinePage.get("nextCursor").getAsString();
			JsonObject secondMachinePage = get(client, app, cookie,
					"/events/search?machine=edge-newest&order=occurred-desc&limit=2&cursor=" + machineCursor, 200);
			assertEventSequencesInOrder(secondMachinePage, 2, 4);
			assertTrue(secondMachinePage.get("hasMore").getAsBoolean());
			JsonObject lastMachinePage = get(client, app, cookie,
					"/events/search?machine=edge-newest&order=occurred-desc&limit=2&cursor=" +
							secondMachinePage.get("nextCursor").getAsString(), 200);
			assertEventSequencesInOrder(lastMachinePage, 1);
			assertFalse(lastMachinePage.get("hasMore").getAsBoolean());

			JsonObject empty = get(client, app, cookie,
					"/events/search?machine=unknown-machine&order=occurred-desc", 200);
			assertEquals(0, empty.getAsJsonArray("items").size());
			assertFalse(empty.get("hasMore").getAsBoolean());
			for (String path : List.of(
					"/events/search?ip=198.51.100.77&order=occurred-desc&cursor=not-a-cursor",
					"/events/search?machine=edge-newest&order=occurred-desc&cursor=" + ipCursor,
					"/events/search?ip=198.51.100.77&order=occurred-desc&after=0&through=5"))
				get(client, app, cookie, path, 400);

			JsonObject expiryPage = get(client, app, cookie,
					"/events/search?ip=198.51.100.77&order=occurred-desc&limit=1", 200);
			prune(app, 1);
			assertEquals("resync_required", get(client, app, cookie,
					"/events/search?ip=198.51.100.77&order=occurred-desc&limit=1&cursor=" +
							expiryPage.get("nextCursor").getAsString(), 410)
					.getAsJsonObject("error").get("code").getAsString());
		}
	}

	@Test(timeout = 60000)
	public void exactMachineSearchUsesBothSourcesStableHeadAndRetentionExpiry() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			seedMachineSearch(app);
			String cookie = login(client, app, "viewer");

			JsonObject first = get(client, app, cookie, "/events/search?machine=edge-primary&limit=1", 200);
			assertMachineSequences(first, 2, 2);
			assertString(first, "through", "1005");
			assertTrue(first.get("hasMore").getAsBoolean());
			assertEquals("fail2ban", first
					.getAsJsonArray("items")
					.get(0)
					.getAsJsonObject()
					.getAsJsonObject("source")
					.get("type")
					.getAsString());

			seedMachineEvent(app, 1006, "edge-primary");
			JsonObject second = get(client, app, cookie,
					"/events/search?machine=edge-primary&after=2&through=1005&limit=1", 200);
			assertMachineSequences(second, 600, 600);
			assertEquals("crowdsec", second
					.getAsJsonArray("items")
					.get(0)
					.getAsJsonObject()
					.getAsJsonObject("source")
					.get("type")
					.getAsString());
			assertTrue(second.get("hasMore").getAsBoolean());
			JsonObject third = get(client, app, cookie,
					"/events/search?machine=edge-primary&after=600&through=1005&limit=1", 200);
			assertMachineSequences(third, 1004, 1004);
			assertEquals("fail2ban", third
					.getAsJsonArray("items")
					.get(0)
					.getAsJsonObject()
					.getAsJsonObject("source")
					.get("type")
					.getAsString());
			assertFalse(third.get("hasMore").getAsBoolean());

			JsonObject exact = get(client, app, cookie, "/events/search?machine=edge-primary-extra", 200);
			assertEquals(1, exact.getAsJsonArray("items").size());
			assertString(exact.getAsJsonArray("items").get(0).getAsJsonObject(), "sequence", "3");
			JsonObject empty = get(client, app, cookie, "/events/search?machine=unknown-machine", 200);
			assertEquals(0, empty.getAsJsonArray("items").size());
			assertFalse(empty.get("hasMore").getAsBoolean());

			for (String path : List.of("/events/search?machine=", "/events/search?machine=bad%20id",
					"/events/search?machine=edge%2Fprimary", "/events/search?machine=edge-primary&machine=edge-primary",
					"/events/search?machine=edge-primary&ip=198.51.100.1",
					"/events/search?machine=edge-primary&offset=1", "/events/search?machine=edge-primary&after=0",
					"/events/search?machine=edge-primary&through=1005",
					"/events/search?machine=edge-primary&after=01&through=1005",
					"/events/search?machine=edge-primary&after=0&through=1005&limit=1001"))
				get(client, app, cookie, path, 400);

			var unauthenticated = HttpRequest
					.newBuilder(uri(app, "/events/search?machine=edge-primary"))
					.timeout(Duration.ofSeconds(10))
					.GET()
					.build();
			assertEquals(401, client.send(unauthenticated, HttpResponse.BodyHandlers.ofString()).statusCode());
			var certificate = app
					.agent()
					.getPrivilegeHandler()
					.getPrivilegeHandler()
					.authenticate("viewer", "viewer-test-password".toCharArray(), false);
			assertEquals(EventReadResult.Outcome.INVALID,
					readResult(app, certificate, new EventReadArgument(false, 0, null, 100, null, "bad id")).outcome());
			assertEquals(EventReadResult.Outcome.INVALID, readResult(app, certificate,
					new EventReadArgument(false, 0, null, 100, "198.51.100.1", "edge-primary")).outcome());

			prune(app, 601);
			assertEquals("resync_required",
					get(client, app, cookie, "/events/search?machine=edge-primary&after=600&through=1005", 410)
							.getAsJsonObject("error")
							.get("code")
							.getAsString());
			JsonObject freshSearch = get(client, app, cookie, "/events/search?machine=edge-primary", 200);
			assertEquals(2, freshSearch.getAsJsonArray("items").size());
			assertString(freshSearch.getAsJsonArray("items").get(0).getAsJsonObject(), "sequence", "1004");
			assertString(freshSearch.getAsJsonArray("items").get(1).getAsJsonObject(), "sequence", "1006");
		}
	}

	@Test(timeout = 60000)
	public void fullWidthSequencesSurviveHttpAndRestart() throws Exception {
		long start = 9007199254740992L;
		try (var database = ViewerSessionIT.database(ORIGIN)) {
			try (var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
				app.start();
				seed(app, start + 1, start + 3, start);
				String cookie = login(client, app, "viewer");
				JsonObject snapshot = get(client, app, cookie, "/events/snapshot", 200);
				assertSequences(snapshot, start + 1, start + 3);
				assertString(snapshot, "cursor", Long.toString(start + 3));
				assertString(snapshot, "minAfter", Long.toString(start));
				get(client, app, cookie, "/events?after=" + (start - 1), 410);
			}
			try (var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
				app.start();
				String cookie = login(client, app, "viewer");
				assertSequences(get(client, app, cookie, "/events?after=" + start + "&limit=2", 200), start + 1,
						start + 2);
				assertSequences(get(client, app, cookie, "/events?after=" + (start + 2), 200), start + 3, start + 3);
				prune(app, start + 3);
				seed(app, Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE - 1);
				JsonObject maximum = get(client, app, cookie, "/events?after=" + (Long.MAX_VALUE - 1), 200);
				assertString(maximum, "through", Long.toString(Long.MAX_VALUE));
				assertString(maximum, "nextAfter", Long.toString(Long.MAX_VALUE));
				assertSequences(maximum, Long.MAX_VALUE, Long.MAX_VALUE);
				assertFalse(maximum.get("hasMore").getAsBoolean());
			}
		}
	}

	@Test(timeout = 60000)
	public void realConcurrentIngestionProducesConsistentSnapshotsAndStablePages() throws Exception {
		try (var database = IngestionIT.database(); var app = new IntruviaApplication(database.runtime, 0);
			 var executor = Executors.newFixedThreadPool(2)) {
			app.start();
			var handler = app.agent().getPrivilegeHandler().getPrivilegeHandler();
			var owner = handler.authenticate("producer", "test-password".toCharArray(), false);
			String token = handler.createPersonalAccessToken(owner, "read-test", ZonedDateTime.now().minusMinutes(1),
					ZonedDateTime.now().plusMinutes(5), Set.of(), Set.of("event:ingest", "event:read"));
			var certificate = handler.authenticatePersonalAccessToken(token, "read-test");
			var services = app.agent().getContainer().getComponent(ServiceHandler.class);
			var identities = new MachineIdentities(Map.of("producer", "server-a"));
			CountDownLatch captured = new CountDownLatch(1);
			CountDownLatch finish = new CountDownLatch(1);
			CyclicBarrier racing = new CyclicBarrier(2);
			var writer = executor.submit(() -> {
				for (int i = 1; i <= 80; i++) {
					if (i > 40)
						await(racing);
					var payload = new Fail2banEvent(UUID.randomUUID(), Instant.now(), "2001:db8::1", "sshd", null);
					var result = services.doService(certificate, new IngestService(identities),
							new IngestArgument(payload));
					assertEquals(IngestResult.Outcome.CREATED, result.outcome());
					if (i == 40) {
						captured.countDown();
						await(finish);
					}
					if (i > 40)
						await(racing);
				}
			});
			try {
				assertTrue(captured.await(20, TimeUnit.SECONDS));
				var first = (EventReadResult.Page) read(app, certificate, false, 0, null, 7).body();
				assertEquals("40", first.through());
				finish.countDown();
				List<String> seen = new ArrayList<>();
				EventReadResult.Page page = first;
				do {
					seen.addAll(page.items().stream().map(SecurityEvent::sequence).toList());
					if (!page.hasMore())
						break;
					page = (EventReadResult.Page) read(app, certificate, false, Long.parseLong(page.nextAfter()),
							40L, 7).body();
				} while (true);
				assertEquals(40, seen.size());
				for (int i = 0; i < 40; i++)
					assertEquals(Integer.toString(i + 1), seen.get(i));
				for (int i = 0; i < 40; i++) {
					await(racing);
					var snapshot = (EventReadResult.Snapshot) read(app, certificate, true, 0, null, 11).body();
					long head = Long.parseLong(snapshot.cursor());
					assertTrue(head == 40 + i || head == 41 + i);
					assertEquals(11, snapshot.items().size());
					assertTrue(snapshot.truncated());
					for (int j = 0; j < 11; j++)
						assertEquals(Long.toString(head - 10 + j), snapshot.items().get(j).sequence());
					await(racing);
				}
				writer.get(20, TimeUnit.SECONDS);
				var tail = (EventReadResult.Page) read(app, certificate, false, 40, null, 1000).body();
				assertEquals(40, tail.items().size());
				assertEquals("80", tail.through());
				assertFalse(tail.hasMore());
			} finally {
				finish.countDown();
			}
		}
	}

	@Test(timeout = 60000)
	public void readRoutesRequireViewerCookiesAndReadPolicy() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			String cookie = login(client, app, "viewer");
			seedMetrics(app);
			var handler = app.agent().getPrivilegeHandler().getPrivilegeHandler();
			var owner = handler.authenticate("issuer", "viewer-test-password".toCharArray(), false);
			String pat = handler.createPersonalAccessToken(owner, "read-route", ZonedDateTime.now().minusMinutes(1),
					ZonedDateTime.now().plusMinutes(5), Set.of(), Set.of("event:read"));
			var api = handler.authenticatePersonalAccessToken(pat, "intruvia-viewer");
			var denied = handler.authenticate("denied", "viewer-test-password".toCharArray(), "intruvia-viewer",
					li.strolch.privilege.model.Usage.ANY, false);
			var policy = handler.authenticate("policydenied", "viewer-test-password".toCharArray(), "intruvia-viewer",
					li.strolch.privilege.model.Usage.ANY, false);
			for (String path : List.of("/events/snapshot", "/events?after=0", "/events/search?ip=198.51.100.1",
					"/events/search?machine=server-a", "/events/metrics")) {
				get(client, app, "", path, 401);
				get(client, app, "IntruviaSession=" + pat, path, 401);
				get(client, app, "IntruviaSession=" + api.getAuthToken(), path, 401);
				get(client, app, "IntruviaSession=" + denied.getAuthToken(), path, 403);
				get(client, app, "IntruviaSession=" + policy.getAuthToken(), path, 403);
				get(client, app, cookie, path, 200);
				var request = HttpRequest
						.newBuilder(uri(app, path))
						.header("Cookie", cookie)
						.header("Authorization", "Bearer " + pat)
						.GET()
						.build();
				assertEquals(401, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
				request = HttpRequest
						.newBuilder(uri(app, path))
						.header("Cookie", cookie)
						.header("Origin", "https://evil.example")
						.GET()
						.build();
				assertEquals(403, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
			}
			var metrics = get(client, app, cookie, "/events/metrics", 200);
			assertEquals(3, metrics.get("events").getAsInt());
			assertEquals(2, metrics.get("uniqueIps").getAsInt());
			assertEquals(1, metrics.get("countries").getAsInt());
			assertEquals(1, metrics.get("cities").getAsInt());
			assertEquals(2, metrics.get("servers").getAsInt());
			assertEquals(2, metrics.get("jails").getAsInt());
			assertEquals(2, metrics.get("mapped").getAsInt());
			assertEquals(6, metrics.get("failures").getAsInt());
			assertEquals(3, metrics.get("last24h").getAsInt());
			assertEquals(3, metrics.get("last7d").getAsInt());
			assertEquals(2, metrics.getAsJsonObject("geoStatuses").get("FOUND").getAsInt());
			assertEquals(1, metrics.getAsJsonObject("geoStatuses").get("NOT_FOUND").getAsInt());
			assertEquals(24, metrics.getAsJsonArray("hourlyActivity").size());
			assertEquals(2, metrics.getAsJsonArray("topIps").get(0).getAsJsonObject().get("count").getAsInt());
			get(client, app, cookie, "/events/metrics?limit=1", 400);
			var certificate = handler.authenticate("viewer", "viewer-test-password".toCharArray(), false);
			assertEquals(EventReadResult.Outcome.INVALID,
					readResult(app, certificate, new EventReadArgument(false, -1, null, 1)).outcome());
			var realm = new EventReadArgument(true, 0, null, 1);
			realm.realm = "defaultRealm";
			assertEquals(EventReadResult.Outcome.INVALID, readResult(app, certificate, realm).outcome());
			prune(app, 1);
			assertThrows(AccessDeniedException.class,
					() -> readResult(app, denied, new EventReadArgument(true, 0, null, 0)));
			assertThrows(AccessDeniedException.class,
					() -> readResult(app, denied, new EventReadArgument(false, 0, 3L, 1)));
			Thread.currentThread().interrupt();
			try {
				assertEquals(EventReadResult.Outcome.UNAVAILABLE,
						readResult(app, certificate, new EventReadArgument(true, 0, null, 1)).outcome());
			} finally {
				Thread.interrupted();
			}
			var logout = HttpRequest
					.newBuilder(uri(app, "/session"))
					.header("Cookie", cookie)
					.header("Origin", ORIGIN)
					.header("X-Intruvia-CSRF", "1")
					.DELETE()
					.build();
			assertEquals(204, client.send(logout, HttpResponse.BodyHandlers.ofString()).statusCode());
			get(client, app, cookie, "/events/snapshot", 401);
			get(client, app, cookie, "/events?after=0", 401);
		}
	}

	@Test(timeout = 60000)
	public void waitingReadsObserveAtomicPrefixRemovalAndExpiry() throws Exception {
		var time = new java.util.concurrent.atomic.AtomicReference<>(Instant.now());
		Clock clock = new Clock() {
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
		try (var database = ViewerSessionIT.database(ORIGIN);
		     var app = new IntruviaApplication(database.runtime, 0, clock); var client = HttpClient.newHttpClient();
		     var executor = Executors.newFixedThreadPool(3)) {
			app.start();
			seed(app, 1, 3, 0);
			String cookie = login(client, app, "viewer");
			var handler = app.agent().getPrivilegeHandler().getPrivilegeHandler();
			var certificate = handler.authenticate("viewer", "viewer-test-password".toCharArray(), false);
			CountDownLatch locked = new CountDownLatch(1);
			CountDownLatch release = new CountDownLatch(1);
			var removal = executor.submit(() -> {
				app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
					try (var tx = app
							.agent()
							.openTx(ctx.getCertificate(), "AtomicReadFixture", false)
							.rollbackOnFailure()) {
						EventStreamLock.acquire(tx);
						tx
								.streamResources(TYPE_SECURITY_EVENT)
								.filter(event -> event.getLong(BAG_ENVELOPE, PARAM_SEQUENCE) <= 2)
								.toList()
								.forEach(tx::remove);
						new EventRepository().updateStreamState(tx, new EventStreamState("3", "2"));
						locked.countDown();
						await(release);
						tx.commitOnClose();
					}
				});
				return true;
			});
			try {
				assertTrue(locked.await(10, TimeUnit.SECONDS));
				CountDownLatch reading = new CountDownLatch(2);
				var snapshot = executor.submit(() -> {
					reading.countDown();
					return readResult(app, certificate, new EventReadArgument(true, 0, null, 1000));
				});
				var page = executor.submit(() -> {
					reading.countDown();
					return readResult(app, certificate, new EventReadArgument(false, 1, 3L, 1000));
				});
				assertTrue(reading.await(10, TimeUnit.SECONDS));
				assertThrows(TimeoutException.class, () -> snapshot.get(100, TimeUnit.MILLISECONDS));
				assertThrows(TimeoutException.class, () -> page.get(100, TimeUnit.MILLISECONDS));
				release.countDown();
				assertTrue(removal.get(10, TimeUnit.SECONDS));
				var value = (EventReadResult.Snapshot) snapshot.get(10, TimeUnit.SECONDS).body();
				assertEquals("3", value.cursor());
				assertEquals("2", value.minAfter());
				assertEquals(List.of("3"), value.items().stream().map(SecurityEvent::sequence).toList());
				assertEquals(EventReadResult.Outcome.EXPIRED, page.get(10, TimeUnit.SECONDS).outcome());
			} finally {
				release.countDown();
			}
			var token = cookie.substring(cookie.indexOf('=') + 1);
			var session = handler.validate(token);
			time.set(session.getCertificate().getLoginTime().toInstant().plusSeconds(1800));
			get(client, app, cookie, "/events/snapshot", 401);
			get(client, app, cookie, "/events?after=2", 401);
		}
	}

	private static EventReadResult readResult(IntruviaApplication app,
			li.strolch.privilege.model.Certificate certificate, EventReadArgument argument) {
		try (var tx = app.agent().openTx(certificate, "EventReadIT", true).rollbackOnFailure()) {
			return new EventReadSearch().read(tx, argument);
		}
	}

	private static EventReadResult read(IntruviaApplication app, li.strolch.privilege.model.Certificate certificate,
			boolean snapshot, long after, Long through, int limit) {
		var result = readResult(app, certificate, new EventReadArgument(snapshot, after, through, limit));
		assertEquals(result.getMessage(), EventReadResult.Outcome.OK, result.outcome());
		return result;
	}

	private static void seedMetrics(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "MetricsFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var now = Instant.now();
				var found = new SecurityEvent.Geo(GeoStatus.FOUND, "US", "United States", null, "Boston", 42.0, -71.0,
						null, null, null, null, null);
				var missing = new SecurityEvent.Geo(GeoStatus.NOT_FOUND, null, null, null, null, null, null, null, null,
						null, null, null);
				repository.addEvent(tx,
						new Fail2banEvent(UUID.randomUUID(), now.minusSeconds(120), "198.51.100.10", "sshd", 2).toEvent(
								"server-a", UUID.randomUUID(), 1, now, found));
				repository.addEvent(tx,
						new Fail2banEvent(UUID.randomUUID(), now.minusSeconds(60), "198.51.100.10", "sshd", 3).toEvent(
								"server-a", UUID.randomUUID(), 2, now, found));
				repository.addEvent(tx,
						new Fail2banEvent(UUID.randomUUID(), now.minusSeconds(20), "198.51.100.11", "web", 1).toEvent(
								"server-b", UUID.randomUUID(), 3, now, missing));
				repository.updateStreamState(tx, new EventStreamState("3", "0"));
				tx.commitOnClose();
			}
		});
	}

	private static void seed(IntruviaApplication app, long first, long last, long minimum) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "ReadFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				for (long sequence = first; ; sequence++) {
					var payload = new Fail2banEvent(UUID.randomUUID(), Instant.now(), "2001:db8::1",
							"<script>plain</script>", null);
					var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null,
							null, null, null, null);
					repository.addEvent(tx,
							payload.toEvent("server-a", UUID.randomUUID(), sequence, Instant.now(), geo));
					if (sequence == last)
						break;
				}
				repository.updateStreamState(tx, new EventStreamState(Long.toString(last), Long.toString(minimum)));
				tx.commitOnClose();
			}
		});
	}

	private static void seedOccurrenceWindow(IntruviaApplication app, long first, long last) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "OccurrenceWindowFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var cutoff = Instant.parse("2026-12-01T00:00:00Z");
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				for (long sequence = first; ; sequence++) {
					Instant occurredAt = sequence == 1 ? cutoff : sequence % 5 == 0 ? cutoff.minusNanos(1) :
							cutoff.plusSeconds(sequence % 2 == 0 ? 10800 : 172800);
					var payload = new Fail2banEvent(UUID.randomUUID(), occurredAt, "2001:db8::1", "sshd", 1);
					repository.addEvent(tx, payload.toEvent("server-a", UUID.randomUUID(), sequence, Instant.now(), geo));
					if (sequence == last)
						break;
				}
				repository.updateStreamState(tx, new EventStreamState(Long.toString(last), "0"));
				tx.commitOnClose();
			}
		});
	}

	private static void seedIpSearch(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "IpSearchFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				for (long sequence = 1; sequence <= 1005; sequence++) {
					String ip = switch ((int) sequence) {
						case 1 -> "198.51.100.1";
						case 2, 600, 1004 -> "2001:db8::1";
						case 3 -> "2001:db8::10";
						default -> "192.0.2.1";
					};
					var payload = new Fail2banEvent(UUID.randomUUID(), Instant.now(), ip, "<script>plain</script>", 1);
					repository.addEvent(tx,
							payload.toEvent("server-a", UUID.randomUUID(), sequence, Instant.now(), geo));
				}
				repository.updateStreamState(tx, new EventStreamState("1005", "0"));
				tx.commitOnClose();
			}
		});
	}

	private static void seedNewestSearchEvents(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "NewestSearchFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				List<String> occurredAt = List.of("2026-12-01T09:00:00Z", "2026-12-01T12:00:00Z",
						"2026-12-01T12:00:00Z", "2026-12-01T11:00:00Z");
				for (int index = 0; index < occurredAt.size(); index++) {
					long sequence = index + 1L;
					var payload = new Fail2banEvent(UUID.randomUUID(), Instant.parse(occurredAt.get(index)),
							"198.51.100.77", "sshd", 1);
					repository.addEvent(tx,
							payload.toEvent("edge-newest", UUID.randomUUID(), sequence, Instant.now(), geo));
				}
				repository.updateStreamState(tx, new EventStreamState("4", "0"));
				tx.commitOnClose();
			}
		});
	}

	private static void seedNewestSearchEvent(IntruviaApplication app, long sequence, String occurredAt)
			throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "NewestSearchLaterEvent", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var state = repository.streamState(tx);
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				var payload = new Fail2banEvent(UUID.randomUUID(), Instant.parse(occurredAt), "198.51.100.77", "sshd", 1);
				repository.addEvent(tx, payload.toEvent("edge-newest", UUID.randomUUID(), sequence, Instant.now(), geo));
				repository.updateStreamState(tx,
						new EventStreamState(Long.toString(sequence), state.minAfter()));
				tx.commitOnClose();
			}
		});
	}

	private static void seedMachineSearch(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "MachineSearchFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				for (long sequence = 1; sequence <= 1005; sequence++) {
					Instant now = Instant.now();
					String machine = switch ((int) sequence) {
						case 2, 600, 1004 -> "edge-primary";
						case 3 -> "edge-primary-extra";
						default -> "edge-other";
					};
					IngestEvent payload = sequence == 600 ?
							new CrowdSecEvent(sequence, now, "2001:db8::1", "crowdsecurity/test") :
							new Fail2banEvent(UUID.randomUUID(), now, "2001:db8::1", "sshd", 1);
					repository.addEvent(tx, payload.toEvent(machine, UUID.randomUUID(), sequence, now, geo));
				}
				repository.updateStreamState(tx, new EventStreamState("1005", "0"));
				tx.commitOnClose();
			}
		});
	}

	private static void seedMachineEvent(IntruviaApplication app, long sequence, String instanceId) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app
					.agent()
					.openTx(ctx.getCertificate(), "MachineSearchLaterEvent", false)
					.rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var state = repository.streamState(tx);
				var now = Instant.now();
				var geo = new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null,
						null, null, null);
				var payload = new CrowdSecEvent(sequence, now, "198.51.100.1", "crowdsecurity/test");
				repository.addEvent(tx, payload.toEvent(instanceId, UUID.randomUUID(), sequence, now, geo));
				repository.updateStreamState(tx, new EventStreamState(Long.toString(sequence), state.minAfter()));
				tx.commitOnClose();
			}
		});
	}

	/**
	 * Test-only prefix deletion under the production lock; automatic retention is task 013.
	 */
	private static void prune(IntruviaApplication app, long through) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "ReadPruningFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				var state = repository.streamState(tx);
				tx
						.streamResources(TYPE_SECURITY_EVENT)
						.filter(event -> event.getLong(BAG_ENVELOPE, PARAM_SEQUENCE) <= through)
						.toList()
						.forEach(tx::remove);
				repository.updateStreamState(tx,
						new EventStreamState(state.lastCommittedSequence(), Long.toString(through)));
				tx.commitOnClose();
			}
		});
	}

	private static void await(CyclicBarrier barrier) {
		try {
			barrier.await(10, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError(e);
		} catch (BrokenBarrierException | TimeoutException e) {
			throw new AssertionError(e);
		}
	}

	private static void await(CountDownLatch latch) {
		try {
			assertTrue(latch.await(20, TimeUnit.SECONDS));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError(e);
		}
	}

	private static URI uri(IntruviaApplication app, String path) {
		return URI.create("http://127.0.0.1:" + app.port() + "/api/v1" + path);
	}

	private static String login(HttpClient client, IntruviaApplication app, String username) throws Exception {
		var request = HttpRequest
				.newBuilder(uri(app, "/session"))
				.header("Origin", ORIGIN)
				.header("X-Intruvia-CSRF", "1")
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(
						"{\"username\":\"" + username + "\",\"password\":\"viewer-test-password\"}"))
				.build();
		var response = client.send(request, HttpResponse.BodyHandlers.ofString());
		assertEquals(response.body(), 200, response.statusCode());
		return response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
	}

	private static JsonObject get(HttpClient client, IntruviaApplication app, String cookie, String path, int status)
			throws Exception {
		var request = HttpRequest
				.newBuilder(uri(app, path))
				.header("Cookie", cookie)
				.timeout(Duration.ofSeconds(10))
				.GET()
				.build();
		var response = client.send(request, HttpResponse.BodyHandlers.ofString());
		assertEquals(response.body(), status, response.statusCode());
		assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
		JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
		if (status >= 400) {
			var error = json.getAsJsonObject("error");
			assertEquals(Set.of("code", "message", "requestId"), error.keySet());
			UUID.fromString(error.get("requestId").getAsString());
			assertFalse(response.body().contains("Exception"));
		}
		return json;
	}

	private static void assertString(JsonObject json, String key, String expected) {
		assertTrue(json.getAsJsonPrimitive(key).isString());
		assertEquals(expected, json.get(key).getAsString());
	}

	private static void assertSequences(JsonObject json, long first, long last) {
		var items = json.getAsJsonArray("items");
		assertEquals(last - first + 1, items.size());
		for (int i = 0; i < items.size(); i++) {
			var event = items.get(i).getAsJsonObject();
			assertString(event, "sequence", Long.toString(first + i));
			assertEquals(Set.of("schemaVersion", "id", "sequence", "source", "category", "action", "occurredAt",
					"receivedAt", "subject", "observer", "attributes", "geo"), event.keySet());
			assertEquals(1, event.get("schemaVersion").getAsInt());
			assertEquals("2001:db8::1", event.getAsJsonObject("subject").get("ip").getAsString());
			assertTrue(event.getAsJsonObject("geo").get("latitude").isJsonNull());
			assertEquals("<script>plain</script>",
					event.getAsJsonObject("attributes").getAsJsonObject("fail2ban").get("jail").getAsString());
		}
	}

	private static void assertMachineSequences(JsonObject json, long first, long last) {
		var items = json.getAsJsonArray("items");
		assertEquals(last - first + 1, items.size());
		for (int i = 0; i < items.size(); i++) {
			var event = items.get(i).getAsJsonObject();
			assertString(event, "sequence", Long.toString(first + i));
			assertEquals("2001:db8::1", event.getAsJsonObject("subject").get("ip").getAsString());
		}
	}

	private static void assertEventSequencesInOrder(JsonObject json, long... expected) {
		var items = json.getAsJsonArray("items");
		assertEquals(expected.length, items.size());
		for (int index = 0; index < expected.length; index++)
			assertString(items.get(index).getAsJsonObject(), "sequence", Long.toString(expected[index]));
	}

	private static void assertOccurrenceBound(JsonObject json, Instant since) {
		for (var item : json.getAsJsonArray("items"))
			assertFalse(Instant.parse(item.getAsJsonObject().get("occurredAt").getAsString()).isBefore(since));
	}
}
