// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.ingest;

import li.strolch.service.api.ServiceArgument;

/**
 * Producer data only. Identity is resolved by the service from its certificate.
 */
public final class IngestArgument extends ServiceArgument {
	public IngestEvent event;

	public IngestArgument() {
	}

	public IngestArgument(IngestEvent event) {
		this.event = event;
	}
}
