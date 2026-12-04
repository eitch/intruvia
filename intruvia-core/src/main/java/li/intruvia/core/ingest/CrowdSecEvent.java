// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.ingest;

import li.intruvia.core.model.SecurityEvent;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * A normalized IP-scoped CrowdSec alert; arbitrary alert metadata is deliberately discarded.
 */
public record CrowdSecEvent(Long alertId, Instant occurredAt, String ip, String scenario) implements IngestEvent {
	public CrowdSecEvent {
		Objects.requireNonNull(occurredAt);
		ip = IpLiteral.normalize(ip);
		if (alertId != null && alertId <= 0 || !validScenario(scenario))
			throw new InvalidEventException(false);
	}

	public static CrowdSecEvent normalize(Long alertId, String startAt, String scope, String ip, String scenario) {
		if (alertId != null && alertId <= 0
				|| !"Ip".equals(scope)
				|| startAt == null
				|| !startAt.matches(
				"[0-9]{4}-[0-9]{2}-[0-9]{2}[Tt][0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?([Zz]|[+-][0-9]{2}:[0-9]{2})")
				|| !validScenario(scenario))
			throw new InvalidEventException(false);
		try {
			return new CrowdSecEvent(alertId, OffsetDateTime.parse(startAt).toInstant(), ip, scenario);
		} catch (DateTimeParseException e) {
			throw new InvalidEventException(false);
		}
	}

	@Override
	public UUID eventId() {
		return this.alertId == null ?
				uuid("intruvia.crowdsec.fallback.v1", this.occurredAt.toString(), this.ip, this.scenario) :
				uuid("intruvia.crowdsec.alert.v1", this.alertId.toString());
	}

	/**
	 * SHA-256 over versioned, length-prefixed normalized fields.
	 */
	@Override
	public String payloadDigest() {
		return HexFormat
				.of()
				.formatHex(digest("intruvia.crowdsec.v1", this.alertId == null ? null : this.alertId.toString(),
						this.occurredAt.toString(), "alert", this.ip, this.scenario));
	}

	@Override
	public SecurityEvent toEvent(String authenticatedInstanceId, UUID id, long sequence, Instant receivedAt,
			SecurityEvent.Geo geo) {
		Objects.requireNonNull(authenticatedInstanceId);
		return new SecurityEvent(1, id, Long.toString(sequence),
				new SecurityEvent.Source("crowdsec", authenticatedInstanceId, eventId()), "network.security", "alert",
				this.occurredAt.toString(), receivedAt.toString(), new SecurityEvent.Subject(this.ip),
				new SecurityEvent.Observer(authenticatedInstanceId),
				new SecurityEvent.Attributes(new SecurityEvent.CrowdSec(this.alertId, this.scenario)), geo);
	}

	private static boolean validScenario(String value) {
		return value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= 128 && value
				.codePoints()
				.noneMatch(
						character -> Character.isISOControl(character) || character >= 0xd800 && character <= 0xdfff);
	}

	private static UUID uuid(String... fields) {
		ByteBuffer bytes = ByteBuffer.wrap(digest(fields));
		long most = bytes.getLong();
		long least = bytes.getLong();
		most = (most & 0xffffffffffff0fffL) | 0x0000000000008000L;
		least = (least & 0x3fffffffffffffffL) | 0x8000000000000000L;
		return new UUID(most, least);
	}

	private static byte[] digest(String... fields) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			for (String field : fields) {
				byte[] bytes = field == null ? new byte[0] : field.getBytes(StandardCharsets.UTF_8);
				digest.update(ByteBuffer.allocate(4).putInt(field == null ? -1 : bytes.length).array());
				digest.update(bytes);
			}
			return digest.digest();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Required SHA-256 algorithm unavailable", e);
		}
	}
}
