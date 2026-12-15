// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.NewCookie;
import li.strolch.exception.StrolchNotAuthenticatedException;
import li.strolch.privilege.base.PrivilegeException;
import li.strolch.privilege.model.Certificate;
import li.strolch.privilege.model.Usage;
import li.strolch.runtime.sessions.StrolchSessionHandler;

import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Shared REST/future WebSocket validation. No cached authorization or parallel session/token registry.
 */
public final class ViewerSessions {
	public static final String COOKIE = "IntruviaSession";
	public static final String READ = "event:read";
	private static final String SOURCE = "intruvia-viewer";
	private final Supplier<StrolchSessionHandler> handler;
	private final ViewerConfiguration configuration;
	public static final String ADMIN_ROLE = "Admin";
	private final Clock clock;
	private final OidcProvider oidc;

	public ViewerSessions(Supplier<StrolchSessionHandler> handler, ViewerConfiguration configuration, Clock clock) {
		this(handler, configuration, clock, null);
	}

	/**
	 * @param oidc the OpenID Connect provider, or {@code null} if single sign-on is not configured
	 */
	public ViewerSessions(Supplier<StrolchSessionHandler> handler, ViewerConfiguration configuration, Clock clock,
			OidcProvider oidc) {
		this.handler = handler;
		this.configuration = configuration;
		this.clock = clock;
		this.oidc = oidc;
	}

	public ViewerConfiguration configuration() {
		return this.configuration;
	}

	/**
	 * @return the OpenID Connect provider, or {@code null} if single sign-on is not configured
	 */
	public OidcProvider oidc() {
		return this.oidc;
	}

	public Clock clock() {
		return this.clock;
	}

	/**
	 * Mutations and WebSocket upgrades require Origin; ordinary same-origin GET fetches may omit it.
	 */
	public void checkOrigin(List<String> origins, boolean required) {
		if (this.configuration.origin() == null)
			throw ViewerHttp.failure(503);
		if (origins == null || origins.isEmpty()) {
			if (required)
				throw ViewerHttp.failure(403);
		} else if (origins.size() != 1 || !this.configuration.origin().equals(origins.getFirst())) {
			throw ViewerHttp.failure(403);
		}
	}

	public void checkRequest(HttpHeaders headers, boolean mutation) {
		checkOrigin(headers.getRequestHeader("Origin"), mutation);
		if (headers.getRequestHeader(HttpHeaders.AUTHORIZATION) != null)
			throw ViewerHttp.failure(401);
		var site = headers.getRequestHeader("Sec-Fetch-Site");
		if (site != null && (site.size() != 1 || !site.getFirst().equals("same-origin")))
			throw ViewerHttp.failure(403);
		// A custom header cannot be sent by a cross-origin form. No CORS/preflight permission is exposed.
		if (mutation && !List.of("1").equals(headers.getRequestHeader("X-Intruvia-CSRF")))
			throw ViewerHttp.failure(403);
	}

	public Certificate login(String username, char[] password) {
		Certificate certificate;
		try {
			certificate = this.handler.get().authenticate(username, password, SOURCE, Usage.ANY, false);
		} catch (PrivilegeException e) {
			throw ViewerHttp.failure(401);
		} finally {
			Arrays.fill(password, '\0');
		}
		try {
			authorize(certificate);
			// With local sign-in disabled, passwords remain only as break-glass access for administrators.
			if (this.oidc != null && !this.oidc.configuration().localLogin() && !certificate.hasRole(ADMIN_ROLE))
				throw ViewerHttp.failure(403, "Password sign-in is limited to administrators. Use single sign-on.");
			return certificate;
		} catch (jakarta.ws.rs.WebApplicationException e) {
			this.handler.get().invalidate(certificate);
			throw e;
		}
	}

	/**
	 * Signs in a user whose ID token was verified; {@link OidcSsoHandler} turns the identity into a remote user.
	 */
	public Certificate loginSingleSignOn(OidcIdentity identity) {
		Certificate certificate;
		try {
			certificate = this.handler.get().authenticateSingleSignOn(identity, SOURCE);
		} catch (PrivilegeException e) {
			throw ViewerHttp.failure(403);
		} catch (IllegalStateException e) {
			// No SsoHandler in PrivilegeConfig.xml; the application refuses to start like that.
			throw ViewerHttp.failure(503);
		}
		try {
			return authorize(certificate);
		} catch (jakarta.ws.rs.WebApplicationException e) {
			this.handler.get().invalidate(certificate);
			throw e;
		}
	}

	/**
	 * The session cookie set by password and single sign-on login alike.
	 */
	public NewCookie sessionCookie(String value, boolean clear) {
		return new NewCookie.Builder(COOKIE)
				.value(value)
				.path("/api/v1")
				.httpOnly(true)
				.secure(this.configuration.secure())
				.sameSite(NewCookie.SameSite.STRICT)
				.maxAge(clear ? 0 : NewCookie.DEFAULT_MAX_AGE)
				.build();
	}

	public Certificate validate(HttpHeaders headers) {
		checkRequest(headers, false);
		return validateToken(cookie(headers));
	}

	/**
	 * Use on a WebSocket upgrade, then revalidate the token during the connection lifetime.
	 */
	public Certificate validateUpgrade(HttpHeaders headers) {
		checkOrigin(headers.getRequestHeader("Origin"), true);
		return validate(headers);
	}

	/**
	 * Caller must enforce exact Origin and cookie-only transport before using this for an upgrade.
	 */
	public Certificate validateToken(String token) {
		if (token == null || token.length() > 1024 || !token.matches("[A-Za-z0-9_-]+:[A-Za-z0-9_-]+"))
			throw ViewerHttp.failure(401);
		try {
			return authorize(this.handler.get().validate(token, SOURCE));
		} catch (StrolchNotAuthenticatedException | PrivilegeException e) {
			throw ViewerHttp.failure(401);
		}
	}

	private Certificate authorize(Certificate certificate) {
		if (!certificate.getUsage().isAny() || certificate.getUserState().isSystem())
			throw ViewerHttp.failure(401);
		// Framework idle cleanup is periodic. Enforce a fixed maximum lifetime synchronously on every read/upgrade.
		if (!this.clock
				.instant()
				.isBefore(certificate
						.getLoginTime()
						.toInstant()
						.plusSeconds(this.handler.get().getSessionMaxKeepAliveMinutes() * 60L))) {
			this.handler.get().invalidate(certificate);
			throw ViewerHttp.failure(401);
		}
		try {
			if (!this.handler.get().validate(certificate, SOURCE).hasPrivilege(READ, READ))
				throw ViewerHttp.failure(403);
		} catch (StrolchNotAuthenticatedException e) {
			throw ViewerHttp.failure(401);
		} catch (PrivilegeException e) {
			throw ViewerHttp.failure(403);
		}
		return certificate;
	}

	public void requirePrivilege(Certificate certificate, String privilege) {
		try {
			if (!this.handler.get().validate(certificate, SOURCE).hasPrivilege(privilege, privilege))
				throw ViewerHttp.failure(403);
		} catch (StrolchNotAuthenticatedException e) {
			throw ViewerHttp.failure(401);
		} catch (PrivilegeException e) {
			throw ViewerHttp.failure(403);
		}
	}

	public void logout(Certificate certificate) {
		this.handler.get().invalidate(certificate);
	}

	/**
	 * Servlet/WebSocket adapter: normalized lowercase header names, preserving duplicate values.
	 */
	public Certificate validateUpgrade(java.util.Map<String, List<String>> headers) {
		checkOrigin(headers.get("origin"), true);
		if (headers.containsKey("authorization"))
			throw ViewerHttp.failure(401);
		var site = headers.get("sec-fetch-site");
		if (site != null && !List.of("same-origin").equals(site))
			throw ViewerHttp.failure(403);
		return validateToken(cookieValues(headers.get("cookie")));
	}

	public static String cookie(HttpHeaders headers) {
		return cookieValues(headers.getRequestHeader(HttpHeaders.COOKIE));
	}

	public static String cookieValues(List<String> cookies) {
		String value = null;
		if (cookies != null) {
			for (String header : cookies) {
				for (String part : header.split(";")) {
					String[] pair = part.strip().split("=", 2);
					if (pair[0].equals(COOKIE)) {
						if (value != null || pair.length != 2)
							throw ViewerHttp.failure(401);
						value = pair[1];
					}
				}
			}
		}
		return value;
	}
}
