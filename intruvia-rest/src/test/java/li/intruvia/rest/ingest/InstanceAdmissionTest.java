// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import li.intruvia.core.auth.MachineIdentities;
import li.intruvia.core.ingest.EventAgePolicy;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class InstanceAdmissionTest {
	@Test
	public void enforcesOnePerInstanceBudgetForAllProducerRoutes() {
		var limits = new IngestionLimits(16_384, 1, 1, 100, 100, 20, 10, EventAgePolicy.DEFAULT);
		var admission = new InstanceAdmission(new MachineIdentities(Map.of("producer", "server-a")), limits);

		assertEquals(0, admission.acquire("server-a"));
		assertTrue(admission.acquire("server-a") > 0);
	}
}
