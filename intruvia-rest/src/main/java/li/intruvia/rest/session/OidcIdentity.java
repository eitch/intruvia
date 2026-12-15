// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A verified ID token mapped to Intruvia roles. This is the data handed to {@link OidcSsoHandler}; it is created only
 * after the ID token's signature, issuer, audience, expiry and nonce were checked.
 */
public record OidcIdentity(String issuer, String subject, String username, String firstname, String lastname,
		Set<String> roles) {

	public static final Set<String> VIEWER_ROLES = Set.of("Viewer");
	public static final Set<String> ADMIN_ROLES = Set.of("Viewer", "Admin", "TokenOperator");

	public OidcIdentity {
		if (issuer == null || issuer.isBlank() || subject == null || subject.isBlank())
			throw new IllegalArgumentException("OIDC identity needs issuer and subject");
		if (username == null || !username.matches("[A-Za-z0-9._@+-]{1,128}"))
			throw new IllegalArgumentException("OIDC username is missing or not allowed");
		if (firstname == null || firstname.isBlank() || lastname == null)
			throw new IllegalArgumentException("OIDC identity needs a first name and a last name (may be empty)");
		roles = Set.copyOf(roles);
	}

	/**
	 * Strolch user ID: stable per issuer and subject, independent of the (changeable) username.
	 */
	public String userId() {
		return UUID.nameUUIDFromBytes((this.issuer + "\n" + this.subject).getBytes(StandardCharsets.UTF_8)).toString();
	}

	/**
	 * Maps the IdP's group claim to Intruvia roles. An empty result means the user may not sign in.
	 */
	public static Set<String> roles(Collection<String> groups, OidcConfiguration configuration) {
		Set<String> roles = new LinkedHashSet<>();
		for (String group : groups) {
			if (configuration.adminGroups().contains(group))
				roles.addAll(ADMIN_ROLES);
			else if (configuration.viewerGroups().contains(group))
				roles.addAll(VIEWER_ROLES);
		}
		return roles;
	}
}
