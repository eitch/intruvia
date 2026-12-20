// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import li.intruvia.rest.ingest.IngestHttp;
import li.strolch.oidc.OidcClientConfiguration;
import li.strolch.oidc.OidcException;
import li.strolch.oidc.StrolchOidcClient;
import li.strolch.oidc.VerifiedOidcIdentity;
import li.strolch.oidc.web.OidcWebApplication;
import li.strolch.oidc.web.OidcWebClient;
import li.strolch.oidc.web.OidcWebLoginResult;
import li.strolch.oidc.web.StrolchOidcWebClient;
import li.strolch.privilege.base.ExternalIdentityPendingException;
import li.strolch.privilege.base.PrivilegeException;
import li.strolch.privilege.handler.PrivilegeHandler;
import li.strolch.privilege.model.UserState;
import li.strolch.privilege.model.internal.ExternalIdentity;
import li.strolch.privilege.model.internal.User;
import li.strolch.privilege.model.internal.UserHistory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.time.Clock;
import java.time.Duration;
import java.util.Collections;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;

/**
 * Browser OIDC initiation and callback. Strolch verifies the protocol and persists the identity binding; this resource
 * binds each one-time transaction to the initiating browser, applies Intruvia's role policy and issues the existing
 * Strict viewer cookie only when the identity has effective roles. Codes, tokens, state and cookies are never logged.
 * Without a configuration OIDC is disabled: only {@code config} answers, reporting it as disabled.
 */
@Path("oidc")
public final class OidcResource implements OidcWebApplication {
	private static final Logger logger = LoggerFactory.getLogger(OidcResource.class);
	private static final Duration TRANSACTION_LIFETIME = Duration.ofMinutes(5);
	private static final Duration DISCOVERY_RETRY = Duration.ofSeconds(30);
	private static final int MAX_CAUSE_DEPTH = 16;

	private final ViewerSessions sessions;
	private final Supplier<PrivilegeHandler> privilege;
	private final OidcConfiguration configuration;
	private final Function<VerifiedOidcIdentity, Set<String>> roleMapper;
	private final Clock clock;
	private final OidcClientFactory clientFactory;
	private final OidcClientConfiguration clientConfiguration;
	private StrolchOidcClient client;
	private long lastDiscoveryFailure;

	@FunctionalInterface
	interface OidcClientFactory {
		StrolchOidcClient create(OidcClientConfiguration configuration) throws OidcException;
	}

	public OidcResource(ViewerSessions sessions, Supplier<PrivilegeHandler> privilege,
			OidcConfiguration configuration, Function<VerifiedOidcIdentity, Set<String>> roleMapper, Clock clock) {
		this(sessions, privilege, configuration, roleMapper, clock, StrolchOidcClient::new);
	}

	OidcResource(ViewerSessions sessions, Supplier<PrivilegeHandler> privilege, OidcConfiguration configuration,
			Function<VerifiedOidcIdentity, Set<String>> roleMapper, Clock clock, OidcClientFactory clientFactory) {
		this.sessions = sessions;
		this.privilege = privilege;
		this.configuration = configuration;
		this.roleMapper = roleMapper;
		this.clock = clock;
		this.clientFactory = clientFactory;
		this.clientConfiguration = configuration == null ? null : new OidcClientConfiguration(configuration.issuer(),
				configuration.clientId(), configuration.clientSecret(),
				configuration.redirectUri(sessions.configuration()),
				Set.of("RS256", "PS256", "ES256", "EdDSA"), configuration.allowHttpLoopback(),
				Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(60), TRANSACTION_LIFETIME,
				configuration.scopes());
	}

	@GET
	@Path("config")
	public Response config(@Context HttpHeaders headers) {
		this.sessions.checkRequest(headers, false);
		if (this.configuration == null)
			return IngestHttp.json(200, Map.of("enabled", false));
		return IngestHttp.json(200, Map.of("enabled", true, "displayName", this.configuration.displayName()));
	}

	@Override
	public jakarta.ws.rs.core.NewCookie validateLoginRequest(HttpServletRequest request, HttpHeaders headers) {
		if (this.configuration == null || this.sessions.configuration().origin() == null)
			throw ViewerHttp.failure(404);
		this.sessions.checkRequest(headers, true);
		this.sessions.revokeExisting(headers);
		return this.sessions.viewerCookie("", true);
	}

	@Override
	public OidcWebLoginResult authenticate(VerifiedOidcIdentity identity, HttpServletRequest request) {
		User user = register(identity);
		if (user == null)
			return OidcWebLoginResult.denied();
		try {
			var certificate = this.sessions.loginExternalIdentity(user.getUserId(), mappedRoles(identity));
			return OidcWebLoginResult.authorized(this.sessions.viewerCookie(certificate.getAuthToken(), false));
		} catch (ExternalIdentityPendingException e) {
			logger.info("oidc_identity_pending user={}", user.getUsername());
			return OidcWebLoginResult.pending();
		} catch (PrivilegeException | ViewerException e) {
			logger.info("oidc_identity_denied user={}", user.getUsername());
			return OidcWebLoginResult.denied();
		}
	}

	public OidcWebClient webClient() {
		return new StrolchOidcWebClient(client());
	}

	private Set<String> mappedRoles(VerifiedOidcIdentity identity) {
		Set<String> roles = this.roleMapper.apply(identity);
		return roles == null ? Set.of() : Set.copyOf(roles);
	}

	/**
	 * @return the linked user or {@code null} if registration is refused, e.g. blocked or a name collision
	 */
	private User register(VerifiedOidcIdentity identity) {
		ExternalIdentity binding = new ExternalIdentity(identity.issuer(), identity.subject(), false, null);
		String name = identity.stringClaim("name")
				.map(OidcResource::displayText)
				.filter(value -> !value.isBlank())
				.or(() -> identity.stringClaim("preferred_username")
						.map(OidcResource::displayText)
						.filter(value -> !value.isBlank()))
				.orElse("External identity");
		User candidate = new User(null, username(identity.issuer(), identity.subject()), null, name, "",
				UserState.REMOTE, Set.of(), Set.of(), Locale.ROOT, Map.of(), false, UserHistory.EMPTY, binding, 0);
		try {
			return this.privilege.get().registerExternalIdentity(candidate);
		} catch (IllegalStateException | IllegalArgumentException | PrivilegeException e) {
			logger.info("oidc_identity_refused user={}", candidate.getUsername());
			return null;
		}
	}

	/**
	 * Local usernames derive only from the exact issuer/subject pair, so provider-chosen names cannot collide with or
	 * take over local accounts. Display names are informational only.
	 */
	public static String username(String issuer, String subject) {
		try {
			byte[] digest = MessageDigest
					.getInstance("SHA-256")
					.digest((issuer + "\n" + subject).getBytes(StandardCharsets.UTF_8));
			return "oidc-" + HexFormat.of().formatHex(digest, 0, 12);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	static String displayText(String value) {
		return value.codePoints()
				.filter(c -> !Character.isISOControl(c))
				.dropWhile(Character::isWhitespace)
				.limit(128)
				.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
				.toString()
				.strip();
	}

	static String discoveryFailureReason(Throwable failure) {
		String message = failure == null ? null : failure.getMessage();
		if (message == null)
			return "unknown";
		return switch (message) {
			case "OIDC discovery issuer did not match the configured issuer" -> "issuer_mismatch";
			case "OIDC authorization endpoint must use HTTPS" -> "authorization_endpoint_https_required";
			case "OIDC token endpoint must use HTTPS" -> "token_endpoint_https_required";
			case "OIDC JWKS endpoint must use HTTPS" -> "jwks_endpoint_https_required";
			case "OIDC provider does not advertise the authorization-code response type" ->
					"authorization_code_unsupported";
			case "OIDC provider does not advertise PKCE S256 support" -> "pkce_s256_unsupported";
			case "OIDC provider does not support the configured client authentication method" ->
					"client_auth_method_unsupported";
			case "OIDC provider has no configured ID-token signing algorithm" -> "signing_algorithm_unsupported";
			case "OIDC metadata endpoint returned an unexpected status" -> "metadata_http_status";
			case "OIDC metadata response exceeded the size limit" -> "metadata_too_large";
			case "OIDC metadata request was interrupted" -> "metadata_interrupted";
			case "OIDC metadata request failed" -> "metadata_request_failed";
			case "Unable to retrieve valid OIDC discovery metadata" -> "metadata_invalid";
			default -> "unknown";
		};
	}

	static String discoveryFailureDiagnostic(Throwable failure) {
		Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		boolean dnsFailure = false;
		boolean certificateFailure = false;
		boolean tlsFailure = false;
		boolean connectTimeout = false;
		boolean requestTimeout = false;
		boolean connectionFailure = false;
		boolean ioFailure = false;
		Throwable cause = failure;
		for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH && visited.add(cause); depth++) {
			if (cause instanceof UnknownHostException || cause instanceof UnresolvedAddressException)
				dnsFailure = true;
			if (cause instanceof CertificateException || cause instanceof SSLPeerUnverifiedException)
				certificateFailure = true;
			if (cause instanceof SSLException)
				tlsFailure = true;
			if (cause instanceof HttpConnectTimeoutException)
				connectTimeout = true;
			else if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException)
				requestTimeout = true;
			if (cause instanceof ConnectException)
				connectionFailure = true;
			if (cause instanceof IOException)
				ioFailure = true;
			cause = cause.getCause();
		}

		if (dnsFailure)
			return "dns_failure";
		if (certificateFailure)
			return "tls_certificate_failure";
		if (tlsFailure)
			return "tls_failure";
		if (connectTimeout)
			return "connect_timeout";
		if (requestTimeout)
			return "request_timeout";
		if (connectionFailure)
			return "connection_failed";
		if (ioFailure)
			return "io_failure";
		return "unknown";
	}

	private synchronized StrolchOidcClient client() {
		if (this.client != null)
			return this.client;
		long now = this.clock.millis();
		if (this.lastDiscoveryFailure != 0 && now - this.lastDiscoveryFailure < DISCOVERY_RETRY.toMillis())
			throw ViewerHttp.failure(503);
		try {
			this.client = this.clientFactory.create(this.clientConfiguration);
			return this.client;
		} catch (OidcException | IllegalArgumentException e) {
			this.lastDiscoveryFailure = now;
			if (e instanceof OidcException oidc && oidc.httpStatus().isPresent()) {
				logger.warn("oidc_discovery_failed reason={} diagnostic={} discovery_http_status={}",
						discoveryFailureReason(e), discoveryFailureDiagnostic(e), oidc.httpStatus().getAsInt());
			} else {
				logger.warn("oidc_discovery_failed reason={} diagnostic={}", discoveryFailureReason(e),
						discoveryFailureDiagnostic(e));
			}
			throw ViewerHttp.failure(503);
		}
	}
}
