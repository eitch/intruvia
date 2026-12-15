// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.oauth2.sdk.AuthorizationCode;
import com.nimbusds.oauth2.sdk.AuthorizationCodeGrant;
import com.nimbusds.oauth2.sdk.GeneralException;
import com.nimbusds.oauth2.sdk.ParseException;
import com.nimbusds.oauth2.sdk.ResponseType;
import com.nimbusds.oauth2.sdk.Scope;
import com.nimbusds.oauth2.sdk.TokenRequest;
import com.nimbusds.oauth2.sdk.auth.ClientSecretBasic;
import com.nimbusds.oauth2.sdk.auth.Secret;
import com.nimbusds.oauth2.sdk.http.HTTPRequest;
import com.nimbusds.oauth2.sdk.id.ClientID;
import com.nimbusds.oauth2.sdk.id.Issuer;
import com.nimbusds.oauth2.sdk.id.State;
import com.nimbusds.oauth2.sdk.pkce.CodeChallengeMethod;
import com.nimbusds.oauth2.sdk.pkce.CodeVerifier;
import com.nimbusds.openid.connect.sdk.AuthenticationRequest;
import com.nimbusds.openid.connect.sdk.Nonce;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponse;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponseParser;
import com.nimbusds.openid.connect.sdk.claims.IDTokenClaimsSet;
import com.nimbusds.openid.connect.sdk.op.OIDCProviderMetadata;
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The OpenID Connect protocol part: discovery, the authorization request (code flow with PKCE S256), the token request
 * and ID token validation. Provider metadata is discovered on first use and kept for the process lifetime.
 */
public final class OidcProvider {
	private static final Logger logger = LoggerFactory.getLogger(OidcProvider.class);
	private static final int TIMEOUT_MILLIS = 5000;
	private final OidcConfiguration configuration;
	private final URI redirectUri;
	private volatile Discovered discovered;

	private record Discovered(OIDCProviderMetadata metadata, IDTokenValidator validator) {
	}

	/**
	 * Thrown when the provider is unreachable or answers in a way that does not allow a sign-in.
	 */
	public static final class OidcFailure extends Exception {
		private final boolean denied;

		OidcFailure(String message, boolean denied, Throwable cause) {
			super(message, cause);
			this.denied = denied;
		}

		/**
		 * @return true if the user or token was refused, false if the provider failed
		 */
		public boolean denied() {
			return this.denied;
		}
	}

	public OidcProvider(OidcConfiguration configuration, String origin) {
		this.configuration = configuration;
		this.redirectUri = configuration.redirectUri(origin);
	}

	public OidcConfiguration configuration() {
		return this.configuration;
	}

	private Discovered discovered() throws OidcFailure {
		Discovered current = this.discovered;
		if (current != null)
			return current;
		synchronized (this) {
			if (this.discovered != null)
				return this.discovered;
			try {
				Issuer issuer = new Issuer(this.configuration.issuer());
				OIDCProviderMetadata metadata = OIDCProviderMetadata.resolve(issuer, TIMEOUT_MILLIS, TIMEOUT_MILLIS);
				List<JWSAlgorithm> algorithms = metadata.getIDTokenJWSAlgs();
				if (algorithms == null || algorithms.isEmpty())
					algorithms = List.of(JWSAlgorithm.RS256);
				// Symmetric (HS*) ID token signatures would use the client secret as key; accept asymmetric only.
				var asymmetric = new HashSet<>(algorithms);
				asymmetric.removeIf(algorithm -> JWSAlgorithm.Family.HMAC_SHA.contains(algorithm));
				if (asymmetric.isEmpty())
					throw new OidcFailure("OIDC provider offers no asymmetric ID token algorithm", false, null);
				var keys = JWKSourceBuilder.<SecurityContext>create(metadata.getJWKSetURI().toURL()).build();
				var validator = new IDTokenValidator(issuer, new ClientID(this.configuration.clientId()),
						new JWSVerificationKeySelector<>(asymmetric, keys), null);
				validator.setMaxClockSkew(60);
				this.discovered = new Discovered(metadata, validator);
				return this.discovered;
			} catch (GeneralException | IOException e) {
				logger.warn("OIDC discovery for {} failed: {}", this.configuration.issuer(), e.getMessage());
				throw new OidcFailure("OIDC provider discovery failed", false, e);
			}
		}
	}

	/**
	 * @return the URI to send the browser to
	 */
	public URI authorizationUri(OidcLoginState state) throws OidcFailure {
		return new AuthenticationRequest.Builder(ResponseType.CODE, new Scope(this.configuration.scopes().toArray(
				String[]::new)), new ClientID(this.configuration.clientId()), this.redirectUri)
				.endpointURI(discovered().metadata().getAuthorizationEndpointURI())
				.state(new State(state.state()))
				.nonce(new Nonce(state.nonce()))
				.codeChallenge(new CodeVerifier(state.verifier()), CodeChallengeMethod.S256)
				.build()
				.toURI();
	}

	/**
	 * Checks the {@code iss} parameter of the authorization response (RFC 9207) against mix-up attacks: when present it
	 * must name the configured issuer, and a provider that advertises
	 * {@code authorization_response_iss_parameter_supported} must send it.
	 */
	public boolean acceptsResponseIssuer(String iss) throws OidcFailure {
		OIDCProviderMetadata metadata = discovered().metadata();
		if (iss == null)
			return !metadata.supportsAuthorizationResponseIssuerParam();
		return iss.equals(metadata.getIssuer().getValue());
	}

	/**
	 * Exchanges the code and validates the ID token (signature via JWKS, issuer, audience, expiry, nonce).
	 */
	public IDTokenClaimsSet exchange(String code, OidcLoginState state) throws OidcFailure {
		Discovered provider = discovered();
		OIDCTokenResponse tokens;
		try {
			var grant = new AuthorizationCodeGrant(new AuthorizationCode(code), this.redirectUri,
					new CodeVerifier(state.verifier()));
			var auth = new ClientSecretBasic(new ClientID(this.configuration.clientId()),
					new Secret(this.configuration.clientSecret()));
			HTTPRequest request = new TokenRequest(provider.metadata().getTokenEndpointURI(), auth, grant).toHTTPRequest();
			request.setConnectTimeout(TIMEOUT_MILLIS);
			request.setReadTimeout(TIMEOUT_MILLIS);
			var response = OIDCTokenResponseParser.parse(request.send());
			if (!response.indicatesSuccess()) {
				logger.warn("OIDC token request refused: {}", response.toErrorResponse().getErrorObject().getCode());
				throw new OidcFailure("OIDC token request refused", true, null);
			}
			tokens = (OIDCTokenResponse) response.toSuccessResponse();
		} catch (ParseException | IOException e) {
			throw new OidcFailure("OIDC token request failed", false, e);
		}
		try {
			return provider.validator().validate(tokens.getOIDCTokens().getIDToken(), new Nonce(state.nonce()));
		} catch (BadJOSEException | JOSEException e) {
			logger.warn("OIDC ID token rejected: {}", e.getMessage());
			throw new OidcFailure("OIDC ID token rejected", true, e);
		}
	}

	/**
	 * @return the RP-initiated logout URI, if enabled and the provider has an end session endpoint
	 */
	public Optional<URI> endSessionUri(String origin) {
		if (!this.configuration.rpLogout())
			return Optional.empty();
		try {
			URI endpoint = discovered().metadata().getEndSessionEndpointURI();
			if (endpoint == null)
				return Optional.empty();
			String separator = endpoint.getRawQuery() == null ? "?" : "&";
			return Optional.of(URI.create(endpoint + separator + "client_id=" + encode(this.configuration.clientId())
					+ "&post_logout_redirect_uri=" + encode(origin + "/")));
		} catch (OidcFailure e) {
			return Optional.empty();
		}
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}
}
