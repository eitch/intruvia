// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.model;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;

import java.lang.reflect.Type;

/** Shared wire codec. String sequences preserve all signed 64-bit values in browsers. */
public final class EventJson {
	private static final Gson GSON = new GsonBuilder().serializeNulls()
			.registerTypeAdapter(SecurityEvent.Attributes.class, new AttributesAdapter()).create();

	private EventJson() {}

	public static String write(Object value) { return GSON.toJson(value); }

	public static <T> T read(String json, Class<T> type) { return GSON.fromJson(json, type); }

	private static final class AttributesAdapter implements JsonSerializer<SecurityEvent.Attributes>,
			JsonDeserializer<SecurityEvent.Attributes> {
		@Override
		public JsonElement serialize(SecurityEvent.Attributes value, Type type, JsonSerializationContext context) {
			if (value == null)
				return com.google.gson.JsonNull.INSTANCE;
			JsonObject object = new JsonObject();
			if (value.fail2ban() != null)
				object.add("fail2ban", context.serialize(value.fail2ban()));
			else
				object.add("crowdsec", context.serialize(value.crowdsec()));
			return object;
		}

		@Override
		public SecurityEvent.Attributes deserialize(JsonElement json, Type type, JsonDeserializationContext context)
				throws JsonParseException {
			if (!json.isJsonObject())
				throw new JsonParseException("Invalid event attributes");
			JsonObject object = json.getAsJsonObject();
			boolean fail2ban = object.has("fail2ban") && !object.get("fail2ban").isJsonNull();
			boolean crowdsec = object.has("crowdsec") && !object.get("crowdsec").isJsonNull();
			if (fail2ban == crowdsec)
				throw new JsonParseException("Exactly one source-specific attribute bag is required");
			return fail2ban ? new SecurityEvent.Attributes(context.deserialize(object.get("fail2ban"), SecurityEvent.Fail2ban.class), null) :
				new SecurityEvent.Attributes(null, context.deserialize(object.get("crowdsec"), SecurityEvent.CrowdSec.class));
		}
	}
}
