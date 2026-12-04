// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.CrowdSecEvent;
import li.intruvia.core.ingest.IngestArgument;
import li.intruvia.core.ingest.IngestService;
import li.intruvia.core.ingest.InvalidEventException;
import li.intruvia.rest.auth.MachineAuthenticationFilter.Identity;
import li.intruvia.rest.auth.MachineIngest;
import li.strolch.service.api.ServiceHandler;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.List;
import java.util.function.Supplier;

@Path("crowdsec/events")
@MachineIngest
public final class CrowdSecResource {
	private final Supplier<ServiceHandler> services;
	private final MachineIdentities identities;
	private final IngestionLimits limits;
	private final CrowdSecRequestParser parser;
	private final InstanceAdmission admission;

	public CrowdSecResource(Supplier<ServiceHandler> services, MachineIdentities identities, IngestionLimits limits,
			InstanceAdmission admission) {
		this.services = services;
		this.identities = identities;
		this.limits = limits;
		this.parser = new CrowdSecRequestParser(limits.crowdsecBodyBytes(), limits.crowdsecBatchEvents());
		this.admission = admission;
	}

	@POST
	public Response ingest(InputStream input, @Context SecurityContext security, @Context HttpHeaders headers) {
		Identity identity = (Identity) security.getUserPrincipal();
		try {
			var media = headers.getMediaType();
			if (media == null || !media.getType().equalsIgnoreCase("application") || !media
					.getSubtype()
					.equalsIgnoreCase("json") || !media
					.getParameters()
					.getOrDefault("charset", "UTF-8")
					.equalsIgnoreCase("UTF-8") || headers.getHeaderString("Content-Encoding") != null)
				return IngestHttp.error(415, "unsupported_media_type", "UTF-8 application/json required");
			List<CrowdSecEvent> events = this.parser.parse(input);
			int created = 0;
			int duplicates = 0;
			for (CrowdSecEvent event : events) {
				int retry = this.admission.acquire(identity.instanceId());
				if (retry > 0)
					return IngestHttp.limited(retry);
				var result = this.services
						.get()
						.doService(identity.certificate(),
								new IngestService(this.identities, Clock.systemUTC(), this.limits.agePolicy(), null),
								new IngestArgument(event));
				if (result.getState() == li.strolch.service.api.ServiceResultState.ACCESS_DENIED)
					return IngestHttp.error(403, "forbidden", "Ingestion permission required");
				switch (result.outcome()) {
					case CREATED -> created++;
					case DUPLICATE -> duplicates++;
					case CONFLICT -> {
						return IngestHttp.error(409, "event_conflict", "Alert ID already used with different payload");
					}
					case INVALID -> {
						return IngestHttp.error(400, "invalid_event", "Invalid event payload");
					}
					case FORBIDDEN -> {
						return IngestHttp.error(403, "forbidden", "Ingestion permission and server identity required");
					}
					case CAPACITY -> {
						return Response
								.fromResponse(IngestHttp.error(429, "receipt_capacity", "Receipt capacity reached"))
								.header("Retry-After", 86400)
								.build();
					}
					case UNAVAILABLE -> {
						return IngestHttp.error(503, "unavailable", "Ingestion unavailable");
					}
				}
			}
			return IngestHttp.json(200, new BatchResponse(events.size(), created, duplicates));
		} catch (InvalidEventException e) {
			return IngestHttp.error(e.isOversized() ? 413 : 400, e.isOversized() ? "body_too_large" : "invalid_event",
					e.getMessage());
		} catch (IOException e) {
			return IngestHttp.error(400, "invalid_event", "Cannot read event body");
		}
	}

	private record BatchResponse(int accepted, int created, int duplicates) {
	}
}
