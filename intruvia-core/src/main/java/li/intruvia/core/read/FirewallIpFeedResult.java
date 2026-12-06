// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.strolch.service.api.ServiceResult;
import li.strolch.service.api.ServiceResultState;

import java.util.List;

public final class FirewallIpFeedResult extends ServiceResult {
	public enum Outcome {
		OK,
		INVALID,
		UNAVAILABLE
	}

	private final Outcome outcome;
	private final List<String> addresses;

	public FirewallIpFeedResult() {
		this(Outcome.UNAVAILABLE, List.of());
	}

	public FirewallIpFeedResult(Outcome outcome, List<String> addresses) {
		super(outcome == Outcome.OK ? ServiceResultState.SUCCESS : ServiceResultState.FAILED);
		this.outcome = outcome;
		this.addresses = List.copyOf(addresses);
		setMessage(outcome.name());
	}

	public Outcome outcome() {
		return this.outcome;
	}

	public List<String> addresses() {
		return this.addresses;
	}
}