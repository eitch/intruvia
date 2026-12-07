// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.firewall;

import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import li.intruvia.core.read.FirewallIpFeedService;
import li.intruvia.rest.dto.ApiError;
import li.intruvia.rest.ops.RequestIds;
import li.strolch.privilege.base.AccessDeniedException;
import li.strolch.privilege.handler.PrivilegeHandler;
import li.strolch.privilege.model.Certificate;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Base64;
import java.util.Set;
import java.util.function.Supplier;

@FirewallFeed
@Priority(Priorities.AUTHENTICATION)
public final class FirewallFeedAuthenticationFilter implements ContainerRequestFilter {
	private static final String TOKEN_QUERY = "token";
	private static final String PRIVILEGE = FirewallIpFeedService.READ_PRIVILEGE;
	private static final String FEED_IDENTITY = "intruvia-firewall-feed";
	private static final int MAX_TOKEN_LENGTH = 512;
	private final Supplier<PrivilegeHandler> handler;

	public FirewallFeedAuthenticationFilter(Supplier<PrivilegeHandler> handler) {
		this.handler = handler;
	}

	@Override
	public void filter(ContainerRequestContext request) {
		if (request.getUriInfo().getQueryParameters().containsKey(TOKEN_QUERY)) {
			request.abortWith(unauthorized());
			return;
		}
		var values = request.getHeaders().get("Authorization");
		String header = values != null && values.size() == 1 ? values.getFirst() : null;
		String encodedToken = header != null && header.regionMatches(true, 0, "Bearer ", 0, 7) ?
				header.substring(7) : null;
		String token = encodedToken == null || encodedToken.length() > MAX_TOKEN_LENGTH ? null :
				decodeToken(encodedToken);
		if (token == null) {
			request.abortWith(unauthorized());
			return;
		}

		PrivilegeHandler privileges = this.handler.get();
		Certificate certificate;
		try {
			certificate = privileges.authenticatePersonalAccessToken(token, "intruvia-firewall-feed");
			var context = privileges.validate(certificate);
			if (!FEED_IDENTITY.equals(certificate.getUsername()) || !certificate.getUsage().isApi() ||
					!context.getPrivileges().keySet().equals(Set.of(PRIVILEGE)) ||
					!context.hasPrivilege(PRIVILEGE, PRIVILEGE)) {
				request.abortWith(forbidden());
				return;
			}
		} catch (AccessDeniedException e) {
			request.abortWith(unauthorized());
			return;
		}

		Identity identity = new Identity(certificate);
		boolean secure = request.getSecurityContext().isSecure();
		request.setSecurityContext(new SecurityContext() {
			@Override
			public Principal getUserPrincipal() {
				return identity;
			}

			@Override
			public boolean isUserInRole(String role) {
				return PRIVILEGE.equals(role);
			}

			@Override
			public boolean isSecure() {
				return secure;
			}

			@Override
			public String getAuthenticationScheme() {
				return "Bearer";
			}
		});
	}

	private static String decodeToken(String value) {
		if (value.matches("[A-Za-z0-9-]+:[A-Za-z0-9_+/=-]+"))
			return value;
		if (!value.matches("[A-Za-z0-9_-]+"))
			return null;
		try {
			byte[] decoded = Base64.getUrlDecoder().decode(value);
			String token = new String(decoded, StandardCharsets.UTF_8);
			if (!Base64.getUrlEncoder().withoutPadding().encodeToString(decoded).equals(value) ||
					!token.matches("[A-Za-z0-9-]+:[A-Za-z0-9_+/=-]+"))
				return null;
			return token;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public record Identity(Certificate certificate) implements Principal {
		@Override
		public String getName() {
			return this.certificate.getUsername();
		}
	}

	private static Response unauthorized() {
		return Response
				.status(401)
				.type(MediaType.APPLICATION_JSON_TYPE)
				.header("Cache-Control", "no-store")
				.header("X-Content-Type-Options", "nosniff")
				.header("WWW-Authenticate", "Bearer")
				.entity(li.intruvia.core.model.EventJson.write(new ApiError(
						new ApiError.Error("unauthorized", "Authentication required", RequestIds.current()))))
				.build();
	}

	private static Response forbidden() {
		return Response
				.status(403)
				.type(MediaType.APPLICATION_JSON_TYPE)
				.header("Cache-Control", "no-store")
				.header("X-Content-Type-Options", "nosniff")
				.entity(li.intruvia.core.model.EventJson.write(new ApiError(
						new ApiError.Error("forbidden", "Firewall feed permission required", RequestIds.current()))))
				.build();
	}
}