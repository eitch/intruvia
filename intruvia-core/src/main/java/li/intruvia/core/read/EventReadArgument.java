// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.strolch.service.api.ServiceArgument;

import java.time.Instant;

/**
 * Trusted parsed cursors; null through captures the current head. No caller-selected realm.
 */
public final class EventReadArgument extends ServiceArgument {
	public final boolean snapshot;
	public final long after;
	public final Long through;
	public final int limit;
	public final String searchIp;
	public final String searchMachineId;
	public final Instant since;
	public final boolean newestFirst;
	public final String searchCursor;

	public EventReadArgument(boolean snapshot, long after, Long through, int limit) {
		this(snapshot, after, through, limit, null, null, null);
	}

	public EventReadArgument(boolean snapshot, long after, Long through, int limit, String searchIp) {
		this(snapshot, after, through, limit, searchIp, null, null);
	}

	public EventReadArgument(boolean snapshot, long after, Long through, int limit, String searchIp,
			String searchMachineId) {
		this(snapshot, after, through, limit, searchIp, searchMachineId, null);
	}

	public EventReadArgument(boolean snapshot, long after, Long through, int limit, String searchIp,
			String searchMachineId, Instant since) {
		this(snapshot, after, through, limit, searchIp, searchMachineId, since, false, null);
	}

	public EventReadArgument(boolean snapshot, long after, Long through, int limit, String searchIp,
			String searchMachineId, Instant since, boolean newestFirst, String searchCursor) {
		this.snapshot = snapshot;
		this.after = after;
		this.through = through;
		this.limit = limit;
		this.searchIp = searchIp;
		this.searchMachineId = searchMachineId;
		this.since = since;
		this.newestFirst = newestFirst;
		this.searchCursor = searchCursor;
	}
}
