// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import li.strolch.privilege.base.AccessDeniedException;
import li.strolch.privilege.base.PrivilegeException;
import li.strolch.privilege.handler.PersistenceHandler;
import li.strolch.privilege.model.UserState;
import li.strolch.privilege.model.internal.User;
import li.strolch.privilege.model.internal.UserHistory;
import org.junit.Test;

public class OidcSsoHandlerTest {
	private final Map<String, User> users = new HashMap<>();

	private OidcSsoHandler handler() {
		var persistence = (PersistenceHandler) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{PersistenceHandler.class}, (proxy, method, args) -> {
					if (method.getName().equals("getUser"))
						return this.users.get((String) args[0]);
					throw new UnsupportedOperationException(method.getName());
				});
		var handler = new OidcSsoHandler();
		handler.initialize(persistence, null);
		return handler;
	}

	private static User user(String username, UserState state) {
		return new User(username, username, null, "Test", "User", state, Set.of(), Set.of("Viewer"), Locale.ENGLISH,
				Map.of(), false, UserHistory.EMPTY);
	}

	@Test
	public void createsRemoteUserWithMappedRoles() {
		var identity = new OidcIdentity("https://id.example.org", "subject-1", "alice", "Alice", "",
				OidcIdentity.ADMIN_ROLES);
		User user = handler().authenticateSingleSignOn(identity);
		assertEquals(UserState.REMOTE, user.getUserState());
		assertEquals(identity.userId(), user.getUserId());
		assertEquals("alice", user.getUsername());
		assertNull(user.getPasswordCrypt());
		assertEquals(OidcIdentity.ADMIN_ROLES, user.getRoles());
		assertEquals("https://id.example.org", user.getProperty(OidcSsoHandler.PROPERTY_ISSUER));
		assertEquals("subject-1", user.getProperty(OidcSsoHandler.PROPERTY_SUBJECT));

		this.users.put("alice", user("alice", UserState.REMOTE));
		assertEquals(UserState.REMOTE, handler().authenticateSingleSignOn(identity).getUserState());
	}

	@Test
	public void neverReplacesLocalUsers() {
		for (UserState state : new UserState[]{UserState.ENABLED, UserState.DISABLED, UserState.NEW,
				UserState.SYSTEM}) {
			this.users.put("admin", user("admin", state));
			var identity = new OidcIdentity("https://id.example.org", "s", "admin", "A", "", OidcIdentity.ADMIN_ROLES);
			assertThrows(state.name(), AccessDeniedException.class, () -> handler().authenticateSingleSignOn(identity));
		}
	}

	@Test
	public void refusesUsersWithoutGroupAndForeignData() {
		var handler = handler();
		var identity = new OidcIdentity("https://id.example.org", "s", "bob", "Bob", "", Set.of());
		assertThrows(AccessDeniedException.class, () -> handler.authenticateSingleSignOn(identity));
		assertThrows(PrivilegeException.class, () -> handler.authenticateSingleSignOn("bob"));
		assertThrows(PrivilegeException.class, () -> handler.authenticateSingleSignOn(null));
		assertEquals(Map.of(), handler.getParameterMap());
	}
}
