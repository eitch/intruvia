// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.InvalidEventException;
import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.model.EventModelMapper;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import li.strolch.exception.StrolchException;
import li.strolch.model.Resource;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransaction;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.search.ResourceSearch;
import li.strolch.utils.concurrent.ElementLockingException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import static li.intruvia.core.model.ModelConstants.*;
import static li.intruvia.core.read.EventReadResult.Outcome.*;

/**
 * Scoped search: no generic search/admin privilege or mutable resources escape to a viewer.
 */
public final class EventReadSearch extends ResourceSearch {
	public static final String READ_PRIVILEGE = "event:read";

	private final boolean trusted;
	private final String privilege;

	public EventReadSearch() {
		this(false, null);
	}

	public EventReadSearch(boolean trusted) {
		this(trusted, null);
	}

	EventReadSearch(String privilege) {
		this(false, privilege);
	}

	private EventReadSearch(boolean trusted, String privilege) {
		this.trusted = trusted;
		this.privilege = privilege;
	}

	@Override
	public String getPrivilegeName() {
		return this.privilege != null ? this.privilege :
				this.trusted ? super.getPrivilegeName() : READ_PRIVILEGE;
	}

	@Override
	public Object getPrivilegeValue() {
		return this.privilege != null ? this.privilege :
				this.trusted ? ResourceSearch.class.getName() : READ_PRIVILEGE;
	}

	public EventReadResult read(StrolchTransaction tx, EventReadArgument arg) {
		// Reject unauthorized requests before validation or any stream-state access.
		tx.getPrivilegeContext().validateAction(this);
		try {
			return readInTransaction(tx, arg);
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			return new EventReadResult(UNAVAILABLE, null);
		}
	}

	private EventReadResult readInTransaction(StrolchTransaction tx, EventReadArgument arg)
			throws StrolchException, StrolchTransactionException, StrolchPersistenceException, ElementLockingException {
		if (arg == null)
			return new EventReadResult(INVALID, null);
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
						|| arg.since != null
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
		var items = window(tx, arg.snapshot ? minimum : after, through, arg.limit + 1, arg.snapshot,
				searchIp, searchMachineId, arg.since);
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

	List<SecurityEvent> window(StrolchTransaction tx, long after, long through, int limit, boolean latest,
			String searchIp, String searchMachineId, Instant since) {
		types(TYPE_SECURITY_EVENT);
		where(resource -> sequence(resource) > after && sequence(resource) <= through && (
				searchIp == null
						|| searchIp.equals(resource.getString(BAG_SUBJECT, PARAM_IP))) && (
				searchMachineId == null || searchMachineId.equals(resource.getString(BAG_SOURCE, PARAM_INSTANCE_ID))) && (
				since == null || !Instant.parse(resource.getString(BAG_ENVELOPE, PARAM_OCCURRED_AT)).isBefore(since)));
		Comparator<Resource> order = Comparator.comparingLong(EventReadSearch::sequence);
		// Keep only limit candidates while scanning the cached realm, rather than sorting all retained resources.
		var candidates = new PriorityQueue<>(limit, latest ? order : order.reversed());
		search(tx).forEach(resource -> {
			candidates.add(resource);
			if (candidates.size() > limit)
				candidates.remove();
		});
		var mapper = new EventModelMapper();
		return candidates.stream().sorted(order).map(mapper::toEvent).toList();
	}

	List<SecurityEvent> all(StrolchTransaction tx) {
		types(TYPE_SECURITY_EVENT);
		var mapper = new EventModelMapper();
		var events = new ArrayList<SecurityEvent>();
		search(tx).forEach(resource -> events.add(mapper.toEvent(resource)));
		return List.copyOf(events);
	}

	private static long sequence(Resource resource) {
		return resource.getLong(BAG_ENVELOPE, PARAM_SEQUENCE);
	}
}
