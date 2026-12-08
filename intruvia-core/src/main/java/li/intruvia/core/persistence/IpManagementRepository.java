// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.persistence;

import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.model.IpManagementState;
import li.strolch.model.Resource;
import li.strolch.persistence.api.StrolchTransaction;
import li.strolch.search.ResourceSearch;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import static li.intruvia.core.model.ModelConstants.*;

/**
 * Caller owns the transaction, authorization and stream lock. No mutable model objects escape reads.
 */
public final class IpManagementRepository {
	public static final int MAX_COMMENT_CODE_POINTS = 500;

	public IpManagementState state(StrolchTransaction tx, String ip) {
		String canonicalIp = IpLiteral.normalize(ip);
		Resource resource = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId(canonicalIp));
		return resource == null ? new IpManagementState(canonicalIp, "", false, false) : toState(resource);
	}

	public Set<String> removedIps(StrolchTransaction tx, String privilege) {
		return removedIps(tx, privilege, privilege);
	}

	public Set<String> removedIps(StrolchTransaction tx, String privilegeName, Object privilegeValue) {
		return ipsWithFlag(tx, PARAM_REMOVED, privilegeName, privilegeValue);
	}

	public Set<String> allowlistedIps(StrolchTransaction tx, String privilege) {
		return ipsWithFlag(tx, PARAM_ALLOWLISTED, privilege, privilege);
	}

	public IpManagementState update(StrolchTransaction tx, String ip, String comment, boolean removed,
			boolean allowlisted) {
		String canonicalIp = IpLiteral.normalize(ip);
		String checkedComment = validateComment(comment);
		String id = resourceId(canonicalIp);
		Resource resource = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, id);
		boolean create = resource == null;
		if (create) {
			resource = tx.getResourceTemplate(TYPE_IP_MANAGEMENT_STATE, true);
			resource.setType(TYPE_IP_MANAGEMENT_STATE);
			resource.setId(id);
		} else {
			resource = tx.readLock(resource);
		}
		resource.setString(BAG_PARAMETERS, PARAM_IP, canonicalIp);
		resource.setString(BAG_PARAMETERS, PARAM_COMMENT, checkedComment);
		resource.setBoolean(BAG_PARAMETERS, PARAM_REMOVED, removed);
		resource.setBoolean(BAG_PARAMETERS, PARAM_ALLOWLISTED, allowlisted);
		if (create)
			tx.add(resource);
		else
			tx.update(resource);
		return new IpManagementState(canonicalIp, checkedComment, removed, allowlisted);
	}

	public static String validateComment(String comment) {
		if (comment == null)
			throw new IllegalArgumentException("An administrator comment is required");
		String checked = comment.strip();
		if (checked.isEmpty() || checked.codePointCount(0, checked.length()) > MAX_COMMENT_CODE_POINTS || checked
				.codePoints()
				.anyMatch(Character::isISOControl))
			throw new IllegalArgumentException("Comment must contain 1 to 500 characters without control characters");
		return checked;
	}

	private static Set<String> ipsWithFlag(StrolchTransaction tx, String flag, String privilegeName,
			Object privilegeValue) {
		var result = new HashSet<String>();
		new IpManagementSearch(privilegeName, privilegeValue).types(TYPE_IP_MANAGEMENT_STATE)
				.where(resource -> resource.is(BAG_PARAMETERS, flag))
				.search(tx)
				.forEach(resource -> result.add(resource.getString(BAG_PARAMETERS, PARAM_IP)));
		return Set.copyOf(result);
	}

	private static IpManagementState toState(Resource resource) {
		return new IpManagementState(resource.getString(BAG_PARAMETERS, PARAM_IP),
				resource.getString(BAG_PARAMETERS, PARAM_COMMENT), resource.is(BAG_PARAMETERS, PARAM_REMOVED),
				resource.is(BAG_PARAMETERS, PARAM_ALLOWLISTED));
	}

	private static String resourceId(String ip) {
		return "ip-" + Base64.getUrlEncoder().withoutPadding()
				.encodeToString(ip.getBytes(StandardCharsets.UTF_8));
	}

	private static final class IpManagementSearch extends ResourceSearch {
		private final String privilegeName;
		private final Object privilegeValue;

		private IpManagementSearch(String privilegeName, Object privilegeValue) {
			this.privilegeName = privilegeName;
			this.privilegeValue = privilegeValue;
		}

		@Override
		public String getPrivilegeName() {
			return this.privilegeName;
		}

		@Override
		public Object getPrivilegeValue() {
			return this.privilegeValue;
		}
	}
}