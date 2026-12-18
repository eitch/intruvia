// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import li.strolch.oidc.VerifiedOidcIdentity;

import java.util.HashSet;
import java.util.Set;

/** Explicit, exact-match mapping from a verified provider group claim to Intruvia roles. */
public final class OidcRolePolicy {
	public static final String VIEWER = "Viewer";
	public static final String ADMIN = "Admin";
	public static final String TOKEN_OPERATOR = "TokenOperator";
	private static final Set<String> ALLOWED_ROLES = Set.of(VIEWER, ADMIN, TOKEN_OPERATOR);
	private final OidcConfiguration configuration;

	public OidcRolePolicy(OidcConfiguration configuration) {
		this.configuration = java.util.Objects.requireNonNull(configuration);
	}

	public Set<String> mappedRoles(VerifiedOidcIdentity identity) {
		Set<String> groups = identity.stringListClaim(this.configuration.groupsClaim())
				.map(HashSet::new)
				.orElseGet(HashSet::new);
		boolean viewer = groups.stream().anyMatch(this.configuration.viewerGroups()::contains);
		boolean admin = groups.stream().anyMatch(this.configuration.adminGroups()::contains);
		boolean tokenOperator = groups.stream().anyMatch(this.configuration.tokenOperatorGroups()::contains);
		Set<String> roles = new HashSet<>();
		if (viewer || admin) {
			roles.add(VIEWER);
			if (admin)
				roles.add(ADMIN);
			if (tokenOperator)
				roles.add(TOKEN_OPERATOR);
		}
		return Set.copyOf(roles);
	}

	/** Validates and canonicalizes a manually assigned role set before persisting it. */
	public static Set<String> normalizeOverride(Set<String> roles) {
		if (roles == null)
			throw new IllegalArgumentException("A role override must be present");
		if (!ALLOWED_ROLES.containsAll(roles))
			throw new IllegalArgumentException("Only Viewer, Admin and TokenOperator may be assigned to OIDC identities");
		Set<String> normalized = new HashSet<>(roles);
		if (normalized.contains(ADMIN))
			normalized.add(VIEWER);
		if (normalized.contains(TOKEN_OPERATOR) && !normalized.contains(VIEWER))
			throw new IllegalArgumentException("TokenOperator must be assigned together with Viewer access");
		return Set.copyOf(normalized);
	}
}