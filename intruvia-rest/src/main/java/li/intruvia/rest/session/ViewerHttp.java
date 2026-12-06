// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import jakarta.ws.rs.core.Response;
import li.intruvia.rest.dto.ApiError;
import li.intruvia.rest.ingest.IngestHttp;

final class ViewerHttp {
	private ViewerHttp() {
	}

	static ViewerException failure(int status) {
		String message = switch (status) {
			case 400 -> "The request is invalid. Check that required fields and values use the expected format.";
			case 401 -> "Your session has expired or is missing. Sign in again to continue.";
			case 403 -> "You do not have permission to perform this action.";
			case 404 -> "The requested administration item was not found. Reload and try again.";
			case 409 -> "This change conflicts with the current state. Reload the page and try again.";
			case 413 -> "The request is too large. Reduce the submitted data and try again.";
			case 415 -> "This request must use UTF-8 JSON.";
			case 429 -> "Too many requests were made. Wait briefly, then try again.";
			case 500, 503 ->
					"Intruvia is temporarily unable to complete this operation. Try again later or contact your administrator.";
			default -> "Intruvia could not complete the request. Try again later.";
		};
		return failure(status, code(status), message);
	}

	static ViewerException failure(int status, String message) {
		return failure(status, code(status), message);
	}

	private static String code(int status) {
		return switch (status) {
			case 400 -> "invalid_request";
			case 401 -> "authentication_required";
			case 403 -> "viewer_access_denied";
			case 404 -> "not_found";
			case 409 -> "conflict";
			case 413 -> "body_too_large";
			case 415 -> "unsupported_media_type";
			case 429 -> "rate_limited";
			case 500, 503 -> "administration_unavailable";
			default -> "session_unavailable";
		};
	}

	static ViewerException failure(int status, String code, String message) {
		return failure(status, code, message, li.intruvia.rest.ops.RequestIds.current());
	}

	static ViewerException failure(int status, String code, String message, String requestId) {
		Response response = IngestHttp.json(status,
				new ApiError(new ApiError.Error(code, message, requestId)));
		return new ViewerException(response);
	}
}
