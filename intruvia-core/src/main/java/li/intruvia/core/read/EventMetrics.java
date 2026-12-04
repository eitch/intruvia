// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.read;

import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Immutable metrics calculated from one retained event snapshot.
 */
public record EventMetrics(long events, long uniqueIps, long countries, long cities, long servers, long jails,
                           long mapped, long failures, Map<String, Long> sourceCounts, String firstOccurredAt,
                           String lastOccurredAt, long last24h, long last7d, Map<String, Long> geoStatuses,
                           List<Ranking> topIps, List<Ranking> topCountries, List<Ranking> topCities,
						   List<Ranking> topJails, List<Ranking> topScenarios, List<Ranking> topServers,
                           List<HourBucket> hourlyActivity) {

	public EventMetrics {
		geoStatuses = Collections.unmodifiableMap(new LinkedHashMap<>(geoStatuses));
		sourceCounts = Collections.unmodifiableMap(new LinkedHashMap<>(sourceCounts));
		topIps = List.copyOf(topIps);
		topCountries = List.copyOf(topCountries);
		topCities = List.copyOf(topCities);
		topJails = List.copyOf(topJails);
		topScenarios = List.copyOf(topScenarios);
		topServers = List.copyOf(topServers);
		hourlyActivity = List.copyOf(hourlyActivity);
	}

	public record Ranking(String key, String label, long count, String country, String lastSeenAt) {
	}

	public record HourBucket(String hour, long count) {
	}

	public static EventMetrics aggregate(Iterable<SecurityEvent> events, Instant now) {
		Objects.requireNonNull(events);
		Objects.requireNonNull(now);
		var aggregation = new Aggregation(now);
		for (var event : events)
			aggregation.add(Objects.requireNonNull(event));
		return aggregation.result();
	}

	private static final class Aggregation {
		private static final int RANKING_LIMIT = 10;
		private final Instant now;
		private final Instant firstHour;
		private final long[] hourlyCounts = new long[24];
		private final Map<String, Counter> ips = new LinkedHashMap<>();
		private final Map<String, Counter> countries = new LinkedHashMap<>();
		private final Map<CityIdentity, Counter> cities = new LinkedHashMap<>();
		private final Map<String, Counter> jails = new LinkedHashMap<>();
		private final Map<String, Counter> scenarios = new LinkedHashMap<>();
		private final Map<String, Counter> servers = new LinkedHashMap<>();
		private final Map<String, Long> sourceCounts = new LinkedHashMap<>();
		private final EnumMap<GeoStatus, Long> geoStatuses = new EnumMap<>(GeoStatus.class);
		private Instant first;
		private Instant last;
		private String firstValue;
		private String lastValue;
		private long events;
		private long mapped;
		private long failures;
		private long last24h;
		private long last7d;

		private Aggregation(Instant now) {
			this.now = now;
			this.firstHour = now.truncatedTo(ChronoUnit.HOURS).minus(23, ChronoUnit.HOURS);
			for (var status : GeoStatus.values())
				this.geoStatuses.put(status, 0L);
		}

		private void add(SecurityEvent event) {
			this.events++;
			var occurredAt = Instant.parse(event.occurredAt());
			if (this.first == null
					|| occurredAt.isBefore(this.first)
					|| occurredAt.equals(this.first) && event.occurredAt().compareTo(this.firstValue) < 0) {
				this.first = occurredAt;
				this.firstValue = event.occurredAt();
			}
			if (this.last == null
					|| occurredAt.isAfter(this.last)
					|| occurredAt.equals(this.last) && event.occurredAt().compareTo(this.lastValue) > 0) {
				this.last = occurredAt;
				this.lastValue = event.occurredAt();
			}
			if (!occurredAt.isAfter(this.now)) {
				if (!occurredAt.isBefore(this.now.minus(24, ChronoUnit.HOURS)))
					this.last24h++;
				if (!occurredAt.isBefore(this.now.minus(7, ChronoUnit.DAYS)))
					this.last7d++;
				if (!occurredAt.isBefore(this.firstHour)) {
					int hour = Math.toIntExact(Duration.between(this.firstHour, occurredAt).toHours());
					if (hour >= 0 && hour < this.hourlyCounts.length)
						this.hourlyCounts[hour]++;
				}
			}

			var ip = event.subject().ip();
			var geo = event.geo();
			var country = geo.status() == GeoStatus.FOUND ? firstValue(geo.countryName(), geo.countryCode()) : null;
			add(this.ips, ip, ip, ip, country, occurredAt, event.occurredAt());
			add(this.servers, event.source().instanceId(), event.source().instanceId(), event.source().instanceId(),
					null, occurredAt, event.occurredAt());
			this.sourceCounts.merge(event.source().type(), 1L, Long::sum);
			if (event.attributes().fail2ban() != null) {
				var jail = event.attributes().fail2ban().jail();
				add(this.jails, jail, jail, jail, null, occurredAt, event.occurredAt());
				if (event.attributes().fail2ban().failures() != null)
					this.failures += event.attributes().fail2ban().failures();
			} else {
				var scenario = event.attributes().crowdsec().scenario();
				add(this.scenarios, scenario, scenario, scenario, null, occurredAt, event.occurredAt());
			}

			this.geoStatuses.merge(geo.status(), 1L, Long::sum);
			if (geo.latitude() != null && geo.longitude() != null)
				this.mapped++;
			if (geo.status() != GeoStatus.FOUND)
				return;
			var countryKey = firstValue(geo.countryCode(), geo.countryName());
			if (countryKey != null)
				add(this.countries, countryKey, countryKey, firstValue(geo.countryName(), geo.countryCode()), null,
						occurredAt, event.occurredAt());
			if (geo.city() != null && !geo.city().isBlank()) {
				var cityCountry = firstValue(geo.countryName(), geo.countryCode());
				var groupKey = new CityIdentity(geo.city(), countryKey);
				var rankKey = cityCountry == null ? geo.city() :
						geo.city() + " · " + cityCountry + " [" + countryKey + "]";
				var counter = this.cities.computeIfAbsent(groupKey, ignored -> new Counter(rankKey, geo.city()));
				counter.add(geo.city(), cityCountry, occurredAt, event.occurredAt());
			}
		}

		private EventMetrics result() {
			var statuses = new LinkedHashMap<String, Long>();
			for (var status : GeoStatus.values())
				statuses.put(status.name(), this.geoStatuses.get(status));
			return new EventMetrics(this.events, this.ips.size(), this.countries.size(), this.cities.size(),
					this.servers.size(), this.jails.size(), this.mapped, this.failures, this.sourceCounts,
					this.firstValue, this.lastValue, this.last24h, this.last7d, statuses, ranking(this.ips),
					ranking(this.countries), ranking(this.cities), ranking(this.jails), ranking(this.scenarios),
					ranking(this.servers), hourlyActivity());
		}

		private List<HourBucket> hourlyActivity() {
			var buckets = new ArrayList<HourBucket>(this.hourlyCounts.length);
			for (int hour = 0; hour < this.hourlyCounts.length; hour++)
				buckets.add(new HourBucket(this.firstHour.plus(hour, ChronoUnit.HOURS).toString(),
						this.hourlyCounts[hour]));
			return buckets;
		}

		private static void add(Map<String, Counter> counters, String groupKey, String key, String label,
				String country, Instant occurredAt, String occurredAtValue) {
			var counter = counters.computeIfAbsent(groupKey, ignored -> new Counter(key, label));
			counter.add(label, country, occurredAt, occurredAtValue);
		}

		private static List<Ranking> ranking(Map<?, Counter> counters) {
			return counters
					.values()
					.stream()
					.sorted(Comparator
							.comparingLong((Counter counter) -> counter.count)
							.reversed()
							.thenComparing(counter -> counter.key))
					.limit(RANKING_LIMIT)
					.map(Counter::ranking)
					.toList();
		}

		private record CityIdentity(String city, String country) {
		}
	}

	private static final class Counter {
		private final String key;
		private String label;
		private long count;
		private String country;
		private Instant lastSeen;
		private String lastSeenAt;

		private Counter(String key, String label) {
			this.key = key;
			this.label = label;
		}

		private void add(String label, String country, Instant occurredAt, String occurredAtValue) {
			this.count++;
			if (this.lastSeen == null
					|| occurredAt.isAfter(this.lastSeen)
					|| occurredAt.equals(this.lastSeen) && occurredAtValue.compareTo(this.lastSeenAt) > 0) {
				this.lastSeen = occurredAt;
				this.lastSeenAt = occurredAtValue;
				this.label = label;
				this.country = country;
			} else if (occurredAt.equals(this.lastSeen)) {
				this.label = preferred(this.label, label);
				this.country = preferred(this.country, country);
			}
		}

		private Ranking ranking() {
			return new Ranking(this.key, this.label, this.count, this.country, this.lastSeenAt);
		}
	}

	private static String firstValue(String preferred, String fallback) {
		if (preferred != null && !preferred.isBlank())
			return preferred;
		return fallback == null || fallback.isBlank() ? null : fallback;
	}

	private static String preferred(String first, String second) {
		if (first == null)
			return second;
		if (second == null)
			return first;
		return first.compareTo(second) <= 0 ? first : second;
	}
}
