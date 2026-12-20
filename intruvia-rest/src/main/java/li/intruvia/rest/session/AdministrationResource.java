// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.core.UriInfo;
import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.IpLiteral;
import li.intruvia.core.model.IpManagementState;
import li.intruvia.core.persistence.EventStreamLock;
import li.intruvia.core.persistence.EventStreamNotifications;
import li.intruvia.core.persistence.IpManagementRepository;
import li.intruvia.core.read.EventReadSearch;
import li.intruvia.core.read.FirewallIpFeedService;
import li.intruvia.rest.auth.MachineAuthenticationFilter;
import li.intruvia.rest.ingest.IngestHttp;
import li.intruvia.rest.ops.RequestIds;
import li.strolch.agent.api.StrolchAgent;
import li.strolch.exception.StrolchException;
import li.strolch.privilege.base.AccessDeniedException;
import li.strolch.privilege.handler.PrivilegeHandler;
import li.strolch.privilege.model.Certificate;
import li.strolch.privilege.model.PersonalAccessTokenRep;
import li.strolch.privilege.model.PrivilegeContext;
import li.strolch.privilege.model.UserRep;
import li.strolch.privilege.model.UserState;
import li.strolch.privilege.model.internal.ExternalIdentity;
import li.strolch.privilege.model.internal.User;
import li.strolch.persistence.api.StrolchPersistenceException;
import li.strolch.persistence.api.StrolchTransactionException;
import li.strolch.utils.concurrent.ElementLockingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.function.Supplier;

import static li.strolch.privilege.handler.PrivilegeHandler.PRIVILEGE_PERSONAL_ACCESS_TOKEN;
import static li.strolch.privilege.handler.PrivilegeHandler.PRIVILEGE_PERSONAL_ACCESS_TOKEN_USER;

@Path("admin")
@ViewerRead
public final class AdministrationResource {
	private static final Logger logger = LoggerFactory.getLogger(AdministrationResource.class);
	private static final String ADMIN = "intruvia:admin";
	private static final String VIEWER = "Viewer";
	private static final String ADMIN_ROLE = "Admin";
	private static final String TOKEN_OPERATOR = "TokenOperator";
	private static final String PRODUCER = "Producer";
	private static final String INGEST = MachineAuthenticationFilter.INGEST;
	private static final String FIREWALL_FEED_USER = "intruvia-firewall-feed";
	private static final String FIREWALL_FEED_ROLE = "FirewallFeed";
	private static final String FIREWALL_FEED_READ = FirewallIpFeedService.READ_PRIVILEGE;
	private static final ZonedDateTime PRACTICAL_NON_EXPIRY = ZonedDateTime.of(9999, 12, 31, 23, 59, 59, 0,
			ZoneOffset.UTC);
	private static final SecureRandom RANDOM = new SecureRandom();
	private final ViewerSessions sessions;
	private final Supplier<PrivilegeHandler> handlers;
	private final MachineIdentities identities;
	private final AlertingSettingsService alertingSettings;
	private final Supplier<StrolchAgent> agents;

	public AdministrationResource(ViewerSessions sessions, Supplier<PrivilegeHandler> handlers,
			MachineIdentities identities) {
		this(sessions, handlers, identities, null);
	}

	public AdministrationResource(ViewerSessions sessions, Supplier<PrivilegeHandler> handlers,
			MachineIdentities identities, AlertingSettingsService alertingSettings) {
		this(sessions, handlers, identities, alertingSettings, null);
	}

	public AdministrationResource(ViewerSessions sessions, Supplier<PrivilegeHandler> handlers,
			MachineIdentities identities, AlertingSettingsService alertingSettings, Supplier<StrolchAgent> agents) {
		this.sessions = sessions;
		this.handlers = handlers;
		this.identities = identities;
		this.alertingSettings = alertingSettings;
		this.agents = agents;
	}

	@GET
	@Path("ip-state")
	public Response ipState(@Context UriInfo uri, @Context SecurityContext security) {
		Certificate certificate = administrator(security);
		var query = uri.getQueryParameters();
		List<String> values = query.get("ip");
		if (!query.keySet().equals(Set.of("ip")) || values == null || values.size() != 1)
			throw ViewerHttp.failure(400, "Provide exactly one IPv4 or IPv6 literal in the ip query parameter.");
		String ip = normalizeIp(values.getFirst());
		StrolchAgent agent = requireAgent();
		IpManagementState state;
		try (var tx = agent.openTx(certificate, "ReadIpManagementState", true).rollbackOnFailure()) {
			EventStreamLock.acquire(tx);
			state = new IpManagementRepository().state(tx, ip);
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			logUnexpectedFailure("read IP management state", e);
			throw ViewerHttp.failure(503);
		}
		return IngestHttp.json(200, state);
	}

	@GET
	@Path("ip-state/allowlisted")
	public Response allowlistedIpStates(@Context SecurityContext security) {
		Certificate certificate = administrator(security);
		StrolchAgent agent = requireAgent();
		List<IpManagementState> states;
		try (var tx = agent.openTx(certificate, "ReadAllowlistedIpStates", true).rollbackOnFailure()) {
			EventStreamLock.acquire(tx);
			states = new IpManagementRepository().allowlistedStates(tx, EventReadSearch.READ_PRIVILEGE,
					EventReadSearch.READ_PRIVILEGE);
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			logUnexpectedFailure("read allowlisted IP states", e);
			throw ViewerHttp.failure(503);
		}
		return IngestHttp.json(200, Map.of("items", states));
	}

	@DELETE
	@Path("ip-state/allowlisted")
	public Response removeAllowlistedIp(@Context HttpHeaders headers, @Context UriInfo uri,
			@Context SecurityContext security) {
		Certificate certificate = administrator(headers, security);
		var query = uri.getQueryParameters();
		List<String> values = query.get("ip");
		if (!query.keySet().equals(Set.of("ip")) || values == null || values.size() != 1)
			throw ViewerHttp.failure(400, "Provide exactly one IPv4 or IPv6 literal in the ip query parameter.");
		String ip = normalizeIp(values.getFirst());
		StrolchAgent agent = requireAgent();
		try (var tx = agent.openTx(certificate, "RemoveAllowlistedIp", false).rollbackOnFailure()) {
			EventStreamLock.acquire(tx);
			new IpManagementRepository().removeFromAllowlist(tx, ip);
			tx.commitOnClose();
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			logUnexpectedFailure("remove IP from allowlist", e);
			throw ViewerHttp.failure(503);
		}
		return Response.noContent().header("Cache-Control", "no-store").build();
	}

	@PUT
	@Path("ip-state/allowlisted")
	public Response setAllowlistedIp(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("ip", "comment", "originalIp"));
		AdminRequest.requireFields(fields, Set.of("ip", "comment"));
		String ip = normalizeIp(fields.get("ip"));
		String originalIp = fields.containsKey("originalIp") ? normalizeIp(fields.get("originalIp")) : null;
		String comment;
		try {
			comment = IpManagementRepository.validateComment(fields.get("comment"));
		} catch (IllegalArgumentException e) {
			throw ViewerHttp.failure(400, "Comment must contain 1 to 500 characters without control characters.");
		}
		StrolchAgent agent = requireAgent();
		IpManagementState state;
		try (var tx = agent.openTx(certificate, "SetAllowlistedIp", false).rollbackOnFailure()) {
			EventStreamLock.acquire(tx);
			state = new IpManagementRepository().setAllowlisted(tx, ip, comment, originalIp,
					certificate.getUsername()).orElseThrow(() -> ViewerHttp.failure(409,
					"The allowlist entry changed or the destination is already allowlisted. Refresh and try again."));
			tx.commitOnClose();
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			logUnexpectedFailure("save allowlisted IP", e);
			throw ViewerHttp.failure(503);
		}
		try {
			agent.getContainer().getComponent(EventStreamNotifications.class).ipStateChanged();
		} catch (RuntimeException e) {
			logUnexpectedFailure("refresh IP management state viewers", e);
		}
		return IngestHttp.json(200, state);
	}

	@PUT
	@Path("ip-state")
	public Response updateIpState(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		Map<String, String> fields = AdminRequest.read(headers, body,
				Set.of("ip", "comment", "removed", "allowlisted"), Set.of("removed", "allowlisted"));
		AdminRequest.requireFields(fields, Set.of("ip", "comment", "removed", "allowlisted"));
		String ip = normalizeIp(fields.get("ip"));
		String comment;
		try {
			comment = IpManagementRepository.validateComment(fields.get("comment"));
		} catch (IllegalArgumentException e) {
			throw ViewerHttp.failure(400, "Comment must contain 1 to 500 characters without control characters.");
		}
		boolean removed = settingBoolean(fields, "removed");
		boolean allowlisted = settingBoolean(fields, "allowlisted");
		StrolchAgent agent = requireAgent();
		IpManagementState state;
		try (var tx = agent.openTx(certificate, "UpdateIpManagementState", false).rollbackOnFailure()) {
			EventStreamLock.acquire(tx);
			state = new IpManagementRepository().update(tx, ip, comment, removed, allowlisted,
					certificate.getUsername());
			tx.commitOnClose();
		} catch (StrolchException | StrolchTransactionException | StrolchPersistenceException |
				 ElementLockingException e) {
			logUnexpectedFailure("update IP management state", e);
			throw ViewerHttp.failure(503);
		}
		try {
			agent.getContainer().getComponent(EventStreamNotifications.class).ipStateChanged();
		} catch (RuntimeException e) {
			logUnexpectedFailure("refresh IP management state viewers", e);
		}
		return IngestHttp.json(200, state);
	}

	private StrolchAgent requireAgent() {
		if (this.agents == null)
			throw ViewerHttp.failure(503);
		StrolchAgent agent = this.agents.get();
		if (agent == null)
			throw ViewerHttp.failure(503);
		return agent;
	}

	private static String normalizeIp(String value) {
		try {
			return IpLiteral.normalize(value);
		} catch (IllegalArgumentException e) {
			throw ViewerHttp.failure(400, "ip must be a valid IPv4 or IPv6 literal.");
		}
	}

	@GET
	@Path("alerts")
	public Response alertingSettings(@Context SecurityContext security) {
		administrator(security);
		if (this.alertingSettings == null)
			throw ViewerHttp.failure(503);
		try {
			return IngestHttp.json(200, Map.of("endpoints", this.alertingSettings.snapshots()));
		} catch (RuntimeException e) {
			logUnexpectedFailure("load alert settings", e);
			throw ViewerHttp.failure(503);
		}
	}

	@POST
	@Path("alerts")
	public Response createAlertingSettings(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		administrator(headers, security);
		if (this.alertingSettings == null)
			throw ViewerHttp.failure(503);
		try {
			return IngestHttp.json(201, this.alertingSettings.create(alertingUpdate(headers, body, false)));
		} catch (IllegalArgumentException e) {
			return alertingFailure(400, "invalid_alert_settings",
					safeMessage(e, "Check the endpoint, authentication settings, and numeric ranges."));
		} catch (java.io.IOException e) {
			logUnexpectedFailure("save alert settings", e);
			return alertingFailure(503, "alert_settings_unavailable",
					"The notification could not be saved. Check that the Intruvia runtime configuration directory is writable and protected.");
		}
	}

	@PUT
	@Path("alerts/{id}")
	public Response updateAlertingSettings(@Context HttpHeaders headers, @Context SecurityContext security,
			@PathParam("id") String id, java.io.InputStream body) {
		administrator(headers, security);
		if (this.alertingSettings == null)
			throw ViewerHttp.failure(503);
		try {
			return IngestHttp.json(200, this.alertingSettings.update(id, alertingUpdate(headers, body, false)));
		} catch (IllegalArgumentException e) {
			return alertingFailure(400, "invalid_alert_settings",
					safeMessage(e, "Check the endpoint, authentication settings, and numeric ranges."));
		} catch (java.io.IOException e) {
			logUnexpectedFailure("update alert settings", e);
			return alertingFailure(503, "alert_settings_unavailable",
					"The notification could not be saved or applied. Check that the Intruvia runtime configuration directory is writable and protected; the previous settings were retained.");
		}
	}

	@DELETE
	@Path("alerts/{id}")
	public Response deleteAlertingSettings(@Context HttpHeaders headers, @Context SecurityContext security,
			@PathParam("id") String id) {
		administrator(headers, security);
		if (this.alertingSettings == null)
			throw ViewerHttp.failure(503);
		try {
			this.alertingSettings.delete(id);
			return IngestHttp.json(200, Map.of("deleted", true));
		} catch (IllegalArgumentException e) {
			return alertingFailure(404, "alert_endpoint_not_found",
					safeMessage(e, "The notification endpoint no longer exists. Reload the page and retry."));
		} catch (java.io.IOException e) {
			logUnexpectedFailure("delete alert settings", e);
			return alertingFailure(503, "alert_settings_unavailable",
					"The notification could not be deleted. Check that the Intruvia runtime configuration directory is writable and protected.");
		}
	}

	@POST
	@Path("alerts/test")
	public Response testAlertingSettings(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		administrator(headers, security);
		if (this.alertingSettings == null)
			throw ViewerHttp.failure(503);
		try {
			Map<String, String> fields = alertingFields(headers, body, true);
			return IngestHttp.json(200, this.alertingSettings.test(fields.get("id"), alertingUpdate(fields)));
		} catch (IllegalArgumentException e) {
			return alertingFailure(400, "invalid_alert_settings",
					safeMessage(e, "Check the endpoint, authentication settings, and numeric ranges."));
		} catch (java.io.IOException e) {
			logUnexpectedFailure("test alert settings", e);
			return alertingFailure(502, "alert_test_failed", safeMessage(e,
					"No response was received. Check that the endpoint is reachable and its TLS certificate is valid."));
		}
	}

	private static AlertingSettingsService.Update alertingUpdate(HttpHeaders headers, java.io.InputStream body,
			boolean allowId) {
		return alertingUpdate(alertingFields(headers, body, allowId));
	}

	private static Map<String, String> alertingFields(HttpHeaders headers, java.io.InputStream body, boolean allowId) {
		Set<String> allowed = allowId ?
				Set.of("id", "endpoint", "authenticationHeaderName", "authenticationHeaderValue", "clearAuthentication",
						"pushEnabled", "pushTitle", "pushPriority", "summaryEnabled", "summaryTitle", "summaryPriority",
						"summaryIntervalHours", "pollIntervalSeconds") :
				Set.of("endpoint", "authenticationHeaderName", "authenticationHeaderValue", "clearAuthentication",
						"pushEnabled", "pushTitle", "pushPriority", "summaryEnabled", "summaryTitle", "summaryPriority",
						"summaryIntervalHours", "pollIntervalSeconds");
		Map<String, String> fields = AdminRequest.read(headers, body, allowed,
				Set.of("clearAuthentication", "pushEnabled", "summaryEnabled"));
		AdminRequest.requireFields(fields,
				Set.of("endpoint", "authenticationHeaderName", "clearAuthentication", "pushEnabled", "pushTitle",
						"pushPriority", "summaryEnabled", "summaryTitle", "summaryPriority", "summaryIntervalHours",
						"pollIntervalSeconds"));
		return fields;
	}

	private static AlertingSettingsService.Update alertingUpdate(Map<String, String> fields) {
		return new AlertingSettingsService.Update(fields.get("endpoint"), settingBoolean(fields, "pushEnabled"),
				fields.get("pushTitle"), settingInteger(fields, "pushPriority"),
				settingBoolean(fields, "summaryEnabled"), fields.get("summaryTitle"),
				settingInteger(fields, "summaryPriority"), settingInteger(fields, "summaryIntervalHours"),
				settingInteger(fields, "pollIntervalSeconds"), fields.get("authenticationHeaderName"),
				fields.get("authenticationHeaderValue"), settingBoolean(fields, "clearAuthentication"));
	}

	private static Response alertingFailure(int status, String code, String message) {
		return IngestHttp.error(status, code, message);
	}

	private static String safeMessage(Exception exception, String fallback) {
		String message = exception.getMessage();
		return message == null || message.isBlank() ? fallback : message;
	}

	@GET
	@Path("users")
	public Response users(@Context SecurityContext security) {
		Certificate certificate = administrator(security);
		try {
			PrivilegeContext context = this.handlers.get().validate(certificate);
			List<Map<String, Object>> users = this.handlers
					.get()
					.getUsers(certificate)
					.stream()
					.filter(user -> user.getUserState() != UserState.SYSTEM && user.getUserState() != UserState.REMOTE &&
							!FIREWALL_FEED_USER.equals(user.getUsername()))
					.sorted(Comparator.comparing(UserRep::getUsername))
					.map(AdministrationResource::userView)
					.toList();
			return IngestHttp.json(200,
					Map.of("users", users, "tokenManagementAvailable", tokenManagementAvailable(context)));
		} catch (RuntimeException e) {
			logUnexpectedFailure("list users", e);
			throw ViewerHttp.failure(503);
		}
	}

	@POST
	@Path("users")
	public Response createUser(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		Map<String, String> fields = AdminRequest.read(headers, body,
				Set.of("username", "firstName", "lastName", "password", "kind"));
		AdminRequest.requireFields(fields, Set.of("username", "firstName", "lastName", "password", "kind"));
		String username = username(fields.get("username"));
		String firstName = AdminRequest.text(fields, "firstName", 128);
		String lastName = AdminRequest.text(fields, "lastName", 128);
		String kind = fields.get("kind");
		String rawPassword = fields.get("password");
		if (rawPassword == null
				|| rawPassword.isBlank()
				|| rawPassword.length() > 1024
				|| kind == null
				|| (!kind.equals("viewer") && !kind.equals("administrator")))
			throw ViewerHttp.failure(400);
		Set<String> roles = kind.equals("administrator") ? Set.of(VIEWER, ADMIN_ROLE, TOKEN_OPERATOR) : Set.of(VIEWER);
		char[] password = rawPassword.toCharArray();
		try {
			UserRep user = new UserRep("", username, firstName, lastName, UserState.ENABLED, Set.of(), roles, Locale.UK,
					Map.of(), null);
			UserRep created = this.handlers.get().addUser(certificate, user, password);
			return IngestHttp.json(201, userView(created));
		} catch (RuntimeException e) {
			throw ViewerHttp.failure(409);
		} finally {
			Arrays.fill(password, '\0');
		}
	}

	@PUT
	@Path("users/{username}/password")
	public Response setPassword(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security, java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("password"));
		AdminRequest.requireFields(fields, Set.of("password"));
		String rawPassword = fields.get("password");
		if (rawPassword == null || rawPassword.isBlank() || rawPassword.length() > 1024)
			throw ViewerHttp.failure(400);
		char[] password = rawPassword.toCharArray();
		try {
			UserRep user = this.handlers.get().getUser(certificate, username);
			if (user == null
					|| user.getUserState() == UserState.SYSTEM
					|| user.getUserState() == UserState.REMOTE
					|| FIREWALL_FEED_USER.equals(username)
					|| user.getRoles().contains(PRODUCER))
				throw ViewerHttp.failure(404);
			return IngestHttp.json(200, userView(this.handlers.get().setUserPassword(certificate, username, password)));
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ViewerHttp.failure(400);
		} finally {
			Arrays.fill(password, '\0');
		}
	}

	@PUT
	@Path("users/{username}/state")
	public Response setUserState(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security, java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("state"));
		AdminRequest.requireFields(fields, Set.of("state"));
		String stateValue = fields.get("state");
		if (!"ENABLED".equals(stateValue) && !"DISABLED".equals(stateValue))
			throw ViewerHttp.failure(400);
		UserState state = UserState.valueOf(stateValue);
		try {
			PrivilegeHandler handler = this.handlers.get();
			UserRep user = handler.getUser(certificate, username);
			if (user == null
					|| user.getUserState() == UserState.SYSTEM
					|| user.getUserState() == UserState.REMOTE
					|| FIREWALL_FEED_USER.equals(username)
					|| user.getRoles().contains(PRODUCER)
					|| (certificate.getUsername().equals(username) && state == UserState.DISABLED))
				throw ViewerHttp.failure(409);
			if (user.getRoles().contains(ADMIN_ROLE)
					&& user.getUserState() == UserState.ENABLED
					&& state == UserState.DISABLED
					&& activeAdministrators(handler.getUsers(certificate)) <= 1)
				throw ViewerHttp.failure(409);
			return IngestHttp.json(200, userView(handler.setUserState(certificate, username, state)));
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ViewerHttp.failure(409);
		}
	}

	@DELETE
	@Path("users/{username}")
	public Response deleteUser(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		try {
			PrivilegeHandler handler = this.handlers.get();
			UserRep user = handler.getUser(certificate, username);
			if (user == null)
				throw ViewerHttp.failure(404);
			if (user.getUserState() == UserState.SYSTEM || user.getUserState() == UserState.REMOTE || user
					.getRoles()
					.contains(PRODUCER) || user.getRoles().contains(ADMIN_ROLE) || certificate
					.getUsername()
					.equals(username) || FIREWALL_FEED_USER.equals(username))
				throw ViewerHttp.failure(409);
			handler.removeUser(certificate, username);
			return Response.noContent().header("Cache-Control", "no-store").build();
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ViewerHttp.failure(409);
		}
	}

	@GET
	@Path("external-identities")
	public Response externalIdentities(@Context SecurityContext security) {
		Certificate certificate = administrator(security);
		try {
			List<Map<String, Object>> identities = this.handlers.get()
					.getExternalIdentities(certificate)
					.stream()
					.map(AdministrationResource::externalIdentityView)
					.toList();
			return IngestHttp.json(200, Map.of("identities", identities));
		} catch (ViewerException e) {
			throw e;
		} catch (AccessDeniedException e) {
			throw ViewerHttp.failure(403);
		} catch (RuntimeException e) {
			String requestId = logUnexpectedFailure("list external identities", e);
			throw ViewerHttp.failure(503, "external_identity_list_unavailable",
					"External identities could not be loaded. Check application logs using the request ID.", requestId);
		}
	}

	@PUT
	@Path("external-identities/{userId}/access")
	public Response updateExternalIdentity(@PathParam("userId") String userId, @Context HttpHeaders headers,
			@Context SecurityContext security, java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		if (userId == null || userId.isBlank() || userId.length() > 128
				|| userId.chars().anyMatch(Character::isISOControl))
			throw ViewerHttp.failure(404);
		Set<String> required = Set.of("authorizationVersion", "blocked", "override", "viewer", "admin", "tokenOperator");
		Map<String, String> fields = AdminRequest.read(headers, body, required,
				Set.of("blocked", "override", "viewer", "admin", "tokenOperator"));
		AdminRequest.requireFields(fields, required);
		long version;
		try {
			version = Long.parseLong(fields.get("authorizationVersion"));
			if (version < 0)
				throw new NumberFormatException();
		} catch (NumberFormatException e) {
			throw ViewerHttp.failure(400, "Invalid authorization version. Refresh the identity and retry.");
		}
		boolean blocked = settingBoolean(fields, "blocked");
		boolean hasOverride = settingBoolean(fields, "override");
		Set<String> requestedRoles = new HashSet<>();
		if (settingBoolean(fields, "viewer"))
			requestedRoles.add(VIEWER);
		if (settingBoolean(fields, "admin"))
			requestedRoles.add(ADMIN_ROLE);
		if (settingBoolean(fields, "tokenOperator"))
			requestedRoles.add(TOKEN_OPERATOR);
		if (!hasOverride && !requestedRoles.isEmpty())
			throw ViewerHttp.failure(400, "Role checkboxes must be clear when the role override is disabled.");
		Set<String> override;
		try {
			override = hasOverride ? OidcRolePolicy.normalizeOverride(requestedRoles) : null;
		} catch (IllegalArgumentException e) {
			throw ViewerHttp.failure(400, e.getMessage());
		}
		PrivilegeHandler handler = this.handlers.get();
		try {
			User current = handler.getExternalIdentity(certificate, userId);
			if (current == null)
				throw ViewerHttp.failure(404);
			ExternalIdentity updatedIdentity = current.getExternalIdentity()
					.withBlocked(blocked)
					.withRoleOverride(override);
			User updated = handler.updateExternalIdentity(certificate, userId, updatedIdentity, version);
			if (updated == null)
				throw ViewerHttp.failure(404);
			logger.info("oidc_admin_access_changed actor={} userId={} issuer={} subject={} blocked={} override={} roles={}",
					certificate.getUsername(), updated.getUserId(), updatedIdentity.issuer(), updatedIdentity.subject(),
					blocked, override == null ? "mapped" : override.stream().sorted().toList(),
					updated.getRoles().stream().sorted().toList());
			return IngestHttp.json(200, externalIdentityView(updated));
		} catch (java.util.ConcurrentModificationException e) {
			throw ViewerHttp.failure(409, "Access changed. Refresh the identity and review its current settings.");
		} catch (ViewerException e) {
			throw e;
		} catch (AccessDeniedException e) {
			throw ViewerHttp.failure(403);
		} catch (RuntimeException e) {
			String requestId = logUnexpectedFailure("update external identity access", e);
			throw ViewerHttp.failure(409, "external_identity_update_conflict",
					"The external identity could not be updated. Reload the identity and try again.", requestId);
		}
	}

	@GET
	@Path("machines")
	public Response machines(@Context SecurityContext security) {
		Certificate certificate = administrator(security);
		try {
			PrivilegeHandler handler = this.handlers.get();
			Map<String, UserRep> producers = new HashMap<>();
			for (UserRep user : handler.getUsers(certificate))
				if (user.getRoles().contains(PRODUCER))
					producers.put(user.getUsername(), user);
			Set<String> usernames = new java.util.TreeSet<>(this.identities.instances().keySet());
			usernames.addAll(producers.keySet());
			List<Map<String, Object>> machines = new ArrayList<>();
			for (String username : usernames) {
				UserRep user = producers.get(username);
				List<Map<String, Object>> tokens = user == null ? List.of() : handler
						.getPersonalAccessTokens(certificate, username)
						.stream()
						.sorted(Comparator.comparing(PersonalAccessTokenRep::name))
						.map(AdministrationResource::tokenView)
						.toList();
				Map<String, Object> machine = new HashMap<>();
				machine.put("username", username);
				machine.put("instanceId", this.identities.instances().getOrDefault(username, ""));
				machine.put("producer", this.identities.producers().getOrDefault(username, ""));
				machine.put("state", user == null ? "MISSING" : user.getUserState().name());
				machine.put("tokens", tokens);
				machines.add(Map.copyOf(machine));
			}
			return IngestHttp.json(200, Map.of("machines", machines));
		} catch (AccessDeniedException e) {
			throw ViewerHttp.failure(403);
		} catch (RuntimeException e) {
			logUnexpectedFailure("list machines", e);
			throw ViewerHttp.failure(503);
		}
	}

	@POST
	@Path("machines")
	public Response createMachine(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		Map<String, String> fields = AdminRequest.read(headers, body,
				Set.of("username", "instanceId", "tokenName", "validDays", "producer"));
		AdminRequest.requireFields(fields, Set.of("username", "instanceId", "tokenName", "validDays"));
		String username = username(fields.get("username"));
		String instanceId = instanceId(fields.get("instanceId"));
		String producer = producer(fields.get("producer"));
		String tokenName = tokenName(fields.get("tokenName"));
		int validDays = AdminRequest.days(fields);
		if (this.identities.instances().containsKey(username) || this.identities.instances().containsValue(instanceId))
			throw ViewerHttp.failure(409);
		PrivilegeHandler handler = this.handlers.get();
		try {
			if (handler.getUser(certificate, username) != null)
				throw ViewerHttp.failure(409);
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			logUnexpectedFailure("check machine user", e);
			throw ViewerHttp.failure(503);
		}
		char[] machinePassword = randomPassword();
		String tokenId = null;
		boolean userCreated = false;
		try {
			UserRep machine = new UserRep("", username, username, "Machine", UserState.ENABLED, Set.of(),
					Set.of(PRODUCER), Locale.UK, Map.of(), null);
			handler.addUser(certificate, machine, machinePassword);
			userCreated = true;
			IssuedToken issued = issueToken(handler, certificate, username, tokenName, validDays);
			tokenId = issued.id();
			this.identities.setMachine(username, instanceId, producer);
			return IngestHttp.json(201,
					Map.of("username", username, "instanceId", instanceId, "producer", producer == null ? "" : producer,
							"tokenId", issued.id(), "token", issued.value()));
		} catch (ViewerException e) {
			rollbackMachine(handler, certificate, username, tokenId, userCreated);
			throw e;
		} catch (IllegalArgumentException e) {
			rollbackMachine(handler, certificate, username, tokenId, userCreated);
			throw ViewerHttp.failure(409);
		} catch (Exception e) {
			rollbackMachine(handler, certificate, username, tokenId, userCreated);
			logUnexpectedFailure("create machine and token", e);
			throw ViewerHttp.failure(503);
		} finally {
			Arrays.fill(machinePassword, '\0');
		}
	}

	@PUT
	@Path("machines/{username}")
	public Response setMachineIdentity(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security, java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("instanceId"));
		AdminRequest.requireFields(fields, Set.of("instanceId"));
		String instanceId = instanceId(fields.get("instanceId"));
		try {
			requireProducer(certificate, username);
			this.identities.setInstance(username, instanceId);
			return IngestHttp.json(200, Map.of("username", username, "instanceId", instanceId));
		} catch (ViewerException e) {
			throw e;
		} catch (IllegalArgumentException e) {
			throw ViewerHttp.failure(409);
		} catch (Exception e) {
			logUnexpectedFailure("update machine identity", e);
			throw ViewerHttp.failure(503);
		}
	}

	@PUT
	@Path("machines/{username}/producer")
	public Response setMachineProducer(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security, java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("producer"));
		AdminRequest.requireFields(fields, Set.of("producer"));
		String producer = producer(fields.get("producer"));
		try {
			requireProducer(certificate, username);
			this.identities.setProducer(username, producer);
			return IngestHttp.json(200, Map.of("username", username, "producer", producer));
		} catch (ViewerException e) {
			throw e;
		} catch (IllegalArgumentException e) {
			throw ViewerHttp.failure(409);
		} catch (Exception e) {
			logUnexpectedFailure("update machine producer", e);
			throw ViewerHttp.failure(503);
		}
	}

	@DELETE
	@Path("machines/{username}")
	public Response deleteMachine(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		try {
			PrivilegeHandler handler = this.handlers.get();
			UserRep user = handler.getUser(certificate, username);
			if (user != null && !user.getRoles().contains(PRODUCER))
				throw ViewerHttp.failure(409);
			if (user != null && !handler.getPersonalAccessTokens(certificate, username).isEmpty())
				throw ViewerHttp.failure(409);
			this.identities.remove(username);
			if (user != null)
				handler.removeUser(certificate, username);
			return Response.noContent().header("Cache-Control", "no-store").build();
		} catch (ViewerException e) {
			throw e;
		} catch (Exception e) {
			logUnexpectedFailure("delete machine", e);
			throw ViewerHttp.failure(503);
		}
	}

	@POST
	@Path("machines/{username}/tokens")
	public Response createMachineToken(@PathParam("username") String username, @Context HttpHeaders headers,
			@Context SecurityContext security, java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("name", "validDays"));
		AdminRequest.requireFields(fields, Set.of("name", "validDays"));
		String name = tokenName(fields.get("name"));
		int validDays = AdminRequest.days(fields);
		try {
			requireMappedProducer(certificate, username);
			IssuedToken token = issueToken(this.handlers.get(), certificate, username, name, validDays);
			return IngestHttp.json(201, Map.of("username", username, "tokenId", token.id(), "token", token.value()));
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			logUnexpectedFailure("create machine token", e);
			throw ViewerHttp.failure(503);
		}
	}

	@DELETE
	@Path("machines/{username}/tokens/{tokenId}")
	public Response revokeMachineToken(@PathParam("username") String username, @PathParam("tokenId") String tokenId,
			@Context HttpHeaders headers, @Context SecurityContext security) {
		Certificate certificate = administrator(headers, security);
		username = username(username);
		if (tokenId == null || !tokenId.matches("[0-9a-fA-F-]{36}"))
			throw ViewerHttp.failure(404);
		try {
			requireProducer(certificate, username);
			PrivilegeHandler handler = this.handlers.get();
			boolean exists = handler
					.getPersonalAccessTokens(certificate, username)
					.stream()
					.anyMatch(token -> token.tokenId().equals(tokenId));
			if (!exists)
				throw ViewerHttp.failure(404);
			handler.removePersonalAccessToken(certificate, tokenId);
			return Response.noContent().header("Cache-Control", "no-store").build();
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			logUnexpectedFailure("revoke machine token", e);
			throw ViewerHttp.failure(503);
		}
	}

	@GET
	@Path("firewall-feeds/tokens")
	public Response firewallFeedTokens(@Context SecurityContext security) {
		Certificate certificate = administrator(security);
		try {
			UserRep feedUser = this.handlers.get().getUser(certificate, FIREWALL_FEED_USER);
			List<Map<String, Object>> tokens = feedUser == null ? List.of() : this.handlers
					.get()
					.getPersonalAccessTokens(certificate, FIREWALL_FEED_USER)
					.stream()
					.filter(token -> token.privileges().equals(Set.of(FIREWALL_FEED_READ)))
					.sorted(Comparator.comparing(PersonalAccessTokenRep::name))
					.map(AdministrationResource::tokenView)
					.toList();
			return IngestHttp.json(200, Map.of("tokens", tokens));
		} catch (RuntimeException e) {
			String requestId = logUnexpectedFailure("list firewall feed tokens", e);
			throw ViewerHttp.failure(503, "firewall_feed_tokens_unavailable",
					"Firewall feed tokens could not be loaded. Check application logs using the request ID.", requestId);
		}
	}

	@POST
	@Path("firewall-feeds/tokens")
	public Response createFirewallFeedToken(@Context HttpHeaders headers, @Context SecurityContext security,
			java.io.InputStream body) {
		Certificate certificate = administrator(headers, security);
		Map<String, String> fields = AdminRequest.read(headers, body, Set.of("name", "validDays"));
		AdminRequest.requireFields(fields, Set.of("name", "validDays"));
		String name = tokenName(fields.get("name"));
		int validDays = AdminRequest.days(fields);
		PrivilegeHandler handler = this.handlers.get();
		boolean created = false;
		String tokenId = null;
		try {
			UserRep feedUser = handler.getUser(certificate, FIREWALL_FEED_USER);
			if (feedUser == null) {
				createFirewallFeedUser(handler, certificate);
				created = true;
			} else {
				requireFirewallFeedUser(feedUser);
			}
			IssuedToken issued = issueToken(handler, certificate, FIREWALL_FEED_USER, name, validDays,
					Set.of(FIREWALL_FEED_ROLE), Set.of(FIREWALL_FEED_READ));
			tokenId = issued.id();
			String token = Base64.getUrlEncoder().withoutPadding()
					.encodeToString(issued.value().getBytes(StandardCharsets.UTF_8));
			if (token.length() > 512)
				throw ViewerHttp.failure(503);
			return IngestHttp.json(201, Map.of("tokenId", issued.id(), "token", token));
		} catch (ViewerException e) {
			rollbackFirewallFeed(handler, certificate, tokenId, created);
			throw e;
		} catch (RuntimeException e) {
			String requestId = logUnexpectedFailure("create firewall feed token", e);
			rollbackFirewallFeed(handler, certificate, tokenId, created);
			throw ViewerHttp.failure(503, "firewall_feed_token_unavailable",
					"The firewall feed token could not be created. Check application logs using the request ID.", requestId);
		}
	}

	@DELETE
	@Path("firewall-feeds/tokens/{tokenId}")
	public Response revokeFirewallFeedToken(@PathParam("tokenId") String tokenId, @Context HttpHeaders headers,
			@Context SecurityContext security) {
		Certificate certificate = administrator(headers, security);
		if (tokenId == null || !tokenId.matches("[0-9a-fA-F-]{36}"))
			throw ViewerHttp.failure(404);
		try {
			PrivilegeHandler handler = this.handlers.get();
			UserRep feedUser = handler.getUser(certificate, FIREWALL_FEED_USER);
			if (feedUser == null)
				throw ViewerHttp.failure(404);
			requireFirewallFeedUser(feedUser);
			boolean exists = handler
					.getPersonalAccessTokens(certificate, FIREWALL_FEED_USER)
					.stream()
					.anyMatch(token -> token.tokenId().equals(tokenId));
			if (!exists)
				throw ViewerHttp.failure(404);
			handler.removePersonalAccessToken(certificate, tokenId);
			return Response.noContent().header("Cache-Control", "no-store").build();
		} catch (ViewerException e) {
			throw e;
		} catch (RuntimeException e) {
			String requestId = logUnexpectedFailure("revoke firewall feed token", e);
			throw ViewerHttp.failure(503, "firewall_feed_token_revoke_unavailable",
					"The firewall feed token could not be revoked. Check application logs using the request ID.", requestId);
		}
	}

	private Certificate administrator(SecurityContext security) {
		if (security == null || !(
				security.getUserPrincipal() instanceof ViewerAuthenticationFilter.Identity(
						Certificate certificate
				)))
			throw ViewerHttp.failure(401);
		this.sessions.requirePrivilege(certificate, ADMIN);
		return certificate;
	}

	private Certificate administrator(HttpHeaders headers, SecurityContext security) {
		this.sessions.checkRequest(headers, true);
		return administrator(security);
	}

	private static boolean settingBoolean(Map<String, String> fields, String name) {
		String value = fields.get(name);
		if ("true".equals(value))
			return true;
		if ("false".equals(value))
			return false;
		throw ViewerHttp.failure(400, name + " must be true or false.");
	}

	private static int settingInteger(Map<String, String> fields, String name) {
		String value = fields.get(name);
		if (value == null || !value.matches("[0-9]{1,4}"))
			throw ViewerHttp.failure(400, name + " must be a whole number.");
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw ViewerHttp.failure(400, name + " must be a whole number.");
		}
	}

	private void requireProducer(Certificate certificate, String username) {
		UserRep user = this.handlers.get().getUser(certificate, username);
		if (user == null || !user.getRoles().contains(PRODUCER) || user.getUserState() == UserState.SYSTEM)
			throw ViewerHttp.failure(404);
	}

	private void requireMappedProducer(Certificate certificate, String username) {
		requireProducer(certificate, username);
		if (!this.identities.instances().containsKey(username))
			throw ViewerHttp.failure(409);
	}

	private static void createFirewallFeedUser(PrivilegeHandler handler, Certificate certificate) {
		char[] password = randomPassword();
		try {
			UserRep user = new UserRep("", FIREWALL_FEED_USER, "Intruvia", "Firewall Feed", UserState.ENABLED,
					Set.of(), Set.of(FIREWALL_FEED_ROLE), Locale.UK, Map.of(), null);
			handler.addUser(certificate, user, password);
		} finally {
			Arrays.fill(password, '\0');
		}
	}

	private static void requireFirewallFeedUser(UserRep user) {
		if (user.getUserState() != UserState.ENABLED || !user.getRoles().equals(Set.of(FIREWALL_FEED_ROLE)))
			throw ViewerHttp.failure(409);
	}

	private static void rollbackFirewallFeed(PrivilegeHandler handler, Certificate certificate, String tokenId,
			boolean userCreated) {
		if (tokenId != null) {
			try {
				handler.removePersonalAccessToken(certificate, tokenId);
			} catch (RuntimeException ignored) {
			}
		}
		if (userCreated) {
			try {
				handler.removeUser(certificate, FIREWALL_FEED_USER);
			} catch (RuntimeException ignored) {
			}
		}
	}

	private static Map<String, Object> userView(UserRep user) {
		return Map.of("username", user.getUsername(), "firstName", user.getFirstname(), "lastName", user.getLastname(),
				"state", user.getUserState().name(), "roles", user.getRoles().stream().sorted().toList());
	}

	private static Map<String, Object> externalIdentityView(User user) {
		ExternalIdentity identity = user.getExternalIdentity();
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("userId", user.getUserId());
		result.put("username", user.getUsername());
		result.put("displayName", SessionDisplayName.format(user.getFirstname(), user.getLastname()));
		result.put("authorizationVersion", Long.toString(user.getAuthorizationVersion()));
		result.put("issuer", identity.issuer());
		result.put("subject", identity.subject());
		result.put("blocked", identity.blocked());
		result.put("override", identity.roleOverride() == null ? null : identity.roleOverride().stream().sorted().toList());
		result.put("roles", user.getRoles().stream().sorted().toList());
		result.put("lastLogin", user.getHistory().isLastLoginEmpty() ? null :
				user.getHistory().getLastLogin().toInstant().toString());
		return result;
	}

	private static String logUnexpectedFailure(String operation, Throwable exception) {
		String requestId = RequestIds.current();
		logger.error("request_failed requestId={} operation={} exceptionType={}", requestId, operation,
				exception.getClass().getName(), withoutExceptionMessages(exception));
		return requestId;
	}

	static Throwable withoutExceptionMessages(Throwable exception) {
		return withoutExceptionMessages(exception, Collections.newSetFromMap(new IdentityHashMap<>()), 0);
	}

	private static Throwable withoutExceptionMessages(Throwable exception, Set<Throwable> visited, int depth) {
		if (depth >= 8 || !visited.add(exception))
			return new Throwable("cause chain truncated");
		var safe = new Throwable(exception.getClass().getName());
		safe.setStackTrace(exception.getStackTrace());
		Throwable cause = exception.getCause();
		if (cause != null && !visited.contains(cause))
			safe.initCause(withoutExceptionMessages(cause, visited, depth + 1));
		return safe;
	}

	private static Map<String, Object> tokenView(PersonalAccessTokenRep token) {
		Map<String, Object> result = new HashMap<>();
		result.put("tokenId", token.tokenId());
		result.put("name", token.name());
		result.put("validFrom", token.validFrom().toInstant().toString());
		result.put("validTo", token.validTo().toInstant().toString());
		result.put("lastUsed", token.lastUsed() == null ? "" : token.lastUsed().toInstant().toString());
		result.put("privileges", token.privileges().stream().sorted().toList());
		return Map.copyOf(result);
	}

	private static boolean tokenManagementAvailable(PrivilegeContext context) {
		var privileges = context.getPrivileges();
		var tokenCreation = privileges.get(PRIVILEGE_PERSONAL_ACCESS_TOKEN);
		var otherUserTokenAccess = privileges.get(PRIVILEGE_PERSONAL_ACCESS_TOKEN_USER);
		return tokenCreation != null && otherUserTokenAccess != null && otherUserTokenAccess.isAllAllowed();
	}

	private static int activeAdministrators(List<UserRep> users) {
		return (int) users
				.stream()
				.filter(user -> user.getUserState() == UserState.ENABLED && user.getRoles().contains(ADMIN_ROLE))
				.count();
	}

	private static String username(String value) {
		if (value == null || !value.matches("[A-Za-z0-9][A-Za-z0-9._-]{2,127}"))
			throw ViewerHttp.failure(400);
		return value;
	}

	private static String instanceId(String value) {
		if (!MachineIdentities.validId(value))
			throw ViewerHttp.failure(400);
		return value;
	}

	private static String producer(String value) {
		if (value != null && !MachineIdentities.validProducer(value))
			throw ViewerHttp.failure(400);
		return value;
	}

	private static String tokenName(String value) {
		if (value == null || value.isBlank() || value.length() > 64 || value.chars().anyMatch(Character::isISOControl))
			throw ViewerHttp.failure(400);
		return value.strip();
	}

	private static IssuedToken issueToken(PrivilegeHandler handler, Certificate certificate, String username,
			String name, int validDays) {
		return issueToken(handler, certificate, username, name, validDays, Set.of(PRODUCER), Set.of(INGEST));
	}

	private static IssuedToken issueToken(PrivilegeHandler handler, Certificate certificate, String username,
			String name, int validDays, Set<String> roles, Set<String> privileges) {
		ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
		String value = handler.createPersonalAccessToken(certificate, username, name, now.minusMinutes(1),
				validDays == 0 ? PRACTICAL_NON_EXPIRY : now.plusDays(validDays), roles, privileges);
		String[] parts = value.split(":", 2);
		if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank())
			throw ViewerHttp.failure(503);
		return new IssuedToken(parts[0], parts[0] + ":" + parts[1]);
	}

	private static char[] randomPassword() {
		byte[] bytes = new byte[32];
		char[] result = new char[64];
		char[] hex = "0123456789abcdef".toCharArray();
		RANDOM.nextBytes(bytes);
		try {
			for (int i = 0; i < bytes.length; i++) {
				int value = bytes[i] & 0xff;
				result[i * 2] = hex[value >>> 4];
				result[i * 2 + 1] = hex[value & 0x0f];
			}
			return result;
		} finally {
			Arrays.fill(bytes, (byte) 0);
			Arrays.fill(hex, '\0');
		}
	}

	private static void rollbackMachine(PrivilegeHandler handler, Certificate certificate, String username,
			String tokenId, boolean userCreated) {
		if (tokenId != null) {
			try {
				handler.removePersonalAccessToken(certificate, tokenId);
			} catch (RuntimeException ignored) {
			}
		}
		if (userCreated) {
			try {
				handler.removeUser(certificate, username);
			} catch (RuntimeException ignored) {
			}
		}
	}

	private record IssuedToken(String id, String value) {
	}
}
