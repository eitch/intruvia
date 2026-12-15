// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Optional OpenID Connect sign-in for viewer sessions, loaded from {@code oidc.properties}. The redirect URI is derived
 * from the viewer origin and is never configured separately.
 */
public record OidcConfiguration(URI issuer, String clientId, String clientSecret, List<String> scopes,
		String groupsClaim, Set<String> viewerGroups, Set<String> adminGroups, boolean localLogin, String label,
		boolean rpLogout) {

	public static final String CALLBACK_PATH = "/api/v1/session/oidc/callback";
	private static final Set<String> REQUIRED = Set.of("issuer", "clientId", "clientSecretFile");
	private static final Set<String> KEYS = Set.of("issuer", "clientId", "clientSecretFile", "scopes", "groupsClaim",
			"viewerGroups", "adminGroups", "localLogin", "label", "rpLogout");

	public OidcConfiguration {
		if (issuer == null || !"https".equals(issuer.getScheme()) && !isLoopback(issuer) || issuer.getHost() == null
				|| issuer.getRawUserInfo() != null || issuer.getRawQuery() != null || issuer.getRawFragment() != null)
			throw new IllegalArgumentException("OIDC issuer must be an HTTPS URL without credentials, query or fragment");
		if (clientId == null || clientId.isBlank() || clientId.length() > 256)
			throw new IllegalArgumentException("OIDC clientId is required");
		if (clientSecret == null || clientSecret.isBlank())
			throw new IllegalArgumentException("OIDC client secret file must not be empty");
		if (scopes == null || !scopes.contains("openid"))
			throw new IllegalArgumentException("OIDC scopes must include openid");
		if (groupsClaim == null || !groupsClaim.matches("[A-Za-z0-9_:.-]{1,64}"))
			throw new IllegalArgumentException("OIDC groupsClaim is invalid");
		viewerGroups = Set.copyOf(viewerGroups);
		adminGroups = Set.copyOf(adminGroups);
		if (viewerGroups.isEmpty() && adminGroups.isEmpty())
			throw new IllegalArgumentException("OIDC needs at least one of viewerGroups or adminGroups");
		if (label == null || label.isBlank() || label.length() > 64)
			throw new IllegalArgumentException("OIDC label must be 1 to 64 characters");
		scopes = List.copyOf(scopes);
	}

	/**
	 * Plain HTTP issuers are accepted only on loopback addresses, for development and tests.
	 */
	private static boolean isLoopback(URI uri) {
		return "http".equals(uri.getScheme()) && Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost());
	}

	public URI redirectUri(String origin) {
		return URI.create(origin + CALLBACK_PATH);
	}

	/**
	 * @return the configuration, or {@code null} if {@code oidc.properties} does not exist (OIDC disabled)
	 */
	public static OidcConfiguration load(Path path) throws IOException {
		if (!Files.exists(path))
			return null;
		Properties properties = new Properties();
		try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			properties.load(reader);
		}
		Set<String> names = properties.stringPropertyNames();
		if (!KEYS.containsAll(names) || !names.containsAll(REQUIRED))
			throw new IllegalArgumentException("oidc.properties requires issuer, clientId and clientSecretFile and "
					+ "accepts only " + String.join(", ", KEYS.stream().sorted().toList()));
		Path secretFile = path.resolveSibling(properties.getProperty("clientSecretFile"));
		String secret = Files.readString(secretFile, StandardCharsets.UTF_8).strip();
		URI issuer;
		try {
			issuer = URI.create(properties.getProperty("issuer"));
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Invalid OIDC issuer");
		}
		return new OidcConfiguration(issuer, properties.getProperty("clientId"), secret,
				List.of(properties.getProperty("scopes", "openid profile email groups").split("\\s+")),
				properties.getProperty("groupsClaim", "groups"), list(properties.getProperty("viewerGroups", "")),
				list(properties.getProperty("adminGroups", "")), bool(properties, "localLogin", true),
				properties.getProperty("label", "Single sign-on"), bool(properties, "rpLogout", true));
	}

	private static Set<String> list(String value) {
		return Arrays
				.stream(value.split(","))
				.map(String::strip)
				.filter(group -> !group.isEmpty())
				.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private static boolean bool(Properties properties, String key, boolean fallback) {
		String value = properties.getProperty(key);
		if (value == null)
			return fallback;
		return switch (value.strip()) {
			case "true" -> true;
			case "false" -> false;
			default -> throw new IllegalArgumentException("OIDC " + key + " must be true or false");
		};
	}

	@Override
	public String toString() {
		// Never print the client secret.
		return "OidcConfiguration[issuer=" + this.issuer + ", clientId=" + this.clientId + "]";
	}
}
