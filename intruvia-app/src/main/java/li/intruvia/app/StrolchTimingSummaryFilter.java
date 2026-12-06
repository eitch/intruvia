// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.filter.Filter;
import ch.qos.logback.core.spi.FilterReply;

import java.util.regex.Pattern;

public final class StrolchTimingSummaryFilter extends Filter<ILoggingEvent> {
	private static final String TRANSACTION_LOGGER = "li.strolch.persistence.api.AbstractTransaction";
	private static final String COMPONENT_LOGGER = "li.strolch.agent.api.StrolchComponent";
	private static final Pattern TRANSACTION_SUMMARY = Pattern.compile(
			"^TX user=[^,\\r\\n]+, realm=[^,\\r\\n]+, took=\\d+ms, action=" +
					"[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)*$");
	private static final Pattern SERVICE_SUMMARY = Pattern.compile(
			"^User [^:\\r\\n]+: Service [A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)* took \\d+ms$");

	@Override
	public FilterReply decide(ILoggingEvent event) {
		if (event.getLevel() != Level.INFO)
			return FilterReply.NEUTRAL;

		String loggerName = event.getLoggerName();
		String message = event.getFormattedMessage();
		if (TRANSACTION_LOGGER.equals(loggerName) && TRANSACTION_SUMMARY.matcher(message).matches())
			return FilterReply.DENY;
		if (COMPONENT_LOGGER.equals(loggerName) && SERVICE_SUMMARY.matcher(message).matches())
			return FilterReply.DENY;
		return FilterReply.NEUTRAL;
	}
}