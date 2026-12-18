// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

import org.xml.sax.InputSource;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

final class FirewallFeedRoleProvisioner {
	private static final Logger logger = LoggerFactory.getLogger(FirewallFeedRoleProvisioner.class);
	private static final String ROLE_NAME = "FirewallFeed";
	private static final String PRIVILEGE = "firewall-feed:read";

	private FirewallFeedRoleProvisioner() {
	}

	static void ensure(Path rolesPath) {
		ensure(rolesPath, false);
	}

	static void ensure(Path rolesPath, boolean perElement) {
		Path rolesFile;
		String xml;
		try {
			if (perElement && !Files.exists(rolesPath)) {
				createPerElementRole(rolesPath);
				return;
			}
			rolesFile = rolesPath.toRealPath();
			xml = Files.readString(rolesFile, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read runtime PrivilegeRoles.xml safely.", e);
		}

		Document document = parse(xml);
		Element root = document.getDocumentElement();
		if (root == null || !root.getTagName().equals("Roles"))
			throw incompatible("expected a Roles document root");
		if (perElement && (childElements(root).size() != 1 || !childElements(root).getFirst()
				.getAttribute("name")
				.equals(ROLE_NAME)))
			throw incompatible("the per-element FirewallFeed file must contain only the FirewallFeed role");

		List<Element> matchingRoles = childElements(root).stream()
				.filter(element -> element.getTagName().equals("Role"))
				.filter(element -> element.getAttribute("name").equals(ROLE_NAME))
				.toList();
		if (matchingRoles.size() > 1)
			throw incompatible("the FirewallFeed role is defined more than once");
		if (!matchingRoles.isEmpty()) {
			if (!isExpectedRole(matchingRoles.getFirst()))
				throw incompatible("the FirewallFeed role must grant only firewall-feed:read");
			return;
		}

		String rootClose = "</" + root.getTagName() + ">";
		int insertion = xml.lastIndexOf(rootClose);
		if (insertion < 0 || xml.indexOf(rootClose) != insertion)
			throw incompatible("cannot locate the Roles closing element safely");

		String newline = xml.contains("\r\n") ? "\r\n" : "\n";
		String prefix = xml.substring(0, insertion);
		if (!prefix.endsWith("\n") && !prefix.endsWith("\r"))
			prefix += newline;
		String updated = prefix + expectedRole(newline) + xml.substring(insertion);
		writeAtomically(rolesFile, updated);
		logger.info("Added the required FirewallFeed privilege role to runtime configuration.");
	}

	private static void createPerElementRole(Path rolesFile) {
		Path parent = rolesFile.getParent();
		Path temporary = null;
		try {
			Files.createDirectories(parent);
			temporary = Files.createTempFile(parent, ".FirewallFeed-", ".tmp");
			String xml = "<Roles>\n" + expectedRole("\n") + "</Roles>\n";
			Files.writeString(temporary, xml, StandardCharsets.UTF_8, StandardOpenOption.WRITE,
					StandardOpenOption.TRUNCATE_EXISTING);
			try (var channel = java.nio.channels.FileChannel.open(temporary, StandardOpenOption.WRITE)) {
				channel.force(true);
			}
			Files.move(temporary, rolesFile, StandardCopyOption.ATOMIC_MOVE);
			temporary = null;
			try (var channel = java.nio.channels.FileChannel.open(parent, StandardOpenOption.READ)) {
				channel.force(true);
			}
		} catch (IOException e) {
			throw new IllegalStateException("Cannot create the required per-element FirewallFeed role safely.", e);
		} finally {
			if (temporary != null) {
				try {
					Files.deleteIfExists(temporary);
				} catch (IOException ignored) {
				}
			}
		}
	}

	private static Document parse(String xml) {
		try {
			var factory = DocumentBuilderFactory.newInstance();
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
			factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
			factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
			factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
			factory.setXIncludeAware(false);
			factory.setExpandEntityReferences(false);
			return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
		} catch (Exception e) {
			throw new IllegalStateException("Cannot safely inspect runtime PrivilegeRoles.xml.", e);
		}
	}

	private static boolean isExpectedRole(Element role) {
		if (role.getAttributes().getLength() != 1 || !onlyWhitespaceText(role))
			return false;
		List<Element> privileges = childElements(role);
		if (privileges.size() != 1)
			return false;
		Element privilege = privileges.getFirst();
		if (!privilege.getTagName().equals("Privilege") || privilege.getAttributes().getLength() != 2 ||
				!privilege.getAttribute("name").equals(PRIVILEGE) ||
				!privilege.getAttribute("policy").equals("DefaultPrivilege") || !onlyWhitespaceText(privilege))
			return false;
		List<Element> grants = childElements(privilege);
		return grants.size() == 1 && grants.getFirst().getTagName().equals("Allow") &&
				grants.getFirst().getAttributes().getLength() == 0 && childElements(grants.getFirst()).isEmpty() &&
				grants.getFirst().getTextContent().strip().equals(PRIVILEGE);
	}

	private static boolean onlyWhitespaceText(Element element) {
		for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
			if ((child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) &&
					!child.getNodeValue().isBlank())
				return false;
		}
		return true;
	}

	private static List<Element> childElements(Element element) {
		List<Element> children = new ArrayList<>();
		for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
			if (child instanceof Element childElement)
				children.add(childElement);
		}
		return children;
	}

	private static String expectedRole(String newline) {
		return "    <Role name=\"FirewallFeed\">" + newline +
				"        <Privilege name=\"firewall-feed:read\" policy=\"DefaultPrivilege\">" + newline +
				"            <Allow>firewall-feed:read</Allow>" + newline +
				"        </Privilege>" + newline +
				"    </Role>" + newline;
	}

	private static void writeAtomically(Path rolesFile, String updated) {
		Path temporary = null;
		try {
			temporary = Files.createTempFile(rolesFile.getParent(), ".PrivilegeRoles-", ".tmp");
			Files.copy(rolesFile, temporary, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
			Files.writeString(temporary, updated, StandardCharsets.UTF_8, StandardOpenOption.WRITE,
					StandardOpenOption.TRUNCATE_EXISTING);
			try {
				Files.move(temporary, rolesFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, rolesFile, StandardCopyOption.REPLACE_EXISTING);
			}
			temporary = null;
		} catch (IOException e) {
			throw new IllegalStateException("Cannot add the required FirewallFeed role to runtime configuration.", e);
		} finally {
			if (temporary != null) {
				try {
					Files.deleteIfExists(temporary);
				} catch (IOException ignored) {
				}
			}
		}
	}

	private static IllegalStateException incompatible(String reason) {
		return new IllegalStateException("Runtime PrivilegeRoles.xml is incompatible: " + reason + ".");
	}
}