// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import org.junit.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class EventMetricsTest {
	private static final Instant NOW = Instant.parse("2026-03-15T12:34:56Z");

	@Test
	public void ranksByCountThenKeyAndCountsUniqueValues() {
		var events = List.of(event("1", "198.51.100.2", "alpha", "host-b", "ssh", "2026-03-15T10:00:00Z",
						found("US", "United States", "Boston")),
				event("2", "198.51.100.1", "beta", "host-a", "web", "2026-03-15T11:00:00Z",
						found("GB", "United Kingdom", "London")),
				event("3", "198.51.100.2", "alpha", "host-b", "ssh", "2026-03-15T12:00:00Z",
						found("US", "United States", "Boston")),
				event("4", "198.51.100.1", "beta", "host-a", "web", "2026-03-15T12:10:00Z",
						found("GB", "United Kingdom", "London")));

		var result = EventMetrics.aggregate(events, NOW);

		assertEquals(4, result.events());
		assertEquals(2, result.uniqueIps());
		assertEquals(2, result.countries());
		assertEquals(2, result.cities());
		assertEquals(2, result.servers());
		assertEquals(2, result.jails());
		assertEquals(List.of("198.51.100.1", "198.51.100.2"),
				result.topIps().stream().map(EventMetrics.Ranking::key).toList());
		assertEquals(List.of(2L, 2L), result.topIps().stream().map(EventMetrics.Ranking::count).toList());
		assertEquals("2026-03-15T12:10:00Z", result.topIps().getFirst().lastSeenAt());
		assertEquals("United Kingdom", result.topIps().getFirst().country());
		assertEquals(List.of("alpha", "beta"), result.topJails().stream().map(EventMetrics.Ranking::key).toList());
	}

	@Test
	public void excludesMissingAndUnmappedGeoFromCountryAndCityRankings() {
		var events = List.of(event("1", "198.51.100.1", "ssh", "host-a", "ssh", "2026-03-15T10:00:00Z",
						found(null, "", "No country")),
				event("2", "198.51.100.2", "ssh", "host-a", "ssh", "2026-03-15T11:00:00Z",
						geo(GeoStatus.NOT_FOUND, "US", "United States", "Hidden City", null, null)),
				event("3", "198.51.100.3", "ssh", "host-a", "ssh", "2026-03-15T12:00:00Z",
						geo(GeoStatus.FOUND, null, null, null, null, null)));

		var result = EventMetrics.aggregate(events, NOW);

		assertEquals(3, result.events());
		assertEquals(3, result.uniqueIps());
		assertEquals(0, result.countries());
		assertEquals(1, result.cities());
		assertEquals(List.of("No country"), result.topCities().stream().map(EventMetrics.Ranking::label).toList());
		assertEquals(1L, result.geoStatuses().get("NOT_FOUND").longValue());
		assertEquals(2L, result.geoStatuses().get("FOUND").longValue());
	}

	@Test
	public void countsInclusiveWindowsAndReturnsTwentyFourOrderedHourlyBuckets() {
		var events = List.of(event("1", "198.51.100.1", "ssh", "host-a", "ssh", "2026-03-08T12:34:56Z",
						geo(GeoStatus.NOT_FOUND, null, null, null, null, null)),
				event("2", "198.51.100.2", "ssh", "host-a", "ssh", "2026-03-14T12:34:56Z",
						geo(GeoStatus.NOT_FOUND, null, null, null, null, null)),
				event("3", "198.51.100.3", "ssh", "host-a", "ssh", "2026-03-15T11:10:00Z",
						geo(GeoStatus.NOT_FOUND, null, null, null, null, null)),
				event("4", "198.51.100.4", "ssh", "host-a", "ssh", "2026-03-15T12:00:00Z",
						geo(GeoStatus.NOT_FOUND, null, null, null, null, null)),
				event("5", "198.51.100.5", "ssh", "host-a", "ssh", "2026-03-15T13:00:00Z",
						geo(GeoStatus.NOT_FOUND, null, null, null, null, null)));

		var result = EventMetrics.aggregate(events, NOW);

		assertEquals(5, result.events());
		assertEquals(3, result.last24h());
		assertEquals(4, result.last7d());
		assertEquals("2026-03-08T12:34:56Z", result.firstOccurredAt());
		assertEquals("2026-03-15T13:00:00Z", result.lastOccurredAt());
		assertEquals(24, result.hourlyActivity().size());
		assertEquals("2026-03-14T13:00:00Z", result.hourlyActivity().getFirst().hour());
		assertEquals("2026-03-15T12:00:00Z", result.hourlyActivity().getLast().hour());
		assertEquals(1L, result.hourlyActivity().get(22).count());
		assertEquals(1L, result.hourlyActivity().getLast().count());
		assertEquals(15L, result.failures());
	}

	@Test
	public void emptyInputHasZeroMetricsAndNoOccurrenceBounds() {
		var result = EventMetrics.aggregate(List.of(), NOW);

		assertEquals(0, result.events());
		assertEquals(0, result.uniqueIps());
		assertNull(result.firstOccurredAt());
		assertNull(result.lastOccurredAt());
		assertEquals(24, result.hourlyActivity().size());
		assertEquals(0L, result.geoStatuses().get("ERROR").longValue());
	}

	@Test
	public void aggregatesSourcesAndScenariosWithoutCountingCrowdSecAsJailsOrFailures() {
		var fail2ban = event("1", "198.51.100.1", "host-a", "host-a", "ssh", "2026-03-15T10:00:00Z",
				geo(GeoStatus.NOT_FOUND, null, null, null, null, null));
		var crowdSec = new SecurityEvent(1, UUID.randomUUID(), "2",
				new SecurityEvent.Source("crowdsec", "host-b", UUID.randomUUID()), "network.security", "alert",
				"2026-03-15T11:00:00Z", "2026-03-15T11:00:00Z", new SecurityEvent.Subject("198.51.100.2"),
				new SecurityEvent.Observer("host-b"),
				new SecurityEvent.Attributes(new SecurityEvent.CrowdSec(12L, "crowdsecurity/ssh-bf")),
				geo(GeoStatus.NOT_FOUND, null, null, null, null, null));

		var result = EventMetrics.aggregate(List.of(fail2ban, crowdSec), NOW);

		assertEquals(Map.of("fail2ban", 1L, "crowdsec", 1L), result.sourceCounts());
		assertEquals(1, result.jails());
		assertEquals(3L, result.failures());
		assertEquals(List.of("crowdsecurity/ssh-bf"),
				result.topScenarios().stream().map(EventMetrics.Ranking::key).toList());
	}

	private static SecurityEvent event(String sequence, String ip, String jail, String server, String sourceEventId,
			String occurredAt, SecurityEvent.Geo geo) {
		return new SecurityEvent(1, UUID.randomUUID(), sequence,
				new SecurityEvent.Source("fail2ban", server, UUID.nameUUIDFromBytes(sourceEventId.getBytes())),
				"SECURITY", "BAN", occurredAt, occurredAt, new SecurityEvent.Subject(ip),
				new SecurityEvent.Observer(server), new SecurityEvent.Attributes(new SecurityEvent.Fail2ban(jail, 3)),
				geo);
	}

	private static SecurityEvent.Geo found(String countryCode, String countryName, String city) {
		return geo(GeoStatus.FOUND, countryCode, countryName, city, 42.0, -71.0);
	}

	private static SecurityEvent.Geo geo(GeoStatus status, String countryCode, String countryName, String city,
			Double latitude, Double longitude) {
		return new SecurityEvent.Geo(status, countryCode, countryName, null, city, latitude, longitude, null, null,
				null, null, null);
	}
}
