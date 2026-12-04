// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.rest.ingest;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import li.intruvia.core.ingest.CrowdSecEvent;
import li.intruvia.core.ingest.InvalidEventException;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses the bounded JSON array emitted by CrowdSec's HTTP notification plugin.
 */
public final class CrowdSecRequestParser {
	public static final int DEFAULT_MAXIMUM_BODY_BYTES = 256 * 1024;
	public static final int DEFAULT_MAXIMUM_ALERTS = 100;
	private final int maximumBodyBytes;
	private final int maximumAlerts;

	public CrowdSecRequestParser() {
		this(DEFAULT_MAXIMUM_BODY_BYTES, DEFAULT_MAXIMUM_ALERTS);
	}

	public CrowdSecRequestParser(int maximumBodyBytes, int maximumAlerts) {
		if (maximumBodyBytes <= 0 || maximumBodyBytes == Integer.MAX_VALUE || maximumAlerts <= 0)
			throw new IllegalArgumentException("CrowdSec batch bounds must be positive and finite");
		this.maximumBodyBytes = maximumBodyBytes;
		this.maximumAlerts = maximumAlerts;
	}

	public List<CrowdSecEvent> parse(InputStream input) throws IOException {
		byte[] body = input.readNBytes(this.maximumBodyBytes + 1);
		if (body.length > this.maximumBodyBytes)
			throw new InvalidEventException(true);
		String json;
		try {
			json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body)).toString();
		} catch (CharacterCodingException e) {
			throw new InvalidEventException(false);
		}
		try (JsonReader reader = new JsonReader(new StringReader(json))) {
			reader.setStrictness(Strictness.STRICT);
			List<CrowdSecEvent> events = new ArrayList<>();
			reader.beginArray();
			while (reader.hasNext()) {
				if (events.size() == this.maximumAlerts)
					throw new InvalidEventException(false);
				events.add(readAlert(reader));
			}
			reader.endArray();
			if (reader.peek() != JsonToken.END_DOCUMENT || events.isEmpty())
				throw new InvalidEventException(false);
			return List.copyOf(events);
		} catch (IOException | IllegalArgumentException | IllegalStateException | ArithmeticException e) {
			throw new InvalidEventException(false);
		}
	}

	private static CrowdSecEvent readAlert(JsonReader reader) throws IOException {
		Long id = null;
		String scenario = null;
		String startAt = null;
		Source source = null;
		boolean idSeen = false;
		boolean scenarioSeen = false;
		boolean startAtSeen = false;
		boolean sourceSeen = false;
		reader.beginObject();
		while (reader.hasNext()) {
			String name = reader.nextName();
			switch (name) {
				case "id" -> {
					if (idSeen)
						throw new InvalidEventException(false);
					idSeen = true;
					id = readId(reader);
				}
				case "scenario" -> {
					if (scenarioSeen)
						throw new InvalidEventException(false);
					scenarioSeen = true;
					scenario = readString(reader);
				}
				case "start_at" -> {
					if (startAtSeen)
						throw new InvalidEventException(false);
					startAtSeen = true;
					startAt = readString(reader);
				}
				case "source" -> {
					if (sourceSeen)
						throw new InvalidEventException(false);
					sourceSeen = true;
					source = readSource(reader);
				}
				default -> reader.skipValue();
			}
		}
		reader.endObject();
		if (!scenarioSeen || !startAtSeen || !sourceSeen || source == null)
			throw new InvalidEventException(false);
		return CrowdSecEvent.normalize(id, startAt, source.scope(), source.value(), scenario);
	}

	private static Source readSource(JsonReader reader) throws IOException {
		String scope = null;
		String value = null;
		boolean scopeSeen = false;
		boolean valueSeen = false;
		reader.beginObject();
		while (reader.hasNext()) {
			switch (reader.nextName()) {
				case "scope" -> {
					if (scopeSeen)
						throw new InvalidEventException(false);
					scopeSeen = true;
					scope = readString(reader);
				}
				case "value" -> {
					if (valueSeen)
						throw new InvalidEventException(false);
					valueSeen = true;
					value = readString(reader);
				}
				default -> reader.skipValue();
			}
		}
		reader.endObject();
		if (!scopeSeen || !valueSeen)
			throw new InvalidEventException(false);
		return new Source(scope, value);
	}

	private static Long readId(JsonReader reader) throws IOException {
		if (reader.peek() == JsonToken.NULL) {
			reader.nextNull();
			return null;
		}
		if (reader.peek() != JsonToken.NUMBER)
			throw new InvalidEventException(false);
		long id = new BigDecimal(reader.nextString()).longValueExact();
		if (id < 0)
			throw new InvalidEventException(false);
		return id == 0 ? null : id;
	}

	private static String readString(JsonReader reader) throws IOException {
		if (reader.peek() != JsonToken.STRING)
			throw new InvalidEventException(false);
		return reader.nextString();
	}

	private record Source(String scope, String value) {
	}
}
