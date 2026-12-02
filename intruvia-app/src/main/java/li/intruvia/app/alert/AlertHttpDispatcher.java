// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import com.google.gson.Gson;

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
		String body = GSON.toJson(new GotifyMessage(title, message, priority));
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

	private record GotifyMessage(String title, String message, int priority) {
	}
}