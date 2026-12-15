// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import static org.junit.Assert.*;

import java.time.Instant;

import org.junit.Test;

public class OidcLoginStateTest {
	private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

	@Test
	public void roundTripsSignedState() {
		var signer = new OidcLoginState.Signer();
		var state = OidcLoginState.create(NOW);
		String cookie = signer.encode(state);
		var decoded = signer.decode(cookie, state.state(), NOW.plusSeconds(30)).orElseThrow();
		assertEquals(state.state(), decoded.state());
		assertEquals(state.nonce(), decoded.nonce());
		assertEquals(state.verifier(), decoded.verifier());
		assertEquals(NOW, decoded.created());
		assertNotEquals(state.state(), OidcLoginState.create(NOW).state());
		assertTrue(state.verifier().length() >= 43);
	}

	@Test
	public void rejectsForeignTamperedExpiredOrMismatchedState() {
		var signer = new OidcLoginState.Signer();
		var state = OidcLoginState.create(NOW);
		String cookie = signer.encode(state);
		assertTrue(new OidcLoginState.Signer().decode(cookie, state.state(), NOW).isEmpty());
		assertTrue(signer.decode(cookie, "other", NOW).isEmpty());
		assertTrue(signer.decode(cookie, null, NOW).isEmpty());
		assertTrue(signer.decode(null, state.state(), NOW).isEmpty());
		assertTrue(signer.decode(cookie, state.state(), NOW.plus(OidcLoginState.MAX_AGE)).isEmpty());
		assertTrue(signer.decode(cookie, state.state(), NOW.minusSeconds(120)).isEmpty());
		String[] parts = cookie.split("\\.");
		String otherNonce = String.join(".", parts[0], "nonce", parts[2], parts[3], parts[4]);
		assertTrue(signer.decode(otherNonce, state.state(), NOW).isEmpty());
		String otherTime = String.join(".", parts[0], parts[1], parts[2], Long.toString(NOW.getEpochSecond() + 1),
				parts[4]);
		assertTrue(signer.decode(otherTime, state.state(), NOW).isEmpty());
		assertTrue(signer.decode(cookie + ".x", state.state(), NOW).isEmpty());
		assertTrue(signer.decode(cookie.substring(0, cookie.length() - 2), state.state(), NOW).isEmpty());
		assertTrue(signer.decode("x".repeat(513), state.state(), NOW).isEmpty());
	}
}
