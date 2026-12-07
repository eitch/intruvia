// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.persistence;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class EventModelTemplateSynchronizerTest {
	@Test
	public void packagedTemplatesContainAllRequiredResources() {
		try (var stream = EventModelTemplateSynchronizer.class.getResourceAsStream("/model/templates.xml")) {
			assertNotNull(stream);
			assertEquals(3, EventModelTemplateSynchronizer.parseTemplates(stream).size());
		} catch (Exception e) {
			throw new AssertionError(e);
		}
	}

	@Test
	public void missingOrMalformedTemplateResourcesFailValidation() {
		assertThrows(IllegalStateException.class, () -> parse("<StrolchModel/>"));
		assertThrows(RuntimeException.class, () -> parse("<StrolchModel>"));
	}

	private static void parse(String xml) {
		EventModelTemplateSynchronizer.parseTemplates(
				new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
	}
}