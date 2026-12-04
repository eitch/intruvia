// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import li.intruvia.core.ingest.InvalidEventException;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class CrowdSecRequestParserTest {
	private static final String ALERT = """
			{"id":42,"scenario":"crowdsecurity/ssh-bf","start_at":"2026-10-04T12:00:00Z",
			"source":{"scope":"Ip","value":"203.0.113.42","as_number":64512},
			"stop_at":"2026-10-04T12:05:00Z","events":[{"meta":{"discarded":"not retained"}}],
			"decisions":[{"type":"ban","duration":"4h"}],"message":"synthetic alert"}
			""";
	private final CrowdSecRequestParser parser = new CrowdSecRequestParser();

	private String batch(String... alerts) {
		return "[" + String.join(",", alerts) + "]";
	}

	private java.util.List<li.intruvia.core.ingest.CrowdSecEvent> parse(String json) throws IOException {
		return this.parser.parse(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
	}

	private void reject(String json) {
		InvalidEventException failure = assertThrows(InvalidEventException.class, () -> parse(json));
		assertFalse(failure.isOversized());
		assertEquals("Invalid event payload", failure.getMessage());
		assertNull(failure.getCause());
	}

	@Test
	public void parsesWholeAlertBatchesAndDropsUnneededAlertMetadata() throws IOException {
		String withoutId = """
				{"scenario":"crowdsecurity/http-scan","start_at":"2026-10-04T14:00:00+02:00",
				"source":{"scope":"Ip","value":"2001:0db8::42","country":"ZZ"}}
				""";
		var events = parse(batch(ALERT, withoutId));

		assertEquals(2, events.size());
		assertEquals(42L, events.getFirst().alertId().longValue());
		assertEquals("203.0.113.42", events.getFirst().ip());
		assertEquals("crowdsecurity/ssh-bf", events.getFirst().scenario());
		assertEquals("2026-10-04T12:00:00Z", events.get(1).occurredAt().toString());
		assertNull(events.get(1).alertId());
	}

	@Test
	public void stableIdsAndDigestsSurviveEquivalentAlertRepresentations() throws IOException {
		String equivalent = ALERT
				.replace("203.0.113.42", "::ffff:cb00:712a")
				.replace("2026-10-04T12:00:00Z", "2026-10-04T14:00:00+02:00");
		var original = parse(batch(ALERT)).getFirst();
		var retry = parse(batch(equivalent)).getFirst();
		assertEquals(original.eventId(), retry.eventId());
		assertEquals(original.payloadDigest(), retry.payloadDigest());
	}

	@Test
	public void rejectsInvalidBatchesBeforeReturningAnyAlerts() {
		for (String invalid : new String[]{"", "null", "{}", "[]", batch(ALERT, "{}"), batch(ALERT + ALERT),
				batch(ALERT.replace("\"Ip\"", "\"Range\"")), batch(ALERT.replace("203.0.113.42", "203.0.113.0/24")),
				batch(ALERT.replace("\"id\":42", "\"id\":-1")), batch(ALERT.replace("\"id\":42", "\"id\":1.5")),
				batch(ALERT.replace("\"start_at\":\"2026-10-04T12:00:00Z\"", "\"start_at\":\"not-a-time\"")),
				batch(ALERT.replace("\"scope\":\"Ip\"", "\"scope\":\"Ip\",\"scope\":\"Ip\""))})
			reject(invalid);
	}

	@Test
	public void enforcesBodyAndAlertCountBoundsAndStrictUtf8() throws IOException {
		String oneAlert = batch(ALERT);
		var bodyLimited = new CrowdSecRequestParser(oneAlert.length(), 2);
		assertEquals(1, bodyLimited.parse(new ByteArrayInputStream(oneAlert.getBytes(StandardCharsets.UTF_8))).size());
		assertTrue(assertThrows(InvalidEventException.class, () -> bodyLimited.parse(
				new ByteArrayInputStream((batch(ALERT) + " ").getBytes(StandardCharsets.UTF_8)))).isOversized());
		var countLimited = new CrowdSecRequestParser(4096, 1);
		assertThrows(InvalidEventException.class, () -> countLimited.parse(
				new ByteArrayInputStream(batch(ALERT, ALERT).getBytes(StandardCharsets.UTF_8))));
		byte[] malformed = batch(ALERT).getBytes(StandardCharsets.UTF_8);
		malformed[2] = (byte) 0xff;
		assertThrows(InvalidEventException.class, () -> this.parser.parse(new ByteArrayInputStream(malformed)));
		assertThrows(IllegalArgumentException.class, () -> new CrowdSecRequestParser(0, 1));
		assertThrows(IllegalArgumentException.class, () -> new CrowdSecRequestParser(1, 0));
	}
}
