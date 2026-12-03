// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AdminRequestTest {
	@Test
	public void parsesNativeBooleansOnlyForDeclaredBooleanFieldsAndKeepsStringCompatibility() {
		var parsed = read("{\"enabled\":true,\"label\":\"active\"}", Set.of("enabled", "label"), Set.of("enabled"));
		assertEquals(Map.of("enabled", "true", "label", "active"), parsed);
		assertEquals(Map.of("enabled", "false"), read("{\"enabled\":\"false\"}", Set.of("enabled"), Set.of("enabled")));

		assertBadRequest(() -> read("{\"enabled\":true}", Set.of("enabled"), Set.of()), "unsupported field or value type");
		assertBadRequest(() -> read("{\"other\":true}", Set.of("enabled"), Set.of("enabled")), "unsupported field or value type");
		assertBadRequest(() -> read("{\"enabled\":[]}", Set.of("enabled"), Set.of("enabled")), "unsupported field or value type");
		assertBadRequest(() -> read("{\"enabled\":true,\"enabled\":false}", Set.of("enabled"), Set.of("enabled")),
				"unsupported field or value type");
		assertBadRequest(() -> read("{\"enabled\":true} trailing", Set.of("enabled"), Set.of("enabled")), "valid JSON");
	}

	private static Map<String, String> read(String json, Set<String> allowed, Set<String> booleanFields) {
		return AdminRequest.read(headers(), new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), allowed, booleanFields);
	}

	private static void assertBadRequest(Runnable action, String expectedMessage) {
		var exception = assertThrows(ViewerException.class, action::run);
		assertEquals(400, exception.getResponse().getStatus());
		assertEquals(String.class, exception.getResponse().getEntity().getClass());
		assertTrue(((String) exception.getResponse().getEntity()).contains(expectedMessage));
	}

	private static HttpHeaders headers() {
		return (HttpHeaders) Proxy.newProxyInstance(HttpHeaders.class.getClassLoader(), new Class<?>[]{HttpHeaders.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "equals" -> proxy == args[0];
					case "hashCode" -> System.identityHashCode(proxy);
					case "toString" -> "test headers";
					case "getMediaType" -> MediaType.APPLICATION_JSON_TYPE;
					default -> null;
				});
	}
}