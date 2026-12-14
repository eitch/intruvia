// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.persistence;

import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.model.IpManagementState;
import li.strolch.model.Resource;
import li.strolch.model.parameter.StringParameter;
import li.strolch.persistence.api.StrolchTransaction;
import li.strolch.search.ResourceSearch;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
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
		return resource == null ? new IpManagementState(canonicalIp, "", false, false, null, null) : toState(resource);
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

	public List<IpManagementState> allowlistedStates(StrolchTransaction tx, String privilegeName,
			Object privilegeValue) {
		var result = new ArrayList<IpManagementState>();
		new IpManagementSearch(privilegeName, privilegeValue).types(TYPE_IP_MANAGEMENT_STATE)
				.where(resource -> resource.is(BAG_PARAMETERS, PARAM_ALLOWLISTED))
				.search(tx)
				.forEach(resource -> result.add(toState(resource)));
		return result.stream()
				.sorted(Comparator.comparing(IpManagementState::ip, IpManagementRepository::compareIpAddresses))
				.toList();
	}

	public IpManagementState update(StrolchTransaction tx, String ip, String comment, boolean removed,
			boolean allowlisted) {
		return update(tx, ip, comment, removed, allowlisted, null);
	}

	public IpManagementState update(StrolchTransaction tx, String ip, String comment, boolean removed,
			boolean allowlisted, String administrator) {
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
		IpManagementState previous = create ? null : toState(resource);
		String allowlistedAt = previous == null ? null : previous.allowlistedAt();
		String allowlistedBy = previous == null ? null : previous.allowlistedBy();
		if (!allowlisted) {
			allowlistedAt = null;
			allowlistedBy = null;
		} else if (previous == null || !previous.allowlisted()) {
			allowlistedAt = Instant.now().toString();
			allowlistedBy = administrator;
		}
		resource.setString(BAG_PARAMETERS, PARAM_IP, canonicalIp);
		resource.setString(BAG_PARAMETERS, PARAM_COMMENT, checkedComment);
		resource.setBoolean(BAG_PARAMETERS, PARAM_REMOVED, removed);
		resource.setBoolean(BAG_PARAMETERS, PARAM_ALLOWLISTED, allowlisted);
		setString(resource, PARAM_ALLOWLISTED_AT, allowlistedAt);
		setString(resource, PARAM_ALLOWLISTED_BY, allowlistedBy);
		if (create)
			tx.add(resource);
		else
			tx.update(resource);
		return new IpManagementState(canonicalIp, checkedComment, removed, allowlisted, allowlistedAt, allowlistedBy);
	}

	public Optional<IpManagementState> setAllowlisted(StrolchTransaction tx, String ip, String comment,
			String originalIp, String administrator) {
		String canonicalIp = IpLiteral.normalize(ip);
		String canonicalOriginalIp = originalIp == null ? null : IpLiteral.normalize(originalIp);
		String checkedComment = validateComment(comment);
		IpManagementState originalState = null;
		if (canonicalOriginalIp != null) {
			Resource original = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId(canonicalOriginalIp));
			if (original == null)
				return Optional.empty();
			original = tx.readLock(original);
			originalState = toState(original);
			if (!originalState.allowlisted())
				return Optional.empty();
		}

		if (canonicalIp.equals(canonicalOriginalIp))
			return Optional.of(update(tx, canonicalIp, checkedComment, originalState.removed(), true, administrator));

		Resource destination = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId(canonicalIp));
		IpManagementState destinationState = destination == null ?
				new IpManagementState(canonicalIp, "", false, false, null, null) : toState(tx.readLock(destination));
		if (destinationState.allowlisted())
			return Optional.empty();

		if (originalState != null)
			removeFromAllowlist(tx, canonicalOriginalIp);
		return Optional.of(update(tx, canonicalIp, checkedComment, destinationState.removed(), true, administrator));
	}

	public IpManagementState removeFromAllowlist(StrolchTransaction tx, String ip) {
		String canonicalIp = IpLiteral.normalize(ip);
		Resource resource = tx.getResourceBy(TYPE_IP_MANAGEMENT_STATE, resourceId(canonicalIp));
		if (resource == null)
			return null;
		resource = tx.readLock(resource);
		IpManagementState previous = toState(resource);
		if (!previous.allowlisted() && previous.allowlistedAt() == null && previous.allowlistedBy() == null)
			return previous;
		resource.setBoolean(BAG_PARAMETERS, PARAM_ALLOWLISTED, false);
		setString(resource, PARAM_ALLOWLISTED_AT, null);
		setString(resource, PARAM_ALLOWLISTED_BY, null);
		tx.update(resource);
		return new IpManagementState(canonicalIp, previous.comment(), previous.removed(), false, null, null);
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
				resource.is(BAG_PARAMETERS, PARAM_ALLOWLISTED), optionalString(resource, PARAM_ALLOWLISTED_AT),
				optionalString(resource, PARAM_ALLOWLISTED_BY));
	}

	private static String optionalString(Resource resource, String parameter) {
		if (!resource.hasParameter(BAG_PARAMETERS, parameter))
			return null;
		String value = resource.getString(BAG_PARAMETERS, parameter);
		return value.isEmpty() ? null : value;
	}

	private static void setString(Resource resource, String parameter, String value) {
		String normalized = value == null ? "" : value;
		if (resource.hasParameter(BAG_PARAMETERS, parameter)) {
			resource.setString(BAG_PARAMETERS, parameter, normalized);
			return;
		}
		resource.getParameterBag(BAG_PARAMETERS, true)
				.addParameter(new StringParameter(parameter, parameter, normalized));
	}

	private static int compareIpAddresses(String left, String right) {
		byte[] leftAddress = InetAddress.ofLiteral(left).getAddress();
		byte[] rightAddress = InetAddress.ofLiteral(right).getAddress();
		int family = Integer.compare(leftAddress.length, rightAddress.length);
		if (family != 0)
			return family;
		for (int i = 0; i < leftAddress.length; i++) {
			int comparison = Integer.compare(Byte.toUnsignedInt(leftAddress[i]), Byte.toUnsignedInt(rightAddress[i]));
			if (comparison != 0)
				return comparison;
		}
		return 0;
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