// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import li.intruvia.core.ingest.InvalidEventException;
import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.model.SecurityEvent;
import li.intruvia.core.read.EventReadArgument;
import li.intruvia.core.read.EventReadResult;
import li.intruvia.core.read.EventReadService;
import li.strolch.agent.api.StrolchAgent;
import li.strolch.service.api.ServiceHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;

import static li.intruvia.core.read.EventReadResult.Outcome.EXPIRED;
import static li.intruvia.core.read.EventReadResult.Outcome.INVALID;
import static li.intruvia.core.read.EventReadResult.Outcome.OK;

/**
 * Polls committed event pages independently of ingestion and best-effort alert delivery.
 */
public final class AlertingWorker implements AutoCloseable {
	private static final Logger logger = LoggerFactory.getLogger(AlertingWorker.class);
	private static final int PAGE_SIZE = 1000;
	private static final int MAX_PAGES_PER_POLL = 10;
	private static final Object EVENT_READ_LOCK = new Object();

	private final AlertingConfiguration configuration;
	private final AlertStateStore stateStore;
	private final EventReader eventReader;
	private final AlertSender sender;
	private final Clock clock;
	private volatile boolean stopping;
	private Thread thread;
	private AlertState state;
	private boolean initialized;

	public static AlertingWorker create(AlertingConfiguration configuration, Path stateFile, StrolchAgent agent,
			Clock clock) {
		EventReader reader = (snapshot, after, through) -> agent.getPrivilegeHandler().runAsAgentWithResult(ctx -> {
			synchronized (EVENT_READ_LOCK) {
				try (var tx = agent.openTx(ctx.getCertificate(), "Alerting event read", true).rollbackOnFailure()) {
					return new EventReadService().readTrusted(tx, new EventReadArgument(snapshot, after, through, PAGE_SIZE));
				}
			}
		});
		AlertHttpDispatcher dispatcher = new AlertHttpDispatcher(configuration);
		return new AlertingWorker(configuration, new AlertStateStore(stateFile), reader, dispatcher::send, clock);
	}

	AlertingWorker(AlertingConfiguration configuration, AlertStateStore stateStore, EventReader eventReader,
			AlertSender sender, Clock clock) {
		this.configuration = configuration;
		this.stateStore = stateStore;
		this.eventReader = eventReader;
		this.sender = sender;
		this.clock = clock;
	}

	public synchronized void start() {
		if (this.thread != null)
			throw new IllegalStateException("Alerting worker already started");
		this.thread = new Thread(this::runLoop, "intruvia-alerting");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	void pollOnce() throws Exception {
		if (!this.initialized && !initialize())
			return;
		int pages = 0;
		boolean morePages = false;
		Long through = null;
		while (pages < MAX_PAGES_PER_POLL && !this.stopping) {
			EventReadResult result = this.eventReader.read(false, this.state.cursor(), through);
			if (result.outcome() == EXPIRED || result.outcome() == INVALID) {
				resynchronize();
				return;
			}
			if (result.outcome() != OK) {
				logger.warn("HTTP alert event polling is unavailable");
				return;
			}
			var page = (EventReadResult.Page) result.body();
			if (through == null)
				through = Long.parseLong(page.through());
			AlertState before = this.state;
			for (SecurityEvent event : page.items()) {
				long sequence = Long.parseLong(event.sequence());
				if (sequence <= this.state.cursor())
					continue;
				if (this.configuration.pushEnabled())
					sendEvent(event);
				long summaryCount = this.configuration.summaryEnabled() ? saturatedIncrement(this.state.summaryCount()) :
						0;
				this.state = new AlertState(sequence, this.state.summaryStartedAt(), summaryCount);
			}
			if (!this.state.equals(before))
				this.stateStore.save(this.state);
			pages++;
			if (!page.hasMore())
				break;
			morePages = pages == MAX_PAGES_PER_POLL;
		}
		if (morePages) {
			logger.warn("HTTP alert event backlog remains; continuing on the next poll");
			return;
		}
		sendSummaryIfDue();
	}

	void synchronizeToCurrentHead() throws Exception {
		if (this.thread != null)
			throw new IllegalStateException("Alerting worker already started");
		EventReadResult result = this.eventReader.read(true, 0, null);
		if (result.outcome() != OK)
			throw new IllegalStateException("Current event head is unavailable");
		var snapshot = (EventReadResult.Snapshot) result.body();
		this.state = initialState(Long.parseLong(snapshot.cursor()), this.clock.instant());
		this.stateStore.save(this.state);
		this.initialized = true;
	}

	AlertState state() {
		return this.state;
	}

	private boolean initialize() throws Exception {
		AlertState stored;
		try {
			stored = this.stateStore.load();
		} catch (IllegalArgumentException e) {
			logger.warn("HTTP alert cursor state is invalid; resynchronizing");
			stored = null;
		}
		EventReadResult result = this.eventReader.read(true, 0, null);
		if (result.outcome() != OK) {
			logger.warn("HTTP alert cursor initialization is unavailable");
			return false;
		}
		var snapshot = (EventReadResult.Snapshot) result.body();
		long head = Long.parseLong(snapshot.cursor());
		long minimum = Long.parseLong(snapshot.minAfter());
		Instant now = this.clock.instant();
		if (stored == null || stored.cursor() > head || stored.cursor() < minimum) {
			this.state = initialState(head, now);
			if (stored != null)
				logger.warn("HTTP alert cursor was outside retained event history; resynchronized to current head");
		} else if (this.configuration.summaryEnabled()) {
			this.state = stored.summaryStartedAt() == null ? new AlertState(stored.cursor(), now, 0) : stored;
		} else {
			this.state = new AlertState(stored.cursor(), null, 0);
		}
		this.stateStore.save(this.state);
		this.initialized = true;
		return true;
	}

	private AlertState initialState(long head, Instant now) {
		return new AlertState(head, this.configuration.summaryEnabled() ? now : null, 0);
	}

	private void resynchronize() throws Exception {
		EventReadResult result = this.eventReader.read(true, 0, null);
		if (result.outcome() != OK) {
			logger.warn("HTTP alert cursor resynchronization is unavailable");
			return;
		}
		var snapshot = (EventReadResult.Snapshot) result.body();
		this.state = initialState(Long.parseLong(snapshot.cursor()), this.clock.instant());
		this.stateStore.save(this.state);
		logger.warn("HTTP alert cursor expired; skipped events outside retained history and resynchronized");
	}

	private void sendEvent(SecurityEvent event) throws InterruptedException {
		String details = event.attributes().fail2ban() != null ? "; jail " + event.attributes().fail2ban().jail() :
				"; scenario " + event.attributes().crowdsec().scenario();
		String ip;
		try {
			ip = IpLiteral.normalize(event.subject().ip());
		} catch (InvalidEventException e) {
			ip = null;
		}
		String message = "Security event "
				+ event.sequence()
				+ ": "
				+ event.action()
				+ " ("
				+ event.category()
				+ ") from "
				+ event.source().instanceId()
				+ "; subject "
				+ event.subject().ip()
				+ details
				+ "; occurred "
				+ event.occurredAt()
				+ ".";
		boolean markdown = ip != null;
		if (markdown) {
			String pathIp = URLEncoder.encode(ip, StandardCharsets.UTF_8);
			message = escapeMarkdown(message)
					+ "\n\n[Threat intelligence](https://app.crowdsec.net/cti/" + pathIp + ")"
					+ " | [Shodan](https://shodan.io/host/" + pathIp + ")";
		}
		deliver(this.configuration.pushTitle(), message, this.configuration.pushPriority(), false, markdown);
	}

	private static String escapeMarkdown(String value) {
		String punctuation = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~";
		StringBuilder escaped = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			char character = value.charAt(i);
			if (Character.isISOControl(character) || character == '\u2028' || character == '\u2029')
				character = ' ';
			if (punctuation.indexOf(character) >= 0)
				escaped.append('\\');
			escaped.append(character);
		}
		return escaped.toString();
	}

	private void sendSummaryIfDue() throws InterruptedException, IOException {
		if (!this.configuration.summaryEnabled() || this.state.summaryStartedAt() == null)
			return;
		Instant now = this.clock.instant();
		Instant due = this.state.summaryStartedAt().plusSeconds(this.configuration.summaryIntervalHours() * 3600L);
		if (now.isBefore(due))
			return;
		String message = "Observed "
				+ this.state.summaryCount()
				+ " security events from "
				+ this.state.summaryStartedAt()
				+ " through "
				+ now
				+ ".";
		if (deliver(this.configuration.summaryTitle(), message, this.configuration.summaryPriority(), true, false)) {
			this.state = new AlertState(this.state.cursor(), now, 0);
			this.stateStore.save(this.state);
		}
	}

	private boolean deliver(String title, String message, int priority, boolean summary, boolean markdown)
			throws InterruptedException {
		try {
			int status = this.sender.send(title, message, priority, markdown);
			if (status >= 200 && status < 300)
				return true;
			logger.warn("HTTP alert {} delivery failed (status {})", summary ? "summary" : "event", status);
		} catch (IOException e) {
			logger.warn("HTTP alert {} delivery failed (network or timeout)", summary ? "summary" : "event");
		}
		return false;
	}

	private void runLoop() {
		while (!this.stopping && !Thread.currentThread().isInterrupted()) {
			try {
				pollOnce();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				break;
			} catch (Exception e) {
				logger.warn("HTTP alert worker cycle failed");
			}
			try {
				Thread.sleep(this.configuration.pollInterval().toMillis());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
	}

	private static long saturatedIncrement(long value) {
		return value == Long.MAX_VALUE ? Long.MAX_VALUE : value + 1;
	}

	@Override
	public void close() {
		this.stopping = true;
		Thread worker = this.thread;
		if (worker == null || worker == Thread.currentThread())
			return;
		worker.interrupt();
		boolean interrupted = false;
		while (worker.isAlive()) {
			try {
				worker.join();
			} catch (InterruptedException e) {
				interrupted = true;
				worker.interrupt();
			}
		}
		if (interrupted)
			Thread.currentThread().interrupt();
	}

	@FunctionalInterface
	interface EventReader {
		EventReadResult read(boolean snapshot, long after, Long through) throws Exception;
	}

	@FunctionalInterface
	interface AlertSender {
		int send(String title, String message, int priority, boolean markdown) throws IOException, InterruptedException;
	}
}