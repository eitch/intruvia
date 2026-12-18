// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest;

import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.rest.auth.MachineAuthenticationFilter;
import li.intruvia.rest.firewall.FirewallFeedAuthenticationFilter;
import li.intruvia.rest.firewall.FirewallFeedResource;
import li.intruvia.rest.ingest.*;
import li.intruvia.rest.read.EventsResource;
import li.intruvia.rest.session.*;
import li.strolch.agent.api.StrolchAgent;
import li.strolch.oidc.web.OidcWebConfiguration;
import li.strolch.oidc.web.OidcWebResource;
import li.strolch.privilege.handler.PrivilegeHandler;
import li.strolch.service.api.ServiceHandler;
import org.glassfish.jersey.server.ResourceConfig;

import java.net.URI;
import java.time.Duration;
import java.util.function.Supplier;

public class IntruviaRestApplication extends ResourceConfig {
	private Supplier<StrolchAgent> agents;
	public IntruviaRestApplication() {
		property("jersey.config.server.wadl.disableWadl", true);
	}

	public IntruviaRestApplication(Supplier<PrivilegeHandler> handler, MachineIdentities identities) {
		this();
		register(new MachineAuthenticationFilter(handler, identities));
	}

	public IntruviaRestApplication(Supplier<PrivilegeHandler> handler, MachineIdentities identities,
			Supplier<ServiceHandler> services, Supplier<StrolchAgent> agents, IngestionLimits limits) {
		this(handler, identities, services, agents, limits,
				new li.intruvia.rest.ingest.TokenBucket(limits.globalPerSecond(), limits.globalBurst()));
	}

	public IntruviaRestApplication(Supplier<PrivilegeHandler> handler, MachineIdentities identities,
			Supplier<ServiceHandler> services, Supplier<StrolchAgent> agents, IngestionLimits limits,
			li.intruvia.rest.ingest.TokenBucket globalAdmission) {
		this(handler, identities);
		this.agents = agents;
		register(new GlobalAdmissionFilter(globalAdmission));
		var admission = new InstanceAdmission(identities, limits);
		register(new Fail2banResource(services, identities, limits, admission));
		register(new CrowdSecResource(services, identities, limits, admission));
		register(new Fail2banInstallResource());
		register(new Fail2banSetupResource());
		register(new EventsResource(services, agents));
		register(new FirewallFeedAuthenticationFilter(handler));
		register(new FirewallFeedResource(services));
		register(IngestExceptionMapper.class);
	}

	public IntruviaRestApplication viewers(ViewerSessions sessions) {
		register(new SessionResource(sessions));
		register(new ViewerAuthenticationFilter(sessions));
		register(ViewerException.Mapper.class);
		return this;
	}

	public IntruviaRestApplication viewers(ViewerSessions sessions, Supplier<PrivilegeHandler> handler,
			MachineIdentities identities) {
		return viewers(sessions, handler, identities, null);
	}

	public IntruviaRestApplication viewers(ViewerSessions sessions, Supplier<PrivilegeHandler> handler,
			MachineIdentities identities, li.intruvia.rest.session.AlertingSettingsService alertingSettings) {
		viewers(sessions);
		register(new AdministrationResource(sessions, handler, identities, alertingSettings, this.agents));
		return this;
	}

	/**
	 * Registers OIDC browser login; a {@code null} configuration keeps it disabled. The role mapper must only grant
	 * explicitly configured roles; enabling OIDC alone grants nothing.
	 */
	public IntruviaRestApplication oidc(ViewerSessions sessions, Supplier<PrivilegeHandler> handler,
			OidcConfiguration configuration,
			java.util.function.Function<li.strolch.oidc.VerifiedOidcIdentity, java.util.Set<String>> roleMapper,
			java.time.Clock clock) {
		OidcResource application = new OidcResource(sessions, handler, configuration, roleMapper, clock);
		register(application);
		if (configuration != null) {
			String origin = sessions.configuration().origin();
			var webConfiguration = new OidcWebConfiguration(configuration.redirectUri(sessions.configuration()),
					URI.create(origin + "/"), URI.create(origin + "/#sso-pending"),
					URI.create(origin + "/#sso-denied"), URI.create(origin + "/#sso-failed"),
					"IntruviaOidcTransaction", sessions.configuration().secure(), configuration.allowHttpLoopback(),
					Duration.ofMinutes(5), OidcWebConfiguration.DEFAULT_MAX_PENDING_TRANSACTIONS);
			register(new OidcWebResource(webConfiguration, application::webClient, application));
		}
		return this;
	}
}
