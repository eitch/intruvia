// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import li.strolch.oidc.OidcException;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class OidcDiscoveryFailureTest {
	@Test
	public void mapsKnownFrameworkDiscoveryMessagesToSafeReasons() {
		assertReason("OIDC discovery issuer did not match the configured issuer", "issuer_mismatch");
		assertReason("OIDC authorization endpoint must use HTTPS", "authorization_endpoint_https_required");
		assertReason("OIDC token endpoint must use HTTPS", "token_endpoint_https_required");
		assertReason("OIDC JWKS endpoint must use HTTPS", "jwks_endpoint_https_required");
		assertReason("OIDC provider does not advertise the authorization-code response type",
				"authorization_code_unsupported");
		assertReason("OIDC provider does not advertise PKCE S256 support", "pkce_s256_unsupported");
		assertReason("OIDC provider does not support the configured client authentication method",
				"client_auth_method_unsupported");
		assertReason("OIDC provider has no configured ID-token signing algorithm", "signing_algorithm_unsupported");
		assertReason("OIDC metadata endpoint returned an unexpected status", "metadata_http_status");
		assertReason("OIDC metadata response exceeded the size limit", "metadata_too_large");
		assertReason("OIDC metadata request was interrupted", "metadata_interrupted");
		assertReason("OIDC metadata request failed", "metadata_request_failed");
		assertReason("Unable to retrieve valid OIDC discovery metadata", "metadata_invalid");
	}

	@Test
	public void unknownMessagesAndSecretsNeverBecomeDiagnosticReasons() {
		assertEquals("unknown", OidcResource.discoveryFailureReason(
				new OidcException("provider response included secret=do-not-log")));
		assertEquals("unknown", OidcResource.discoveryFailureReason(new OidcException(null)));
		assertEquals("unknown", OidcResource.discoveryFailureReason(
				new IllegalArgumentException("secret=do-not-log")));
		assertEquals("unknown", OidcResource.discoveryFailureReason(null));
	}

	private static void assertReason(String frameworkMessage, String expected) {
		assertEquals(expected, OidcResource.discoveryFailureReason(new OidcException(frameworkMessage)));
	}
}