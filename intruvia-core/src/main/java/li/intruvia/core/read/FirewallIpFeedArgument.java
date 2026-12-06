// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.strolch.service.api.ServiceArgument;

public final class FirewallIpFeedArgument extends ServiceArgument {
	public enum Family {
		IPV4,
		IPV6
	}

	public final Family family;
	public final int days;

	public FirewallIpFeedArgument(Family family, int days) {
		this.family = family;
		this.days = days;
	}
}