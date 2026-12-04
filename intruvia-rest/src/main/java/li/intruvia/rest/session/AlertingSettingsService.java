// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import java.io.IOException;
import java.util.List;

/**
 * Application-owned settings boundary for administrator-managed HTTP alerting.
 */
public interface AlertingSettingsService {
	List<Snapshot> snapshots();

	Snapshot create(Update update) throws IOException;

	Snapshot update(String id, Update update) throws IOException;

	void delete(String id) throws IOException;

	TestResult test(String id, Update update) throws IOException;

	record Snapshot(String id, String endpoint, boolean pushEnabled, String pushTitle, int pushPriority,
	                boolean summaryEnabled, String summaryTitle, int summaryPriority, int summaryIntervalHours,
	                int pollIntervalSeconds, String authenticationHeaderName, boolean authenticationConfigured) {
	}

	record TestResult(boolean delivered, int statusCode, String message) {
	}

	record Update(String endpoint, boolean pushEnabled, String pushTitle, int pushPriority, boolean summaryEnabled,
				  String summaryTitle, int summaryPriority, int summaryIntervalHours, int pollIntervalSeconds,
				  String authenticationHeaderName, String authenticationHeaderValue, boolean clearAuthentication) {
	}
}
