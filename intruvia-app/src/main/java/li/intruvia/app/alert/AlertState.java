// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import java.time.Instant;

record AlertState(long cursor, Instant summaryStartedAt, long summaryCount) {
	AlertState {
		if (cursor < 0 || summaryCount < 0 || summaryStartedAt == null && summaryCount != 0)
			throw new IllegalArgumentException("Invalid alert state");
	}
}