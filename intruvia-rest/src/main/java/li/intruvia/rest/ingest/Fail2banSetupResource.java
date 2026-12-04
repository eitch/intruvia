// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.Supplier;

@Path("fail2ban/setup.sh")
public final class Fail2banSetupResource {
	private static final String ASSET = "/li/intruvia/rest/ingest/fail2ban/setup.sh";
	private final Supplier<InputStream> asset;

	public Fail2banSetupResource() {
		this(() -> Fail2banSetupResource.class.getResourceAsStream(ASSET));
	}

	Fail2banSetupResource(Supplier<InputStream> asset) {
		this.asset = asset;
	}

	@GET
	public Response download() {
		try (InputStream input = this.asset.get()) {
			if (input == null)
				throw new IOException("Setup launcher unavailable");
			byte[] bytes = input.readAllBytes();
			if (bytes.length == 0)
				throw new IOException("Setup launcher empty");
			return Response
					.ok(bytes, "text/x-shellscript; charset=UTF-8")
					.header("Cache-Control", "no-store")
					.header("X-Content-Type-Options", "nosniff")
					.build();
		} catch (IOException e) {
			return IngestHttp.error(503, "unavailable", "Setup launcher unavailable");
		}
	}
}