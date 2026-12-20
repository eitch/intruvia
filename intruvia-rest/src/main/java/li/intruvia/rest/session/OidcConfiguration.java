// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Optional single-provider OIDC settings from {@code config/PrivilegeConfig.xml}. The callback URI is always derived
 * from the configured viewer origin, never from request headers. Enabling OIDC grants no roles by itself.
 */
public record OidcConfiguration(URI issuer, String clientId, String clientSecret, boolean allowHttpLoopback,
		String displayName, String groupsClaim, Set<String> viewerGroups, Set<String> adminGroups,
		Set<String> tokenOperatorGroups, List<String> scopes) {
	public static final String CALLBACK_PATH = "/api/v1/strolch/oidc/callback";
	private static final int MAX_SCOPE_COUNT = 32;
	private static final int MAX_SCOPE_LENGTH = 256;
	private static final List<String> DEFAULT_SCOPES = List.of("openid");
	private static final Set<String> REQUIRED = Set.of("issuer", "clientId");
	private static final Set<String> ALLOWED = Set.of("issuer", "clientId", "clientSecret", "allowHttpLoopback",
			"displayName", "groupsClaim", "viewerGroups", "adminGroups", "tokenOperatorGroups", "scopes");

	public OidcConfiguration(URI issuer, String clientId, String clientSecret, boolean allowHttpLoopback,
			String displayName) {
		this(issuer, clientId, clientSecret, allowHttpLoopback, displayName, "groups", Set.of(), Set.of(), Set.of(),
				DEFAULT_SCOPES);
	}

	public OidcConfiguration(URI issuer, String clientId, String clientSecret, boolean allowHttpLoopback,
			String displayName, String groupsClaim, Set<String> viewerGroups, Set<String> adminGroups,
			Set<String> tokenOperatorGroups) {
		this(issuer, clientId, clientSecret, allowHttpLoopback, displayName, groupsClaim, viewerGroups, adminGroups,
				tokenOperatorGroups, DEFAULT_SCOPES);
	}

	public OidcConfiguration {
		if (issuer == null || issuer.getHost() == null || issuer.getRawQuery() != null
				|| issuer.getRawFragment() != null || issuer.getRawUserInfo() != null)
			throw new IllegalArgumentException("OIDC issuer must be an absolute URI without credentials, query or fragment");
		if (clientId == null || clientId.isBlank() || clientId.length() > 256)
			throw new IllegalArgumentException("OIDC clientId is required");
		if (clientSecret != null && (clientSecret.isEmpty() || clientSecret.length() > 1024))
			throw new IllegalArgumentException("OIDC clientSecret must not be empty when present");
		if (displayName == null || displayName.isBlank())
			displayName = "Single sign-on";
		if (displayName.length() > 64 || !displayName.chars().allMatch(c -> c >= 0x20 && c != 0x7f))
			throw new IllegalArgumentException("OIDC displayName must be at most 64 printable characters");
		if (groupsClaim == null)
			groupsClaim = "groups";
		if (groupsClaim.isBlank() || groupsClaim.length() > 256 || groupsClaim
				.chars()
				.anyMatch(Character::isISOControl))
			throw new IllegalArgumentException("OIDC groupsClaim must be a non-empty claim name");
		viewerGroups = Set.copyOf(viewerGroups);
		adminGroups = Set.copyOf(adminGroups);
		tokenOperatorGroups = Set.copyOf(tokenOperatorGroups);
		validateGroups(viewerGroups);
		validateGroups(adminGroups);
		validateGroups(tokenOperatorGroups);
		scopes = normalizeScopes(scopes);
	}

	private static void validateGroups(Set<String> groups) {
		if (groups.stream().anyMatch(group -> group == null || group.isBlank() || group.length() > 256 || group
				.chars()
				.anyMatch(Character::isISOControl)))
			throw new IllegalArgumentException("OIDC group mappings must contain non-empty printable group names");
	}

	public URI redirectUri(ViewerConfiguration viewer) {
		if (viewer.origin() == null)
			throw new IllegalStateException("OIDC requires a configured viewer origin");
		return URI.create(viewer.origin() + CALLBACK_PATH);
	}

	/**
	 * Never include the client secret in diagnostics.
	 */
	@Override
	public String toString() {
		return "OidcConfiguration[issuer=" + this.issuer + ", clientId=" + this.clientId + ", clientSecret="
				+ (this.clientSecret == null ? "none" : "***") + ", allowHttpLoopback=" + this.allowHttpLoopback
				+ ", displayName=" + this.displayName + ", scopes=" + this.scopes + "]";
	}

	/**
	 * @return {@code null} when {@code PrivilegeConfig.xml} has no top-level {@code Oidc} element
	 */
	public static OidcConfiguration load(Path path) throws IOException {
		Document document = parsePrivilegeConfig(path);
		Element root = document.getDocumentElement();
		if (root == null || !root.getTagName().equals("Privilege"))
			throw invalidConfiguration();

		List<Element> directOidcElements = new ArrayList<>();
		for (Node child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
			if (child.getNodeType() == Node.ELEMENT_NODE && child.getNodeName().equals("Oidc"))
				directOidcElements.add((Element) child);
		}
		if (document.getElementsByTagName("Oidc").getLength() == 0)
			return null;
		if (directOidcElements.size() != 1 || document.getElementsByTagName("Oidc").getLength() != 1)
			throw invalidConfiguration();

		Element oidc = directOidcElements.getFirst();
		Set<String> names = new HashSet<>();
		var attributes = oidc.getAttributes();
		for (int index = 0; index < attributes.getLength(); index++)
			names.add(attributes.item(index).getNodeName());
		if (!names.containsAll(REQUIRED) || !ALLOWED.containsAll(names))
			throw new IllegalArgumentException(
					"PrivilegeConfig.xml Oidc requires issuer and clientId and allows only documented OIDC, scope and group-mapping attributes");
		for (Node child = oidc.getFirstChild(); child != null; child = child.getNextSibling()) {
			if (child.getNodeType() != Node.COMMENT_NODE
					&& (child.getNodeType() != Node.TEXT_NODE || !child.getNodeValue().isBlank()))
				throw invalidConfiguration();
		}

		String loopback = attribute(oidc, "allowHttpLoopback", "false").strip();
		if (!loopback.equals("true") && !loopback.equals("false"))
			throw new IllegalArgumentException("PrivilegeConfig.xml Oidc allowHttpLoopback must be true or false");
		URI issuer;
		try {
			issuer = URI.create(attribute(oidc, "issuer", null).strip());
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Invalid OIDC issuer");
		}
		String secret = attribute(oidc, "clientSecret", null);
		return new OidcConfiguration(issuer, attribute(oidc, "clientId", null).strip(),
				secret == null ? null : secret.strip(), Boolean.parseBoolean(loopback),
				attribute(oidc, "displayName", null), attribute(oidc, "groupsClaim", "groups").strip(),
				parseGroups(attribute(oidc, "viewerGroups", null)), parseGroups(attribute(oidc, "adminGroups", null)),
				parseGroups(attribute(oidc, "tokenOperatorGroups", null)),
				parseScopes(attribute(oidc, "scopes", null)));
	}

	private static Document parsePrivilegeConfig(Path path) throws IOException {
		try {
			var factory = DocumentBuilderFactory.newInstance();
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
			factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
			factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
			factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
			factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
			factory.setXIncludeAware(false);
			factory.setExpandEntityReferences(false);
			var builder = factory.newDocumentBuilder();
			builder.setErrorHandler(new DefaultHandler() {
				@Override
				public void error(SAXParseException exception) throws SAXException {
					throw exception;
				}

				@Override
				public void fatalError(SAXParseException exception) throws SAXException {
					throw exception;
				}
			});
			return builder.parse(path.toFile());
		} catch (ParserConfigurationException | SAXException | IllegalArgumentException e) {
			throw invalidConfiguration();
		}
	}

	private static String attribute(Element element, String name, String defaultValue) {
		return element.hasAttribute(name) ? element.getAttribute(name) : defaultValue;
	}

	private static IllegalArgumentException invalidConfiguration() {
		return new IllegalArgumentException("Invalid OIDC configuration in PrivilegeConfig.xml");
	}

	private static List<String> parseScopes(String value) {
		if (value == null || value.isBlank())
			return DEFAULT_SCOPES;
		if (value.length() > MAX_SCOPE_COUNT * (MAX_SCOPE_LENGTH + 1))
			throw new IllegalArgumentException("OIDC scopes exceed the supported size limit");
		return Arrays.asList(value.strip().split("\\s+"));
	}

	private static List<String> normalizeScopes(List<String> scopes) {
		if (scopes == null)
			throw new IllegalArgumentException("OIDC scopes must not be null");
		if (scopes.isEmpty())
			return DEFAULT_SCOPES;
		if (scopes.size() > MAX_SCOPE_COUNT)
			throw new IllegalArgumentException("OIDC scopes must contain at most " + MAX_SCOPE_COUNT + " values");
		List<String> normalized = new ArrayList<>(scopes.size() + 1);
		Set<String> seen = new HashSet<>();
		for (String scope : scopes) {
			if (scope == null || scope.isEmpty() || scope.length() > MAX_SCOPE_LENGTH)
				throw new IllegalArgumentException("OIDC scopes must contain non-empty values of at most "
						+ MAX_SCOPE_LENGTH + " characters");
			for (int i = 0; i < scope.length(); i++) {
				char character = scope.charAt(i);
				if (!(character == 0x21 || character >= 0x23 && character <= 0x5B
						|| character >= 0x5D && character <= 0x7E))
					throw new IllegalArgumentException("OIDC scope contains a character not allowed by RFC 6749");
			}
			if (!seen.add(scope))
				throw new IllegalArgumentException("OIDC scopes must not contain duplicates");
			normalized.add(scope);
		}
		if (!seen.contains("openid"))
			normalized.addFirst("openid");
		if (normalized.size() > MAX_SCOPE_COUNT)
			throw new IllegalArgumentException("OIDC scopes must contain at most " + MAX_SCOPE_COUNT + " values");
		return List.copyOf(normalized);
	}

	private static Set<String> parseGroups(String value) {
		if (value == null || value.isBlank())
			return Set.of();
		String[] groups = value.split(",", -1);
		Set<String> result = new java.util.LinkedHashSet<>();
		Arrays.stream(groups).map(String::strip).forEach(group -> {
			if (group.isEmpty())
				throw new IllegalArgumentException("OIDC group mapping contains an empty group name");
			result.add(group);
		});
		return Set.copyOf(result);
	}
}
