// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.nimbusds.openid.connect.sdk.claims.IDTokenClaimsSet;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;
import li.intruvia.rest.ingest.IngestHttp;
import li.strolch.privilege.model.Certificate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Browser sign-in with OpenID Connect. {@code start} and {@code callback} are top-level navigations, so they answer
 * with redirects instead of JSON. {@code start} also accepts {@code Sec-Fetch-Site: none} (address bar, bookmark), but
 * no navigation from another site. The callback comes back from the identity provider as a cross-site navigation: it is
 * exempt from the {@code Sec-Fetch-Site} check, and the signed state cookie, the state parameter and PKCE protect it
 * instead.
 */
@Path("session/oidc")
public final class OidcResource {
	public static final String STATE_COOKIE = "IntruviaOidc";
	private static final Logger logger = LoggerFactory.getLogger(OidcResource.class);
	private static final String STATE_PATH = "/api/v1/session/oidc";
	private static final List<String> START_SITES = List.of("same-origin", "none");
	private final ViewerSessions sessions;
	private final OidcProvider provider;
	private final OidcLoginState.Signer signer = new OidcLoginState.Signer();
	private final Clock clock;

	public OidcResource(ViewerSessions sessions) {
		this.sessions = sessions;
		this.provider = sessions.oidc();
		this.clock = sessions.clock();
		if (this.provider == null)
			throw new IllegalArgumentException("OIDC is not configured");
	}

	/**
	 * Public: tells the sign-in page which methods to offer.
	 */
	@GET
	public Response methods(@Context HttpHeaders headers) {
		this.sessions.checkRequest(headers, false);
		var configuration = this.provider.configuration();
		return IngestHttp.json(200, Map.of("oidc", true, "label", configuration.label(), "localLogin",
				configuration.localLogin()));
	}

	@GET
	@Path("start")
	public Response start(@Context HttpHeaders headers) {
		this.sessions.checkOrigin(headers.getRequestHeader("Origin"), false);
		if (headers.getRequestHeader(HttpHeaders.AUTHORIZATION) != null)
			throw ViewerHttp.failure(401);
		var site = headers.getRequestHeader("Sec-Fetch-Site");
		if (site != null && (site.size() != 1 || !START_SITES.contains(site.getFirst())))
			return back("denied");
		OidcLoginState state = OidcLoginState.create(this.clock.instant());
		try {
			URI target = this.provider.authorizationUri(state);
			return Response
					.seeOther(target)
					.header("Cache-Control", "no-store")
					.cookie(stateCookie(this.signer.encode(state), false))
					.build();
		} catch (OidcProvider.OidcFailure e) {
			return back("unavailable");
		}
	}

	@GET
	@Path("callback")
	public Response callback(@Context HttpHeaders headers, @QueryParam("code") String code,
			@QueryParam("state") String returnedState, @QueryParam("error") String error,
			@QueryParam("iss") String iss) {
		this.sessions.checkOrigin(headers.getRequestHeader("Origin"), false);
		if (headers.getRequestHeader(HttpHeaders.AUTHORIZATION) != null)
			throw ViewerHttp.failure(401);
		if (error != null)
			return back("denied");
		Optional<OidcLoginState> state = this.signer.decode(cookie(headers.getRequestHeader(HttpHeaders.COOKIE)),
				returnedState, this.clock.instant());
		if (state.isEmpty() || code == null || code.isEmpty() || code.length() > 2048)
			return back("expired");
		IDTokenClaimsSet claims;
		try {
			if (!this.provider.acceptsResponseIssuer(iss)) {
				logger.warn("OIDC sign-in refused: authorization response issuer does not match");
				return back("denied");
			}
			claims = this.provider.exchange(code, state.get());
		} catch (OidcProvider.OidcFailure e) {
			return back(e.denied() ? "denied" : "unavailable");
		}
		OidcIdentity identity;
		try {
			identity = identity(claims, this.provider.configuration());
		} catch (IllegalArgumentException e) {
			logger.warn("OIDC sign-in refused for subject {}: {}", claims.getSubject(), e.getMessage());
			return back("denied");
		}
		if (identity.roles().isEmpty()) {
			logger.info("OIDC sign-in refused for {}: no matching group", identity.username());
			return back("denied");
		}
		invalidateExisting(headers);
		Certificate certificate;
		try {
			certificate = this.sessions.loginSingleSignOn(identity);
		} catch (ViewerException e) {
			return back("denied");
		}
		return Response
				.seeOther(URI.create(this.sessions.configuration().origin() + "/"))
				.header("Cache-Control", "no-store")
				.cookie(this.sessions.sessionCookie(certificate.getAuthToken(), false), stateCookie("", true))
				.build();
	}

	static OidcIdentity identity(IDTokenClaimsSet claims, OidcConfiguration configuration) {
		Object raw = claims.getClaim(configuration.groupsClaim());
		Collection<String> groups = new ArrayList<>();
		if (raw instanceof String group)
			groups.add(group);
		else if (raw instanceof Collection<?> values)
			for (Object value : values)
				if (value instanceof String group)
					groups.add(group);
		String username = claims.getStringClaim("preferred_username");
		// Strolch requires a first name for every non-system user; fall back to the username.
		String firstname = text(claims.getStringClaim("given_name"), username);
		return new OidcIdentity(claims.getIssuer().getValue(), claims.getSubject().getValue(), username, firstname,
				text(claims.getStringClaim("family_name"), ""), OidcIdentity.roles(groups, configuration));
	}

	private static String text(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value.strip();
	}

	private void invalidateExisting(HttpHeaders headers) {
		// Rotate like the password login: an existing session is invalidated, never reused.
		String old;
		try {
			old = ViewerSessions.cookie(headers);
		} catch (ViewerException e) {
			return;
		}
		if (old == null)
			return;
		try {
			this.sessions.logout(this.sessions.validateToken(old));
		} catch (ViewerException e) {
			// An expired or foreign session needs no invalidation.
		}
	}

	private Response back(String reason) {
		return Response
				.seeOther(URI.create(this.sessions.configuration().origin() + "/?sso_error=" + reason))
				.header("Cache-Control", "no-store")
				.cookie(stateCookie("", true))
				.build();
	}

	private NewCookie stateCookie(String value, boolean clear) {
		return new NewCookie.Builder(STATE_COOKIE)
				.value(value)
				.path(STATE_PATH)
				.httpOnly(true)
				.secure(this.sessions.configuration().secure())
				// Lax: the cookie must come along on the cross-site navigation back from the identity provider.
				.sameSite(NewCookie.SameSite.LAX)
				.maxAge(clear ? 0 : (int) OidcLoginState.MAX_AGE.toSeconds())
				.build();
	}

	private static String cookie(List<String> headers) {
		String value = null;
		if (headers != null)
			for (String header : headers)
				for (String part : header.split(";")) {
					String[] pair = part.strip().split("=", 2);
					if (pair[0].equals(STATE_COOKIE) && pair.length == 2) {
						if (value != null)
							return null;
						value = pair[1];
					}
				}
		return value;
	}
}
