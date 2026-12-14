// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import li.intruvia.core.model.EventStreamState;
import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import li.intruvia.core.persistence.IpManagementRepository;
import li.intruvia.core.read.EventReadSearch;
import li.strolch.model.Resource;
import org.junit.Test;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;
import static li.intruvia.core.model.ModelConstants.*;

public class IpManagementIT {
	private static final String ORIGIN = "https://intruvia.example.org";

	@Test(timeout = 60000)
	public void administratorIpStateIsCanonicalPersistentAndFilteredOnlyFromMapReads() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			ViewerSessionIT.addAdministrator(database);
			String reallowedAt;
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				seed(app);
				String adminCookie = login(client, app, "admin", "admin-test-password");
				String viewerCookie = login(client, app, "viewer", "viewer-test-password");
				var adminHeaders = ViewerSessionIT.headers("Cookie", adminCookie);
				var viewerCertificate = app.agent().getPrivilegeHandler().getPrivilegeHandler().authenticate("viewer",
						"viewer-test-password".toCharArray(), "intruvia-viewer", li.strolch.privilege.model.Usage.ANY,
						false);
				try (var tx = app.agent().openTx(viewerCertificate, "ReadIpManagementFlags", true).rollbackOnFailure()) {
					EventStreamLock.acquire(tx);
					assertTrue(new IpManagementRepository().removedIps(tx, EventReadSearch.READ_PRIVILEGE,
							EventReadSearch.READ_PRIVILEGE).isEmpty());
				}

				assertEquals(403, state(client, app, viewerCookie, "203.0.113.1").statusCode());
				assertEquals(403, ViewerSessionIT.adminSend(client, app, "GET", "/admin/ip-state/allowlisted", "",
						Map.of("Cookie", viewerCookie)).statusCode());
				assertEquals(403, update(client, app, "203.0.113.1", "not allowed", true, false,
						ViewerSessionIT.headers("Cookie", viewerCookie)).statusCode());
				var missingCsrf = new HashMap<>(adminHeaders);
				missingCsrf.remove("X-Intruvia-CSRF");
				assertEquals(403, update(client, app, "203.0.113.1", "missing CSRF", true, false, missingCsrf)
						.statusCode());
				assertEquals(403, update(client, app, "203.0.113.1", "wrong origin", true, false,
						ViewerSessionIT.headers("Cookie", adminCookie, "Origin", "https://evil.example"))
						.statusCode());
				ViewerSessionIT.check(update(client, app, "host.example", "Invalid address", true, false, adminHeaders),
						400);
				ViewerSessionIT.check(update(client, app, "203.0.113.1", "  ", true, false, adminHeaders), 400);
				ViewerSessionIT.check(update(client, app, "203.0.113.1", "bad\ncomment", true, false, adminHeaders), 400);
				JsonObject untouched = readState(client, app, adminCookie, "203.0.113.1");
				assertFalse(untouched.get("removed").getAsBoolean());
				assertEquals("", untouched.get("comment").getAsString());

				JsonObject ipv4 = JsonParser.parseString(update(client, app, "203.0.113.1", "Known scanner noise", true,
						false, adminHeaders).body()).getAsJsonObject();
				assertEquals(Set.of("ip", "comment", "removed", "allowlisted", "allowlistedAt", "allowlistedBy"),
						ipv4.keySet());
				assertEquals("203.0.113.1", ipv4.get("ip").getAsString());
				assertTrue(ipv4.get("removed").getAsBoolean());
				app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
					try (var tx = app.agent().openTx(ctx.getCertificate(), "IpManagementRollback", false)
							.rollbackOnFailure()) {
						EventStreamLock.acquire(tx);
						new IpManagementRepository().update(tx, "203.0.113.1", "Uncommitted state", false, true);
					}
				});
				JsonObject afterRollback = readState(client, app, adminCookie, "203.0.113.1");
				assertEquals("Known scanner noise", afterRollback.get("comment").getAsString());
				assertTrue(afterRollback.get("removed").getAsBoolean());
				assertFalse(afterRollback.get("allowlisted").getAsBoolean());
				JsonObject ipv6 = JsonParser.parseString(update(client, app, "2001:0db8:0:0:0:0:0:1",
						"Threat feed exception", false, true, adminHeaders).body()).getAsJsonObject();
				assertEquals("2001:db8::1", ipv6.get("ip").getAsString());
				assertFalse(ipv6.get("removed").getAsBoolean());
				assertTrue(ipv6.get("allowlisted").getAsBoolean());
				String firstAllowlistedAt = ipv6.get("allowlistedAt").getAsString();
				assertEquals("admin", ipv6.get("allowlistedBy").getAsString());
				java.time.Instant.parse(firstAllowlistedAt);
				update(client, app, "203.0.113.1", "Known scanner noise", true, true, adminHeaders);
				JsonObject allowlist = get(client, app, adminCookie, "/admin/ip-state/allowlisted", 200);
				assertEquals(2, allowlist.getAsJsonArray("items").size());
				assertEquals("203.0.113.1", allowlist.getAsJsonArray("items").get(0).getAsJsonObject()
						.get("ip").getAsString());
				assertEquals("2001:db8::1", allowlist.getAsJsonArray("items").get(1).getAsJsonObject()
						.get("ip").getAsString());
				JsonObject listed = allowlist.getAsJsonArray("items").get(1).getAsJsonObject();
				assertEquals("2001:db8::1", listed.get("ip").getAsString());
				assertEquals("Threat feed exception", listed.get("comment").getAsString());
				assertEquals(firstAllowlistedAt, listed.get("allowlistedAt").getAsString());
				assertEquals("admin", listed.get("allowlistedBy").getAsString());
				JsonObject edited = JsonParser.parseString(update(client, app, "2001:db8::1", "Still approved", false,
						true, adminHeaders).body()).getAsJsonObject();
				assertEquals("Still approved", edited.get("comment").getAsString());
				assertEquals(firstAllowlistedAt, edited.get("allowlistedAt").getAsString());
				assertEquals("admin", edited.get("allowlistedBy").getAsString());
				app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
					try (var tx = app.agent().openTx(ctx.getCertificate(), "RemoveLegacyIpAuditFields", false)
							.rollbackOnFailure()) {
						EventStreamLock.acquire(tx);
						Resource resource = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId("2001:db8::1"));
						resource = tx.readLock(resource);
						var parameters = resource.getParameterBag(BAG_PARAMETERS, false);
						parameters.removeParameter(PARAM_ALLOWLISTED_AT);
						parameters.removeParameter(PARAM_ALLOWLISTED_BY);
						tx.update(resource);
						tx.commitOnClose();
					}
				});
				JsonObject legacy = readState(client, app, adminCookie, "2001:db8::1");
				assertUnknown(legacy, "allowlistedAt");
				assertUnknown(legacy, "allowlistedBy");
				JsonObject legacyListed = get(client, app, adminCookie, "/admin/ip-state/allowlisted", 200)
						.getAsJsonArray("items").get(1).getAsJsonObject();
				assertUnknown(legacyListed, "allowlistedAt");
				assertUnknown(legacyListed, "allowlistedBy");
				JsonObject legacyEdited = JsonParser.parseString(update(client, app, "2001:db8::1", "Legacy review",
						false, true, adminHeaders).body()).getAsJsonObject();
				assertUnknown(legacyEdited, "allowlistedAt");
				assertUnknown(legacyEdited, "allowlistedBy");
				assertEquals("192.0.2.1", JsonParser.parseString(update(client, app, "::ffff:192.0.2.1",
						"Mapped IPv4 form", false, false, adminHeaders).body()).getAsJsonObject().get("ip").getAsString());
				assertEquals("2001:db8::1", readState(client, app, adminCookie, "2001:db8::1").get("ip")
						.getAsString());

				JsonObject snapshot = get(client, app, viewerCookie, "/events/snapshot", 200);
				assertEquals(1, snapshot.getAsJsonArray("items").size());
				assertEquals("2001:db8::1", snapshot.getAsJsonArray("items").get(0).getAsJsonObject()
						.getAsJsonObject("subject").get("ip").getAsString());
				JsonObject matchingIp = get(client, app, viewerCookie,
						"/events/search?ip=203.0.113.1&limit=100", 200);
				assertEquals(1, matchingIp.getAsJsonArray("items").size());
				JsonObject matchingMachine = get(client, app, viewerCookie,
						"/events/search?machine=edge-primary&limit=100", 200);
				assertEquals(2, matchingMachine.getAsJsonArray("items").size());
				assertEquals(2, get(client, app, viewerCookie, "/events/metrics", 200).get("events").getAsLong());

				update(client, app, "2001:db8::1", "Hide both observations", true, true, adminHeaders);
				JsonObject filtered = get(client, app, viewerCookie, "/events?after=0&limit=10", 200);
				assertTrue(filtered.getAsJsonArray("items").isEmpty());
				assertEquals("2", filtered.get("nextAfter").getAsString());
				assertEquals("2", filtered.get("through").getAsString());
				assertFalse(filtered.get("hasMore").getAsBoolean());
				assertEquals("2", get(client, app, viewerCookie, "/events/snapshot", 200).get("cursor").getAsString());
				assertEquals(2, get(client, app, viewerCookie,
						"/events/search?machine=edge-primary&limit=100", 200).getAsJsonArray("items").size());

				update(client, app, "203.0.113.1", "Restore map visibility", false, false, adminHeaders);
				update(client, app, "2001:db8::1", "Restore all visibility", false, false, adminHeaders);
				assertEquals(2, get(client, app, viewerCookie, "/events/snapshot", 200).getAsJsonArray("items").size());
				assertTrue(get(client, app, adminCookie, "/admin/ip-state/allowlisted", 200)
						.getAsJsonArray("items").isEmpty());
				JsonObject reallowed = JsonParser.parseString(update(client, app, "2001:db8::1", "Reapproved", false,
						true, adminHeaders).body()).getAsJsonObject();
				reallowedAt = reallowed.get("allowlistedAt").getAsString();
				assertNotEquals(firstAllowlistedAt, reallowedAt);
				assertEquals("admin", reallowed.get("allowlistedBy").getAsString());
			}

			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				String adminCookie = login(client, app, "admin", "admin-test-password");
				JsonObject persisted = readState(client, app, adminCookie, "203.0.113.1");
				assertEquals("Restore map visibility", persisted.get("comment").getAsString());
				assertFalse(persisted.get("removed").getAsBoolean());
				JsonObject persistedAllowlist = readState(client, app, adminCookie, "2001:db8::1");
				assertTrue(persistedAllowlist.get("allowlisted").getAsBoolean());
				assertEquals(reallowedAt, persistedAllowlist.get("allowlistedAt").getAsString());
				assertEquals("admin", persistedAllowlist.get("allowlistedBy").getAsString());
			}
		}
	}

	@Test(timeout = 60000)
	public void administratorCanRemoveAllowlistWithoutChangingOtherIpState() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			ViewerSessionIT.addAdministrator(database);
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				seed(app);
				String adminCookie = login(client, app, "admin", "admin-test-password");
				String viewerCookie = login(client, app, "viewer", "viewer-test-password");
				var adminHeaders = ViewerSessionIT.headers("Cookie", adminCookie);
				String ip = "2001:db8::1";
				update(client, app, "2001:0db8:0:0:0:0:0:1", "Keep this note", true, true, adminHeaders);
				app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
					try (var tx = app.agent().openTx(ctx.getCertificate(), "RemoveIpAuditMetadata", false)
							.rollbackOnFailure()) {
						EventStreamLock.acquire(tx);
						Resource resource = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId(ip));
						resource = tx.readLock(resource);
						var parameters = resource.getParameterBag(BAG_PARAMETERS, false);
						parameters.removeParameter(PARAM_ALLOWLISTED_AT);
						parameters.removeParameter(PARAM_ALLOWLISTED_BY);
						tx.update(resource);
						tx.commitOnClose();
					}
				});

				assertEquals(403, removeAllowlisted(client, app, ip, Map.of("Cookie", viewerCookie)).statusCode());
				var missingCsrf = new HashMap<>(adminHeaders);
				missingCsrf.remove("X-Intruvia-CSRF");
				assertEquals(403, removeAllowlisted(client, app, ip, missingCsrf).statusCode());
				assertEquals(403, removeAllowlisted(client, app, ip,
						ViewerSessionIT.headers("Cookie", adminCookie, "Origin", "https://evil.example")).statusCode());
				ViewerSessionIT.check(removeAllowlisted(client, app, "host.example", adminHeaders), 400);

				ViewerSessionIT.check(removeAllowlisted(client, app, "2001:0db8:0:0:0:0:0:1", adminHeaders), 204);
				ViewerSessionIT.check(removeAllowlisted(client, app, ip, adminHeaders), 204);
				JsonObject state = readState(client, app, adminCookie, ip);
				assertEquals("Keep this note", state.get("comment").getAsString());
				assertTrue(state.get("removed").getAsBoolean());
				assertFalse(state.get("allowlisted").getAsBoolean());
				assertUnknown(state, "allowlistedAt");
				assertUnknown(state, "allowlistedBy");
				assertTrue(get(client, app, adminCookie, "/admin/ip-state/allowlisted", 200)
						.getAsJsonArray("items").isEmpty());
				assertEquals(1, get(client, app, viewerCookie,
						"/events/search?ip=" + URLEncoder.encode(ip, StandardCharsets.UTF_8) + "&limit=100", 200)
						.getAsJsonArray("items").size());

				String missingIp = "198.51.100.250";
				ViewerSessionIT.check(removeAllowlisted(client, app, missingIp, adminHeaders), 204);
				app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
					try (var tx = app.agent().openTx(ctx.getCertificate(), "CheckMissingIpNotCreated", true)
							.rollbackOnFailure()) {
						assertNull(tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId(missingIp)));
					}
				});
			}

			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				String adminCookie = login(client, app, "admin", "admin-test-password");
				JsonObject persisted = readState(client, app, adminCookie, "2001:db8::1");
				assertEquals("Keep this note", persisted.get("comment").getAsString());
				assertTrue(persisted.get("removed").getAsBoolean());
				assertFalse(persisted.get("allowlisted").getAsBoolean());
				assertUnknown(persisted, "allowlistedAt");
				assertUnknown(persisted, "allowlistedBy");
			}
		}
	}

	@Test(timeout = 60000)
	public void administratorCanAddAndEditAllowlistedAddressesWithoutLosingIndependentState() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			ViewerSessionIT.addAdministrator(database);
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				seed(app);
				String adminCookie = login(client, app, "admin", "admin-test-password");
				String viewerCookie = login(client, app, "viewer", "viewer-test-password");
				var adminHeaders = ViewerSessionIT.headers("Cookie", adminCookie);
				var viewerHeaders = ViewerSessionIT.headers("Cookie", viewerCookie);

				assertEquals(403, setAllowlistEntry(client, app, "2001:db8::5", "Blocked", null, viewerHeaders)
						.statusCode());
				var missingCsrf = new HashMap<>(adminHeaders);
				missingCsrf.remove("X-Intruvia-CSRF");
				assertEquals(403, setAllowlistEntry(client, app, "2001:db8::5", "Blocked", null, missingCsrf)
						.statusCode());
				assertEquals(403, setAllowlistEntry(client, app, "2001:db8::5", "Blocked", null,
					ViewerSessionIT.headers("Cookie", adminCookie, "Origin", "https://evil.example")).statusCode());
				ViewerSessionIT.check(setAllowlistEntry(client, app, "host.example", "Invalid address", null, adminHeaders),
					400);
				ViewerSessionIT.check(setAllowlistEntry(client, app, "2001:db8::5", " ", null, adminHeaders), 400);

				JsonObject added = JsonParser.parseString(setAllowlistEntry(client, app, "2001:0db8:0:0:0:0:0:5",
					"New IPv6 entry", null, adminHeaders).body()).getAsJsonObject();
				assertEquals("2001:db8::5", added.get("ip").getAsString());
				assertEquals("New IPv6 entry", added.get("comment").getAsString());
				assertTrue(added.get("allowlisted").getAsBoolean());
				assertFalse(added.get("removed").getAsBoolean());
				String firstAllowlistedAt = added.get("allowlistedAt").getAsString();
				assertEquals("admin", added.get("allowlistedBy").getAsString());
				Instant.parse(firstAllowlistedAt);
				assertEquals(409, setAllowlistEntry(client, app, "2001:db8::5", "Duplicate", null, adminHeaders)
						.statusCode());
				JsonObject mappedIpv4 = JsonParser.parseString(setAllowlistEntry(client, app, "::ffff:192.0.2.15",
					"Mapped IPv4 entry", null, adminHeaders).body()).getAsJsonObject();
				assertEquals("192.0.2.15", mappedIpv4.get("ip").getAsString());
				assertEquals(409, setAllowlistEntry(client, app, "192.0.2.15", "Canonical duplicate", null, adminHeaders)
						.statusCode());

				update(client, app, "203.0.113.55", "Destination note", true, false, adminHeaders);
				JsonObject destination = JsonParser.parseString(setAllowlistEntry(client, app, "203.0.113.55",
					"Allowlisted destination", null, adminHeaders).body()).getAsJsonObject();
				assertEquals("Allowlisted destination", destination.get("comment").getAsString());
				assertTrue(destination.get("removed").getAsBoolean());
				assertTrue(destination.get("allowlisted").getAsBoolean());
				JsonObject destinationEdit = JsonParser.parseString(setAllowlistEntry(client, app, "203.0.113.55",
					"Updated destination description", "203.0.113.55", adminHeaders).body()).getAsJsonObject();
				assertEquals("Updated destination description", destinationEdit.get("comment").getAsString());
				assertTrue(destinationEdit.get("removed").getAsBoolean());
				assertEquals(destination.get("allowlistedAt").getAsString(),
					destinationEdit.get("allowlistedAt").getAsString());

				update(client, app, "203.0.113.1", "Source note", true, true, adminHeaders);
				JsonObject blockedMove = new JsonObject();
				blockedMove.addProperty("ip", "203.0.113.55");
				blockedMove.addProperty("comment", "Must not replace destination");
				blockedMove.addProperty("originalIp", "203.0.113.1");
				assertEquals(409, setAllowlistEntry(client, app, blockedMove, adminHeaders).statusCode());
				assertEquals("Updated destination description", readState(client, app, adminCookie, "203.0.113.55")
					.get("comment").getAsString());
				assertTrue(readState(client, app, adminCookie, "203.0.113.1").get("allowlisted").getAsBoolean());
				update(client, app, "198.51.100.12", "IPv4 source note", true, true, adminHeaders);
				JsonObject moved = JsonParser.parseString(setAllowlistEntry(client, app, "2001:0db8::12",
					"Moved description", "198.51.100.12", adminHeaders).body()).getAsJsonObject();
				assertEquals("2001:db8::12", moved.get("ip").getAsString());
				assertEquals("Moved description", moved.get("comment").getAsString());
				assertTrue(moved.get("allowlisted").getAsBoolean());
				assertFalse(moved.get("removed").getAsBoolean());
				assertEquals("admin", moved.get("allowlistedBy").getAsString());
				JsonObject oldSource = readState(client, app, adminCookie, "198.51.100.12");
				assertEquals("IPv4 source note", oldSource.get("comment").getAsString());
				assertTrue(oldSource.get("removed").getAsBoolean());
				assertFalse(oldSource.get("allowlisted").getAsBoolean());
				assertUnknown(oldSource, "allowlistedAt");
				assertUnknown(oldSource, "allowlistedBy");
				assertEquals(409, setAllowlistEntry(client, app, "2001:db8::12", "Stale edit", "198.51.100.12",
					adminHeaders).statusCode());
				JsonObject sameAddress = JsonParser.parseString(setAllowlistEntry(client, app, "2001:0db8::12",
					"Updated description", "2001:db8::12", adminHeaders).body()).getAsJsonObject();
				assertEquals("Updated description", sameAddress.get("comment").getAsString());
				assertEquals(moved.get("allowlistedAt").getAsString(), sameAddress.get("allowlistedAt").getAsString());
				assertEquals("admin", sameAddress.get("allowlistedBy").getAsString());
				assertEquals(409, setAllowlistEntry(client, app, "2001:db8::12", "Missing source",
					"2001:db8::13", adminHeaders).statusCode());
				assertEquals("Updated description", readState(client, app, adminCookie, "2001:db8::12")
					.get("comment").getAsString());
			}
		}
	}

	@Test(timeout = 60000)
	public void allowlistedAddressesAreSortedNumericallyAfterAdditionAndEdit() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			ViewerSessionIT.addAdministrator(database);
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				seed(app);
				String adminCookie = login(client, app, "admin", "admin-test-password");
				var adminHeaders = ViewerSessionIT.headers("Cookie", adminCookie);

				String[] insertionOrder = {"2001:db8::10", "192.0.2.10", "ffff::1", "192.0.2.2", "2001:db8::2",
						"255.255.255.255", "10.0.0.1"};
				for (String ip : insertionOrder)
					ViewerSessionIT.check(setAllowlistEntry(client, app, ip, "Description " + ip, null, adminHeaders), 200);

				JsonObject allowlist = get(client, app, adminCookie, "/admin/ip-state/allowlisted", 200);
				assertAllowlistOrder(allowlist, "10.0.0.1", "192.0.2.2", "192.0.2.10", "255.255.255.255",
						"2001:db8::2", "2001:db8::10", "ffff::1");
				JsonObject lowIpv4 = allowlist.getAsJsonArray("items").get(1).getAsJsonObject();
				assertEquals("Description 192.0.2.2", lowIpv4.get("comment").getAsString());
				assertEquals("admin", lowIpv4.get("allowlistedBy").getAsString());

				JsonObject moved = JsonParser.parseString(setAllowlistEntry(client, app, "2001:0db8:0:0:0:0:0:1",
						"Moved IPv4 address", "192.0.2.2", adminHeaders).body()).getAsJsonObject();
				assertEquals("2001:db8::1", moved.get("ip").getAsString());
				JsonObject editedAllowlist = get(client, app, adminCookie, "/admin/ip-state/allowlisted", 200);
				assertAllowlistOrder(editedAllowlist, "10.0.0.1", "192.0.2.10", "255.255.255.255", "2001:db8::1",
						"2001:db8::2", "2001:db8::10", "ffff::1");
				JsonObject movedEntry = editedAllowlist.getAsJsonArray("items").get(3).getAsJsonObject();
				assertEquals("Moved IPv4 address", movedEntry.get("comment").getAsString());
				assertEquals("admin", movedEntry.get("allowlistedBy").getAsString());
				assertFalse(readState(client, app, adminCookie, "192.0.2.2").get("allowlisted").getAsBoolean());
			}
		}
	}

	private static void seed(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "IpManagementFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				Instant now = Instant.now();
				repository.addEvent(tx, event(1, "203.0.113.1", now));
				repository.addEvent(tx, event(2, "2001:db8::1", now));
				repository.updateStreamState(tx, new EventStreamState("2", "0"));
				tx.commitOnClose();
			}
		});
	}

	private static SecurityEvent event(long sequence, String ip, Instant now) {
		return new SecurityEvent(1, UUID.randomUUID(), Long.toString(sequence),
				new SecurityEvent.Source("fail2ban", "edge-primary", UUID.randomUUID()), "network.security", "ban",
				now.toString(), now.toString(), new SecurityEvent.Subject(ip), new SecurityEvent.Observer("edge-primary"),
				new SecurityEvent.Attributes(new SecurityEvent.Fail2ban("sshd", 1)),
				new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null, null, null,
						null));
	}

	private static String resourceId(String ip) {
		return "ip-" + Base64.getUrlEncoder().withoutPadding().encodeToString(ip.getBytes(StandardCharsets.UTF_8));
	}

	private static void assertUnknown(JsonObject object, String field) {
		assertTrue(!object.has(field) || object.get(field).isJsonNull() || object.get(field).getAsString().isBlank());
	}

	private static String login(HttpClient client, IntruviaApplication app, String username, String password)
			throws Exception {
		var response = ViewerSessionIT.check(ViewerSessionIT.send(client, app, "POST",
				"{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}",
				ViewerSessionIT.headers()), 200);
		return ViewerSessionIT.cookie(response);
	}

	private static HttpResponse<String> state(HttpClient client, IntruviaApplication app, String cookie, String ip)
			throws Exception {
		return ViewerSessionIT.adminSend(client, app, "GET", "/admin/ip-state?ip=" +
				URLEncoder.encode(ip, StandardCharsets.UTF_8), "", Map.of("Cookie", cookie));
	}

	private static JsonObject readState(HttpClient client, IntruviaApplication app, String cookie, String ip)
			throws Exception {
		return JsonParser.parseString(ViewerSessionIT.check(state(client, app, cookie, ip), 200).body())
				.getAsJsonObject();
	}

	private static HttpResponse<String> update(HttpClient client, IntruviaApplication app, String ip, String comment,
			boolean removed, boolean allowlisted, Map<String, String> headers) throws Exception {
		var body = new JsonObject();
		body.addProperty("ip", ip);
		body.addProperty("comment", comment);
		body.addProperty("removed", removed);
		body.addProperty("allowlisted", allowlisted);
		return ViewerSessionIT.adminSend(client, app, "PUT", "/admin/ip-state", body.toString(), headers);
	}

	private static HttpResponse<String> removeAllowlisted(HttpClient client, IntruviaApplication app, String ip,
			Map<String, String> headers) throws Exception {
		String path = "/admin/ip-state/allowlisted?ip=" + URLEncoder.encode(ip, StandardCharsets.UTF_8);
		return ViewerSessionIT.adminSend(client, app, "DELETE", path, "", headers);
	}

	private static HttpResponse<String> setAllowlistEntry(HttpClient client, IntruviaApplication app, String ip,
			String comment, String originalIp, Map<String, String> headers) throws Exception {
		var body = new JsonObject();
		body.addProperty("ip", ip);
		body.addProperty("comment", comment);
		if (originalIp != null)
			body.addProperty("originalIp", originalIp);
		return setAllowlistEntry(client, app, body, headers);
	}

	private static HttpResponse<String> setAllowlistEntry(HttpClient client, IntruviaApplication app, JsonObject body,
			Map<String, String> headers) throws Exception {
		return ViewerSessionIT.adminSend(client, app, "PUT", "/admin/ip-state/allowlisted", body.toString(), headers);
	}

	private static JsonObject get(HttpClient client, IntruviaApplication app, String cookie, String path, int status)
			throws Exception {
		return JsonParser.parseString(ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "GET", path, "",
				Map.of("Cookie", cookie)), status).body()).getAsJsonObject();
	}

	private static void assertAllowlistOrder(JsonObject response, String... expectedIps) {
		var items = response.getAsJsonArray("items");
		assertEquals(expectedIps.length, items.size());
		for (int i = 0; i < expectedIps.length; i++)
			assertEquals(expectedIps[i], items.get(i).getAsJsonObject().get("ip").getAsString());
	}
}