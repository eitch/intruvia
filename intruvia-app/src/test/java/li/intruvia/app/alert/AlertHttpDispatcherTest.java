// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AlertHttpDispatcherTest {
	@Test
	public void postsGotifyJsonWithConfiguredAuthenticationAndDoesNotFollowRedirects() throws Exception {
		var received = new AtomicReference<String>();
		var token = new AtomicReference<String>();
		var redirectTargetCalls = new AtomicInteger();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/message", exchange -> {
			received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			token.set(exchange.getRequestHeaders().getFirst("X-Gotify-Key"));
			exchange.sendResponseHeaders(201, -1);
			exchange.close();
		});
		server.createContext("/redirect", exchange -> {
			exchange.getResponseHeaders().add("Location", "/target");
			exchange.sendResponseHeaders(307, -1);
			exchange.close();
		});
		server.createContext("/target", exchange -> {
			redirectTargetCalls.incrementAndGet();
			exchange.sendResponseHeaders(204, -1);
			exchange.close();
		});
		server.start();
		try {
			String base = "http://127.0.0.1:" + server.getAddress().getPort();
			var dispatcher = new AlertHttpDispatcher(configuration(URI.create(base + "/message")));
			assertEquals(201, dispatcher.send("Intruvia event", "Security event 7", 6));
			var json = JsonParser.parseString(received.get()).getAsJsonObject();
			assertEquals("Intruvia event", json.get("title").getAsString());
			assertEquals("Security event 7", json.get("message").getAsString());
			assertTrue(json.get("priority").isJsonPrimitive());
			assertTrue(json.get("priority").getAsJsonPrimitive().isNumber());
			assertEquals(6, json.get("priority").getAsInt());
			assertTrue(!json.has("extras"));
			assertEquals("test-application-token", token.get());
			assertEquals(201, dispatcher.send("Intruvia event", "Security event 7", 6, true));
			var markdown = JsonParser.parseString(received.get()).getAsJsonObject();
			assertEquals("text/markdown", markdown.getAsJsonObject("extras").getAsJsonObject("client::display")
					.get("contentType").getAsString());

			var redirect = new AlertHttpDispatcher(configuration(URI.create(base + "/redirect")));
			assertEquals(307, redirect.send("title", "message", 1));
			assertEquals(0, redirectTargetCalls.get());
		} finally {
			server.stop(0);
		}
	}

	private static AlertingConfiguration configuration(URI endpoint) {
		return new AlertingConfiguration(endpoint, "X-Gotify-Key", "test-application-token", true, "Event", 5, false,
				"Summary", 5, 24, 5);
	}
}
