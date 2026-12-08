// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import org.junit.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static li.intruvia.core.read.FirewallIpFeedArgument.Family.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FirewallIpFeedServiceTest {
	private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

	@Test
	public void includesCutoffAndDeduplicatesCanonicalAddressesByFamily() {
		var events = List.of(
				event("203.0.113.10", NOW.minusSeconds(7 * 86400)),
				event("203.0.113.2", NOW.minusSeconds(1)),
				event("203.0.113.10", NOW),
				event("2001:db8::2", NOW.minusSeconds(10)),
				event("2001:db8::1", NOW.minusSeconds(30 * 86400)));

		assertEquals(List.of("203.0.113.10", "203.0.113.2"),
				FirewallIpFeedService.collect(events, IPV4, 7, NOW));
		assertEquals(List.of("2001:db8::1", "2001:db8::2"),
				FirewallIpFeedService.collect(events, IPV6, 30, NOW));
	}

	@Test
	public void excludesAddressesOlderThanTheRequestedWindow() {
		var events = List.of(
				event("192.0.2.1", NOW.minusSeconds(7 * 86400 + 1)),
				event("192.0.2.2", NOW.minusSeconds(30 * 86400 + 1)));

		assertTrue(FirewallIpFeedService.collect(events, IPV4, 7, NOW).isEmpty());
		assertEquals(List.of("192.0.2.1"), FirewallIpFeedService.collect(events, IPV4, 30, NOW));
	}

	@Test
	public void omitsAllowlistedAddressesIndependentlyForBothFamilies() {
		var events = List.of(
				event("203.0.113.10", NOW),
				event("203.0.113.20", NOW),
				event("2001:db8::1", NOW),
				event("2001:db8::2", NOW));

		assertEquals(List.of("203.0.113.20"),
				FirewallIpFeedService.collect(events, IPV4, 7, NOW, Set.of("203.0.113.10")));
		assertEquals(List.of("2001:db8::2"),
				FirewallIpFeedService.collect(events, IPV6, 7, NOW, Set.of("2001:db8::1")));
	}

	@Test
	public void acceptsOnlySupportedAgeBounds() {
		assertFalse(FirewallIpFeedService.validDays(0));
		assertTrue(FirewallIpFeedService.validDays(1));
		assertTrue(FirewallIpFeedService.validDays(30));
		assertFalse(FirewallIpFeedService.validDays(31));
}

	private static SecurityEvent event(String ip, Instant occurredAt) {
		return new SecurityEvent(1, UUID.randomUUID(), "1",
				new SecurityEvent.Source("fail2ban", "test", UUID.randomUUID()), "network.security", "ban",
				occurredAt.toString(), NOW.toString(), new SecurityEvent.Subject(ip), new SecurityEvent.Observer("test"),
				new SecurityEvent.Attributes(new SecurityEvent.Fail2ban("sshd", null)),
				new SecurityEvent.Geo(GeoStatus.UNAVAILABLE, null, null, null, null, null, null, null, null, null, null,
						null));
	}
}