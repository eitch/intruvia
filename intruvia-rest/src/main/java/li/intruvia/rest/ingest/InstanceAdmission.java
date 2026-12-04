// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import li.intruvia.core.auth.MachineIdentities;

import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared per-instance token buckets for all authenticated producer endpoints.
 */
public final class InstanceAdmission {
	private final MachineIdentities identities;
	private final IngestionLimits limits;
	private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();

	public InstanceAdmission(MachineIdentities identities, IngestionLimits limits) {
		this.identities = identities;
		this.limits = limits;
		identities
				.instances()
				.values()
				.forEach(instance -> this.buckets.put(instance,
						new TokenBucket(limits.eventsPerSecond(), limits.burst())));
	}

	public int acquire(String instanceId) {
		TokenBucket bucket = this.buckets.get(instanceId);
		if (bucket != null)
			return bucket.acquire();
		synchronized (this.buckets) {
			var active = new HashSet<>(this.identities.instances().values());
			this.buckets.keySet().removeIf(value -> !active.contains(value));
			return this.buckets
					.computeIfAbsent(instanceId,
							ignored -> new TokenBucket(this.limits.eventsPerSecond(), this.limits.burst()))
					.acquire();
		}
	}
}
