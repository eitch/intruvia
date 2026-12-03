// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import li.intruvia.rest.session.AlertingSettingsService;
import li.strolch.agent.api.StrolchAgent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.util.*;

/**
 * Persists administrator-managed notification endpoints and swaps their workers independently.
 */
public final class AlertingSettingsManager implements AlertingSettingsService, AutoCloseable {
	private static final String LEGACY_ID = "legacy";
	private final Path legacyConfigurationFile;
	private final Path endpointsDirectory;
	private final Path legacyStateFile;
	private final StrolchAgent agent;
	private final Clock clock;
	private final LinkedHashMap<String, Endpoint> endpoints = new LinkedHashMap<>();
	private boolean started;
	private boolean closed;

	public AlertingSettingsManager(Path configurationFile, Path stateFile, StrolchAgent agent,
			AlertingConfiguration configuration, Clock clock) {
		this.legacyConfigurationFile = configurationFile.toAbsolutePath().normalize();
		this.endpointsDirectory = this.legacyConfigurationFile.resolveSibling("alerts.d");
		this.legacyStateFile = stateFile.toAbsolutePath().normalize();
		this.agent = agent;
		this.clock = clock;
		if (configuration.endpoint() != null)
			this.endpoints.put(LEGACY_ID,
					new Endpoint(LEGACY_ID, configuration, this.legacyConfigurationFile, this.legacyStateFile));
	}

	public synchronized void start() throws Exception {
		if (this.closed)
			throw new IllegalStateException("Alert settings manager is closed");
		if (this.started)
			throw new IllegalStateException("Alert settings manager already started");
		loadAdditionalEndpoints();
		this.started = true;
		for (Endpoint endpoint : this.endpoints.values())
			if (endpoint.configuration.enabled())
				startWorker(endpoint, false);
	}

	@Override
	public synchronized List<Snapshot> snapshots() {
		return this.endpoints.values().stream().map(AlertingSettingsManager::view).toList();
	}

	@Override
	public synchronized Snapshot create(Update update) throws IOException {
		ensureOpen();
		AlertingConfiguration configuration = configuration(update, null);
		if (configuration.endpoint() == null)
			throw new IllegalArgumentException("Enter an HTTP(S) endpoint before saving this notification.");
		String id = UUID.randomUUID().toString();
		Path file = this.endpointsDirectory.resolve(id + ".properties");
		Endpoint endpoint = new Endpoint(id, configuration, file, stateFile(id));
		ensureEndpointDirectory();
		writeConfiguration(file, configuration);
		try {
			if (this.started && configuration.enabled())
				startWorker(endpoint, false);
			this.endpoints.put(id, endpoint);
			return view(endpoint);
		} catch (Exception e) {
			closeWorker(endpoint);
			deleteConfiguration(file);
			throw storageFailure("The notification could not be activated. The previous settings were kept.", e);
		}
	}

	@Override
	public synchronized Snapshot update(String id, Update update) throws IOException {
		ensureOpen();
		Endpoint endpoint = requireEndpoint(id);
		AlertingConfiguration replacement = configuration(update, endpoint.configuration);
		if (replacement.endpoint() == null)
			throw new IllegalArgumentException("Enter an HTTP(S) endpoint before saving this notification.");
		AlertingConfiguration previous = endpoint.configuration;
		if (replacement.equals(previous))
			return view(endpoint);

		writeConfiguration(endpoint.configurationFile, replacement);
		if (!this.started) {
			endpoint.configuration = replacement;
			return view(endpoint);
		}

		closeWorker(endpoint);
		try {
			if (replacement.enabled()) {
				startWorker(endpoint, !previous.enabled());
			} else if (previous.enabled()) {
				try (AlertingWorker checkpoint = createWorker(replacement, endpoint.stateFile)) {
					checkpoint.synchronizeToCurrentHead();
				}
			}
			endpoint.configuration = replacement;
			return view(endpoint);
		} catch (Exception e) {
			try {
				writeConfiguration(endpoint.configurationFile, previous);
			} catch (IOException rollback) {
				e.addSuppressed(rollback);
			}
			endpoint.configuration = previous;
			if (previous.enabled()) {
				try {
					startWorker(endpoint, false);
				} catch (Exception restart) {
					e.addSuppressed(restart);
				}
			}
			throw storageFailure("The notification could not be applied. Its previous settings were restored.", e);
		}
	}

	@Override
	public synchronized void delete(String id) throws IOException {
		ensureOpen();
		Endpoint endpoint = requireEndpoint(id);
		closeWorker(endpoint);
		try {
			deleteConfiguration(endpoint.configurationFile);
			this.endpoints.remove(endpoint.id);
		} catch (IOException e) {
			if (this.started && endpoint.configuration.enabled()) {
				try {
					startWorker(endpoint, false);
				} catch (Exception restart) {
					e.addSuppressed(restart);
				}
			}
			throw storageFailure("The notification could not be deleted. Its previous settings were kept.", e);
		}
	}

	@Override
	public synchronized TestResult test(String id, Update update) throws IOException {
		ensureOpen();
		Endpoint endpoint = id == null || id.isBlank() ? null : requireEndpoint(id);
		AlertingConfiguration candidate = configuration(update, endpoint == null ? null : endpoint.configuration);
		if (candidate.endpoint() == null)
			throw new IllegalArgumentException("Enter an HTTP(S) endpoint before testing this notification.");
		try {
			int status = new AlertHttpDispatcher(candidate).send("Intruvia test notification",
					"This is a test notification from Intruvia.", 5);
			boolean delivered = status >= 200 && status < 300;
			String message = delivered ? "Test notification delivered successfully." : testFailure(status);
			return new TestResult(delivered, status, message);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("The test request was interrupted before the endpoint responded.");
		} catch (IOException e) {
			throw new IOException(
					"No response was received. Check that the endpoint is reachable and its TLS certificate is valid.");
		}
	}

	private void loadAdditionalEndpoints() throws IOException {
		if (!Files.exists(this.endpointsDirectory, LinkOption.NOFOLLOW_LINKS)) {
			Files.createDirectory(this.endpointsDirectory,
					PosixFilePermissions.asFileAttribute(AlertFiles.DIRECTORY_PERMISSIONS));
		}
		AlertFiles.requireDirectory(this.endpointsDirectory);
		try (DirectoryStream<Path> files = Files.newDirectoryStream(this.endpointsDirectory, "*.properties")) {
			for (Path file : files) {
				String filename = file.getFileName().toString();
				String id = filename.substring(0, filename.length() - ".properties".length());
				if (!isUuid(id) || this.endpoints.containsKey(id))
					throw new IOException("Alert endpoint storage contains an invalid entry");
				AlertingConfiguration configuration = AlertingConfiguration.load(file);
				if (configuration.endpoint() == null)
					throw new IOException("Alert endpoint storage contains an incomplete entry");
				this.endpoints.put(id, new Endpoint(id, configuration, file, stateFile(id)));
			}
		}
	}

	private void ensureEndpointDirectory() throws IOException {
		if (!Files.exists(this.endpointsDirectory, LinkOption.NOFOLLOW_LINKS))
			Files.createDirectory(this.endpointsDirectory,
					PosixFilePermissions.asFileAttribute(AlertFiles.DIRECTORY_PERMISSIONS));
		AlertFiles.requireDirectory(this.endpointsDirectory);
	}

	private Path stateFile(String id) {
		return this.legacyStateFile.resolveSibling("alerts-" + id + ".state");
	}

	private Endpoint requireEndpoint(String id) {
		if (id == null || !(LEGACY_ID.equals(id) || isUuid(id)))
			throw new IllegalArgumentException("The selected notification endpoint is invalid.");
		Endpoint endpoint = this.endpoints.get(id);
		if (endpoint == null)
			throw new IllegalArgumentException(
					"The selected notification endpoint no longer exists. Reload the page and retry.");
		return endpoint;
	}

	private void ensureOpen() throws IOException {
		if (this.closed)
			throw new IOException("Alert settings manager is closed.");
	}

	private static boolean isUuid(String id) {
		try {
			return UUID.fromString(id).toString().equals(id);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static AlertingConfiguration configuration(Update update, AlertingConfiguration current) {
		Objects.requireNonNull(update);
		String headerName = update.authenticationHeaderName() == null ? "" : update.authenticationHeaderName();
		String headerValue = Objects.toString(update.authenticationHeaderValue(), "");
		if (update.clearAuthentication() && (!headerName.isEmpty() || !headerValue.isEmpty()))
			throw new IllegalArgumentException("Clear authentication or enter a header name and secret, not both.");
		if (!update.clearAuthentication() && !headerName.isEmpty() && headerValue.isEmpty()) {
			if (current != null && headerName.equals(current.authenticationHeaderName()))
				headerValue = current.authenticationHeaderValue();
			else
				throw new IllegalArgumentException("Enter the authentication secret for the selected header name.");
		}
		if (headerName.isEmpty() && !headerValue.isEmpty())
			throw new IllegalArgumentException("Enter an authentication header name for the supplied secret.");

		Properties properties = new Properties();
		if (update.endpoint() != null && !update.endpoint().isEmpty())
			properties.setProperty("endpoint", update.endpoint());
		properties.setProperty("push.enabled", Boolean.toString(update.pushEnabled()));
		properties.setProperty("push.title", update.pushTitle());
		properties.setProperty("push.priority", Integer.toString(update.pushPriority()));
		properties.setProperty("summary.enabled", Boolean.toString(update.summaryEnabled()));
		properties.setProperty("summary.title", update.summaryTitle());
		properties.setProperty("summary.priority", Integer.toString(update.summaryPriority()));
		properties.setProperty("summary.intervalHours", Integer.toString(update.summaryIntervalHours()));
		properties.setProperty("pollIntervalSeconds", Integer.toString(update.pollIntervalSeconds()));
		if (!headerName.isEmpty()) {
			properties.setProperty("authentication.header.name", headerName);
			properties.setProperty("authentication.header.value", headerValue);
		}
		return AlertingConfiguration.fromProperties(properties);
	}

	private static Snapshot view(Endpoint endpoint) {
		AlertingConfiguration configuration = endpoint.configuration;
		return new Snapshot(endpoint.id, configuration.endpoint().toString(), configuration.pushEnabled(),
				configuration.pushTitle(), configuration.pushPriority(), configuration.summaryEnabled(),
				configuration.summaryTitle(), configuration.summaryPriority(), configuration.summaryIntervalHours(),
				configuration.pollIntervalSeconds(),
				configuration.authenticationHeaderName() == null ? "" : configuration.authenticationHeaderName(),
				configuration.authenticationHeaderValue() != null);
	}

	private AlertingWorker createWorker(AlertingConfiguration configuration, Path state) {
		return AlertingWorker.create(configuration, state, this.agent, this.clock);
	}

	private void startWorker(Endpoint endpoint, boolean synchronize) throws Exception {
		AlertingWorker replacement = createWorker(endpoint.configuration, endpoint.stateFile);
		try {
			if (synchronize)
				replacement.synchronizeToCurrentHead();
			replacement.start();
		} catch (Exception e) {
			replacement.close();
			throw e;
		}
		endpoint.worker = replacement;
	}

	private static void closeWorker(Endpoint endpoint) {
		if (endpoint.worker != null) {
			endpoint.worker.close();
			endpoint.worker = null;
		}
	}

	private void writeConfiguration(Path file, AlertingConfiguration configuration) throws IOException {
		Path parent = file.getParent();
		AlertFiles.requireDirectory(parent);
		Path temporary = file.resolveSibling(file.getFileName() + ".new");
		if (Files.exists(file, LinkOption.NOFOLLOW_LINKS))
			AlertFiles.requirePrivateFile(file);
		if (Files.exists(temporary, LinkOption.NOFOLLOW_LINKS))
			AlertFiles.requirePrivateFile(temporary);
		Properties properties = new Properties();
		properties.setProperty("endpoint", configuration.endpoint().toString());
		if (configuration.authenticationHeaderName() != null) {
			properties.setProperty("authentication.header.name", configuration.authenticationHeaderName());
			properties.setProperty("authentication.header.value", configuration.authenticationHeaderValue());
		}
		properties.setProperty("push.enabled", Boolean.toString(configuration.pushEnabled()));
		properties.setProperty("push.title", configuration.pushTitle());
		properties.setProperty("push.priority", Integer.toString(configuration.pushPriority()));
		properties.setProperty("summary.enabled", Boolean.toString(configuration.summaryEnabled()));
		properties.setProperty("summary.title", configuration.summaryTitle());
		properties.setProperty("summary.priority", Integer.toString(configuration.summaryPriority()));
		properties.setProperty("summary.intervalHours", Integer.toString(configuration.summaryIntervalHours()));
		properties.setProperty("pollIntervalSeconds", Integer.toString(configuration.pollIntervalSeconds()));
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		properties.store(output, "Managed by Intruvia administration");
		byte[] bytes = output.toByteArray();
		Set<OpenOption> options = Set.of(StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
				StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
		try (FileChannel channel = FileChannel.open(temporary, options,
				PosixFilePermissions.asFileAttribute(AlertFiles.FILE_PERMISSIONS))) {
			ByteBuffer buffer = ByteBuffer.wrap(bytes);
			while (buffer.hasRemaining()) {
				int written = channel.write(buffer);
				if (written == 0)
					Thread.yield();
			}
			channel.force(true);
		}
		AlertFiles.requirePrivateFile(temporary);
		Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		try (FileChannel directory = FileChannel.open(parent, StandardOpenOption.READ)) {
			directory.force(true);
		}
	}

	private static void deleteConfiguration(Path file) throws IOException {
		Path temporary = file.resolveSibling(file.getFileName() + ".new");
		if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
			AlertFiles.requirePrivateFile(file);
			Files.delete(file);
		}
		if (Files.exists(temporary, LinkOption.NOFOLLOW_LINKS)) {
			AlertFiles.requirePrivateFile(temporary);
			Files.delete(temporary);
		}
	}

	private static IOException storageFailure(String message, Exception cause) {
		return new IOException(
				message + " Check that the Intruvia runtime configuration directory is writable and protected.", cause);
	}

	private static String testFailure(int status) {
		if (status == 401 || status == 403)
			return "The endpoint rejected the test (HTTP " + status + "). Check the authentication header and token.";
		if (status >= 300 && status < 400)
			return "The endpoint redirected the test (HTTP "
					+ status
					+ "); redirects are not followed. Use the final endpoint URL.";
		return "The endpoint returned HTTP "
				+ status
				+ ". Check its URL, permissions, and expected JSON request format.";
	}

	@Override
	public synchronized void close() {
		this.closed = true;
		for (Endpoint endpoint : this.endpoints.values())
			closeWorker(endpoint);
	}

	private static final class Endpoint {
		private final String id;
		private final Path configurationFile;
		private final Path stateFile;
		private AlertingConfiguration configuration;
		private AlertingWorker worker;

		private Endpoint(String id, AlertingConfiguration configuration, Path configurationFile, Path stateFile) {
			this.id = id;
			this.configuration = configuration;
			this.configurationFile = configurationFile;
			this.stateFile = stateFile;
		}
	}
}
