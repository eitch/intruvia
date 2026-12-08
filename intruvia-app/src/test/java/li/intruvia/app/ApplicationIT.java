// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import li.intruvia.core.geo.GeoIpComponent;
import li.intruvia.core.model.GeoStatus;
import li.strolch.agent.api.ComponentState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

public class ApplicationIT {
	private static final String TEST_BIND_ADDRESS = "127.0.0.2";
	private DatabaseFixture database;

	@Before
	public void createDatabase() throws Exception {
		this.database = new DatabaseFixture();
	}

	@After
	public void dropDatabase() throws Exception {
		if (this.database != null)
			this.database.close();
	}

	@Test(timeout = 60000)
	public void assembledApplicationServesPageAndHealthThenTerminates() throws Exception {
		Path applicationJar = TestArtifacts.applicationJar();
		Path distribution = applicationJar.getParent();
		Path log = Path.of("target/application-smoke.log").toAbsolutePath();
		ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin/java").toString(),
				"-jar", applicationJar.toString(), this.database.runtime.toString(), "0")
				.directory(distribution.toFile())
				.redirectErrorStream(true)
				.redirectOutput(log.toFile());
		builder.environment().putAll(this.database.productionEnvironment());
		builder.environment().put("INTRUVIA_BIND_ADDRESS", TEST_BIND_ADDRESS);
		Process process = builder.start();
		try {
			int port = awaitPort(process, log);
			try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
				HttpResponse<String> page = get(client, port, "/");
				assertEquals(200, page.statusCode());
				assertTrue(page.body().contains("<h1>Intruvia</h1>"));
				assertTrue(page.body().contains("<h2 id=\"about-title\">About Intruvia</h2>"));
				assertTrue(page.body().contains("name=\"intruvia-version\" content=\"" +
						System.getProperty("intruvia.application.version") + "\""));
				assertTrue(page.body().contains("name=\"strolch-version\" content=\"" +
						System.getProperty("strolch.framework.version") + "\""));
				assertTrue(page.body().contains("<dd>AGPL-3.0-only</dd>"));
				assertFalse(page.body().contains("@project.version@"));
				assertFalse(page.body().contains("@strolch.version@"));
				assertTrue(page.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
				assertEquals(page.body(), get(client, port, "/index.html").body());
				for (String path : new String[]{"/js/app.js", "/js/pages/ViewerPage.js", "/viewer.css",
						"/vendor/leaflet/leaflet.js", "/vendor/leaflet/leaflet.css", "/data/world-110m.geojson",
						"/favicon.svg", "/favicon.ico", "/apple-touch-icon.png"}) {
					var asset = get(client, port, path);
					assertEquals(path, 200, asset.statusCode());
					assertEquals("nosniff", asset.headers().firstValue("X-Content-Type-Options").orElseThrow());
					assertTrue(asset
							.headers()
							.firstValue("Content-Security-Policy")
							.orElseThrow()
							.contains("script-src 'self'"));
					assertFalse(asset.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
				}
				for (String path : new String[]{"/js/../config/StrolchConfiguration.xml", "/data/NOTICE.txt",
						"/js/missing.js", "/vendor/leaflet/../../runtime/config/PrivilegeUsers.xml"})
					assertEquals(path, 404, get(client, port, path).statusCode());
				HttpResponse<String> health = get(client, port, "/health/live");
				assertEquals(200, health.statusCode());
				assertEquals(200, get(client, port, "/health/ready").statusCode());
				assertEquals("{\"status\":\"UP\"}", health.body());
				assertTrue(health.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
				for (String path : new String[]{"/config/StrolchConfiguration.xml", "/missing"})
					assertEquals(path, 404, get(client, port, path).statusCode());
				for (String path : new String[]{"/api/v1/events?after=0", "/api/v1/events/snapshot"})
					assertEquals(path, 503, get(client, port, path).statusCode());
			}
		} finally {
			process.destroy();
			if (!process.waitFor(15, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				fail("Process did not shut down within 15 seconds: " + Files.readString(log));
			}
		}
		String output = Files.readString(log);
		assertTrue(output, output.contains("Intruvia stopped: Jetty STOPPED; Strolch DESTROYED"));
		assertFalse(output, output.contains("Application shutdown failed"));
	}

	@Test(timeout = 30000)
	public void closesBothLifecyclesAndAllowsRepeatedClose() throws Exception {
		IntruviaApplication application = new IntruviaApplication(this.database.runtime, 0);
		GeoIpComponent geo;
		try (application) {
			application.start();
			assertTrue(application.port() > 0);
			geo = application.agent().getContainer().getComponent(GeoIpComponent.class);
			assertEquals(ComponentState.STARTED, geo.getState());
			assertEquals(GeoStatus.UNAVAILABLE, geo.enrich("8.8.8.8").status());
			assertEquals(GeoStatus.NON_PUBLIC, geo.enrich("2001:db8::1").status());
		}
		application.close();
		assertEquals(ComponentState.DESTROYED, geo.getState());
		assertTrue("Closed connector has no listening port", application.port() < 0);
	}

	private static int awaitPort(Process process, Path log) throws Exception {
		var pattern = Pattern.compile("Intruvia started on " + Pattern.quote(TEST_BIND_ADDRESS) + ":(\\d+)");
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
		while (System.nanoTime() < deadline) {
			String output = Files.readString(log);
			var matcher = pattern.matcher(output);
			if (matcher.find())
				return Integer.parseInt(matcher.group(1));
			assertTrue(output, process.isAlive());
			Thread.sleep(100);
		}
		throw new AssertionError("Startup timed out: " + Files.readString(log));
	}

	private static HttpResponse<String> get(HttpClient client, int port, String path) throws Exception {
		return client.send(HttpRequest
				.newBuilder(URI.create("http://" + TEST_BIND_ADDRESS + ":" + port + path))
				.timeout(Duration.ofSeconds(5))
				.build(), HttpResponse.BodyHandlers.ofString());
	}
}
