// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class OidcConfigurationTest {
	@Rule
	public TemporaryFolder temporary = new TemporaryFolder();

	@Test
	public void callbackUsesTheStrolchFrameworkPrefix() {
		assertEquals("/api/v1/strolch/oidc/callback", OidcConfiguration.CALLBACK_PATH);
	}

	@Test
	public void preservesSupplementaryCharactersAtDisplayNameLimit() {
		String name = "a".repeat(127) + "😀";
		assertEquals(name, OidcResource.displayText("  " + name + "extra"));
	}

	@Test
	public void defaultsToOpenidWhenScopesAreMissingOrBlank() throws Exception {
		assertEquals(List.of("openid"), load("").scopes());
		assertEquals(List.of("openid"), load("scopes=   \n").scopes());
		var legacyConvenience = new OidcConfiguration(java.net.URI.create("https://idp.example.org"), "intruvia", null,
				false, "Test IdP");
		assertEquals(List.of("openid"), legacyConvenience.scopes());
		var legacyCanonical = new OidcConfiguration(java.net.URI.create("https://idp.example.org"), "intruvia", null,
				false, "Test IdP", "groups", java.util.Set.of(), java.util.Set.of(), java.util.Set.of());
		assertEquals(List.of("openid"), legacyCanonical.scopes());
	}

	@Test
	public void prependsOpenidAndPreservesConfiguredScopeOrder() throws Exception {
		assertEquals(List.of("openid", "profile", "groups"), load("scopes=profile groups\n").scopes());
		assertEquals(List.of("openid", "profile", "groups"), load("scopes=openid profile groups\n").scopes());
		assertEquals(List.of("openid", "roles,read"), load("scopes=roles,read\n").scopes());
	}

	@Test
	public void rejectsInvalidDuplicateAndUnknownScopeSettings() {
		assertThrows(IllegalArgumentException.class, () -> load("scopes=openid profile profile\n"));
		assertThrows(IllegalArgumentException.class, () -> load("scopes=openid bad\"scope\n"));
		assertThrows(IllegalArgumentException.class, () -> load("scopes=openid bad\\\\scope\n"));
		assertThrows(IllegalArgumentException.class, () -> load("scopes=openid bad\u0001scope\n"));
		assertThrows(IllegalArgumentException.class, () -> load("scopes=openid " + "s".repeat(257) + "\n"));
		assertThrows(IllegalArgumentException.class,
				() -> load("scopes=" + String.join(" ", java.util.stream.IntStream.range(0, 32)
						.mapToObj(index -> "scope" + index).toList()) + "\n"));
		assertThrows(IllegalArgumentException.class, () -> load("unrecognized=value\n"));
	}

	private OidcConfiguration load(String additionalProperties) throws Exception {
		Path path = this.temporary.getRoot().toPath().resolve("oidc.properties");
		Files.writeString(path, "issuer=https://idp.example.org\nclientId=intruvia\n" + additionalProperties);
		return OidcConfiguration.load(path);
	}
}