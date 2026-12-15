// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import li.strolch.privilege.base.AccessDeniedException;
import li.strolch.privilege.base.PrivilegeException;
import li.strolch.privilege.handler.PersistenceHandler;
import li.strolch.privilege.handler.SingleSignOnHandler;
import li.strolch.privilege.model.UserState;
import li.strolch.privilege.model.internal.User;
import li.strolch.privilege.model.internal.UserHistory;

/**
 * Turns a verified {@link OidcIdentity} into a Strolch {@link UserState#REMOTE} user. Configure it in
 * {@code PrivilegeConfig.xml} as {@code <SsoHandler class="li.intruvia.rest.session.OidcSsoHandler"/>}.
 * <p>
 * Strolch replaces a stored user with the same username on every SSO login. A local (password) user must never be
 * replaced that way, so a username that belongs to a non-remote user is refused.
 */
public final class OidcSsoHandler implements SingleSignOnHandler {
	public static final String PROPERTY_ISSUER = "oidcIssuer";
	public static final String PROPERTY_SUBJECT = "oidcSubject";
	private PersistenceHandler persistenceHandler;
	private Map<String, String> parameterMap = Map.of();

	@Override
	public void initialize(PersistenceHandler persistenceHandler, Map<String, String> parameterMap) {
		this.persistenceHandler = persistenceHandler;
		this.parameterMap = parameterMap == null ? Map.of() : Map.copyOf(parameterMap);
	}

	@Override
	public User authenticateSingleSignOn(Object data) throws PrivilegeException {
		if (!(data instanceof OidcIdentity identity))
			throw new PrivilegeException("OIDC sign-on requires a verified identity");
		if (identity.roles().isEmpty())
			throw new AccessDeniedException("OIDC user " + identity.username() + " has no Intruvia group");
		User existing = this.persistenceHandler.getUser(identity.username());
		if (existing != null && existing.getUserState() != UserState.REMOTE)
			throw new AccessDeniedException("OIDC username " + identity.username() + " belongs to a local user");
		return new User(identity.userId(), identity.username(), null, identity.firstname(), identity.lastname(),
				UserState.REMOTE, Set.of(), identity.roles(), Locale.ENGLISH,
				Map.of(PROPERTY_ISSUER, identity.issuer(), PROPERTY_SUBJECT, identity.subject()), false,
				UserHistory.EMPTY);
	}

	@Override
	public Map<String, String> getParameterMap() {
		return this.parameterMap;
	}
}
