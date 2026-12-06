// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.firewall;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.core.UriInfo;
import li.intruvia.core.read.FirewallIpFeedArgument;
import li.intruvia.core.read.FirewallIpFeedResult;
import li.intruvia.core.read.FirewallIpFeedService;
import li.intruvia.rest.ingest.IngestHttp;
import li.strolch.service.api.ServiceHandler;
import li.strolch.service.api.ServiceResultState;

import java.util.Set;
import java.util.function.Supplier;

@Path("firewall/ips")
@FirewallFeed
public final class FirewallFeedResource {
	private final Supplier<ServiceHandler> services;

	public FirewallFeedResource(Supplier<ServiceHandler> services) {
		this.services = services;
	}

	@GET
	@Path("{family}")
	public Response get(@PathParam("family") String family, @Context UriInfo uri,
			@Context SecurityContext security) {
		FirewallIpFeedArgument.Family addressFamily = switch (family) {
			case "ipv4" -> FirewallIpFeedArgument.Family.IPV4;
			case "ipv6" -> FirewallIpFeedArgument.Family.IPV6;
			default -> null;
		};
		if (addressFamily == null)
			return IngestHttp.error(404, "not_found", "Firewall IP feed not found");

		var query = uri.getQueryParameters();
		if (!Set.of("days").containsAll(query.keySet()) ||
				query.values().stream().anyMatch(values -> values.size() != 1))
			return invalid();
		int days = FirewallIpFeedService.DEFAULT_DAYS;
		if (query.containsKey("days")) {
			String value = query.getFirst("days");
			if (value == null || !value.matches("(?:[1-9]|[12][0-9]|30)"))
				return invalid();
			days = Integer.parseInt(value);
		}

		var identity = (FirewallFeedAuthenticationFilter.Identity) security.getUserPrincipal();
		var result = this.services
				.get()
				.doService(identity.certificate(), new FirewallIpFeedService(), new FirewallIpFeedArgument(addressFamily, days));
		if (result.getState() == ServiceResultState.ACCESS_DENIED)
			return IngestHttp.error(403, "forbidden", "Firewall feed permission required");
		FirewallIpFeedResult feed = (FirewallIpFeedResult) result;
		if (feed.outcome() == FirewallIpFeedResult.Outcome.INVALID)
			return invalid();
		if (feed.outcome() != FirewallIpFeedResult.Outcome.OK)
			return IngestHttp.error(503, "feed_unavailable", "Firewall IP feed unavailable");
		String body = feed.addresses().isEmpty() ? "" : String.join("\n", feed.addresses()) + "\n";
		return Response
				.ok(body, MediaType.TEXT_PLAIN_TYPE.withCharset("utf-8"))
				.header("Cache-Control", "no-store")
				.header("Pragma", "no-cache")
				.header("X-Content-Type-Options", "nosniff")
				.build();
	}

	private static Response invalid() {
		return IngestHttp.error(400, "invalid_request", "Invalid firewall IP feed query");
	}
}