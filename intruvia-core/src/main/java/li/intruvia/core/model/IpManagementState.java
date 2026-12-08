// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.model;

public record IpManagementState(String ip, String comment, boolean removed, boolean allowlisted, String allowlistedAt,
		String allowlistedBy) {
}