// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.ingest;

import li.intruvia.core.model.GeoStatus;
import li.intruvia.core.model.SecurityEvent;
import org.junit.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.Assert.*;

public class CrowdSecEventTest {
	@Test
	public void normalizesIpScopedAlertsAndUsesStableAlertIdentity() {
		var first = CrowdSecEvent.normalize(42L, "2026-10-04T14:00:00+02:00", "Ip", "::ffff:cb00:712a",
				"crowdsecurity/ssh-bf");
		var retry = CrowdSecEvent.normalize(42L, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42", "crowdsecurity/ssh-bf");
		var changed = CrowdSecEvent.normalize(42L, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42",
				"crowdsecurity/http-scan");

		assertEquals(first, retry);
		assertEquals(first.eventId(), retry.eventId());
		assertNotEquals(first.payloadDigest(), changed.payloadDigest());
		assertEquals(first.eventId(), changed.eventId());
		assertEquals("203.0.113.42", first.ip());
		assertEquals(64, first.payloadDigest().length());
	}

	@Test
	public void fallbackIdentityIsStableForAlertsWithoutAnId() {
		var first = CrowdSecEvent.normalize(null, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42", "crowdsecurity/ssh-bf");
		var retry = CrowdSecEvent.normalize(null, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42", "crowdsecurity/ssh-bf");
		var other = CrowdSecEvent.normalize(null, "2026-10-04T12:00:00Z", "Ip", "203.0.113.43", "crowdsecurity/ssh-bf");

		assertEquals(first.eventId(), retry.eventId());
		assertEquals(first.payloadDigest(), retry.payloadDigest());
		assertNotEquals(first.eventId(), other.eventId());
		assertEquals(8, first.eventId().version());
	}

	@Test
	public void buildsTrustedTypedSecurityEvent() {
		var payload = CrowdSecEvent.normalize(7L, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42", "crowdsecurity/ssh-bf");
		var geo = new SecurityEvent.Geo(GeoStatus.NOT_FOUND, null, null, null, null, null, null, null, null, null, null,
				null);
		UUID id = UUID.randomUUID();
		SecurityEvent event = payload.toEvent("trusted-instance", id, 42, Instant.parse("2026-10-04T12:00:01Z"), geo);

		assertEquals("crowdsec", event.source().type());
		assertEquals("trusted-instance", event.source().instanceId());
		assertEquals(payload.eventId(), event.source().eventId());
		assertEquals("network.security", event.category());
		assertEquals("alert", event.action());
		assertEquals("203.0.113.42", event.subject().ip());
		assertEquals(Long.valueOf(7), event.attributes().crowdsec().alertId());
		assertEquals("crowdsecurity/ssh-bf", event.attributes().crowdsec().scenario());
		assertNull(event.attributes().fail2ban());
	}

	@Test
	public void rejectsUnsupportedScopeInvalidIpTimeAndScenario() {
		assertThrows(InvalidEventException.class,
				() -> CrowdSecEvent.normalize(1L, "2026-10-04T12:00:00Z", "Range", "203.0.113.0/24",
						"crowdsecurity/ssh-bf"));
		assertThrows(InvalidEventException.class,
				() -> CrowdSecEvent.normalize(1L, "2026-10-04T12:00:00Z", "Ip", "localhost", "crowdsecurity/ssh-bf"));
		assertThrows(InvalidEventException.class,
				() -> CrowdSecEvent.normalize(1L, "2026-10-04T12:00:00", "Ip", "203.0.113.42", "crowdsecurity/ssh-bf"));
		assertThrows(InvalidEventException.class,
				() -> CrowdSecEvent.normalize(0L, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42",
						"crowdsecurity/ssh-bf"));
		assertThrows(InvalidEventException.class,
				() -> CrowdSecEvent.normalize(null, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42", ""));
		assertThrows(InvalidEventException.class,
				() -> CrowdSecEvent.normalize(null, "2026-10-04T12:00:00Z", "Ip", "203.0.113.42", "x".repeat(129)));
	}
}
