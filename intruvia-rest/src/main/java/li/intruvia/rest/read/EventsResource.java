// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.read;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.core.UriInfo;
import li.intruvia.core.read.EventMetricsService;
import li.intruvia.core.read.EventReadArgument;
import li.intruvia.core.read.EventReadResult;
import li.intruvia.core.read.EventReadSearch;
import li.intruvia.rest.ingest.IngestHttp;
import li.intruvia.rest.session.ViewerAuthenticationFilter.Identity;
import li.intruvia.rest.session.ViewerRead;
import li.strolch.agent.api.StrolchAgent;
import li.strolch.exception.StrolchException;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.privilege.base.AccessDeniedException;
import li.strolch.service.api.ServiceHandler;
import li.strolch.service.api.ServiceResultState;
import li.strolch.utils.concurrent.ElementLockingException;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.function.Supplier;

@Path("events")
@ViewerRead
public final class EventsResource {
	private final Supplier<ServiceHandler> services;
	private final Supplier<StrolchAgent> agents;

	public EventsResource(Supplier<ServiceHandler> services, Supplier<StrolchAgent> agents) {
		this.services = services;
		this.agents = agents;
	}

	@GET
	@Path("snapshot")
	public Response snapshot(@Context UriInfo uri, @Context SecurityContext security) {
		return read(uri, security, true);
	}

	@GET
	@Path("metrics")
	public Response metrics(@Context UriInfo uri, @Context SecurityContext security) {
		if (!uri.getQueryParameters().isEmpty())
			return IngestHttp.error(400, "invalid_request", "Event metrics do not accept query parameters");
		var identity = (Identity) security.getUserPrincipal();
		var result = this.services
				.get()
				.doService(identity.certificate(), new EventMetricsService(),
						new EventReadArgument(true, 0, null, 1000));
		if (result.getState() == ServiceResultState.ACCESS_DENIED)
			return IngestHttp.error(403, "viewer_access_denied", "Event read permission required");
		return switch (result.outcome()) {
			case OK -> IngestHttp.json(200, result.body());
			case INVALID -> IngestHttp.error(400, "invalid_request", "Invalid event metrics request");
			case EXPIRED -> IngestHttp.error(503, "events_unavailable", "Event metrics unavailable");
			case UNAVAILABLE -> IngestHttp.error(503, "events_unavailable", "Event metrics unavailable");
		};
	}

	@GET
	public Response history(@Context UriInfo uri, @Context SecurityContext security) {
		return read(uri, security, false);
	}

	@GET
	@Path("search")
	public Response search(@Context UriInfo uri, @Context SecurityContext security) {
		return read(uri, security, false, true);
	}

	private Response read(UriInfo uri, SecurityContext security, boolean snapshot) {
		return read(uri, security, snapshot, false);
	}

	private Response read(UriInfo uri, SecurityContext security, boolean snapshot, boolean search) {
		EventReadArgument argument;
		try {
			var query = uri.getQueryParameters();
			Set<String> allowed = snapshot ? Set.of("limit") :
					search ? Set.of("ip", "machine", "after", "through", "limit", "order", "cursor") :
							Set.of("after", "through", "limit", "since");
			if (!allowed.containsAll(query.keySet()) || query.values().stream().anyMatch(values -> values.size() != 1))
				throw new IllegalArgumentException();
			String ip = search ? query.getFirst("ip") : null;
			String machineId = search ? query.getFirst("machine") : null;
			String order = search ? query.getFirst("order") : null;
			boolean newestFirst = "occurred-desc".equals(order);
			if (search && (ip == null) == (machineId == null))
				throw new IllegalArgumentException();
			if (search && query.containsKey("after") != query.containsKey("through"))
				throw new IllegalArgumentException();
			if (search && order != null && !newestFirst
					|| search && query.containsKey("cursor") && !newestFirst
					|| newestFirst && (query.containsKey("after") || query.containsKey("through")))
				throw new IllegalArgumentException();
			int limit = query.containsKey("limit") ? Math.toIntExact(decimal(query.getFirst("limit"))) :
					snapshot ? 1000 : 500;
			if (limit < 1 || limit > 1000)
				throw new IllegalArgumentException();
			long after = snapshot || search && !query.containsKey("after") ? 0 : decimal(query.getFirst("after"));
			Long through = query.containsKey("through") ? decimal(query.getFirst("through")) : null;
			Instant since = query.containsKey("since") ? instant(query.getFirst("since")) : null;
			argument = new EventReadArgument(snapshot, after, through, limit, ip, machineId, since, newestFirst,
					query.getFirst("cursor"));
		} catch (IllegalArgumentException | ArithmeticException e) {
			return invalid();
		}
		var identity = (Identity) security.getUserPrincipal();
		EventReadResult result;
		try (var tx = this.agents
				.get()
				.openTx(identity.certificate(), "Event read", true)
				.rollbackOnFailure()) {
			result = new EventReadSearch().read(tx, argument);
		} catch (AccessDeniedException e) {
			return IngestHttp.error(403, "viewer_access_denied", "Event read permission required");
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			result = new EventReadResult(EventReadResult.Outcome.UNAVAILABLE, null);
		}
		return switch (result.outcome()) {
			case OK -> IngestHttp.json(200, result.body());
			case INVALID -> invalid();
			case EXPIRED -> IngestHttp.error(410, "resync_required",
					search ? "Search cursor expired; start a new search" :
							"Replay cursor expired; load a new snapshot");
			case UNAVAILABLE -> IngestHttp.error(503, "events_unavailable", "Event reads unavailable");
		};
	}

	private static long decimal(String value) {
		if (value == null || value.length() > 19 || !value.matches("0|[1-9][0-9]*"))
			throw new IllegalArgumentException();
		return Long.parseLong(value);
	}

	private static Instant instant(String value) {
		if (value == null || value.length() > 40 || !value.endsWith("Z"))
			throw new IllegalArgumentException();
		try {
			return Instant.parse(value);
		} catch (DateTimeParseException e) {
			throw new IllegalArgumentException(e);
		}
	}

	private static Response invalid() {
		return IngestHttp.error(400, "invalid_request", "Invalid event bound, limit, or cursor");
	}
}
