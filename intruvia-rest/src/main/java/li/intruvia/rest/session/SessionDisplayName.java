// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import li.strolch.privilege.model.Certificate;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class SessionDisplayName {
	private static final String EXTERNAL_IDENTITY = "External identity";

	private SessionDisplayName() {
	}

	static String forCertificate(Certificate certificate) {
		if (!certificate.isRemoteUser())
			return certificate.getUsername();
		return format(certificate.getFirstname(), certificate.getLastname());
	}

	static String format(String firstName, String lastName) {
		String name = Stream.of(firstName, lastName)
				.filter(Objects::nonNull)
				.map(String::strip)
				.filter(value -> !value.isEmpty())
				.collect(Collectors.joining(" "));
		return name.isEmpty() ? EXTERNAL_IDENTITY : name;
	}
}