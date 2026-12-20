// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.google.gson.JsonParser;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import li.intruvia.rest.session.OidcResource;
import li.strolch.privilege.model.UserRep;
import li.strolch.privilege.model.UserState;
import li.strolch.privilege.model.internal.User;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/**
 * End-to-end OIDC login against a loopback mock identity provider. Cross-site browser behaviour is modelled by only
 * sending the cookies a browser would attach to a top-level cross-site GET: the Lax transaction cookie, never the
 * Strict viewer cookie.
 */
public class OidcSessionIT {
	private static final String ORIGIN = "https://intruvia.example.org";
	private static final String CLIENT_ID = "intruvia-test";
	private static final String CLIENT_SECRET = "oidc-test-client-secret";
	private static final String PROVIDER_DENIAL_BODY = "private-proxy-response-detail";

	private HttpServer provider;
	private String issuer;
	private RSAKey key;
	private final AtomicReference<String> nonce = new AtomicReference<>();
	private final AtomicReference<String> subject = new AtomicReference<>("subject-1");
	private final AtomicReference<Map<String, Object>> extraClaims = new AtomicReference<>(Map.of());
	private final AtomicReference<String> lastTokenRequest = new AtomicReference<>();
	private final AtomicReference<String> discoveryMetadata = new AtomicReference<>();
	private final AtomicInteger discoveryRequests = new AtomicInteger();
	private final AtomicInteger discoveryStatus = new AtomicInteger(200);

	@Before
	public void startProvider() throws Exception {
		var generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(2048);
		var pair = generator.generateKeyPair();
		this.key = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
				.privateKey((RSAPrivateKey) pair.getPrivate())
				.keyID("key-1")
				.build();
		this.provider = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
		this.issuer = "http://127.0.0.1:" + this.provider.getAddress().getPort() + "/issuer";
		this.discoveryMetadata.set("""
				{"issuer":"%1$s","authorization_endpoint":"%1$s/authorize","token_endpoint":"%1$s/token",
				"jwks_uri":"%1$s/jwks","response_types_supported":["code"],"subject_types_supported":["public"],
				"id_token_signing_alg_values_supported":["RS256"],"code_challenge_methods_supported":["S256"]}
				""".formatted(this.issuer));
		this.provider.createContext("/issuer/.well-known/openid-configuration", exchange -> {
			this.discoveryRequests.incrementAndGet();
			int status = this.discoveryStatus.get();
			respond(exchange, status, status == 200 ? this.discoveryMetadata.get() : PROVIDER_DENIAL_BODY);
		});
		this.provider.createContext("/issuer/jwks",
				exchange -> respond(exchange, new JWKSet(this.key.toPublicJWK()).toString()));
		this.provider.createContext("/issuer/token", this::token);
		this.provider.start();
	}

	@After
	public void stopProvider() {
		this.provider.stop(0);
	}

	@Test(timeout = 120000)
	public void pendingIdentityApprovalReplayAndRevocation() throws Exception {
		try (var database = oidcDatabase(); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			var handler = app.agent().getPrivilegeHandler().getPrivilegeHandler();
			var config = ViewerSessionIT.check(get(client, app, "/oidc/config", Map.of()), 200);
			assertEquals(true, JsonParser.parseString(config.body()).getAsJsonObject().get("enabled").getAsBoolean());
			assertLegacyOidcRoutesRejected(client, app);

			// Initiation requires Origin and the CSRF header.
			ViewerSessionIT.check(post(client, app, "/strolch/oidc/login", Map.of("Origin", ORIGIN)), 403);
			ViewerSessionIT.check(post(client, app, "/strolch/oidc/login", Map.of("X-Intruvia-CSRF", "1")), 403);
			ViewerSessionIT.check(
					post(client, app, "/strolch/oidc/login", csrf("Origin", "https://evil.example")), 403);

			// A maliciously named, unmapped identity is registered as pending and gets no viewer cookie.
			this.extraClaims.set(Map.of("preferred_username", "admin", "name", "admin", "groups", List.of("admins")));
			var flow = begin(client, app, Map.of());
			assertFalse(flow.authorizationUri.toString().contains(CLIENT_SECRET));
			var callback = callback(client, app, flow.state, "code-1", flow.transactionCookie);
			assertRedirect(callback, "/#sso-pending");
			assertNoViewerSession(callback);
			assertTrue(this.lastTokenRequest.get().contains("code_verifier="));
			String username = OidcResource.username(this.issuer, "subject-1");
			User registered = handler.getPersistenceHandler().getUser(username);
			assertNotNull(registered);
			assertTrue(registered.getRoles().isEmpty());
			assertEquals(this.issuer, registered.getExternalIdentity().issuer());
			assertEquals("subject-1", registered.getExternalIdentity().subject());
			var localAdmin = handler.getPersistenceHandler().getUser("admin");
			assertNull("Provider names must never be linked to the local administrator",
					localAdmin.getExternalIdentity());

			// Replaying the same callback with its cookie, or a callback without a binding cookie, fails.
			assertRedirect(callback(client, app, flow.state, "code-1", flow.transactionCookie), "/#sso-failed");
			var unbound = begin(client, app, Map.of());
			assertRedirect(callback(client, app, unbound.state, "code-2", null), "/#sso-failed");
			// A forged callback lacking the browser binding cannot consume the legitimate browser's transaction.
			assertRedirect(callback(client, app, unbound.state, "code-2", unbound.transactionCookie),
					"/#sso-pending");
			assertRedirect(callback(client, app, unbound.state, "code-2", unbound.transactionCookie),
					"/#sso-failed");
			var wrongState = begin(client, app, Map.of());
			assertRedirect(callback(client, app, "x".repeat(43), "code-3", wrongState.transactionCookie),
					"/#sso-failed");
			var duplicate = begin(client, app, Map.of());
			assertRedirect(callback(client, app, duplicate.state, "code-4",
					duplicate.transactionCookie + "; " + duplicate.transactionCookie), "/#sso-failed");
			var cancelled = begin(client, app, Map.of());
			assertRedirect(send(client, URI.create(base(app) + "/strolch/oidc/callback?error=access_denied&state="
					+ cancelled.state), Map.of("Cookie", cancelled.transactionCookie), "GET"), "/#sso-failed");

			// An administrator's explicit override grants Viewer only; no Admin or TokenOperator.
			handler.updateExternalIdentity(registered.getUserId(),
					registered.getExternalIdentity().withRoleOverride(Set.of("Viewer")));
			var approved = begin(client, app, Map.of());
			var success = callback(client, app, approved.state, "code-5", approved.transactionCookie);
			assertRedirect(success, "/");
			String viewerCookie = viewerCookie(success);
			var session = ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", viewerCookie)), 200);
			assertEquals(username,
					JsonParser.parseString(session.body()).getAsJsonObject().get("username").getAsString());
			ViewerSessionIT.check(get(client, app, "/admin/users", Map.of("Cookie", viewerCookie)), 403);

			// Initiating a new flow revokes the old Strict session even if the flow is never completed.
			var rotation = begin(client, app, Map.of("Cookie", viewerCookie));
			assertTrue(rotation.setCookies.stream()
					.anyMatch(c -> c.startsWith("IntruviaSession=;") && c.contains("Max-Age=0")));
			ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", viewerCookie)), 401);

			// Blocking revokes sessions and denies future logins.
			var again = begin(client, app, Map.of());
			String second = viewerCookie(callback(client, app, again.state, "code-6", again.transactionCookie));
			ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", second)), 200);
			var current = handler.getPersistenceHandler().getUser(username);
			handler.updateExternalIdentity(current.getUserId(), current.getExternalIdentity().withBlocked(true));
			ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", second)), 401);
			var blocked = begin(client, app, Map.of());
			var denied = callback(client, app, blocked.state, "code-7", blocked.transactionCookie);
			assertRedirect(denied, "/#sso-denied");
			assertNoViewerSession(denied);

			// The local recovery administrator still signs in with a password.
			ViewerSessionIT.check(ViewerSessionIT.send(client, app, "POST",
					"{\"username\":\"admin\",\"password\":\"" + ViewerSessionIT.ADMIN_PASSWORD + "\"}",
					ViewerSessionIT.headers()), 200);
		}
	}

	@Test(timeout = 120000)
	public void invalidTokensAreRejected() throws Exception {
		try (var database = oidcDatabase(); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			this.subject.set("subject-2");
			this.extraClaims.set(Map.of("aud", "another-client"));
			var flow = begin(client, app, Map.of());
			assertRedirect(callback(client, app, flow.state, "code-1", flow.transactionCookie), "/#sso-failed");
			assertNull(app.agent().getPrivilegeHandler().getPrivilegeHandler().getPersistenceHandler()
					.getUser(OidcResource.username(this.issuer, "subject-2")));
		}
	}

	@Test(timeout = 60000)
	public void simultaneousUpdatesOfOneVersionHaveOneWinner() throws Exception {
		try (var database = oidcDatabase("adminGroups=\"admins\""); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient(); var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			app.start();
			var pending = begin(client, app, Map.of());
			assertRedirect(callback(client, app, pending.state, "pending", pending.transactionCookie), "/#sso-pending");
			var user = app.agent().getPrivilegeHandler().getPrivilegeHandler().getPersistenceHandler()
					.getUser(OidcResource.username(this.issuer, "subject-1"));
			this.subject.set("approver");
			this.extraClaims.set(Map.of("groups", List.of("admins")));
			var login = begin(client, app, Map.of());
			String cookie = viewerCookie(callback(client, app, login.state, "admin", login.transactionCookie));
			var start = new CyclicBarrier(2);
			var requests = List.of(true, false).stream().map(block -> executor.submit(() -> {
				start.await(5, TimeUnit.SECONDS);
				String json = """
						{"blocked":%s,"override":true,"viewer":true,"admin":false,"tokenOperator":false}
						""".formatted(block);
				return updateAccess(client, app, cookie, user.getUserId(), user.getAuthorizationVersion(), json);
			})).toList();
			var first = requests.getFirst().get();
			var second = requests.getLast().get();
			assertEquals(List.of(200, 409), List.of(first.statusCode(), second.statusCode()).stream().sorted().toList());
			var stored = app.agent().getPrivilegeHandler().getPrivilegeHandler().getPersistenceHandler()
					.getUser(user.getUsername());
			assertEquals(user.getAuthorizationVersion() + 1, stored.getAuthorizationVersion());
			assertEquals(first.statusCode() == 200, stored.getExternalIdentity().blocked());
		}
	}

	@Test(timeout = 120000)
	public void explicitGroupMappingsAndAdministratorOverridesControlAccess() throws Exception {
		try (var database = oidcDatabase("viewerGroups=\"intruvia-viewers\" adminGroups=\"intruvia-admins\" "
				+ "tokenOperatorGroups=\"intruvia-token-operators\"");
			 var app = new IntruviaApplication(database.runtime, 0); var client = HttpClient.newHttpClient()) {
			app.start();
			var handler = app.agent().getPrivilegeHandler().getPrivilegeHandler();
			var localAdmin = handler.authenticate("admin", ViewerSessionIT.ADMIN_PASSWORD.toCharArray(), false);
			handler.addUser(localAdmin,
					new UserRep("", "managed-machine", "Managed", "Machine", UserState.ENABLED, Set.of(),
							Set.of("Producer"), Locale.UK, Map.of(), null),
					"machine-test-password".toCharArray());

			this.subject.set("unmatched-groups");
			this.extraClaims.set(Map.of("groups", List.of("Admin", "TokenOperator")));
			var unmatched = begin(client, app, Map.of());
			var pending = callback(client, app, unmatched.state, "code-unmatched", unmatched.transactionCookie);
			assertRedirect(pending, "/#sso-pending");
			assertNoViewerSession(pending);

			this.subject.set("group-viewer");
			this.extraClaims.set(Map.of("name", "Robert von Burg", "preferred_username", "robvburg",
					"groups", List.of("intruvia-viewers", "Admin", "TokenOperator")));
			var viewerFlow = begin(client, app, Map.of());
			var viewerLogin = callback(client, app, viewerFlow.state, "code-viewer", viewerFlow.transactionCookie);
			assertRedirect(viewerLogin, "/");
			String viewerCookie = viewerCookie(viewerLogin);
			assertEquals(Set.of("Viewer"), sessionRoles(handler, viewerCookie));
			String viewerUsername = OidcResource.username(this.issuer, "group-viewer");
			var viewerSession = ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", viewerCookie)), 200);
			var viewerSessionJson = JsonParser.parseString(viewerSession.body()).getAsJsonObject();
			assertEquals(viewerUsername, viewerSessionJson.get("username").getAsString());
			assertEquals("Robert von Burg", viewerSessionJson.get("displayName").getAsString());
			ViewerSessionIT.check(get(client, app, "/admin/external-identities", Map.of("Cookie", viewerCookie)), 403);
			ViewerSessionIT.check(updateAccess(client, app, viewerCookie, "missing-user",
					"{\"blocked\":false,\"override\":true,\"viewer\":true,\"admin\":false,\"tokenOperator\":false}"),
					403);
			String viewerId = OidcResource.username(this.issuer, "group-viewer");
			User viewer = handler.getPersistenceHandler().getUser(viewerId);
			assertNotNull(viewer);

			this.subject.set("group-admin");
			this.extraClaims.set(Map.of("groups", List.of("intruvia-admins")));
			var adminFlow = begin(client, app, Map.of());
			var adminLogin = callback(client, app, adminFlow.state, "code-admin", adminFlow.transactionCookie);
			assertRedirect(adminLogin, "/");
			String adminCookie = viewerCookie(adminLogin);
			assertEquals(Set.of("Admin", "Viewer"), sessionRoles(handler, adminCookie));
			var adminAccess = ViewerSessionIT.check(get(client, app, "/admin/users", Map.of("Cookie", adminCookie)), 200);
			assertFalse(JsonParser.parseString(adminAccess.body()).getAsJsonObject()
					.get("tokenManagementAvailable").getAsBoolean());
			ViewerSessionIT.check(get(client, app, "/admin/machines", Map.of("Cookie", adminCookie)), 403);
			var identityList = get(client, app, "/admin/external-identities", Map.of("Cookie", adminCookie));
			assertEquals(200, identityList.statusCode());
			assertTrue(identityList.body().contains(this.issuer));
			assertTrue(identityList.body().contains("group-viewer"));
			assertTrue(identityList.body().contains("authorizationVersion"));
			var listedViewer = JsonParser.parseString(identityList.body()).getAsJsonObject().getAsJsonArray("identities")
					.asList().stream().map(value -> value.getAsJsonObject())
					.filter(value -> viewerUsername.equals(value.get("username").getAsString()))
					.findFirst().orElseThrow();
			assertEquals("Robert von Burg", listedViewer.get("displayName").getAsString());

			this.subject.set("group-viewer-name-fallback");
			this.extraClaims.set(Map.of("name", "  ", "preferred_username", "Robert von Burg",
					"groups", List.of("intruvia-viewers")));
			var fallbackFlow = begin(client, app, Map.of());
			var fallbackLogin = callback(client, app, fallbackFlow.state, "code-name-fallback",
					fallbackFlow.transactionCookie);
			assertRedirect(fallbackLogin, "/");
			var fallbackSession = ViewerSessionIT.check(get(client, app, "/session",
					Map.of("Cookie", viewerCookie(fallbackLogin))), 200);
			var fallbackJson = JsonParser.parseString(fallbackSession.body()).getAsJsonObject();
			assertEquals(OidcResource.username(this.issuer, "group-viewer-name-fallback"),
					fallbackJson.get("username").getAsString());
			assertEquals("Robert von Burg", fallbackJson.get("displayName").getAsString());

			var tokenOperatorAlone = updateAccess(client, app, adminCookie, viewer.getUserId(),
					viewer.getAuthorizationVersion(),
					"{\"blocked\":false,\"override\":true,\"viewer\":false,\"admin\":false,\"tokenOperator\":true}");
			assertEquals(400, tokenOperatorAlone.statusCode());
			var manualAdmin = updateAccess(client, app, adminCookie, viewer.getUserId(),
					viewer.getAuthorizationVersion(),
					"{\"blocked\":false,\"override\":true,\"viewer\":false,\"admin\":true,\"tokenOperator\":false}");
			assertEquals(200, manualAdmin.statusCode());
			assertEquals(Set.of("Admin", "Viewer"), sessionRoles(handler, adminCookie));
			assertEquals(Set.of("Admin", "Viewer"), new HashSet<>(JsonParser.parseString(manualAdmin.body())
					.getAsJsonObject().getAsJsonArray("roles").asList().stream().map(value -> value.getAsString()).toList()));

			this.subject.set("group-token-admin");
			this.extraClaims.set(Map.of("groups", List.of("intruvia-admins", "intruvia-token-operators")));
			var tokenAdminFlow = begin(client, app, Map.of());
			var tokenAdminLogin = callback(client, app, tokenAdminFlow.state, "code-token-admin",
					tokenAdminFlow.transactionCookie);
			String tokenAdminCookie = viewerCookie(tokenAdminLogin);
			var tokenAdminAccess = ViewerSessionIT.check(
					get(client, app, "/admin/users", Map.of("Cookie", tokenAdminCookie)), 200);
			assertTrue(JsonParser.parseString(tokenAdminAccess.body()).getAsJsonObject()
					.get("tokenManagementAvailable").getAsBoolean());
			var machines = ViewerSessionIT.check(
					get(client, app, "/admin/machines", Map.of("Cookie", tokenAdminCookie)), 200);
			assertTrue(machines.body().contains("managed-machine"));

			var emptyOverride = updateAccess(client, app, adminCookie, viewer.getUserId(),
					version(manualAdmin),
					"{\"blocked\":false,\"override\":true,\"viewer\":false,\"admin\":false,\"tokenOperator\":false}");
			assertEquals(200, emptyOverride.statusCode());
			assertEquals("[]", JsonParser.parseString(emptyOverride.body()).getAsJsonObject().get("override").toString());
			ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", viewerCookie)), 401);
			this.subject.set("group-viewer");
			this.extraClaims.set(Map.of("groups", List.of("intruvia-viewers", "Admin", "TokenOperator")));
			var emptyManualLogin = begin(client, app, Map.of());
			var stillPending = callback(client, app, emptyManualLogin.state, "code-empty-override",
					emptyManualLogin.transactionCookie);
			assertRedirect(stillPending, "/#sso-pending");
			assertNoViewerSession(stillPending);

			var clearedOverride = updateAccess(client, app, adminCookie, viewer.getUserId(),
					version(emptyOverride),
					"{\"blocked\":false,\"override\":false,\"viewer\":false,\"admin\":false,\"tokenOperator\":false}");
			assertEquals(200, clearedOverride.statusCode());
			assertTrue(JsonParser.parseString(clearedOverride.body()).getAsJsonObject().get("override").isJsonNull());
			var restoredFlow = begin(client, app, Map.of());
			var restoredLogin = callback(client, app, restoredFlow.state, "code-restored", restoredFlow.transactionCookie);
			assertRedirect(restoredLogin, "/");
			String restoredCookie = viewerCookie(restoredLogin);
			assertEquals(Set.of("Viewer"), sessionRoles(handler, restoredCookie));

			this.subject.set("group-operator");
			this.extraClaims.set(Map.of("groups", List.of("intruvia-viewers", "intruvia-token-operators")));
			var operatorFlow = begin(client, app, Map.of());
			var operatorLogin = callback(client, app, operatorFlow.state, "code-operator", operatorFlow.transactionCookie);
			assertRedirect(operatorLogin, "/");
			String operatorCookie = viewerCookie(operatorLogin);
			assertEquals(Set.of("Viewer", "TokenOperator"), sessionRoles(handler, operatorCookie));
			this.extraClaims.set(Map.of("groups", List.of()));
			var removedGroupFlow = begin(client, app, Map.of());
			var removedGroupLogin = callback(client, app, removedGroupFlow.state, "code-group-removed",
					removedGroupFlow.transactionCookie);
			assertRedirect(removedGroupLogin, "/#sso-pending");
			assertNoViewerSession(removedGroupLogin);
			ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", operatorCookie)), 401);

			var blocked = updateAccess(client, app, adminCookie, viewer.getUserId(),
					version(clearedOverride),
					"{\"blocked\":true,\"override\":false,\"viewer\":false,\"admin\":false,\"tokenOperator\":false}");
			assertEquals(200, blocked.statusCode());
			// A second administrator opened the form before the block and saved a role change afterwards.
			String grant = """
					{"blocked":false,"override":true,"viewer":true,"admin":true,"tokenOperator":false}
					""";
			assertEquals(400, updateAccess(client, app, adminCookie, viewer.getUserId(), grant).statusCode());
			assertEquals(409, updateAccess(client, app, adminCookie, viewer.getUserId(),
					version(clearedOverride), grant).statusCode());
			assertEquals(version(blocked), handler.getPersistenceHandler().getUser(viewerId).getAuthorizationVersion());
			ViewerSessionIT.check(get(client, app, "/session", Map.of("Cookie", restoredCookie)), 401);
			this.subject.set("group-viewer");
			this.extraClaims.set(Map.of("groups", List.of("intruvia-viewers")));
			var blockedFlow = begin(client, app, Map.of());
			var blockedLogin = callback(client, app, blockedFlow.state, "code-blocked", blockedFlow.transactionCookie);
			assertRedirect(blockedLogin, "/#sso-denied");
			assertNoViewerSession(blockedLogin);

			ViewerSessionIT.check(get(client, app, "/admin/external-identities", Map.of()), 401);
			ViewerSessionIT.check(updateAccess(client, app, "", viewer.getUserId(),
					"{\"blocked\":false,\"override\":true,\"viewer\":true,\"admin\":false,\"tokenOperator\":false}"),
					401);
		}
	}

	@Test(timeout = 60000)
	public void disabledWithoutConfiguration() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			var config = ViewerSessionIT.check(get(client, app, "/oidc/config", Map.of()), 200);
			assertEquals(false,
					JsonParser.parseString(config.body()).getAsJsonObject().get("enabled").getAsBoolean());
			ViewerSessionIT.check(post(client, app, "/strolch/oidc/login", csrf()), 404);
			assertEquals(404, get(client, app, "/strolch/oidc/callback?state=a&code=b", Map.of()).statusCode());
			assertLegacyOidcRoutesRejected(client, app);
		}
	}

	@Test(timeout = 60000)
	public void discoveryHttpFailureLogsStatusButReturnsSafeSsoResponseAndIsThrottled() throws Exception {
		try (var database = oidcDatabase(); var client = HttpClient.newHttpClient()) {
			this.discoveryStatus.set(403);
			Logger logger = (Logger) LoggerFactory.getLogger(OidcResource.class);
			var appender = new ListAppender<ILoggingEvent>();
			appender.start();
			logger.addAppender(appender);
			try {
				try (var app = new IntruviaApplication(database.runtime, 0)) {
					app.start();

					var failed = post(client, app, "/strolch/oidc/login", csrf());
					assertEquals(503, failed.statusCode());
					var error = JsonParser.parseString(failed.body()).getAsJsonObject().getAsJsonObject("error");
					assertEquals("sso_unavailable", error.get("code").getAsString());
					assertTrue(error.get("message").getAsString().contains("contact an administrator"));
					assertFalse(failed.body().contains(PROVIDER_DENIAL_BODY));
					assertFalse(failed.body().contains(CLIENT_SECRET));
					assertFalse(failed.body().contains(this.issuer));
					assertEquals(1, this.discoveryRequests.get());

					String log = appender.list.stream()
							.map(ILoggingEvent::getFormattedMessage)
							.filter(message -> message.startsWith("oidc_discovery_failed"))
							.findFirst()
							.orElseThrow();
					assertTrue(log, log.contains("reason=metadata_http_status"));
					assertTrue(log, log.contains("discovery_http_status=403"));
					assertFalse(log.contains(PROVIDER_DENIAL_BODY));
					assertFalse(log.contains(CLIENT_SECRET));
					assertFalse(log.contains(this.issuer));

					var throttled = post(client, app, "/strolch/oidc/login", csrf());
					assertEquals(503, throttled.statusCode());
					assertEquals(1, this.discoveryRequests.get());
				}
			} finally {
				logger.detachAppender(appender);
				appender.stop();
			}
		}
	}

	@Test(timeout = 60000)
	public void discoveryFailureHasSafeSsoResponseAndIsThrottled() throws Exception {
		try (var database = oidcDatabase(); var client = HttpClient.newHttpClient()) {
			int unavailablePort;
			try (ServerSocket socket = new ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))) {
				unavailablePort = socket.getLocalPort();
			}
			String unreachableIssuer = "http://127.0.0.1:" + unavailablePort + "/issuer";
			Path privilege = database.runtime.resolve("config/PrivilegeConfig.xml");
			String config = Files.readString(privilege);
			String unavailableConfig = config.replace("issuer=\"" + this.issuer + "\"",
					"issuer=\"" + unreachableIssuer + "\"");
			assertNotEquals(config, unavailableConfig);
			Files.writeString(privilege, unavailableConfig);

			try (var app = new IntruviaApplication(database.runtime, 0)) {
				app.start();

				var failed = post(client, app, "/strolch/oidc/login", csrf());
				assertEquals(503, failed.statusCode());
				var error = JsonParser.parseString(failed.body()).getAsJsonObject().getAsJsonObject("error");
				assertEquals("sso_unavailable", error.get("code").getAsString());
				assertTrue(error.get("message").getAsString().contains("Single sign-on"));
				assertFalse(failed.body().contains("Ingestion unavailable"));
				assertFalse(failed.body().contains(CLIENT_SECRET));
				assertFalse(failed.body().contains(unreachableIssuer));
				assertEquals(0, this.discoveryRequests.get());

				var restoredProvider = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),
						unavailablePort), 0);
				AtomicInteger restoredProviderRequests = new AtomicInteger();
				String restoredMetadata = this.discoveryMetadata.get().replace(this.issuer, unreachableIssuer);
				restoredProvider.createContext("/issuer/.well-known/openid-configuration", exchange -> {
					restoredProviderRequests.incrementAndGet();
					respond(exchange, restoredMetadata);
				});
				restoredProvider.start();
				try {
					var throttled = post(client, app, "/strolch/oidc/login", csrf());
					assertEquals(503, throttled.statusCode());
					assertEquals(0, restoredProviderRequests.get());
				} finally {
					restoredProvider.stop(0);
				}
			}
		}
	}

	@Test
	public void rejectsInvalidEndpointsBeforeServingRequests() throws Exception {
		try (var database = oidcDatabase()) {
			var privilege = database.runtime.resolve("config/PrivilegeConfig.xml");
			String config = Files.readString(privilege);
			String validOidc = oidcElement("");
			String invalidOidc = validOidc.replace("issuer=\"" + this.issuer + "\"", "issuer=\"http://id.example.org\"");
			Files.writeString(privilege, config.replace(validOidc, invalidOidc));
			assertThrows(IllegalArgumentException.class, () -> new IntruviaApplication(database.runtime, 0));
			writeOidcConfiguration(database);
			Files.writeString(database.runtime.resolve("config/viewer.properties"), "origin=http://app.example.org\n");
			assertThrows(IllegalArgumentException.class, () -> new IntruviaApplication(database.runtime, 0));
		}
	}

	@Test
	public void rejectsLegacyOidcPropertiesWithMigrationGuidance() throws Exception {
		try (var database = oidcDatabase()) {
			Files.writeString(database.runtime.resolve("config/oidc.properties"),
					"issuer=" + this.issuer + "\nclientId=" + CLIENT_ID + "\nclientSecret=" + CLIENT_SECRET + "\n");
			var error = assertThrows(IllegalArgumentException.class,
					() -> new IntruviaApplication(database.runtime, 0));
			assertTrue(error.getMessage().contains("PrivilegeConfig.xml"));
			assertFalse(error.getMessage().contains(CLIENT_SECRET));
		}
	}

	@Test
	public void staleTabCannotConsumeOrClearNewerSignIn() throws Exception {
		try (var database = oidcDatabase(); var app = new IntruviaApplication(database.runtime, 0);
			 var client = HttpClient.newHttpClient()) {
			app.start();
			var first = begin(client, app, Map.of());
			var latest = begin(client, app, Map.of());
			var stale = callback(client, app, first.state, "old-code", latest.transactionCookie);
			assertRedirect(stale, "/#sso-failed");
			assertTrue(stale.headers().allValues("Set-Cookie").isEmpty());
			var success = callback(client, app, latest.state, "new-code", latest.transactionCookie);
			assertRedirect(success, "/#sso-pending");
			assertTrue(success.headers().allValues("Set-Cookie").stream()
					.anyMatch(c -> c.startsWith("IntruviaOidcTransaction=;") && c.contains("Max-Age=0")));
		}
	}

	@Test(timeout = 60000)
	public void refusesToStartWithoutExternalIdentityStore() throws Exception {
		try (var database = ViewerSessionIT.database(ORIGIN)) {
			writeOidcConfiguration(database);
			try (var app = new IntruviaApplication(database.runtime, 0)) {
				var error = assertThrows(IllegalStateException.class, app::start);
				assertTrue(error.getMessage().contains("externalIdentitiesEnabled"));
			}
		}
	}

	private DatabaseFixture oidcDatabase() throws Exception {
		return oidcDatabase("");
	}

	private DatabaseFixture oidcDatabase(String groupConfiguration) throws Exception {
		var database = ViewerSessionIT.database(ORIGIN);
		ViewerSessionIT.addAdministrator(database);
		var privilege = database.runtime.resolve("config/PrivilegeConfig.xml");
		String config = Files.readString(privilege);
		String oidcConfig = config.replace("<Parameter name=\"externalIdentitiesEnabled\" value=\"false\"/>",
				"<Parameter name=\"externalIdentitiesEnabled\" value=\"true\"/>");
		if (oidcConfig.equals(config))
			throw new IllegalStateException("Test privilege config does not use PerElementXmlPersistenceHandler");
		Files.writeString(privilege, oidcConfig);
		writeOidcConfiguration(database, groupConfiguration);
		return database;
	}

	private void writeOidcConfiguration(DatabaseFixture database) throws IOException {
		writeOidcConfiguration(database, "");
	}

	private void writeOidcConfiguration(DatabaseFixture database, String groupConfiguration) throws IOException {
		Path privilege = database.runtime.resolve("config/PrivilegeConfig.xml");
		String config = Files.readString(privilege);
		int start = config.indexOf("<Oidc ");
		if (start >= 0) {
			int end = config.indexOf("/>", start);
			if (end < 0)
				throw new IllegalStateException("Test OIDC element is not self-closing");
			config = config.substring(0, start) + config.substring(end + 2);
		}
		String updated = config.replace("</Privilege>", "\t" + oidcElement(groupConfiguration) + "\n</Privilege>");
		Files.writeString(privilege, updated);
	}

	private String oidcElement(String groupConfiguration) {
		return "<Oidc issuer=\"" + this.issuer + "\" clientId=\"" + CLIENT_ID + "\" clientSecret=\"" + CLIENT_SECRET
				+ "\" allowHttpLoopback=\"true\" displayName=\"Test IdP\" scopes=\"profile groups\" "
				+ groupConfiguration + " />";
	}

	private static Set<String> sessionRoles(li.strolch.privilege.handler.PrivilegeHandler handler, String cookie) {
		String token = cookie.substring("IntruviaSession=".length());
		return handler.validate(token).getRoles();
	}

	private static long version(HttpResponse<String> response) {
		return JsonParser.parseString(response.body()).getAsJsonObject().get("authorizationVersion").getAsLong();
	}

	private static HttpResponse<String> updateAccess(HttpClient client, IntruviaApplication app, String cookie,
			String userId, long version, String json) throws Exception {
		var fields = JsonParser.parseString(json).getAsJsonObject();
		fields.addProperty("authorizationVersion", Long.toString(version));
		return updateAccess(client, app, cookie, userId, fields.toString());
	}

	private static HttpResponse<String> updateAccess(HttpClient client, IntruviaApplication app, String cookie,
			String userId, String json) throws Exception {
		var headers = csrf();
		if (!cookie.isEmpty())
			headers.put("Cookie", cookie);
		headers.put("Content-Type", "application/json");
		return send(client, URI.create(base(app) + "/admin/external-identities/" + userId + "/access"), headers,
				"PUT", json);
	}

	private record Flow(URI authorizationUri, String state, String transactionCookie, List<String> setCookies) {
	}

	private Flow begin(HttpClient client, IntruviaApplication app, Map<String, String> extra) throws Exception {
		var headers = csrf();
		headers.putAll(extra);
		var response = ViewerSessionIT.check(post(client, app, "/strolch/oidc/login", headers), 200);
		var uri = URI.create(JsonParser.parseString(response.body()).getAsJsonObject().get("authorizationUri")
				.getAsString());
		var query = query(uri.getRawQuery());
		assertEquals("openid profile groups", query.get("scope"));
		assertEquals("S256", query.get("code_challenge_method"));
		assertEquals(ORIGIN + "/api/v1/strolch/oidc/callback", query.get("redirect_uri"));
		this.nonce.set(query.get("nonce"));
		List<String> setCookies = response.headers().allValues("Set-Cookie");
		String transaction = setCookies.stream()
				.filter(c -> c.startsWith("IntruviaOidcTransaction="))
				.findFirst()
				.orElseThrow();
		for (String flag : List.of("HttpOnly", "Secure", "SameSite=Lax", "Path=/api/v1/strolch/oidc/callback"))
			assertTrue(transaction, transaction.contains(flag));
		return new Flow(uri, query.get("state"), transaction.split(";", 2)[0], setCookies);
	}

	private HttpResponse<String> callback(HttpClient client, IntruviaApplication app, String state, String code,
			String cookie) throws Exception {
		Map<String, String> headers = cookie == null ? Map.of() : Map.of("Cookie", cookie);
		return send(client, URI.create(base(app) + "/strolch/oidc/callback?state=" + state + "&code=" + code), headers,
				"GET");
	}

	private static void assertLegacyOidcRoutesRejected(HttpClient client, IntruviaApplication app) throws Exception {
		var login = post(client, app, "/oidc/login", csrf());
		assertTrue("Legacy login route must not be registered", login.statusCode() >= 400);
		var callback = get(client, app, "/oidc/callback?state=legacy&code=legacy", Map.of());
		assertTrue("Legacy callback route must not be registered", callback.statusCode() >= 400);
	}

	private static void assertRedirect(HttpResponse<String> response, String path) {
		assertEquals(response.body(), 303, response.statusCode());
		assertEquals(ORIGIN + path, response.headers().firstValue("Location").orElseThrow());
		assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
	}

	private static void assertNoViewerSession(HttpResponse<String> response) {
		assertTrue(response.headers().allValues("Set-Cookie").stream()
				.noneMatch(c -> c.startsWith("IntruviaSession=") && !c.startsWith("IntruviaSession=;")));
	}

	private static String viewerCookie(HttpResponse<String> response) {
		String cookie = response.headers().allValues("Set-Cookie").stream()
				.filter(c -> c.startsWith("IntruviaSession=") && !c.startsWith("IntruviaSession=;"))
				.findFirst()
				.orElseThrow();
		for (String flag : List.of("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1"))
			assertTrue(cookie, cookie.contains(flag));
		return cookie.split(";", 2)[0];
	}

	private void token(HttpExchange exchange) throws IOException {
		String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		this.lastTokenRequest.set(body);
		try {
			var claims = new JWTClaimsSet.Builder()
					.issuer(this.issuer)
					.subject(this.subject.get())
					.audience(CLIENT_ID)
					.claim("nonce", this.nonce.get())
					.issueTime(Date.from(Instant.now()))
					.expirationTime(Date.from(Instant.now().plus(Duration.ofMinutes(2))));
			this.extraClaims.get().forEach(claims::claim);
			var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("key-1").build(), claims.build());
			jwt.sign(new RSASSASigner(this.key));
			respond(exchange, """
					{"access_token":"access","token_type":"Bearer","expires_in":60,"id_token":"%s"}
					""".formatted(jwt.serialize()));
		} catch (Exception e) {
			exchange.sendResponseHeaders(500, -1);
			exchange.close();
		}
	}

	private static void respond(HttpExchange exchange, String body) throws IOException {
		respond(exchange, 200, body);
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (var output = exchange.getResponseBody()) {
			output.write(bytes);
		}
	}

	private static Map<String, String> query(String raw) {
		Map<String, String> values = new HashMap<>();
		for (String part : raw.split("&")) {
			String[] pair = part.split("=", 2);
			values.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
					URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
		}
		return values;
	}

	private static Map<String, String> csrf(String... extra) {
		var headers = new HashMap<>(Map.of("Origin", ORIGIN, "X-Intruvia-CSRF", "1"));
		for (int i = 0; i < extra.length; i += 2)
			headers.put(extra[i], extra[i + 1]);
		return headers;
	}

	private static String base(IntruviaApplication app) {
		return "http://127.0.0.1:" + app.port() + "/api/v1";
	}

	private static HttpResponse<String> get(HttpClient client, IntruviaApplication app, String path,
			Map<String, String> headers) throws Exception {
		return send(client, URI.create(base(app) + path), headers, "GET");
	}

	private static HttpResponse<String> post(HttpClient client, IntruviaApplication app, String path,
			Map<String, String> headers) throws Exception {
		return send(client, URI.create(base(app) + path), headers, "POST");
	}

	private static HttpResponse<String> send(HttpClient client, URI uri, Map<String, String> headers, String method)
			throws Exception {
		return send(client, uri, headers, method, null);
	}

	private static HttpResponse<String> send(HttpClient client, URI uri, Map<String, String> headers, String method,
			String body) throws Exception {
		var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20));
		headers.forEach(request::header);
		var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
		return client.send(request.method(method, publisher).build(),
				HttpResponse.BodyHandlers.ofString());
	}
}
