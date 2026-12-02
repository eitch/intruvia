// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.persistence.EventStreamLock;
import li.strolch.exception.StrolchException;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.service.api.AbstractService;
import li.strolch.utils.concurrent.ElementLockingException;

import java.time.Instant;

import static li.intruvia.core.read.EventReadResult.Outcome.INVALID;
import static li.intruvia.core.read.EventReadResult.Outcome.OK;
import static li.intruvia.core.read.EventReadResult.Outcome.UNAVAILABLE;

public final class EventMetricsService extends AbstractService<EventReadArgument, EventReadResult> {
	@Override
	public String getPrivilegeName() {
		return EventReadService.READ_PRIVILEGE;
	}

	@Override
	public String getPrivilegeValue() {
		return EventReadService.READ_PRIVILEGE;
	}

	@Override
	public EventReadArgument getArgumentInstance() {
		return new EventReadArgument(true, 0, null, 1000);
	}

	@Override
	protected EventReadResult getResultInstance() {
		return new EventReadResult();
	}

	@Override
	protected EventReadResult internalDoService(EventReadArgument arg) {
		if (arg.realm != null)
			return new EventReadResult(INVALID, null);

		try (var tx = openUserTx(true)) {
			EventStreamLock.acquire(tx);
			var events = new EventReadSearch().all(tx);
			return new EventReadResult(OK, EventMetrics.aggregate(events, Instant.now()));
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
		         ElementLockingException e) {
			return new EventReadResult(UNAVAILABLE, null);
		}
	}
}
