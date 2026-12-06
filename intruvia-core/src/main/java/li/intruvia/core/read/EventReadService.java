// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.InvalidEventException;
import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import li.strolch.exception.StrolchException;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransaction;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.service.api.AbstractService;
import li.strolch.utils.concurrent.ElementLockingException;

import java.util.concurrent.TimeUnit;

import static li.intruvia.core.read.EventReadResult.Outcome.*;

/**
 * One invocation through ServiceHandler; capture and materialization share ingestion's stream lock.
 */
public final class EventReadService extends AbstractService<EventReadArgument, EventReadResult> {
	public static final String READ_PRIVILEGE = "event:read";

	@Override
	public String getPrivilegeName() {
		return READ_PRIVILEGE;
	}

	@Override
	public String getPrivilegeValue() {
		return READ_PRIVILEGE;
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
		try (var tx = openUserTx(true).silentThreshold(15, TimeUnit.MILLISECONDS)) {
			return readInTransaction(tx, arg);
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			return new EventReadResult(UNAVAILABLE, null);
		}
	}

	/**
	 * Trusted in-process reader for application workers; callers own the read-only transaction.
	 */
	public EventReadResult readTrusted(StrolchTransaction tx, EventReadArgument arg) {
		try {
			return readInTransaction(tx, arg, true);
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			return new EventReadResult(UNAVAILABLE, null);
		}
	}

	private EventReadResult readInTransaction(StrolchTransaction tx, EventReadArgument arg)
			throws StrolchException, StrolchTransactionException, StrolchPersistenceException, ElementLockingException {
		return readInTransaction(tx, arg, false);
	}

	private EventReadResult readInTransaction(StrolchTransaction tx, EventReadArgument arg, boolean trusted)
			throws StrolchException, StrolchTransactionException, StrolchPersistenceException, ElementLockingException {
		String searchIp = null;
		String searchMachineId = arg.searchMachineId;
		if (arg.searchIp != null) {
			try {
				searchIp = IpLiteral.normalize(arg.searchIp);
			} catch (InvalidEventException e) {
				return new EventReadResult(INVALID, null);
			}
		}
		if (searchMachineId != null && !MachineIdentities.validId(searchMachineId))
			return new EventReadResult(INVALID, null);
		if (arg.realm != null
				|| searchIp != null && searchMachineId != null
				|| arg.limit < 1
				|| arg.limit > 1000
				|| arg.after < 0
				|| arg.through != null && arg.through < arg.after
				|| arg.snapshot && (
				arg.after != 0
						|| arg.through != null
						|| searchIp != null
						|| searchMachineId != null))
			return new EventReadResult(INVALID, null);

		EventStreamLock.acquire(tx);
		var state = new EventRepository().streamState(tx);
		long head = Long.parseLong(state.lastCommittedSequence());
		long minimum = Long.parseLong(state.minAfter());
		long through = arg.through == null ? head : arg.through;
		if (arg.after > head || through > head)
			return new EventReadResult(INVALID, null);
		long after = arg.after;
		if ((searchIp != null || searchMachineId != null) && arg.through == null)
			after = Math.max(after, minimum);
		else if (!arg.snapshot && after < minimum)
			return new EventReadResult(EXPIRED, null);
		var items = new EventReadSearch(trusted).window(tx, arg.snapshot ? minimum : after, through, arg.limit + 1,
				arg.snapshot, searchIp, searchMachineId);
		boolean more = items.size() > arg.limit;
		if (arg.snapshot) {
			if (more)
				items = items.subList(1, items.size());
			return new EventReadResult(OK,
					new EventReadResult.Snapshot(items, state.lastCommittedSequence(), state.minAfter(), more));
		}
		if (more)
			items = items.subList(0, arg.limit);
		String next = items.isEmpty() ? Long.toString(after) : items.getLast().sequence();
		return new EventReadResult(OK, new EventReadResult.Page(items, next, more, Long.toString(through)));
	}
}
