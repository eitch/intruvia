// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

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
	public void absentOidcElementDisablesOidc() throws Exception {
		assertNull(load(""));
	}

	@Test
	public void defaultsAndPublicClientConfigurationAreSupported() throws Exception {
		var config = load(oidc(""));
		assertEquals(java.net.URI.create("https://idp.example.org"), config.issuer());
		assertEquals("intruvia", config.clientId());
		assertNull(config.clientSecret());
		assertFalse(config.allowHttpLoopback());
		assertEquals("Single sign-on", config.displayName());
		assertEquals("groups", config.groupsClaim());
		assertEquals(Set.of(), config.viewerGroups());
		assertEquals(List.of("openid"), config.scopes());
		var convenience = new OidcConfiguration(java.net.URI.create("https://idp.example.org"), "intruvia", null,
				false, "Test IdP");
		assertEquals(List.of("openid"), convenience.scopes());
		var fullConstructor = new OidcConfiguration(java.net.URI.create("https://idp.example.org"), "intruvia", null,
				false, "Test IdP", "groups", java.util.Set.of(), java.util.Set.of(), java.util.Set.of());
		assertEquals(List.of("openid"), fullConstructor.scopes());
	}

	@Test
	public void parsesAllSettingsAndXmlEscapedAttributeValues() throws Exception {
		var config = load("<Oidc issuer=\"https://idp.example.org\" clientId=\"client&amp;one\" "
				+ "clientSecret=\"secret &amp; value\" allowHttpLoopback=\"true\" "
				+ "displayName=\"Example &amp; Test\" groupsClaim=\"member-groups\" "
				+ "viewerGroups=\"viewers, operators\" adminGroups=\"admins\" "
				+ "tokenOperatorGroups=\"token-operators\" scopes=\"profile groups\" />");
		assertEquals("client&one", config.clientId());
		assertEquals("secret & value", config.clientSecret());
		assertTrue(config.allowHttpLoopback());
		assertEquals("Example & Test", config.displayName());
		assertEquals("member-groups", config.groupsClaim());
		assertEquals(Set.of("viewers", "operators"), config.viewerGroups());
		assertEquals(Set.of("admins"), config.adminGroups());
		assertEquals(Set.of("token-operators"), config.tokenOperatorGroups());
		assertEquals(List.of("openid", "profile", "groups"), config.scopes());
		assertFalse(config.toString().contains("secret & value"));
	}

	@Test
	public void prependsOpenidAndPreservesConfiguredScopeOrder() throws Exception {
		assertEquals(List.of("openid", "profile", "groups"), load(oidc("scopes=\"profile groups\"")).scopes());
		assertEquals(List.of("openid", "profile", "groups"), load(oidc("scopes=\"openid profile groups\"")).scopes());
		assertEquals(List.of("openid", "roles,read"), load(oidc("scopes=\"roles,read\"")).scopes());
	}

	@Test
	public void rejectsInvalidScopeAndGroupSettings() {
		assertThrows(IllegalArgumentException.class, () -> load(oidc("scopes=\"openid profile profile\"")));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("scopes=\"openid bad\\\"scope\"")));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("scopes=\"openid bad\\\\scope\"")));
		assertThrows(IllegalArgumentException.class,
				() -> load(oidc("scopes=\"openid " + "s".repeat(257) + "\"")));
		assertThrows(IllegalArgumentException.class,
				() -> load(oidc("scopes=\"" + String.join(" ", java.util.stream.IntStream.range(0, 32)
						.mapToObj(index -> "scope" + index).toList()) + "\"")));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("viewerGroups=\"viewers,,admins\"")));
	}

	@Test
	public void rejectsMalformedDuplicateNestedAndUnknownOidcXml() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> load("<Oidc issuer=\"https://idp.example.org\" />"));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("unexpected=\"secret-value\"")));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("allowHttpLoopback=\"yes\"")));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("") + oidc("")));
		assertThrows(IllegalArgumentException.class, () -> load("<Container>" + oidc("") + "</Container>"));
		assertThrows(IllegalArgumentException.class, () -> load(oidc("").replace(" />", "><Extra/></Oidc>")));
		var error = assertThrows(IllegalArgumentException.class,
				() -> loadXml("<Privilege><Oidc clientSecret=\"secret-value\""));
		assertFalse(error.getMessage().contains("secret-value"));
		assertThrows(IllegalArgumentException.class,
				() -> loadXml("<!DOCTYPE Privilege [<!ENTITY x SYSTEM 'file:///etc/passwd'>]>"
						+ "<Privilege><Oidc issuer=\"https://idp.example.org\" clientId=\"&x;\"/></Privilege>"));
	}

	private static String oidc(String attributes) {
		return "<Oidc issuer=\"https://idp.example.org\" clientId=\"intruvia\" " + attributes + " />";
	}

	private OidcConfiguration load(String oidcElement) throws Exception {
		return loadXml("<Privilege>" + oidcElement + "<Container/>" + "</Privilege>");
	}

	private OidcConfiguration loadXml(String xml) throws Exception {
		Path path = this.temporary.getRoot().toPath().resolve("PrivilegeConfig.xml");
		Files.writeString(path, xml);
		return OidcConfiguration.load(path);
	}
}