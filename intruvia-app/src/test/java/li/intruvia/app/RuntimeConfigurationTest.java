// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class RuntimeConfigurationTest {
	@Test
	public void requiredFilesMalformedXmlAndDoctypeFailWithoutEchoingValues() throws Exception {
		Path runtime = Files.createTempDirectory(Path.of("target"), "config-validation-");
		Path config = Files.createDirectories(runtime.resolve("config"));
		assertTrue(assertThrows(IllegalArgumentException.class, () -> RuntimeConfiguration.validate(runtime))
				.getMessage()
				.contains("StrolchConfiguration.xml"));
		for (String file : new String[]{"StrolchConfiguration.xml", "PrivilegeRoles.xml", "PrivilegeUsers.xml"})
			Files.writeString(config.resolve(file), "<test/>");
		for (String content : new String[]{"<malformed secret-CANARY",
				"<!DOCTYPE x SYSTEM 'file:///etc/passwd'><x/>"}) {
			Files.writeString(config.resolve("PrivilegeConfig.xml"), content);
			String error = assertThrows(ConfigurationFailure.class,
					() -> RuntimeConfiguration.validate(runtime)).getMessage();
			assertTrue(error.contains("Invalid PrivilegeConfig.xml"));
			assertFalse(error.contains("CANARY"));
		}
		Files.writeString(config.resolve("PrivilegeConfig.xml"), "<Privilege/>");
		RuntimeConfiguration.validate(runtime);
		Files.writeString(config.resolve("PrivilegeConfig.xml"), """
				<Parameters><Parameter name="secretKey" value="legacy-key"/>
				<Parameter name="secretSalt" value="legacy-salt"/></Parameters>
				""");
		RuntimeConfiguration.validate(runtime);
		Files.delete(config.resolve("PrivilegeRoles.xml"));
		assertEquals("Missing required runtime config/PrivilegeRoles.xml",
				assertThrows(ConfigurationFailure.class, () -> RuntimeConfiguration.validate(runtime)).getMessage());
		Files.writeString(config.resolve("PrivilegeRoles.xml"), "<test/>");
		Files.delete(config.resolve("PrivilegeUsers.xml"));
		assertEquals("Missing required runtime config/PrivilegeUsers.xml",
				assertThrows(ConfigurationFailure.class, () -> RuntimeConfiguration.validate(runtime)).getMessage());
	}

	@Test
	public void perElementStoreIsValidBeforeAndAfterMonolithicMigration() throws Exception {
		Path runtime = Files.createTempDirectory(Path.of("target"), "per-element-config-validation-");
		Path config = Files.createDirectories(runtime.resolve("config"));
		Files.writeString(config.resolve("StrolchConfiguration.xml"), "<Strolch/>");
		Files.writeString(config.resolve("PrivilegeRoles.xml"), "<Roles/>");
		Files.writeString(config.resolve("PrivilegeUsers.xml"), "<Users/>");
		Files.writeString(config.resolve("PrivilegeConfig.xml"), """
				<Privilege><Container><EncryptionHandler/><PersistenceHandler
				class="li.strolch.privilege.handler.PerElementXmlPersistenceHandler"><Parameters>
				<Parameter name="modelDir" value="model"/>
				</Parameters></PersistenceHandler></Container></Privilege>
				""");
		RuntimeConfiguration.validate(runtime);

		Files.delete(config.resolve("PrivilegeRoles.xml"));
		Files.delete(config.resolve("PrivilegeUsers.xml"));
		Path modelRoles = Files.createDirectories(config.resolve("model/roles"));
		Path modelUsers = Files.createDirectories(config.resolve("model/users"));
		Files.writeString(modelRoles.resolve("Viewer.xml"), "<Roles/>");
		Files.writeString(modelUsers.resolve("admin.xml"), "<Users/>");
		RuntimeConfiguration.validate(runtime);
		Files.delete(modelRoles.resolve("Viewer.xml"));
		assertThrows(ConfigurationFailure.class, () -> RuntimeConfiguration.validate(runtime));
	}
}
