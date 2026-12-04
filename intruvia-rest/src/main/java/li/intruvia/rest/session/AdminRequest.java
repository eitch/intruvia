// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.session;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

final class AdminRequest {
	private AdminRequest() {
	}

	static Map<String, String> read(HttpHeaders headers, InputStream body, Set<String> allowed) {
		return read(headers, body, allowed, Set.of());
	}

	static Map<String, String> read(HttpHeaders headers, InputStream body, Set<String> allowed,
			Set<String> booleanFields) {
		MediaType media = headers.getMediaType();
		if (media == null || !media.isCompatible(MediaType.APPLICATION_JSON_TYPE) || !media
				.getParameters()
				.getOrDefault("charset", "UTF-8")
				.equalsIgnoreCase("UTF-8") || headers.getHeaderString("Content-Encoding") != null)
			throw ViewerHttp.failure(415, "This request must use UTF-8 JSON. Check the Content-Type header.");
		try {
			byte[] bytes = body.readNBytes(8193);
			if (bytes.length > 8192)
				throw ViewerHttp.failure(413,
						"The request body exceeds the 8 KB limit. Reduce the submitted data and try again.");
			String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
			try (var reader = new JsonReader(new StringReader(text))) {
				reader.setStrictness(Strictness.STRICT);
				Map<String, String> fields = new HashMap<>();
				reader.beginObject();
				while (reader.hasNext()) {
					String key = reader.nextName();
					JsonToken value = reader.peek();
					if (!allowed.contains(key) || fields.containsKey(key) || (
							value != JsonToken.STRING && value != JsonToken.NUMBER && (
									value != JsonToken.BOOLEAN
											|| !booleanFields.contains(key))))
						throw ViewerHttp.failure(400,
								"The request contains an unsupported field or value type. Use true or false for checkbox fields.");
					fields.put(key,
							value == JsonToken.BOOLEAN ? Boolean.toString(reader.nextBoolean()) : reader.nextString());
				}
				reader.endObject();
				if (reader.peek() != JsonToken.END_DOCUMENT)
					throw ViewerHttp.failure(400, "The request body contains extra data after the JSON object.");
				return Map.copyOf(fields);
			}
		} catch (IOException | IllegalArgumentException | IllegalStateException e) {
			throw ViewerHttp.failure(400, "The request body is not valid JSON. Check its syntax and required fields.");
		}
	}

	static void requireFields(Map<String, String> fields, Set<String> required) {
		if (!fields.keySet().containsAll(required)) {
			Set<String> missing = new java.util.HashSet<>(required);
			missing.removeAll(fields.keySet());
			throw ViewerHttp.failure(400, "Missing required request field(s): " + String.join(", ", missing) + ".");
		}
	}

	static String text(Map<String, String> fields, String name, int maximum) {
		String value = fields.get(name);
		if (value == null || value.isBlank() || value.length() > maximum || value
				.chars()
				.anyMatch(Character::isISOControl))
			throw ViewerHttp.failure(400,
					"Field '" + name + "' must be non-empty and no longer than " + maximum + " characters.");
		return value.strip();
	}

	static int days(Map<String, String> fields) {
		String value = fields.get("validDays");
		if (value == null || !value.matches("[0-9]{1,4}"))
			throw ViewerHttp.failure(400, "validDays must be a whole number between 0 and 3650.");
		try {
			int days = Integer.parseInt(value);
			if (days < 0 || days > 3650)
				throw ViewerHttp.failure(400, "validDays must be between 0 and 3650.");
			return days;
		} catch (NumberFormatException e) {
			throw ViewerHttp.failure(400, "validDays must be a whole number between 0 and 3650.");
		}
	}
}
