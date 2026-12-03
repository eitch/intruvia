// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;
import java.util.Set;

/**
 * Protected operator configuration for optional HTTP alerts.
 */
public record AlertingConfiguration(URI endpoint, String authenticationHeaderName, String authenticationHeaderValue,
									boolean pushEnabled, String pushTitle, int pushPriority, boolean summaryEnabled,
                                    String summaryTitle, int summaryPriority, int summaryIntervalHours,
                                    int pollIntervalSeconds) {
	private static final Set<String> PROPERTY_NAMES = Set.of("endpoint", "authentication.header.name",
			"authentication.header.value", "push.enabled", "push.title", "push.priority", "summary.enabled",
			"summary.title", "summary.priority", "summary.intervalHours", "pollIntervalSeconds");
	private static final Set<String> RESTRICTED_HEADERS = Set.of("connection", "content-length", "content-type",
			"expect", "host", "upgrade", "transfer-encoding");

	public static AlertingConfiguration load(Path path) throws IOException {
		path = path.toAbsolutePath().normalize();
		AlertFiles.requireDirectory(path.toAbsolutePath().normalize().getParent());
		if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS))
			return disabled();
		AlertFiles.requirePrivateFile(path);
		if (Files.size(path) > 32 * 1024)
			throw invalid("file");
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IllegalArgumentException e) {
			throw invalid("file");
		}
		for (String key : properties.stringPropertyNames())
			if (!PROPERTY_NAMES.contains(key))
				throw invalid("unknown");
		return fromProperties(properties);
	}

	static AlertingConfiguration fromProperties(Properties properties) {
		for (String key : properties.stringPropertyNames())
			if (!PROPERTY_NAMES.contains(key))
				throw invalid("unknown");

		boolean pushEnabled = bool(properties, "push.enabled");
		boolean summaryEnabled = bool(properties, "summary.enabled");
		URI endpoint = uri(value(properties, "endpoint", ""));
		if ((pushEnabled || summaryEnabled) && endpoint == null)
			throw invalid("endpoint");
		String headerName = value(properties, "authentication.header.name", "");
		String headerValue = value(properties, "authentication.header.value", "");
		if (headerName.isEmpty() != headerValue.isEmpty())
			throw invalid("authentication.header.name");
		if (!headerName.isEmpty()) {
			if (!headerName.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+") || RESTRICTED_HEADERS.contains(
					headerName.toLowerCase(java.util.Locale.ROOT)))
				throw invalid("authentication.header.name");
			if (headerValue.length() > 8192 || headerValue.isBlank() || headerValue
					.chars()
					.anyMatch(value -> value < 0x20 || value > 0x7e))
				throw invalid("authentication.header.value");
		}
		return new AlertingConfiguration(endpoint, headerName.isEmpty() ? null : headerName,
				headerValue.isEmpty() ? null : headerValue, pushEnabled,
				text(properties, "push.title", "Intruvia event"), integer(properties, "push.priority", 5, 0, 10),
				summaryEnabled, text(properties, "summary.title", "Intruvia summary"),
				integer(properties, "summary.priority", 5, 0, 10),
				integer(properties, "summary.intervalHours", 24, 1, 720),
				integer(properties, "pollIntervalSeconds", 5, 1, 300));
	}

	public boolean enabled() {
		return this.pushEnabled || this.summaryEnabled;
	}

	public Duration pollInterval() {
		return Duration.ofSeconds(this.pollIntervalSeconds);
	}

	@Override
	public String toString() {
		return "AlertingConfiguration[enabled=" + enabled() + ", pushEnabled=" + this.pushEnabled +
				", summaryEnabled=" + this.summaryEnabled + "]";
	}

	private static AlertingConfiguration disabled() {
		return new AlertingConfiguration(null, null, null, false, "Intruvia event", 5, false, "Intruvia summary", 5, 24,
				5);
	}

	private static URI uri(String value) {
		if (value.isBlank())
			return null;
		try {
			URI uri = new URI(value);
			String scheme = uri.getScheme();
			if (scheme == null
					|| !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
					|| uri.getHost() == null
					|| uri.getHost().isBlank()
					|| uri.getUserInfo() != null
					|| uri.getFragment() != null)
				throw invalid("endpoint");
			return uri;
		} catch (URISyntaxException e) {
			throw invalid("endpoint");
		}
	}

	private static boolean bool(Properties properties, String key) {
		String value = properties.getProperty(key);
		if (value == null)
			return false;
		if (value.equals("true"))
			return true;
		if (value.equals("false"))
			return false;
		throw invalid(key);
	}

	private static int integer(Properties properties, String key, int fallback, int minimum, int maximum) {
		String value = properties.getProperty(key);
		if (value == null)
			return fallback;
		try {
			int parsed = Integer.parseInt(value);
			if (parsed >= minimum && parsed <= maximum)
				return parsed;
		} catch (NumberFormatException ignored) {
			// Use a fixed setting name in the validation error; values may be sensitive.
		}
		throw invalid(key);
	}

	private static String text(Properties properties, String key, String fallback) {
		String value = value(properties, key, fallback);
		if (value.isBlank() || value.length() > 100 || value.codePoints().anyMatch(Character::isISOControl))
			throw invalid(key);
		return value;
	}

	private static String value(Properties properties, String key, String fallback) {
		return properties.getProperty(key, fallback);
	}

	private static IllegalArgumentException invalid(String key) {
		String message = switch (key) {
			case "endpoint" -> "Enter a valid absolute HTTP(S) endpoint without user information or a URL fragment.";
			case "authentication.header.name" -> "Use a valid, non-restricted authentication header name.";
			case "authentication.header.value" -> "The authentication secret must be non-empty printable ASCII text no longer than 8192 characters.";
			case "push.title" -> "The event title must contain 1–100 printable characters.";
			case "push.priority" -> "Event priority must be a whole number from 0 to 10.";
			case "summary.title" -> "The summary title must contain 1–100 printable characters.";
			case "summary.priority" -> "Summary priority must be a whole number from 0 to 10.";
			case "summary.intervalHours" -> "Summary interval must be a whole number from 1 to 720 hours.";
			case "pollIntervalSeconds" -> "Polling interval must be a whole number from 1 to 300 seconds.";
			case "unknown" -> "The alert settings contain an unsupported field.";
			case "file" -> "The stored alert settings file is invalid or too large.";
			default -> "The alert setting '" + key + "' has an invalid value.";
		};
		return new IllegalArgumentException(message);
	}
}