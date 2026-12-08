// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.persistence.EventStreamLock;
import li.intruvia.core.persistence.IpManagementRepository;
import li.strolch.exception.StrolchException;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.service.api.AbstractService;
import li.strolch.utils.concurrent.ElementLockingException;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static li.intruvia.core.read.FirewallIpFeedArgument.Family.*;
import static li.intruvia.core.read.FirewallIpFeedResult.Outcome.*;

public final class FirewallIpFeedService extends AbstractService<FirewallIpFeedArgument, FirewallIpFeedResult> {
	public static final String READ_PRIVILEGE = "firewall-feed:read";
	public static final int DEFAULT_DAYS = 7;
	public static final int MAX_DAYS = 30;
	private final Clock clock;

	public FirewallIpFeedService() {
		this(Clock.systemUTC());
	}

	FirewallIpFeedService(Clock clock) {
		this.clock = clock;
	}

	@Override
	public String getPrivilegeName() {
		return READ_PRIVILEGE;
	}

	@Override
	public String getPrivilegeValue() {
		return READ_PRIVILEGE;
	}

	@Override
	public FirewallIpFeedArgument getArgumentInstance() {
		return new FirewallIpFeedArgument(IPV4, DEFAULT_DAYS);
	}

	@Override
	protected FirewallIpFeedResult getResultInstance() {
		return new FirewallIpFeedResult();
	}

	@Override
	protected FirewallIpFeedResult internalDoService(FirewallIpFeedArgument arg) {
		if (arg.realm != null || !validDays(arg.days) || arg.family == null)
			return new FirewallIpFeedResult(INVALID, List.of());

		try (var tx = openUserTx(true)) {
			EventStreamLock.acquire(tx);
			var events = new EventReadSearch(READ_PRIVILEGE).all(tx);
			var allowlisted = new IpManagementRepository().allowlistedIps(tx, READ_PRIVILEGE);
			return new FirewallIpFeedResult(OK,
					collect(events, arg.family, arg.days, this.clock.instant(), allowlisted));
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			return new FirewallIpFeedResult(UNAVAILABLE, List.of());
		}
	}

	static List<String> collect(List<SecurityEvent> events, FirewallIpFeedArgument.Family family, int days,
			Instant now) {
		return collect(events, family, days, now, Set.of());
	}

	static List<String> collect(List<SecurityEvent> events, FirewallIpFeedArgument.Family family, int days,
			Instant now, Set<String> allowlistedIps) {
		if (!validDays(days) || family == null)
			throw new IllegalArgumentException("Invalid firewall feed arguments");
		Instant cutoff = now.minus(days, ChronoUnit.DAYS);
		var addresses = new TreeSet<String>();
		for (SecurityEvent event : events) {
			if (Instant.parse(event.occurredAt()).isBefore(cutoff))
				continue;
			String ip = event.subject().ip();
			if (allowlistedIps.contains(ip))
				continue;
			if (family == IPV4 && !ip.contains(":") || family == IPV6 && ip.contains(":"))
				addresses.add(ip);
		}
		return List.copyOf(addresses);
	}

	public static boolean validDays(int days) {
		return days >= 1 && days <= MAX_DAYS;
	}
}