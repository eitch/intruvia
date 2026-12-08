// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.InvalidEventException;
import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.model.EventModelMapper;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventRepository;
import li.intruvia.core.persistence.EventStreamLock;
import li.intruvia.core.persistence.IpManagementRepository;
import li.strolch.exception.StrolchException;
import li.strolch.model.Resource;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransaction;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.search.ResourceSearch;
import li.strolch.utils.concurrent.ElementLockingException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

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
						|| searchMachineId != null)
				|| arg.newestFirst && (arg.snapshot
						|| searchIp == null && searchMachineId == null
						|| arg.after != 0
						|| arg.through != null
						|| arg.since != null)
				|| !arg.newestFirst && arg.searchCursor != null)
			return new EventReadResult(INVALID, null);

		String filter = searchIp != null ? "ip:" + searchIp : "machine:" + searchMachineId;
		SearchCursor searchCursor = null;
		if (arg.newestFirst && arg.searchCursor != null) {
			try {
				searchCursor = SearchCursor.parse(arg.searchCursor);
			} catch (IllegalArgumentException | DateTimeParseException e) {
				return new EventReadResult(INVALID, null);
			}
			if (!filter.equals(searchCursor.filter()))
				return new EventReadResult(INVALID, null);
		}

		EventStreamLock.acquire(tx);
		Set<String> removedIps = searchIp == null && searchMachineId == null ?
				new IpManagementRepository().removedIps(tx, getPrivilegeName(), getPrivilegeValue()) : Set.of();
		var state = new EventRepository().streamState(tx);
		long head = Long.parseLong(state.lastCommittedSequence());
		long minimum = Long.parseLong(state.minAfter());
		if (arg.newestFirst) {
			if (searchCursor != null && (searchCursor.minimum() != minimum || searchCursor.head() > head))
				return new EventReadResult(EXPIRED, null);
			if (searchCursor == null)
				searchCursor = new SearchCursor(head, minimum, null, 0, filter);
			List<SecurityEvent> items = newestWindow(tx, arg.limit + 1, searchCursor, searchIp,
					searchMachineId);
			boolean more = items.size() > arg.limit;
			if (more)
				items = items.subList(0, arg.limit);
			String nextCursor = null;
			if (more) {
				SecurityEvent last = items.getLast();
				nextCursor = new SearchCursor(searchCursor.head(), searchCursor.minimum(),
						Instant.parse(last.occurredAt()), Long.parseLong(last.sequence()), filter).encode();
			}
			return new EventReadResult(OK, new EventReadResult.SearchPage(items, nextCursor, more));
		}
		long through = arg.through == null ? head : arg.through;
		if (arg.after > head || through > head)
			return new EventReadResult(INVALID, null);
		long after = arg.after;
		if ((searchIp != null || searchMachineId != null) && arg.through == null)
			after = Math.max(after, minimum);
		else if (!arg.snapshot && after < minimum)
			return new EventReadResult(EXPIRED, null);
		var items = window(tx, arg.snapshot ? minimum : after, through, arg.limit + 1, arg.snapshot,
				searchIp, searchMachineId, arg.since, removedIps);
		boolean more = items.size() > arg.limit;
		if (arg.snapshot) {
			if (more)
				items = items.subList(1, items.size());
			return new EventReadResult(OK,
					new EventReadResult.Snapshot(items, state.lastCommittedSequence(), state.minAfter(), more));
		}
		if (more)
			items = items.subList(0, arg.limit);
		String next = items.isEmpty() && searchIp == null && searchMachineId == null ? Long.toString(through) :
				items.isEmpty() ? Long.toString(after) : items.getLast().sequence();
		return new EventReadResult(OK, new EventReadResult.Page(items, next, more, Long.toString(through)));
	}

	List<SecurityEvent> window(StrolchTransaction tx, long after, long through, int limit, boolean latest,
			String searchIp, String searchMachineId, Instant since, Set<String> removedIps) {
		types(TYPE_SECURITY_EVENT);
		where(resource -> sequence(resource) > after && sequence(resource) <= through && (
				!removedIps.contains(resource.getString(BAG_SUBJECT, PARAM_IP))) && (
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

	private List<SecurityEvent> newestWindow(StrolchTransaction tx, int limit, SearchCursor cursor, String searchIp,
			String searchMachineId) {
		types(TYPE_SECURITY_EVENT);
		where(resource -> {
			long sequence = sequence(resource);
			if (sequence <= cursor.minimum() || sequence > cursor.head())
				return false;
			if (searchIp != null && !searchIp.equals(resource.getString(BAG_SUBJECT, PARAM_IP)))
				return false;
			if (searchMachineId != null && !searchMachineId.equals(resource.getString(BAG_SOURCE, PARAM_INSTANCE_ID)))
				return false;
			if (cursor.occurredAt() == null)
				return true;
			int timeOrder = occurredAt(resource).compareTo(cursor.occurredAt());
			return timeOrder < 0 || timeOrder == 0 && sequence < cursor.sequence();
		});
		Comparator<Resource> newestFirst = Comparator.comparing(EventReadSearch::occurredAt)
				.reversed()
				.thenComparing(Comparator.comparingLong(EventReadSearch::sequence).reversed());
		var candidates = new PriorityQueue<Resource>(limit, newestFirst.reversed());
		search(tx).forEach(resource -> {
			candidates.add(resource);
			if (candidates.size() > limit)
				candidates.remove();
		});
		var mapper = new EventModelMapper();
		return candidates.stream().sorted(newestFirst).map(mapper::toEvent).toList();
	}

	private static Instant occurredAt(Resource resource) {
		return Instant.parse(resource.getString(BAG_ENVELOPE, PARAM_OCCURRED_AT));
	}

	private record SearchCursor(long head, long minimum, Instant occurredAt, long sequence, String filter) {
		private SearchCursor {
			if (head < 0 || minimum < 0 || minimum > head || filter == null || filter.isEmpty()
					|| occurredAt == null && sequence != 0
					|| occurredAt != null && (sequence <= minimum || sequence > head))
				throw new IllegalArgumentException("Invalid search cursor");
		}

		private String encode() {
			if (this.occurredAt == null)
				throw new IllegalArgumentException("Initial search state is not a cursor");
			String value = String.join("\n", "v1", Long.toString(this.head), Long.toString(this.minimum),
					this.occurredAt.toString(), Long.toString(this.sequence), this.filter);
			return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
		}

		private static SearchCursor parse(String value) {
			if (value == null || value.length() > 2048 || !value.matches("[A-Za-z0-9_-]+"))
				throw new IllegalArgumentException("Invalid search cursor");
			byte[] decoded = Base64.getUrlDecoder().decode(value);
			String payload = new String(decoded, StandardCharsets.UTF_8);
			if (!Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(value))
				throw new IllegalArgumentException("Invalid search cursor");
			String[] fields = payload.split("\n", -1);
			if (fields.length != 6 || !"v1".equals(fields[0]))
				throw new IllegalArgumentException("Invalid search cursor");
			Instant occurredAt = Instant.parse(fields[3]);
			if (!occurredAt.toString().equals(fields[3]))
				throw new IllegalArgumentException("Invalid search cursor");
			return new SearchCursor(decimal(fields[1]), decimal(fields[2]), occurredAt, decimal(fields[4]), fields[5]);
		}

		private static long decimal(String value) {
			if (value.length() > 19 || !value.matches("0|[1-9][0-9]*"))
				throw new IllegalArgumentException("Invalid search cursor");
			return Long.parseLong(value);
		}
	}
}
