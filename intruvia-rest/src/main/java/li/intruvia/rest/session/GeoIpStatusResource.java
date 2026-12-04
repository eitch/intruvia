// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import li.intruvia.rest.ingest.IngestHttp;

import java.util.function.Supplier;

@Path("admin/geoip")
@ViewerRead
public final class GeoIpStatusResource {
	private static final String ADMIN = "intruvia:admin";
	private final ViewerSessions sessions;
	private final Supplier<Object> snapshot;

	public GeoIpStatusResource(ViewerSessions sessions, Supplier<Object> snapshot) {
		this.sessions = sessions;
		this.snapshot = snapshot;
	}

	@GET
	public Response get(@Context SecurityContext security) {
		if (security == null || !(
				security.getUserPrincipal() instanceof ViewerAuthenticationFilter.Identity(
						li.strolch.privilege.model.Certificate certificate
				)))
			throw ViewerHttp.failure(401);
		this.sessions.requirePrivilege(certificate, ADMIN);
		return IngestHttp.json(200, this.snapshot.get());
	}
}