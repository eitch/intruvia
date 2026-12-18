// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Validate required files and privilege secrets before the framework opens components. No values in errors.
 */
final class RuntimeConfiguration {
	record PrivilegeRoleFile(Path path, boolean perElement) {
	}
	private RuntimeConfiguration() {
	}

	static void validateSessions(li.strolch.runtime.configuration.StrolchConfiguration configuration) {
		var sessions = configuration.getComponentConfiguration("SessionHandler");
		for (String key : new String[]{"session.ttl.minutes", "session.maxKeepAlive.minutes"}) {
			try {
				int minutes = Integer.parseInt(sessions.getAsMap().getOrDefault(key, "30"));
				if (minutes >= 1 && minutes <= 10080)
					continue;
			} catch (NumberFormatException e) {
				// Fixed setting name only, never the configured value.
			}
			throw new ConfigurationFailure("Invalid SessionHandler setting: " + key + " (1–10080 minutes required)");
		}
	}

	static void validate(Path runtime) {
		Path config = runtime.resolve("config");
		for (String name : new String[]{"StrolchConfiguration.xml", "PrivilegeConfig.xml"})
			if (!Files.isRegularFile(runtime.resolve("config").resolve(name)))
				throw new ConfigurationFailure("Missing required runtime config/" + name);
		try {
			var document = parsePrivilegeConfig(config.resolve("PrivilegeConfig.xml"));
			var parameters = document.getElementsByTagName("Parameter");
			for (String key : new String[]{"secretKey", "secretSalt"}) {
				String value = null;
				for (int index = 0; index < parameters.getLength(); index++) {
					var parameter = (org.w3c.dom.Element) parameters.item(index);
					if (key.equals(parameter.getAttribute("name"))) {
						if (value != null)
							throw new IllegalArgumentException();
						value = parameter.getAttribute("value");
					}
				}
				if (value == null || value.isBlank() || value.equals("CHANGE-ME"))
					throw new IllegalArgumentException();
			}
			Path roles = config.resolve("PrivilegeRoles.xml");
			Path users = config.resolve("PrivilegeUsers.xml");
			if (usesPerElementPersistence(document)) {
				Path model = config.resolve(parameter(document, "modelDir", "model")).normalize();
				if (!Files.isRegularFile(roles) && !hasXmlFiles(model.resolve("roles")))
					throw new ConfigurationFailure("Missing required runtime privilege roles");
				if (!Files.isRegularFile(users) && !hasXmlFiles(model.resolve("users")))
					throw new ConfigurationFailure("Missing required runtime privilege users");
			} else {
				if (!Files.isRegularFile(roles))
					throw new ConfigurationFailure("Missing required runtime config/PrivilegeRoles.xml");
				if (!Files.isRegularFile(users))
					throw new ConfigurationFailure("Missing required runtime config/PrivilegeUsers.xml");
			}
		} catch (ConfigurationFailure e) {
			throw e;
		} catch (IOException | org.xml.sax.SAXException | javax.xml.parsers.ParserConfigurationException |
		         IllegalArgumentException e) {
			throw new ConfigurationFailure("Invalid PrivilegeConfig.xml; configure secretKey and secretSalt");
		}
	}

	static Path privilegeUsersFile(Path runtime) {
		Path config = runtime.resolve("config");
		try {
			var document = parsePrivilegeConfig(config.resolve("PrivilegeConfig.xml"));
			if (!usesPerElementPersistence(document))
				return config.resolve("PrivilegeUsers.xml");
			Path monolithic = config.resolve("PrivilegeUsers.xml");
			if (Files.isRegularFile(monolithic))
				return monolithic;
			Path model = privilegeModelDirectory(runtime, document);
			return model.resolve("users/admin.xml");
		} catch (Exception e) {
			throw new ConfigurationFailure("Invalid PrivilegeConfig.xml; cannot locate the administrator record");
		}
	}

	static boolean usesPerElementPersistence(Path runtime) {
		try {
			return usesPerElementPersistence(parsePrivilegeConfig(runtime.resolve("config/PrivilegeConfig.xml")));
		} catch (Exception e) {
			throw new ConfigurationFailure("Invalid PrivilegeConfig.xml; cannot determine the privilege store");
		}
	}

	static Path privilegeModelDirectory(Path runtime) {
		try {
			return privilegeModelDirectory(runtime,
					parsePrivilegeConfig(runtime.resolve("config/PrivilegeConfig.xml")));
		} catch (Exception e) {
			throw new ConfigurationFailure("Invalid PrivilegeConfig.xml; cannot locate the privilege model");
		}
	}

	static Path privilegeStateDirectory(Path runtime) {
		try {
			var document = parsePrivilegeConfig(runtime.resolve("config/PrivilegeConfig.xml"));
			return runtime.resolve("config").resolve(parameter(document, "stateDir", "state")).normalize();
		} catch (Exception e) {
			throw new ConfigurationFailure("Invalid PrivilegeConfig.xml; cannot locate the privilege state");
		}
	}

	static PrivilegeRoleFile privilegeRoleFile(Path runtime) {
		Path config = runtime.resolve("config");
		Path monolithic = config.resolve("PrivilegeRoles.xml");
		try {
			var document = parsePrivilegeConfig(config.resolve("PrivilegeConfig.xml"));
			if (!usesPerElementPersistence(document))
				return new PrivilegeRoleFile(monolithic, false);
			if (Files.isRegularFile(monolithic))
				return new PrivilegeRoleFile(monolithic, false);
			Path model = config.resolve(parameter(document, "modelDir", "model")).normalize();
			return new PrivilegeRoleFile(model.resolve("roles/FirewallFeed.xml"), true);
		} catch (Exception e) {
			throw new ConfigurationFailure("Invalid PrivilegeConfig.xml; cannot locate privilege roles");
		}
	}

	private static Path privilegeModelDirectory(Path runtime, org.w3c.dom.Document document) {
		return runtime.resolve("config").resolve(parameter(document, "modelDir", "model")).normalize();
	}

	private static org.w3c.dom.Document parsePrivilegeConfig(Path file)
			throws IOException, org.xml.sax.SAXException, javax.xml.parsers.ParserConfigurationException {
		var factory = DocumentBuilderFactory.newInstance();
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
		var builder = factory.newDocumentBuilder();
		builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
		return builder.parse(file.toFile());
	}

	private static boolean usesPerElementPersistence(org.w3c.dom.Document document) {
		var handlers = document.getElementsByTagName("PersistenceHandler");
		return handlers.getLength() == 1
				&& ((org.w3c.dom.Element) handlers.item(0)).getAttribute("class")
						.equals("li.strolch.privilege.handler.PerElementXmlPersistenceHandler");
	}

	private static String parameter(org.w3c.dom.Document document, String name, String defaultValue) {
		var parameters = document.getElementsByTagName("Parameter");
		for (int index = 0; index < parameters.getLength(); index++) {
			var parameter = (org.w3c.dom.Element) parameters.item(index);
			if (name.equals(parameter.getAttribute("name")))
				return parameter.getAttribute("value");
		}
		return defaultValue;
	}

	private static boolean hasXmlFiles(Path directory) throws IOException {
		if (!Files.isDirectory(directory))
			return false;
		try (var files = Files.list(directory)) {
			return files.anyMatch(file -> Files.isRegularFile(file) && file.getFileName().toString().endsWith(".xml"));
		}
	}
}
