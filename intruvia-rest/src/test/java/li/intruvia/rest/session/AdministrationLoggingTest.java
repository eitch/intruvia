// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdministrationLoggingTest {
	@Test
	public void stripsExceptionMessagesButRetainsTypesAndStackLocations() {
		String secret = "token-secret-marker";
		var cause = new IOException(secret);
		var exception = new IllegalStateException(secret, cause);

		Throwable safe = AdministrationResource.withoutExceptionMessages(exception);

		assertEquals(IllegalStateException.class.getName(), safe.getMessage());
		assertEquals(IOException.class.getName(), safe.getCause().getMessage());
		assertFalse(safe.getMessage().contains(secret));
		assertFalse(safe.getCause().getMessage().contains(secret));
		assertTrue(safe.getStackTrace().length > 0);
		assertTrue(safe.getCause().getStackTrace().length > 0);
	}
}