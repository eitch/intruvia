// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.Gson;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * In-process OpenID Connect provider for tests: discovery, authorization (answers at once with a code), token
 * endpoint with client_secret_basic and PKCE S256 checks, JWKS and an end session endpoint. {@link #tamper} makes the
 * next ID token invalid in one specific way.
 */
final class MockOidcProvider implements AutoCloseable {
	static final String CLIENT_ID = "intruvia-test";
	static final String CLIENT_SECRET = "oidc-test-secret";

	enum Tamper {NONE, ISSUER, AUDIENCE, EXPIRED, NONCE, SIGNATURE}

	/**
	 * RFC 9207: whether discovery advertises {@code authorization_response_iss_parameter_supported} and which
	 * {@code iss} the authorization response carries.
	 */
	enum Iss {CORRECT, MISSING, WRONG, UNADVERTISED, UNADVERTISED_WRONG}

	record User(String subject, String username, List<String> groups) {
	}

	private record Pending(User user, String nonce, String challenge, String redirectUri) {
	}

	private final HttpServer server;
	private final RSAKey key;
	private final RSAKey foreignKey;
	private final Map<String, Pending> codes = new ConcurrentHashMap<>();
	private volatile User user = new User("subject-1", "alice", List.of("intruvia-viewers"));
	private volatile Tamper tamper = Tamper.NONE;
	private volatile Iss iss = Iss.CORRECT;

	MockOidcProvider() throws IOException, JOSEException {
		this.key = new RSAKeyGenerator(2048).keyID("test-key").generate();
		this.foreignKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
		this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		this.server.createContext("/.well-known/openid-configuration", this::discovery);
		this.server.createContext("/authorize", this::authorize);
		this.server.createContext("/token", this::token);
		this.server.createContext("/jwks", exchange -> reply(exchange, 200, new JWKSet(this.key.toPublicJWK()).toString()));
		this.server.createContext("/logout", exchange -> reply(exchange, 200, "{}"));
		this.server.start();
	}

	String issuer() {
		return "http://127.0.0.1:" + this.server.getAddress().getPort();
	}

	void user(String subject, String username, String... groups) {
		this.user = new User(subject, username, List.of(groups));
	}

	void tamper(Tamper tamper) {
		this.tamper = tamper;
	}

	void iss(Iss iss) {
		this.iss = iss;
	}

	private void discovery(HttpExchange exchange) throws IOException {
		String issuer = issuer();
		Map<String, Object> metadata = new HashMap<>(Map.of("issuer", issuer, "authorization_endpoint",
				issuer + "/authorize", "token_endpoint", issuer + "/token", "jwks_uri", issuer + "/jwks",
				"end_session_endpoint", issuer + "/logout", "response_types_supported", List.of("code"),
				"subject_types_supported", List.of("public"), "id_token_signing_alg_values_supported",
				List.of("RS256"), "code_challenge_methods_supported", List.of("S256")));
		Iss mode = this.iss;
		if (mode != Iss.UNADVERTISED && mode != Iss.UNADVERTISED_WRONG)
			metadata.put("authorization_response_iss_parameter_supported", true);
		reply(exchange, 200, new Gson().toJson(metadata));
	}

	private void authorize(HttpExchange exchange) throws IOException {
		Map<String, String> query = form(exchange.getRequestURI().getRawQuery());
		if (!CLIENT_ID.equals(query.get("client_id")) || !"code".equals(query.get("response_type"))
				|| !"S256".equals(query.get("code_challenge_method")) || query.get("nonce") == null) {
			reply(exchange, 400, "{}");
			return;
		}
		String code = UUID.randomUUID().toString();
		this.codes.put(code, new Pending(this.user, query.get("nonce"), query.get("code_challenge"),
				query.get("redirect_uri")));
		String location = query.get("redirect_uri") + "?code=" + code + "&state=" + URLEncoder.encode(query.get(
				"state"), StandardCharsets.UTF_8);
		String issued = switch (this.iss) {
			case CORRECT -> issuer();
			case WRONG, UNADVERTISED_WRONG -> "https://evil.example";
			case MISSING, UNADVERTISED -> null;
		};
		if (issued != null)
			location += "&iss=" + URLEncoder.encode(issued, StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Location", location);
		exchange.sendResponseHeaders(302, -1);
		exchange.close();
	}

	private void token(HttpExchange exchange) throws IOException {
		String basic = "Basic " + Base64.getEncoder().encodeToString((CLIENT_ID + ":" + CLIENT_SECRET).getBytes(
				StandardCharsets.UTF_8));
		Map<String, String> form = form(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		Pending pending = this.codes.remove(form.getOrDefault("code", ""));
		if (!basic.equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
			reply(exchange, 401, "{\"error\":\"invalid_client\"}");
			return;
		}
		if (pending == null || !pending.redirectUri().equals(form.get("redirect_uri")) || !pending
				.challenge()
				.equals(challenge(form.getOrDefault("code_verifier", "")))) {
			reply(exchange, 400, "{\"error\":\"invalid_grant\"}");
			return;
		}
		try {
			reply(exchange, 200, new Gson().toJson(Map.of("access_token", "access", "token_type", "Bearer",
					"expires_in", 300, "id_token", idToken(pending))));
		} catch (JOSEException e) {
			reply(exchange, 500, "{}");
		}
	}

	private String idToken(Pending pending) throws JOSEException {
		Tamper mode = this.tamper;
		Instant now = Instant.now();
		var claims = new JWTClaimsSet.Builder()
				.issuer(mode == Tamper.ISSUER ? "https://evil.example" : issuer())
				.subject(pending.user().subject())
				.audience(mode == Tamper.AUDIENCE ? "someone-else" : CLIENT_ID)
				.issueTime(Date.from(now.minusSeconds(mode == Tamper.EXPIRED ? 900 : 0)))
				.expirationTime(Date.from(mode == Tamper.EXPIRED ? now.minusSeconds(600) : now.plusSeconds(300)))
				.claim("nonce", mode == Tamper.NONCE ? "other-nonce" : pending.nonce())
				.claim("preferred_username", pending.user().username())
				.claim("given_name", "Test")
				.claim("family_name", "User")
				.claim("groups", pending.user().groups())
				.build();
		var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test-key").build(), claims);
		jwt.sign(new RSASSASigner(mode == Tamper.SIGNATURE ? this.foreignKey : this.key));
		return jwt.serialize();
	}

	private static String challenge(String verifier) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	static Map<String, String> form(String raw) {
		Map<String, String> values = new HashMap<>();
		if (raw != null && !raw.isEmpty())
			for (String pair : raw.split("&")) {
				String[] parts = pair.split("=", 2);
				values.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
						parts.length == 2 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
			}
		return values;
	}

	static URI location(java.net.http.HttpResponse<?> response) {
		return URI.create(response.headers().firstValue("Location").orElseThrow());
	}

	private static void reply(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (var out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	@Override
	public void close() {
		this.server.stop(0);
	}
}
