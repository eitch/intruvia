// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import static org.junit.Assert.*;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class OidcConfigurationTest {
	private static final String VALID = """
			issuer=https://id.example.org
			clientId=intruvia
			clientSecretFile=secret
			viewerGroups=viewers, readers
			adminGroups=admins
			""";

	@Rule
	public TemporaryFolder temporary = new TemporaryFolder();

	private Path write(String properties) throws Exception {
		Path path = this.temporary.getRoot().toPath().resolve("oidc.properties");
		Files.writeString(path, properties);
		Files.writeString(path.resolveSibling("secret"), "client-secret-value\n");
		return path;
	}

	@Test
	public void missingFileDisablesOidc() throws Exception {
		assertNull(OidcConfiguration.load(this.temporary.getRoot().toPath().resolve("oidc.properties")));
	}

	@Test
	public void loadsDefaultsAndSecretFile() throws Exception {
		var configuration = OidcConfiguration.load(write(VALID));
		assertEquals(URI.create("https://id.example.org"), configuration.issuer());
		assertEquals("intruvia", configuration.clientId());
		assertEquals("client-secret-value", configuration.clientSecret());
		assertEquals(List.of("openid", "profile", "email", "groups"), configuration.scopes());
		assertEquals("groups", configuration.groupsClaim());
		assertEquals(Set.of("viewers", "readers"), configuration.viewerGroups());
		assertEquals(Set.of("admins"), configuration.adminGroups());
		assertTrue(configuration.localLogin());
		assertTrue(configuration.rpLogout());
		assertEquals("Single sign-on", configuration.label());
		assertEquals(URI.create("https://intruvia.example.org/api/v1/session/oidc/callback"),
				configuration.redirectUri("https://intruvia.example.org"));
		assertFalse(configuration.toString().contains("client-secret-value"));
	}

	@Test
	public void loadsOptionalKeys() throws Exception {
		var configuration = OidcConfiguration.load(write(VALID + """
				scopes=openid groups
				groupsClaim=roles
				label=Pocket ID
				localLogin=false
				rpLogout=false
				"""));
		assertEquals(List.of("openid", "groups"), configuration.scopes());
		assertEquals("roles", configuration.groupsClaim());
		assertEquals("Pocket ID", configuration.label());
		assertFalse(configuration.localLogin());
		assertFalse(configuration.rpLogout());
	}

	@Test
	public void acceptsPlainHttpOnlyOnLoopback() throws Exception {
		for (String issuer : List.of("http://localhost:8080", "http://127.0.0.1:1234/realm", "http://[::1]:80"))
			assertNotNull(issuer, OidcConfiguration.load(write(VALID.replace("https://id.example.org", issuer))));
		for (String issuer : List.of("http://id.example.org", "ftp://id.example.org", "https://user@id.example.org",
				"https://id.example.org?x=1", "https://id.example.org#f", "id.example.org", "https://"))
			assertThrows(issuer, IllegalArgumentException.class,
					() -> OidcConfiguration.load(write(VALID.replace("https://id.example.org", issuer))));
	}

	@Test
	public void rejectsInvalidFiles() throws Exception {
		for (String invalid : List.of("", VALID + "unknown=1\n", VALID.replace("clientId=intruvia\n", ""),
				VALID.replace("clientSecretFile=secret\n", ""), VALID + "scopes=profile email\n",
				VALID + "groupsClaim=bad claim\n", VALID + "localLogin=yes\n", VALID + "rpLogout=\n",
				VALID.replace("viewerGroups=viewers, readers\nadminGroups=admins\n", "viewerGroups= , \n"),
				VALID + "label=\n", VALID + "label=" + "x".repeat(65) + "\n"))
			assertThrows(invalid, IllegalArgumentException.class, () -> OidcConfiguration.load(write(invalid)));
		Path path = write(VALID);
		Files.writeString(path.resolveSibling("secret"), " \n");
		assertThrows(IllegalArgumentException.class, () -> OidcConfiguration.load(path));
		Files.delete(path.resolveSibling("secret"));
		assertThrows(java.io.IOException.class, () -> OidcConfiguration.load(path));
	}
}
