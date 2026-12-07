// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy;
import org.junit.Assert;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertTrue;

public class OperationalLoggingTest {
	@Test
	public void productionPolicyEmitsFrameworkValuesAndActuallyRollsFiles() throws Exception {
		Path folder = Files.createTempDirectory(Path.of("target"), "bounded-logs-").toAbsolutePath();
		var context = new LoggerContext();
		context.setMDCAdapter(new ch.qos.logback.classic.util.LogbackMDCAdapter());
		var compression = context.getExecutorService();
		var cleanup = context.getAlternateExecutorService();
		try {
			context.putProperty("intruvia.log.dir", folder.toString());
			var configurator = new JoranConfigurator();
			configurator.setContext(context);
			// Exercise the shipped policy with smaller thresholds; do not generate megabytes for a unit check.
			String xml = Files
					.readString(Path.of("src/main/resources/logback.xml"))
					.replace("10MB", "1KB")
					.replace("50MB", "3KB");
			configurator.doConfigure(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
			var logger = context.getLogger("li.intruvia.app.RequestLifecycle");
			var root = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
			var appender = (RollingFileAppender<?>) root.getAppender("FILE");
			assertTrue(appender.isStarted());
			assertTrue(appender.getRollingPolicy() instanceof SizeAndTimeBasedRollingPolicy);
			Assert.assertEquals(ch.qos.logback.classic.Level.INFO, root.getLevel());
			for (int index = 0; index < 150; index++)
				logger.warn("request_failed requestId=00000000-0000-0000-0000-000000000000 status=503");
			var frameworkLogger = context.getLogger("li.strolch.persistence");
			assertTrue(frameworkLogger.isInfoEnabled());
			frameworkLogger.info("framework-info-marker");
			frameworkLogger.error("framework-error-marker", new IllegalStateException("framework-stack-marker"));
			appender.stop();
			compression.shutdown();
			cleanup.shutdown();
			assertTrue("Compression tasks finished", compression.awaitTermination(30, TimeUnit.SECONDS));
			assertTrue("Cleanup tasks finished", cleanup.awaitTermination(30, TimeUnit.SECONDS));
		} finally {
			context.stop();
			compression.shutdownNow();
			cleanup.shutdownNow();
		}
		boolean archived = false;
		StringBuilder logs = new StringBuilder();
		try (var files = Files.list(folder)) {
			for (Path file : files.toList()) {
				String text;
				if (file.toString().endsWith(".gz")) {
					archived = true;
					try (var stream = new GZIPInputStream(Files.newInputStream(file))) {
						text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
					}
				} else
					text = Files.readString(file);
				logs.append(text);
				assertTrue("A single stack-trace event may exceed the 1 KB rollover threshold: " + file + " (" +
						Files.size(file) + " bytes)", Files.size(file) < 8192);
			}
		}
		assertTrue("Size rollover created an archive", archived);
		assertTrue(logs.toString().contains("framework-info-marker"));
		assertTrue(logs.toString().contains("framework-error-marker"));
		assertTrue(logs.toString().contains("framework-stack-marker"));
		assertTrue(logs.toString().contains("java.lang.IllegalStateException"));
	}

	@Test
	public void filtersOnlyStrolchTimingSummariesFromConsoleAndFile() throws Exception {
		Path folder = Files.createTempDirectory(Path.of("target"), "filtered-logs-").toAbsolutePath();
		ByteArrayOutputStream consoleOutput = new ByteArrayOutputStream();
		PrintStream originalOut = System.out;
		PrintStream capturedOut = new PrintStream(consoleOutput, true, StandardCharsets.UTF_8);
		var context = new LoggerContext();
		context.setMDCAdapter(new ch.qos.logback.classic.util.LogbackMDCAdapter());
		String transactionSummary = "TX user=admin, realm=defaultRealm, took=2ms, action=" +
				"li.intruvia.core.read.EventReadSearch";
		String serviceSummary = "User admin: Service li.intruvia.core.read.EventMetricsService took 3ms";
		String transactionWarningSummary = transactionSummary.replace("took=2ms", "took=4ms");
		String serviceWarningSummary = serviceSummary.replace("took 3ms", "took 4ms");
		String otherTransactionSummary = transactionSummary.replace("user=admin", "user=other");
		String otherServiceSummary = serviceSummary.replace("User admin", "User other");
		String diagnosticSummary = transactionSummary.replaceFirst("^TX ", "TX detail ");
		try {
			System.setOut(capturedOut);
			context.putProperty("intruvia.log.dir", folder.toString());
			var configurator = new JoranConfigurator();
			configurator.setContext(context);
			String xml = Files.readString(Path.of("src/main/resources/logback.xml"));
			configurator.doConfigure(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

			var transactionLogger = context.getLogger("li.strolch.persistence.api.AbstractTransaction");
			var componentLogger = context.getLogger("li.strolch.agent.api.StrolchComponent");
			transactionLogger.info(transactionSummary);
			transactionLogger.info(diagnosticSummary);
			transactionLogger.info("transaction diagnostic marker");
			transactionLogger.warn(transactionWarningSummary);
			transactionLogger.warn("transaction warning marker");
			transactionLogger.error("transaction error marker", new IllegalStateException("transaction stack marker"));
			componentLogger.info(serviceSummary);
			componentLogger.info("component diagnostic marker");
			componentLogger.warn(serviceWarningSummary);
			context.getLogger("li.strolch.persistence.api.OtherTransaction").info(otherTransactionSummary);
			context.getLogger("li.strolch.agent.api.OtherComponent").info(otherServiceSummary);
			context.getLogger("li.strolch.model.xml.XmlModelSaxReader").info("SAX parsed stream took 333us");
			context.getLogger("li.strolch.other.FrameworkComponent").info("unrelated framework INFO marker");
		} finally {
			context.stop();
			System.setOut(originalOut);
			capturedOut.close();
		}

		String console = consoleOutput.toString(StandardCharsets.UTF_8);
		String file = Files.readString(folder.resolve("intruvia.log"));
		for (String output : new String[]{console, file}) {
			Assert.assertFalse(output.contains(transactionSummary));
			Assert.assertFalse(output.contains(serviceSummary));
			assertTrue(output.contains(diagnosticSummary));
			assertTrue(output.contains("transaction diagnostic marker"));
			assertTrue(output.contains("transaction warning marker"));
			assertTrue(output.contains("transaction error marker"));
			assertTrue(output.contains("transaction stack marker"));
			assertTrue(output.contains("component diagnostic marker"));
			assertTrue(output.contains(transactionWarningSummary));
			assertTrue(output.contains(serviceWarningSummary));
			assertTrue(output.contains(otherTransactionSummary));
			assertTrue(output.contains(otherServiceSummary));
			assertTrue(output.contains("SAX parsed stream took 333us"));
			assertTrue(output.contains("unrelated framework INFO marker"));
		}
	}

	@Test
	public void redactsPostgresJdbcUrlsFromConsoleAndFile() throws Exception {
		Path folder = Files.createTempDirectory(Path.of("target"), "redacted-logs-").toAbsolutePath();
		ByteArrayOutputStream consoleOutput = new ByteArrayOutputStream();
		PrintStream originalOut = System.out;
		PrintStream capturedOut = new PrintStream(consoleOutput, true, StandardCharsets.UTF_8);
		var context = new LoggerContext();
		context.setMDCAdapter(new ch.qos.logback.classic.util.LogbackMDCAdapter());
		String plainUrl = "jdbc:postgresql://127.0.0.1:5432/intruvia_test";
		String credentialUrl = "jdbc:postgresql://user:password@db.example:5432/intruvia" +
				"?user=intruvia&password=secret%40value&sslmode=require";
		String nestedExceptionUrl = "jdbc:postgresql://nested.example:5432/runtime" +
				"?user=nested&password=nested-secret";
		try {
			System.setOut(capturedOut);
			context.putProperty("intruvia.log.dir", folder.toString());
			var configurator = new JoranConfigurator();
			configurator.setContext(context);
			String xml = Files.readString(Path.of("src/main/resources/logback.xml"));
			configurator.doConfigure(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

			var logger = context.getLogger("li.intruvia.app.DatabaseConnection");
			logger.info("Opening plain connection {}", plainUrl);
			logger.warn("Connection options {}", credentialUrl);
			var cause = new IllegalArgumentException("Driver URL rejected: " + nestedExceptionUrl);
			logger.error("Nested connection failure", new IllegalStateException("Database startup failed", cause));
			logger.info("Unrelated database diagnostic retained");
			logger.warn("Unrelated database warning retained");
		} finally {
			context.stop();
			System.setOut(originalOut);
			capturedOut.close();
		}

		String console = consoleOutput.toString(StandardCharsets.UTF_8);
		String file = Files.readString(folder.resolve("intruvia.log"));
		for (String output : new String[]{console, file}) {
			Assert.assertFalse(output.contains(plainUrl));
			Assert.assertFalse(output.contains(credentialUrl));
			Assert.assertFalse(output.contains(nestedExceptionUrl));
			Assert.assertFalse(output.contains("jdbc:postgresql://"));
			assertTrue(output.contains("[REDACTED JDBC URL]"));
			assertTrue(output.contains("Unrelated database diagnostic retained"));
			assertTrue(output.contains("Unrelated database warning retained"));
			assertTrue(output.contains("Database startup failed"));
			assertTrue(output.contains("Driver URL rejected"));
			assertTrue(output.contains("java.lang.IllegalArgumentException"));
			assertTrue(output.contains("\tat "));
		}
	}

	@Test
	public void forwardsJulIntoSlf4j() {
		var logger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger("li.strolch.jul.bridge.test");
		var appender = new ListAppender<ILoggingEvent>();
		appender.setContext(logger.getLoggerContext());
		appender.start();
		logger.addAppender(appender);
		var julLogger = java.util.logging.Logger.getLogger("li.strolch.jul.bridge.test");
		Level originalLevel = julLogger.getLevel();
		try {
			IntruviaApplication.installJulLoggingBridge();
			julLogger.setLevel(Level.INFO);
			julLogger.info("jul-bridge-marker");
			assertTrue(appender.list.stream()
					.anyMatch(event -> event.getFormattedMessage().contains("jul-bridge-marker")));
		} finally {
			julLogger.setLevel(originalLevel);
			logger.detachAppender(appender);
			appender.stop();
		}
	}
}
