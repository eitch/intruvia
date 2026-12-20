// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import li.strolch.exception.StrolchAccessDeniedException;

/**
 * Last HTTP boundary: never serialize framework exception messages, payloads or credentials.
 */
public final class IngestExceptionMapper implements ExceptionMapper<Exception> {
	@Context
	private UriInfo uriInfo;

	@Override
	public Response toResponse(Exception exception) {
		String path = this.uriInfo == null ? null : this.uriInfo.getPath(false);
		return toResponse(exception, path);
	}

	Response toResponse(Exception exception, String path) {
		if (exception instanceof StrolchAccessDeniedException)
			return IngestHttp.error(403, "forbidden", "Ingestion permission required");
		if (exception instanceof WebApplicationException web) {
			int status = web.getResponse().getStatus();
			if (status >= 400 && status < 500)
				return IngestHttp.error(status, "invalid_request", "Request rejected");
			if (isOidcLoginPath(path) && status >= 500 && status < 600)
				return ssoUnavailable(status);
		}
		if (isOidcLoginPath(path))
			return ssoUnavailable(503);
		return IngestHttp.error(503, "unavailable", "Ingestion unavailable");
	}

	private static boolean isOidcLoginPath(String path) {
		return path != null && (path.equals("strolch/oidc/login") || path.endsWith("/strolch/oidc/login"));
	}

	private static Response ssoUnavailable(int status) {
		return IngestHttp.error(status, "sso_unavailable",
				"Single sign-on is temporarily unavailable. Try again later, contact an administrator, or use local sign-in.");
	}
}
