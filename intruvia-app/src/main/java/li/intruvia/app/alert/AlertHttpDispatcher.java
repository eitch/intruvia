// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

final class AlertHttpDispatcher {
	private static final Gson GSON = new Gson();
	private final AlertingConfiguration configuration;
	private final HttpClient client;

	AlertHttpDispatcher(AlertingConfiguration configuration) {
		this.configuration = configuration;
		this.client = HttpClient
				.newBuilder()
				.connectTimeout(Duration.ofSeconds(3))
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();
	}

	int send(String title, String message, int priority) throws IOException, InterruptedException {
		return send(title, message, priority, false);
	}

	int send(String title, String message, int priority, boolean markdown) throws IOException, InterruptedException {
		String body = GSON.toJson(new GotifyMessage(title, message, priority, markdown ? markdownExtras() : null));
		HttpRequest.Builder request = HttpRequest
				.newBuilder(this.configuration.endpoint())
				.timeout(Duration.ofSeconds(5))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body));
		if (this.configuration.authenticationHeaderName() != null)
			request.header(this.configuration.authenticationHeaderName(),
					this.configuration.authenticationHeaderValue());
		HttpResponse<Void> response = this.client.send(request.build(), HttpResponse.BodyHandlers.discarding());
		return response.statusCode();
	}

	private static JsonObject markdownExtras() {
		JsonObject display = new JsonObject();
		display.addProperty("contentType", "text/markdown");
		JsonObject extras = new JsonObject();
		extras.add("client::display", display);
		return extras;
	}

	private record GotifyMessage(String title, String message, int priority, JsonObject extras) {
	}
}