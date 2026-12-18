// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.EventStreamState;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import li.intruvia.rest.session.AdministrationResource;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.Test;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

public class FirewallFeedIT {
	private static final String ORIGIN = "https://intruvia.example.org";
	private static final String FIREWALL_USER = "intruvia-firewall-feed";
	private static final String FIREWALL_PRIVILEGE = "firewall-feed:read";

	@Test(timeout = 60000)
	public void scopedTokensGenerateFamilyFeedsAndSupportOverlapAndRevocation() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			ViewerSessionIT.addAdministrator(database);
			app.start();
			seed(app);

			var login = ViewerSessionIT.check(ViewerSessionIT.send(client, app, "POST",
					"{\"username\":\"admin\",\"password\":\"admin-test-password\"}", ViewerSessionIT.headers()), 200);
			String cookie = ViewerSessionIT.cookie(login);
			var adminHeaders = ViewerSessionIT.headers("Cookie", cookie);

			var unauthenticated = feed(client, app, "ipv4", null, null, Map.of());
			assertEquals(401, unauthenticated.statusCode());
			assertEquals("Bearer", unauthenticated.headers().firstValue("WWW-Authenticate").orElseThrow());

			String firstToken = issue(client, app, adminHeaders, "opnsense-edge-a");
			String secondToken = issue(client, app, adminHeaders, "opnsense-edge-b");
			assertTrue("Issued token must fit the OPNsense Bearer-token field",
					firstToken.matches("[A-Za-z0-9._-]{1,512}"));
			String firstRawToken = rawToken(firstToken);
			assertTrue(firstRawToken.matches("[A-Za-z0-9-]+:[A-Za-z0-9_+/=-]+"));
			var listing = ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "GET",
					"/admin/firewall-feeds/tokens", "", Map.of("Cookie", cookie)), 200);
			var listedTokens = JsonParser.parseString(listing.body()).getAsJsonObject().getAsJsonArray("tokens");
			assertEquals(2, listedTokens.size());
			assertFalse(listing.body().contains(firstToken));
			assertFalse(listing.body().contains(secondToken));
			var users = ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "GET", "/admin/users", "",
					Map.of("Cookie", cookie)), 200);
			assertFalse(users.body().contains(FIREWALL_USER));
			assertEquals(404, ViewerSessionIT.adminSend(client, app, "PUT",
					"/admin/users/" + FIREWALL_USER + "/password", "{\"password\":\"new-password\"}", adminHeaders)
					.statusCode());
			assertEquals(409, ViewerSessionIT.adminSend(client, app, "PUT",
					"/admin/users/" + FIREWALL_USER + "/state", "{\"state\":\"DISABLED\"}", adminHeaders)
					.statusCode());
			assertEquals(409, ViewerSessionIT.adminSend(client, app, "DELETE", "/admin/users/" + FIREWALL_USER, "",
					adminHeaders).statusCode());

			var firstCertificate = app.agent()
					.getPrivilegeHandler()
					.getPrivilegeHandler()
					.authenticatePersonalAccessToken(firstRawToken, "intruvia-firewall-feed");
			assertEquals(FIREWALL_USER, firstCertificate.getUsername());
			assertEquals(Set.of(FIREWALL_PRIVILEGE),
					app.agent().getPrivilegeHandler().validate(firstCertificate).getPrivileges().keySet());

			assertFeed(feed(client, app, "ipv4", firstToken, null, Map.of()),
					"198.51.100.10\n203.0.113.20\n");
			assertFeed(feed(client, app, "ipv4", null, null,
					Map.of("Authorization", "bEaReR " + firstToken)), "198.51.100.10\n203.0.113.20\n");
			assertFeed(feed(client, app, "ipv4", firstRawToken, null, Map.of()),
					"198.51.100.10\n203.0.113.20\n");
			assertFeed(feed(client, app, "ipv6", firstToken, null, Map.of()), "2001:db8::5\n");
			assertFeed(feed(client, app, "ipv4", firstToken, "days=30", Map.of()),
					"192.0.2.77\n198.51.100.10\n203.0.113.20\n");
			for (String days : new String[]{"0", "31", "01", "+7", "abc"})
				assertEquals(days, 400, feed(client, app, "ipv4", firstToken, "days=" + encode(days), Map.of())
						.statusCode());
			assertEquals(400, feed(client, app, "ipv4", firstToken, "days=7&days=8", Map.of()).statusCode());
			assertEquals(400, feed(client, app, "ipv4", firstToken, "days=7&unknown=1", Map.of()).statusCode());
			assertEquals(401, feed(client, app, "ipv4", null, "token=" + encode(firstToken), Map.of()).statusCode());
			assertEquals(401, feed(client, app, "ipv4", firstToken,
					"token=" + encode(firstToken), Map.of()).statusCode());
			assertEquals(401, feed(client, app, "ipv4", null, null,
					Map.of("Authorization", "Basic " + firstToken)).statusCode());
			assertEquals(401, feed(client, app, "ipv4", null, null,
					Map.of("Authorization", "Bearer not-a-pat")).statusCode());
			String tamperedToken = firstToken.substring(0, firstToken.length() - 1) +
					(firstToken.endsWith("A") ? "B" : "A");
			assertEquals(401, feed(client, app, "ipv4", tamperedToken, null, Map.of()).statusCode());
			assertEquals(401, feed(client, app, "ipv4", firstToken + "=", null, Map.of()).statusCode());
			var duplicateAuthorization = HttpRequest.newBuilder(URI.create(base(app) + "/firewall/ips/ipv4"))
					.header("Authorization", "Bearer " + firstToken)
					.header("Authorization", "Bearer " + secondToken)
					.GET()
					.build();
			assertEquals(401, client.send(duplicateAuthorization, HttpResponse.BodyHandlers.ofString()).statusCode());

			var ingestion = HttpRequest
					.newBuilder(URI.create(base(app) + "/fail2ban/events"))
					.header("Authorization", "Bearer " + firstToken)
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString("{}"))
					.build();
			assertEquals(401, client.send(ingestion, HttpResponse.BodyHandlers.ofString()).statusCode());
			var viewerRead = HttpRequest
					.newBuilder(URI.create(base(app) + "/events/snapshot?limit=1"))
					.header("Authorization", "Bearer " + firstToken)
					.GET()
					.build();
			assertEquals(401, client.send(viewerRead, HttpResponse.BodyHandlers.ofString()).statusCode());

			var revoke = ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "DELETE",
					"/admin/firewall-feeds/tokens/" + tokenId(firstToken), "", adminHeaders), 204);
			assertEquals(204, revoke.statusCode());
			assertEquals(401, feed(client, app, "ipv4", firstToken, null, Map.of()).statusCode());
			assertFeed(feed(client, app, "ipv4", secondToken, null, Map.of()), "198.51.100.10\n203.0.113.20\n");
		}
	}

	@Test(timeout = 60000)
	public void existingInstallationWithoutFirewallFeedRoleCanIssueOverlappingTokensAcrossRestart() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			var rolesPath = database.runtime.resolve("config/PrivilegeRoles.xml");
			String roles = Files.readString(rolesPath);
			String legacyRoles = roles.replaceAll("(?s)\\s*<Role name=\"FirewallFeed\">.*?</Role>", "");
			assertNotEquals("The fixture must represent a pre-feed runtime", roles, legacyRoles);
			Files.writeString(rolesPath, legacyRoles);
			ViewerSessionIT.addAdministrator(database);

			String firstToken;
			String secondToken;
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				var login = ViewerSessionIT.check(ViewerSessionIT.send(client, app, "POST",
						"{\"username\":\"admin\",\"password\":\"admin-test-password\"}", ViewerSessionIT.headers()), 200);
				String cookie = ViewerSessionIT.cookie(login);
				var adminHeaders = ViewerSessionIT.headers("Cookie", cookie);
				firstToken = issue(client, app, adminHeaders, "legacy-install-a");
				secondToken = issue(client, app, adminHeaders, "legacy-install-b");
				assertFeed(feed(client, app, "ipv4", firstToken, null, Map.of()), "");
				var listing = ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "GET",
						"/admin/firewall-feeds/tokens", "", adminHeaders), 200);
				assertEquals(2, JsonParser.parseString(listing.body()).getAsJsonObject().getAsJsonArray("tokens").size());
			}

			Path feedRoleFile = database.runtime.resolve("config/model/roles/FirewallFeed.xml");
			String migratedFeedRole = Files.readString(feedRoleFile);
			assertTrue(migratedFeedRole.contains("<Role name=\"FirewallFeed\">"));
			assertTrue(migratedFeedRole.contains("<Allow>firewall-feed:read</Allow>"));
			for (String roleName : List.of("agent", "AppUser", "Viewer", "Admin", "TokenOperator", "Producer"))
				assertTrue(Files.isRegularFile(database.runtime.resolve("config/model/roles/" + roleName + ".xml")));
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				assertEquals(migratedFeedRole, Files.readString(feedRoleFile));
				assertFeed(feed(client, app, "ipv4", firstToken, null, Map.of()), "");
				assertFeed(feed(client, app, "ipv6", secondToken, null, Map.of()), "");
				var certificate = app.agent()
						.getPrivilegeHandler()
						.getPrivilegeHandler()
						.authenticatePersonalAccessToken(rawToken(firstToken), FIREWALL_USER);
				assertEquals(Set.of(FIREWALL_PRIVILEGE),
						app.agent().getPrivilegeHandler().validate(certificate).getPrivileges().keySet());
			}
		}
	}

	@Test(timeout = 60000)
	public void failedTokenCreationLogsRequestIdAndReturnsAnOperationSpecificError() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			var rolesPath = database.runtime.resolve("config/PrivilegeRoles.xml");
			String roles = Files.readString(rolesPath);
			String withoutAddUser = roles.replaceAll(
					"(?s)\\s*<Privilege name=\"PrivilegeAddUser\" policy=\"UserAccessPrivilege\">.*?</Privilege>", "");
			assertNotEquals("The fixture must deny adding users", roles, withoutAddUser);
			Files.writeString(rolesPath, withoutAddUser);
			ViewerSessionIT.addAdministrator(database);

			var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory
					.getLogger(AdministrationResource.class);
			var appender = new ListAppender<ILoggingEvent>();
			appender.setContext(logger.getLoggerContext());
			appender.start();
			logger.addAppender(appender);
			String clientLabel = "never-log-this-feed-client";
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				var login = ViewerSessionIT.check(ViewerSessionIT.send(client, app, "POST",
						"{\"username\":\"admin\",\"password\":\"admin-test-password\"}", ViewerSessionIT.headers()), 200);
				String cookie = ViewerSessionIT.cookie(login);
				var response = ViewerSessionIT.adminSend(client, app, "POST", "/admin/firewall-feeds/tokens",
						"{\"name\":\"" + clientLabel + "\",\"validDays\":365}", ViewerSessionIT.headers("Cookie", cookie));
				assertEquals(response.body(), 503, response.statusCode());
				var error = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("error");
				assertEquals("firewall_feed_token_unavailable", error.get("code").getAsString());
				String requestId = error.get("requestId").getAsString();
				var logEvent = appender.list.stream()
						.filter(event -> event.getFormattedMessage().contains(requestId))
						.findFirst()
						.orElseThrow();
				assertTrue(logEvent.getFormattedMessage().contains("create firewall feed token"));
				assertFalse(logEvent.getFormattedMessage().contains(clientLabel));
				assertNotNull(logEvent.getThrowableProxy());
				assertTrue(logEvent.getThrowableProxy().getMessage().endsWith("Exception"));
				assertTrue(logEvent.getThrowableProxy().getStackTraceElementProxyArray().length > 0);
				assertFalse(logEvent.getThrowableProxy().getMessage().contains(clientLabel));
			} finally {
				logger.detachAppender(appender);
				appender.stop();
			}
		}
	}

	@Test(timeout = 60000)
	public void allowlistedAddressesAreOmittedFromBothFeedFamiliesAndCanBeRestored() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var client = HttpClient.newHttpClient()) {
			ViewerSessionIT.addAdministrator(database);
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();
				seed(app);
				var login = ViewerSessionIT.check(ViewerSessionIT.send(client, app, "POST",
						"{\"username\":\"admin\",\"password\":\"admin-test-password\"}", ViewerSessionIT.headers()), 200);
				String cookie = ViewerSessionIT.cookie(login);
				var adminHeaders = ViewerSessionIT.headers("Cookie", cookie);
				String token = issue(client, app, adminHeaders, "allowlist-test");

				setIpState(client, app, adminHeaders, "198.51.100.10", true, true);
				setIpState(client, app, adminHeaders, "2001:db8::5", false, true);
				setIpState(client, app, adminHeaders, "192.0.2.77", false, true);
				assertFeed(feed(client, app, "ipv4", token, null, Map.of()), "203.0.113.20\n");
				assertFeed(feed(client, app, "ipv4", token, "days=30", Map.of()), "203.0.113.20\n");
				assertFeed(feed(client, app, "ipv6", token, "days=30", Map.of()), "");

				removeAllowlisted(client, app, adminHeaders, "2001:db8::5");
				removeAllowlisted(client, app, adminHeaders, "198.51.100.10");
				assertFeed(feed(client, app, "ipv6", token, null, Map.of()), "2001:db8::5\n");
				assertFeed(feed(client, app, "ipv4", token, null, Map.of()), "198.51.100.10\n203.0.113.20\n");
			}
		}
	}

	private static void setIpState(HttpClient client, IntruviaApplication app, Map<String, String> headers, String ip,
			boolean removed, boolean allowlisted) throws Exception {
		var body = new JsonObject();
		body.addProperty("ip", ip);
		body.addProperty("comment", "Firewall feed decision");
		body.addProperty("removed", removed);
		body.addProperty("allowlisted", allowlisted);
		ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "PUT", "/admin/ip-state", body.toString(), headers),
				200);
	}

	private static void removeAllowlisted(HttpClient client, IntruviaApplication app, Map<String, String> headers,
			String ip) throws Exception {
		String path = "/admin/ip-state/allowlisted?ip=" + encode(ip);
		ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "DELETE", path, "", headers), 204);
	}

	private static String issue(HttpClient client, IntruviaApplication app, Map<String, String> headers, String name)
			throws Exception {
		var response = ViewerSessionIT.check(ViewerSessionIT.adminSend(client, app, "POST",
				"/admin/firewall-feeds/tokens", "{\"name\":\"" + name + "\",\"validDays\":365}", headers), 201);
		return JsonParser.parseString(response.body()).getAsJsonObject().get("token").getAsString();
	}

	private static String expectedRole() {
		return "    <Role name=\"FirewallFeed\">\n" +
				"        <Privilege name=\"firewall-feed:read\" policy=\"DefaultPrivilege\">\n" +
				"            <Allow>firewall-feed:read</Allow>\n" +
				"        </Privilege>\n" +
				"    </Role>\n";
	}

	private static String insertedRole(String roles) {
		int rootClose = roles.lastIndexOf("</Roles>");
		String prefix = roles.substring(0, rootClose);
		String separator = prefix.endsWith("\n") || prefix.endsWith("\r") ? "" : "\n";
		return separator + expectedRole();
	}

	private static HttpResponse<String> feed(HttpClient client, IntruviaApplication app, String family, String token,
			String query, Map<String, String> headers) throws Exception {
		String path = "/firewall/ips/" + family;
		if (query != null)
			path += "?" + query;
		var request = HttpRequest.newBuilder(URI.create(base(app) + path));
		if (token != null)
			request.header("Authorization", "Bearer " + token);
		headers.forEach(request::header);
		return client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
	}

	private static void assertFeed(HttpResponse<String> response, String body) {
		assertEquals(response.body(), 200, response.statusCode());
		assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/plain"));
		assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
		assertEquals("no-cache", response.headers().firstValue("Pragma").orElseThrow());
		assertEquals(body, response.body());
	}

	private static String tokenId(String token) {
		String raw = rawToken(token);
		return raw.substring(0, raw.indexOf(':'));
	}

	private static String rawToken(String token) {
		if (token.contains(":"))
			return token;
		return new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String base(IntruviaApplication app) {
		return "http://127.0.0.1:" + app.port() + "/api/v1";
	}

	private static void seed(IntruviaApplication app) throws Exception {
		app.agent().getPrivilegeHandler().runAsAgent(ctx -> {
			try (var tx = app.agent().openTx(ctx.getCertificate(), "FirewallFeedFixture", false).rollbackOnFailure()) {
				EventStreamLock.acquire(tx);
				var repository = new EventRepository();
				Instant now = Instant.now();
				repository.addEvent(tx, event(1, "fail2ban", "203.0.113.20", now.minusSeconds(3600), now));
				repository.addEvent(tx, event(2, "crowdsec", "203.0.113.20", now.minusSeconds(1800), now));
				repository.addEvent(tx, event(3, "fail2ban", "198.51.100.10", now.minusSeconds(86400), now));
				repository.addEvent(tx, event(4, "crowdsec", "2001:db8::5", now.minusSeconds(3600), now));
				repository.addEvent(tx, event(5, "fail2ban", "192.0.2.9", now.minusSeconds(31L * 86400), now));
				repository.addEvent(tx, event(6, "fail2ban", "192.0.2.77", now.minusSeconds(10L * 86400), now));
				repository.updateStreamState(tx, new EventStreamState("6", "0"));
				tx.commitOnClose();
			}
		});
	}

	private static SecurityEvent event(long sequence, String source, String ip, Instant occurredAt, Instant receivedAt) {
		var attributes = source.equals("crowdsec") ? new SecurityEvent.Attributes(new SecurityEvent.CrowdSec(null, "test")) :
				new SecurityEvent.Attributes(new SecurityEvent.Fail2ban("sshd", null));
		return new SecurityEvent(1, UUID.randomUUID(), Long.toString(sequence),
				new SecurityEvent.Source(source, "firewall-test", UUID.randomUUID()), "network.security", "ban",
				occurredAt.toString(), receivedAt.toString(), new SecurityEvent.Subject(ip),
				new SecurityEvent.Observer("firewall-test"), attributes,
				new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null, null, null,
						null));
	}
}