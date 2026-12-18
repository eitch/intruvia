// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class FirewallFeedRoleProvisionerTest {
	@Rule
	public final TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void appendsOnlyFeedRoleAndIsIdempotent() throws Exception {
		Path rolesFile = rolesFile("""
				<?xml version="1.0" encoding="UTF-8"?>
				<Roles>
				    <Role name="Operator"><Privilege name="event:read" policy="DefaultPrivilege"><AllAllowed>true</AllAllowed></Privilege></Role>
				</Roles>
				""");
		String original = Files.readString(rolesFile);

		FirewallFeedRoleProvisioner.ensure(rolesFile);

		String updated = Files.readString(rolesFile);
		assertTrue(updated.contains("<Role name=\"Operator\"><Privilege name=\"event:read\""));
		assertTrue(updated.contains("<Role name=\"FirewallFeed\">"));
		assertTrue(updated.contains("<Allow>firewall-feed:read</Allow>"));
		assertTrue(updated.replace(expectedRole(), "").equals(original));
		FirewallFeedRoleProvisioner.ensure(rolesFile);
		assertEquals(updated, Files.readString(rolesFile));
	}

	@Test
	public void appendsWhenRolesClosingElementSharesALineWithExistingContent() throws Exception {
		Path rolesFile = rolesFile("<Roles><Role name=\"Operator\"/></Roles>");

		FirewallFeedRoleProvisioner.ensure(rolesFile);

		String updated = Files.readString(rolesFile);
		assertTrue(updated.startsWith("<Roles><Role name=\"Operator\"/>\n"));
		assertTrue(updated.endsWith("</Role>\n</Roles>"));
	}

	@Test
	public void preservesAnExistingCompatibleRoleWithoutRewriting() throws Exception {
		Path rolesFile = rolesFile("""
				<?xml version="1.0" encoding="UTF-8"?>
				<Roles>
				    <Role name="FirewallFeed">
				        <Privilege name="firewall-feed:read" policy="DefaultPrivilege">
				            <Allow>firewall-feed:read</Allow>
				        </Privilege>
				    </Role>
				</Roles>
				""");
		String original = Files.readString(rolesFile);

		FirewallFeedRoleProvisioner.ensure(rolesFile);

		assertEquals(original, Files.readString(rolesFile));
	}

	@Test
	public void rejectsAnIncompatibleExistingRoleWithoutChangingTheFile() throws Exception {
		Path rolesFile = rolesFile("""
				<?xml version="1.0" encoding="UTF-8"?>
				<Roles>
				    <Role name="FirewallFeed">
				        <Privilege name="firewall-feed:read" policy="DefaultPrivilege"><AllAllowed>true</AllAllowed></Privilege>
				    </Role>
				</Roles>
				""");
		String original = Files.readString(rolesFile);

		var failure = assertThrows(IllegalStateException.class, () -> FirewallFeedRoleProvisioner.ensure(rolesFile));

		assertTrue(failure.getMessage().contains("only firewall-feed:read"));
		assertEquals(original, Files.readString(rolesFile));
	}

	@Test
	public void createsPerElementRoleFileAtomicallyAndIsIdempotent() throws Exception {
		Path rolesFile = this.temporaryFolder.getRoot().toPath().resolve("model/roles/FirewallFeed.xml");

		FirewallFeedRoleProvisioner.ensure(rolesFile, true);

		String created = Files.readString(rolesFile);
		assertTrue(created.startsWith("<Roles>\n"));
		assertTrue(created.contains("<Role name=\"FirewallFeed\">"));
		assertTrue(created.contains("<Allow>firewall-feed:read</Allow>"));
		FirewallFeedRoleProvisioner.ensure(rolesFile, true);
		assertEquals(created, Files.readString(rolesFile));
	}

	@Test
	public void rejectsUnexpectedContentsInPerElementFeedRoleFile() throws Exception {
		Path rolesFile = this.temporaryFolder.getRoot().toPath().resolve("FirewallFeed.xml");
		Files.writeString(rolesFile, "<Roles><Role name=\"Admin\"/></Roles>");
		String original = Files.readString(rolesFile);

		assertThrows(IllegalStateException.class, () -> FirewallFeedRoleProvisioner.ensure(rolesFile, true));
		assertEquals(original, Files.readString(rolesFile));
	}

	private Path rolesFile(String content) throws Exception {
		Path path = this.temporaryFolder.newFile("PrivilegeRoles.xml").toPath();
		Files.writeString(path, content);
		return path;
	}

	private static String expectedRole() {
		return "    <Role name=\"FirewallFeed\">\n" +
				"        <Privilege name=\"firewall-feed:read\" policy=\"DefaultPrivilege\">\n" +
				"            <Allow>firewall-feed:read</Allow>\n" +
				"        </Privilege>\n" +
				"    </Role>\n";
	}
}