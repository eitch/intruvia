// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import static org.junit.Assert.*;

import java.net.URI;
import java.util.Date;
import java.util.List;
import java.util.Set;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.openid.connect.sdk.claims.IDTokenClaimsSet;
import org.junit.Test;

public class OidcIdentityTest {
	private static final OidcConfiguration CONFIGURATION = new OidcConfiguration(URI.create("https://id.example.org"),
			"intruvia", "secret", List.of("openid"), "groups", Set.of("viewers"), Set.of("admins"), true, "SSO", true);

	@Test
	public void mapsGroupsToRoles() {
		assertEquals(Set.of(), OidcIdentity.roles(List.of(), CONFIGURATION));
		assertEquals(Set.of(), OidcIdentity.roles(List.of("other", "Viewers"), CONFIGURATION));
		assertEquals(OidcIdentity.VIEWER_ROLES, OidcIdentity.roles(List.of("viewers"), CONFIGURATION));
		assertEquals(OidcIdentity.ADMIN_ROLES, OidcIdentity.roles(List.of("admins"), CONFIGURATION));
		assertEquals(OidcIdentity.ADMIN_ROLES, OidcIdentity.roles(List.of("viewers", "admins"), CONFIGURATION));
	}

	@Test
	public void userIdIsStablePerIssuerAndSubject() {
		var alice = new OidcIdentity("https://a", "1", "alice", "Alice", "", Set.of("Viewer"));
		var renamed = new OidcIdentity("https://a", "1", "alice2", "Alice", "", Set.of("Viewer"));
		var otherIssuer = new OidcIdentity("https://b", "1", "alice", "Alice", "", Set.of("Viewer"));
		assertEquals(alice.userId(), renamed.userId());
		assertNotEquals(alice.userId(), otherIssuer.userId());
	}

	@Test
	public void rejectsIncompleteIdentities() {
		for (String username : new String[]{null, "", "a b", "x".repeat(129), "../admin"})
			assertThrows(String.valueOf(username), IllegalArgumentException.class,
					() -> new OidcIdentity("https://a", "1", username, "A", "", Set.of()));
		assertThrows(IllegalArgumentException.class, () -> new OidcIdentity("https://a", "", "a", "A", "", Set.of()));
		assertThrows(IllegalArgumentException.class, () -> new OidcIdentity("https://a", "1", "a", " ", "", Set.of()));
	}

	@Test
	public void readsVerifiedClaims() throws Exception {
		var identity = OidcResource.identity(claims(new JWTClaimsSet.Builder()
				.claim("preferred_username", "alice")
				.claim("given_name", "Alice")
				.claim("family_name", "Example")
				.claim("groups", List.of("viewers", 7, "admins"))), CONFIGURATION);
		assertEquals("https://id.example.org", identity.issuer());
		assertEquals("subject-1", identity.subject());
		assertEquals("alice", identity.username());
		assertEquals("Alice", identity.firstname());
		assertEquals("Example", identity.lastname());
		assertEquals(OidcIdentity.ADMIN_ROLES, identity.roles());

		var minimal = OidcResource.identity(claims(new JWTClaimsSet.Builder()
				.claim("preferred_username", "bob")
				.claim("groups", "viewers")), CONFIGURATION);
		assertEquals("bob", minimal.firstname());
		assertEquals("", minimal.lastname());
		assertEquals(OidcIdentity.VIEWER_ROLES, minimal.roles());

		assertThrows(IllegalArgumentException.class, () -> OidcResource.identity(claims(new JWTClaimsSet.Builder()
				.claim("groups", "viewers")), CONFIGURATION));
	}

	private static IDTokenClaimsSet claims(JWTClaimsSet.Builder builder) throws Exception {
		Date now = new Date();
		return new IDTokenClaimsSet(builder
				.issuer("https://id.example.org")
				.subject("subject-1")
				.audience("intruvia")
				.issueTime(now)
				.expirationTime(new Date(now.getTime() + 60000))
				.build());
	}
}
