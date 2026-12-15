// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import static li.intruvia.app.ViewerSessionIT.*;
import static org.junit.Assert.*;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonParser;
import li.intruvia.rest.session.OidcSsoHandler;
import org.junit.Test;

/**
 * OpenID Connect sign-in against an in-process provider. The browser is played by hand: each redirect is followed
 * explicitly, so every hop can be checked and tampered with.
 */
public class OidcSessionIT {
	private static final String ORIGIN = "https://intruvia.example.org";
	private static final String SSO_HANDLER = "<SsoHandler class=\"" + OidcSsoHandler.class.getName() + "\"/>";

	private static DatabaseFixture oidcDatabase(MockOidcProvider provider, String extra) throws Exception {
		var database = database(ORIGIN);
		addAdministrator(database);
		Path config = database.runtime.resolve("config");
		Path privilege = config.resolve("PrivilegeConfig.xml");
		Files.writeString(privilege, Files.readString(privilege).replace("</Container>", SSO_HANDLER + "</Container>"));
		Files.writeString(config.resolve("oidc-client-secret"), MockOidcProvider.CLIENT_SECRET + "\n");
		Files.writeString(config.resolve("oidc.properties"), """
				issuer=%s
				clientId=%s
				clientSecretFile=oidc-client-secret
				viewerGroups=intruvia-viewers
				adminGroups=intruvia-admins
				label=Test ID
				""".formatted(provider.issuer(), MockOidcProvider.CLIENT_ID) + extra);
		return database;
	}

	private static String api(IntruviaApplication app) {
		return "http://127.0.0.1:" + app.port() + "/api/v1";
	}

	private static HttpResponse<String> get(HttpClient client, String url, Map<String, String> headers)
			throws Exception {
		var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET();
		headers.forEach(request::header);
		return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static String setCookie(HttpResponse<?> response, String name) {
		return response
				.headers()
				.allValues("Set-Cookie")
				.stream()
				.filter(value -> value.startsWith(name + "="))
				.findFirst()
				.orElse(null);
	}

	/**
	 * The browser part of a sign-in up to the provider's redirect back: start, then the provider's authorize step.
	 *
	 * @return the callback URL (pointing at the test server) and the state cookie
	 */
	private static String[] begin(HttpClient client, IntruviaApplication app) throws Exception {
		var start = check(get(client, api(app) + "/session/oidc/start", Map.of("Sec-Fetch-Site", "same-origin")),
				303);
		String stateCookie = setCookie(start, "IntruviaOidc");
		assertNotNull(stateCookie);
		for (String flag : List.of("HttpOnly", "Secure", "SameSite=Lax", "Path=/api/v1/session/oidc"))
			assertTrue(stateCookie, stateCookie.contains(flag));
		URI authorize = MockOidcProvider.location(start);
		var query = MockOidcProvider.form(authorize.getRawQuery());
		assertEquals(ORIGIN + "/api/v1/session/oidc/callback", query.get("redirect_uri"));
		assertEquals("S256", query.get("code_challenge_method"));
		assertTrue(query.get("scope").contains("openid"));
		var back = get(client, authorize.toString(), Map.of());
		assertEquals(302, back.statusCode());
		String callback = MockOidcProvider.location(back).toString();
		assertTrue(callback, callback.startsWith(ORIGIN + "/api/v1/session/oidc/callback?"));
		return new String[]{callback.replace(ORIGIN + "/api/v1", api(app)), stateCookie.split(";", 2)[0]};
	}

	/**
	 * @return the callback response; it redirects to {@code /} on success or {@code /?sso_error=...}
	 */
	private static HttpResponse<String> signIn(HttpClient client, IntruviaApplication app) throws Exception {
		String[] flow = begin(client, app);
		return check(get(client, flow[0], Map.of("Cookie", flow[1], "Sec-Fetch-Site", "cross-site")), 303);
	}

	private static String session(HttpResponse<String> callback) {
		assertEquals(URI.create(ORIGIN + "/"), MockOidcProvider.location(callback));
		String cookie = setCookie(callback, "IntruviaSession");
		assertNotNull(cookie);
		for (String flag : List.of("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1"))
			assertTrue(cookie, cookie.contains(flag));
		assertTrue(setCookie(callback, "IntruviaOidc").contains("Max-Age=0"));
		return cookie.split(";", 2)[0];
	}

	private static void refused(HttpResponse<String> callback, String reason) {
		assertEquals(URI.create(ORIGIN + "/?sso_error=" + reason), MockOidcProvider.location(callback));
		assertNull(setCookie(callback, "IntruviaSession"));
	}

	@Test(timeout = 120000)
	public void signsInMapsGroupsAndProtectsLocalUsers() throws Exception {
		try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "");
			 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
			app.start();
			var methods = check(get(client, api(app) + "/session/oidc", Map.of()), 200);
			var body = JsonParser.parseString(methods.body()).getAsJsonObject();
			assertTrue(body.get("oidc").getAsBoolean());
			assertEquals("Test ID", body.get("label").getAsString());
			assertTrue(body.get("localLogin").getAsBoolean());

			// Viewer group: read access only.
			String viewer = session(signIn(client, app));
			var current = check(get(client, api(app) + "/session", Map.of("Cookie", viewer)), 200);
			assertEquals("alice", JsonParser.parseString(current.body()).getAsJsonObject().get("username").getAsString());
			check(adminSend(client, app, "GET", "/admin/users", "", Map.of("Cookie", viewer)), 403);
			Path users = database.runtime.resolve("config/PrivilegeUsers.xml");
			assertTrue(Files.readString(users).contains("username=\"alice\""));

			// Group change at the provider takes effect on the next sign-in; the old session is rotated away.
			provider.user("subject-1", "alice", "intruvia-admins");
			String[] flow = begin(client, app);
			String admin = session(check(get(client, flow[0], Map.of("Cookie", flow[1] + "; " + viewer)), 303));
			check(get(client, api(app) + "/session", Map.of("Cookie", viewer)), 401);
			var list = check(adminSend(client, app, "GET", "/admin/users", "", Map.of("Cookie", admin)), 200);
			// Remote users are managed by the provider and never listed or modifiable locally.
			assertFalse(list.body(), list.body().contains("\"alice\""));
			String adminCookie = cookie(check(send(client, app, "POST",
					"{\"username\":\"admin\",\"password\":\"admin-test-password\"}", headers()), 200));
			check(adminSend(client, app, "PUT", "/admin/users/alice/password", "{\"password\":\"local-password-1\"}",
					headers("Cookie", adminCookie)), 404);
			check(adminSend(client, app, "DELETE", "/admin/users/alice", "", headers("Cookie", adminCookie)), 409);
			check(send(client, app, "POST", "{\"username\":\"alice\",\"password\":\"local-password-1\"}", headers()),
					401);

			// No matching group: no session and no stored user.
			provider.user("subject-2", "carol", "other-group");
			refused(signIn(client, app), "denied");
			assertFalse(Files.readString(users).contains("carol"));

			// A provider user must never take over a local account of the same name.
			provider.user("subject-3", "admin", "intruvia-admins");
			refused(signIn(client, app), "denied");
			provider.user("subject-4", "viewer", "intruvia-viewers");
			refused(signIn(client, app), "denied");
			check(send(client, app, "POST", "{\"username\":\"admin\",\"password\":\"admin-test-password\"}",
					headers()), 200);
			check(send(client, app, "POST", "{\"username\":\"viewer\",\"password\":\"viewer-test-password\"}",
					headers()), 200);

			// A renamed provider user keeps one Intruvia account (same issuer and subject).
			provider.user("subject-1", "alice.renamed", "intruvia-viewers");
			String renamed = session(signIn(client, app));
			assertEquals("alice.renamed", JsonParser
					.parseString(check(get(client, api(app) + "/session", Map.of("Cookie", renamed)), 200).body())
					.getAsJsonObject()
					.get("username")
					.getAsString());
			String stored = Files.readString(users);
			assertFalse(stored.contains("username=\"alice\""));
			assertTrue(stored.contains("username=\"alice.renamed\""));
		}
	}

	@Test(timeout = 120000)
	public void rejectsInvalidTokensAndCallbacks() throws Exception {
		try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "");
			 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
			app.start();
			for (var tamper : List.of(MockOidcProvider.Tamper.ISSUER, MockOidcProvider.Tamper.AUDIENCE,
					MockOidcProvider.Tamper.EXPIRED, MockOidcProvider.Tamper.NONCE,
					MockOidcProvider.Tamper.SIGNATURE)) {
				provider.tamper(tamper);
				refused(signIn(client, app), "denied");
			}
			provider.tamper(MockOidcProvider.Tamper.NONE);
			session(signIn(client, app));

			String[] flow = begin(client, app);
			// Without, with a foreign or with a mismatched state cookie the callback is refused.
			refused(check(get(client, flow[0], Map.of()), 303), "expired");
			String[] other = begin(client, app);
			refused(check(get(client, flow[0], Map.of("Cookie", other[1])), 303), "expired");
			refused(check(get(client, flow[0].replaceFirst("state=[^&]+", "state=forged"), Map.of("Cookie", flow[1])),
					303), "expired");
			refused(check(get(client, flow[0], Map.of("Cookie", flow[1] + "; " + flow[1])), 303), "expired");
			// The code is single-use at the provider: a replay of a valid callback fails.
			session(check(get(client, other[0], Map.of("Cookie", other[1])), 303));
			refused(check(get(client, other[0], Map.of("Cookie", other[1])), 303), "denied");
			refused(check(get(client, api(app) + "/session/oidc/callback?error=access_denied&state=x",
					Map.of("Cookie", flow[1])), 303), "denied");
			check(get(client, flow[0], Map.of("Cookie", flow[1], "Authorization", "Bearer x")), 401);
			check(get(client, flow[0], Map.of("Cookie", flow[1], "Origin", "https://evil.example")), 403);
			// start accepts the address bar or a bookmark, but no navigation from another site.
			String direct = MockOidcProvider.location(check(get(client, api(app) + "/session/oidc/start",
					Map.of("Sec-Fetch-Site", "none")), 303)).toString();
			assertTrue(direct, direct.startsWith(provider.issuer()));
			for (String site : List.of("cross-site", "same-site"))
				refused(check(get(client, api(app) + "/session/oidc/start", Map.of("Sec-Fetch-Site", site)), 303),
						"denied");
			check(get(client, api(app) + "/session/oidc/start", Map.of("Authorization", "Bearer x")), 401);
		}
	}

	/**
	 * RFC 9207: a wrong {@code iss} is always refused; a missing one only when the provider advertises it. Discovery is
	 * cached per process, so every mode gets its own application.
	 */
	@Test(timeout = 300000)
	public void checksAuthorizationResponseIssuer() throws Exception {
		for (var mode : MockOidcProvider.Iss.values()) {
			try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "");
				 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
				provider.iss(mode);
				app.start();
				var callback = signIn(client, app);
				if (mode == MockOidcProvider.Iss.CORRECT || mode == MockOidcProvider.Iss.UNADVERTISED)
					session(callback);
				else
					refused(callback, "denied");
			}
		}
	}

	@Test(timeout = 120000)
	public void logoutEndsProviderSessionForRemoteUsersOnly() throws Exception {
		try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "");
			 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
			app.start();
			String remote = session(signIn(client, app));
			var logout = check(send(client, app, "DELETE", "", headers("Cookie", remote)), 200);
			assertTrue(setCookie(logout, "IntruviaSession").contains("Max-Age=0"));
			var body = JsonParser.parseString(logout.body()).getAsJsonObject();
			assertEquals(Set.of("logoutUrl"), body.keySet());
			assertEquals(provider.issuer() + "/logout?client_id=" + MockOidcProvider.CLIENT_ID
					+ "&post_logout_redirect_uri=" + URLEncoder.encode(ORIGIN + "/", StandardCharsets.UTF_8),
					body.get("logoutUrl").getAsString());
			check(get(client, api(app) + "/session", Map.of("Cookie", remote)), 401);

			String local = cookie(check(send(client, app, "POST",
					"{\"username\":\"viewer\",\"password\":\"viewer-test-password\"}", headers()), 200));
			check(send(client, app, "DELETE", "", headers("Cookie", local)), 204);
		}
		try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "rpLogout=false\n");
			 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
			app.start();
			String remote = session(signIn(client, app));
			check(send(client, app, "DELETE", "", headers("Cookie", remote)), 204);
		}
	}

	@Test(timeout = 120000)
	public void localLoginOffKeepsAdministratorBreakGlass() throws Exception {
		try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "localLogin=false\n");
			 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
			app.start();
			var methods = check(get(client, api(app) + "/session/oidc", Map.of()), 200);
			assertFalse(JsonParser.parseString(methods.body()).getAsJsonObject().get("localLogin").getAsBoolean());
			check(send(client, app, "POST", "{\"username\":\"viewer\",\"password\":\"viewer-test-password\"}",
					headers()), 403);
			String admin = cookie(check(send(client, app, "POST",
					"{\"username\":\"admin\",\"password\":\"admin-test-password\"}", headers()), 200));
			check(get(client, api(app) + "/session", Map.of("Cookie", admin)), 200);
			session(signIn(client, app));
		}
	}

	@Test(timeout = 120000)
	public void withoutOidcThereIsNoSingleSignOn() throws Exception {
		try (var database = database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			assertEquals(404, get(client, api(app) + "/session/oidc", Map.of()).statusCode());
			assertEquals(404, get(client, api(app) + "/session/oidc/start", Map.of()).statusCode());
		}
	}

	@Test(timeout = 120000)
	public void refusesToStartWithoutSsoHandler() throws Exception {
		try (var provider = new MockOidcProvider(); var database = oidcDatabase(provider, "")) {
			Path privilege = database.runtime.resolve("config/PrivilegeConfig.xml");
			Files.writeString(privilege, Files.readString(privilege).replace(SSO_HANDLER, ""));
			var failure = assertThrows(ConfigurationFailure.class, () -> {
				try (var app = new IntruviaApplication(database.runtime, 0)) {
					app.start();
				}
			});
			assertTrue(failure.getMessage(), failure.getMessage().contains("SsoHandler"));
		}
		try (var database = database(ORIGIN)) {
			Files.delete(database.runtime.resolve("config/viewer.properties"));
			Files.writeString(database.runtime.resolve("config/oidc-client-secret"), "secret\n");
			Files.writeString(database.runtime.resolve("config/oidc.properties"), """
					issuer=http://127.0.0.1:1
					clientId=intruvia
					clientSecretFile=oidc-client-secret
					viewerGroups=viewers
					""");
			assertThrows(ConfigurationFailure.class, () -> new IntruviaApplication(database.runtime, 0).close());
		}
	}
}
