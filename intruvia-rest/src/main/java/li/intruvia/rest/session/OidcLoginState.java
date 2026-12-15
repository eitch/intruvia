// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * State, nonce and PKCE verifier of one pending sign-in. They travel in a short-lived cookie that is signed with a key
 * held only in memory, so a restart invalidates pending sign-ins and nothing is stored on the server.
 */
public record OidcLoginState(String state, String nonce, String verifier, Instant created) {
	public static final Duration MAX_AGE = Duration.ofMinutes(10);
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

	public static OidcLoginState create(Instant now) {
		return new OidcLoginState(random(), random(), random(), now);
	}

	private static String random() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return ENCODER.encodeToString(bytes);
	}

	/**
	 * Signs pending sign-in states with a per-process random key.
	 */
	public static final class Signer {
		private final SecretKeySpec key;

		public Signer() {
			byte[] bytes = new byte[32];
			RANDOM.nextBytes(bytes);
			this.key = new SecretKeySpec(bytes, "HmacSHA256");
		}

		public String encode(OidcLoginState state) {
			String payload = String.join(".", state.state(), state.nonce(), state.verifier(),
					Long.toString(state.created().getEpochSecond()));
			return payload + "." + mac(payload);
		}

		/**
		 * @return the state if the cookie is authentic, not expired and its state matches the returned one
		 */
		public Optional<OidcLoginState> decode(String cookie, String returnedState, Instant now) {
			if (cookie == null || returnedState == null || cookie.length() > 512)
				return Optional.empty();
			String[] parts = cookie.split("\\.", -1);
			if (parts.length != 5)
				return Optional.empty();
			String payload = String.join(".", parts[0], parts[1], parts[2], parts[3]);
			if (!MessageDigest.isEqual(mac(payload).getBytes(StandardCharsets.US_ASCII),
					parts[4].getBytes(StandardCharsets.US_ASCII)))
				return Optional.empty();
			Instant created;
			try {
				created = Instant.ofEpochSecond(Long.parseLong(parts[3]));
			} catch (NumberFormatException e) {
				return Optional.empty();
			}
			if (created.isAfter(now.plusSeconds(60)) || !now.isBefore(created.plus(MAX_AGE)))
				return Optional.empty();
			if (!MessageDigest.isEqual(parts[0].getBytes(StandardCharsets.US_ASCII),
					returnedState.getBytes(StandardCharsets.US_ASCII)))
				return Optional.empty();
			return Optional.of(new OidcLoginState(parts[0], parts[1], parts[2], created));
		}

		private String mac(String payload) {
			try {
				Mac mac = Mac.getInstance("HmacSHA256");
				mac.init(this.key);
				return ENCODER.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.US_ASCII)));
			} catch (GeneralSecurityException e) {
				throw new IllegalStateException("HmacSHA256 is not available", e);
			}
		}
	}
}
