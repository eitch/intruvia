// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.ingest;

import li.intruvia.core.model.SecurityEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * Validated producer data normalized for the shared ingestion pipeline.
 */
public interface IngestEvent {
	UUID eventId();

	Instant occurredAt();

	String ip();

	String payloadDigest();

	SecurityEvent toEvent(String authenticatedInstanceId, UUID id, long sequence, Instant receivedAt,
			SecurityEvent.Geo geo);
}
