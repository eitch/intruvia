// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import li.strolch.oidc.OidcException;
import org.junit.Test;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.security.cert.CertificateException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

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

	@Test
	public void httpStatusIsAvailableWithoutChangingTheSafeReasonOrDiagnostic() {
		var failure = new OidcException("OIDC metadata endpoint returned an unexpected status", null, 403);
		assertEquals(403, failure.httpStatus().orElseThrow());
		assertEquals("metadata_http_status", OidcResource.discoveryFailureReason(failure));
		assertEquals("unknown", OidcResource.discoveryFailureDiagnostic(failure));
		assertFalse(new OidcException("OIDC metadata endpoint returned an unexpected status").httpStatus().isPresent());
	}

	@Test
	public void classifiesNestedNetworkCausesWithoutReturningTheirMessages() {
		assertDiagnostic(failureWith(new UnknownHostException("private-provider-host")), "dns_failure");
		assertDiagnostic(failureWith(new UnresolvedAddressException()), "dns_failure");

		var handshake = new SSLHandshakeException("private-certificate-details");
		handshake.initCause(new CertificateException("private-certificate"));
		assertDiagnostic(failureWith(handshake), "tls_certificate_failure");
		assertDiagnostic(failureWith(new SSLPeerUnverifiedException("private-peer-details")),
				"tls_certificate_failure");
		assertDiagnostic(failureWith(new SSLException("private-tls-details")), "tls_failure");
		assertDiagnostic(failureWith(new HttpConnectTimeoutException("private-connect-timeout")), "connect_timeout");
		assertDiagnostic(failureWith(new HttpTimeoutException("private-request-timeout")), "request_timeout");
		assertDiagnostic(failureWith(new SocketTimeoutException("private-socket-timeout")), "request_timeout");
		assertDiagnostic(failureWith(new ConnectException("private-connection-details")), "connection_failed");
		assertDiagnostic(failureWith(new IOException("private-io-details")), "io_failure");
		assertDiagnostic(new OidcException("metadata request failed", new IllegalArgumentException("secret")),
				"unknown");
		assertDiagnostic(null, "unknown");

		var wrappedConnection = new ConnectException("private-connection-details");
		wrappedConnection.initCause(new UnknownHostException("private-provider-host"));
		assertDiagnostic(new OidcException("metadata request failed", wrappedConnection), "dns_failure");

		Throwable deepCause = new IOException("private-deep-io-details");
		for (int depth = 0; depth < 20; depth++)
			deepCause = new IllegalStateException("private-wrapper", deepCause);
		assertDiagnostic(new OidcException("metadata request failed", deepCause), "unknown");

		var cycleStart = new IllegalStateException("private-cycle-start");
		var cycleEnd = new IllegalArgumentException("private-cycle-end");
		cycleStart.initCause(cycleEnd);
		cycleEnd.initCause(cycleStart);
		assertDiagnostic(new OidcException("metadata request failed", cycleStart), "unknown");
	}

	private static void assertReason(String frameworkMessage, String expected) {
		assertEquals(expected, OidcResource.discoveryFailureReason(new OidcException(frameworkMessage)));
	}

	private static OidcException failureWith(Throwable cause) {
		return new OidcException("OIDC metadata request failed", new IOException("sensitive wrapper", cause));
	}

	private static void assertDiagnostic(Throwable failure, String expected) {
		assertEquals(expected, OidcResource.discoveryFailureDiagnostic(failure));
	}
}