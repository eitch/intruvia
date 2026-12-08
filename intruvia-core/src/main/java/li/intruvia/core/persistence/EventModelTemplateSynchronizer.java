// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.persistence;

import li.strolch.agent.api.ComponentContainer;
import li.strolch.model.Resource;
import li.strolch.model.StrolchRootElement;
import li.strolch.model.xml.StrolchXmlHelper;
import li.strolch.privilege.model.Certificate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static li.intruvia.core.model.ModelConstants.*;
import static li.strolch.model.StrolchModelConstants.TEMPLATE;

public final class EventModelTemplateSynchronizer {
	private static final String TEMPLATE_RESOURCE = "/model/templates.xml";
	private static final Map<String, Map<String, Set<String>>> REQUIRED_PARAMETERS = Map.of(
			TYPE_SECURITY_EVENT, Map.of(
					BAG_ENVELOPE, Set.of(PARAM_SCHEMA_VERSION, PARAM_SEQUENCE, PARAM_CATEGORY, PARAM_ACTION,
							PARAM_OCCURRED_AT, PARAM_RECEIVED_AT),
					BAG_SOURCE, Set.of(PARAM_TYPE, PARAM_INSTANCE_ID, PARAM_EVENT_ID),
					BAG_SUBJECT, Set.of(PARAM_IP),
					BAG_OBSERVER, Set.of(PARAM_ID),
					BAG_ATTRIBUTES_FAIL2BAN, Set.of(PARAM_JAIL, PARAM_FAILURES),
					BAG_ATTRIBUTES_CROWDSEC, Set.of(PARAM_ALERT_ID, PARAM_SCENARIO),
					BAG_GEO, Set.of(PARAM_STATUS, PARAM_COUNTRY_CODE, PARAM_COUNTRY_NAME, PARAM_REGION, PARAM_CITY,
							PARAM_LATITUDE, PARAM_LONGITUDE, PARAM_ACCURACY_RADIUS_KM, PARAM_PROVIDER,
							PARAM_DATABASE_EDITION, PARAM_DATABASE_BUILD_AT, PARAM_LOOKED_UP_AT)),
			TYPE_INGEST_RECEIPT, Map.of(
					BAG_PARAMETERS, Set.of(PARAM_INSTANCE_ID, PARAM_SOURCE_EVENT_ID, PARAM_PAYLOAD_DIGEST, PARAM_EVENT_ID,
							PARAM_SEQUENCE, PARAM_EXPIRES_AT)),
			TYPE_EVENT_STREAM_STATE, Map.of(
					BAG_PARAMETERS, Set.of(PARAM_LAST_COMMITTED_SEQUENCE, PARAM_MIN_AFTER)),
			TYPE_IP_MANAGEMENT_STATE, Map.of(
					BAG_PARAMETERS, Set.of(PARAM_IP, PARAM_COMMENT, PARAM_REMOVED, PARAM_ALLOWLISTED, PARAM_ALLOWLISTED_AT,
							PARAM_ALLOWLISTED_BY)));

	public void synchronize(ComponentContainer container, Certificate certificate) {
		Map<String, Resource> templates = loadTemplates();
		for (String realm : container.getRealmNames()) {
			try (var tx = container.getRealm(realm)
					.openTx(certificate, "SynchronizeEventModelTemplates", false)
					.rollbackOnFailure()) {
				for (Resource template : templates.values())
					tx.addOrUpdate(template.getClone());
				tx.commitOnClose();
			}
		}
	}

	private static Map<String, Resource> loadTemplates() {
		try (InputStream stream = EventModelTemplateSynchronizer.class.getResourceAsStream(TEMPLATE_RESOURCE)) {
			if (stream == null)
				throw new IllegalStateException("Missing event model templates");
			return parseTemplates(stream);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read event model templates", e);
		}
	}

	static Map<String, Resource> parseTemplates(InputStream stream) {
		Map<String, StrolchRootElement> parsed = StrolchXmlHelper.parseToMap(stream, StandardCharsets.UTF_8.name());
		if (!parsed.keySet().equals(REQUIRED_PARAMETERS.keySet()))
			throw new IllegalStateException("Unexpected event model template IDs: " + parsed.keySet());

		Map<String, Resource> templates = new HashMap<>();
		for (var entry : parsed.entrySet()) {
			if (!(entry.getValue() instanceof Resource resource))
				throw new IllegalStateException("Event model template is not a Resource: " + entry.getKey());
			if (!TEMPLATE.equals(resource.getType()))
				throw new IllegalStateException("Event model template has unexpected type: " + entry.getKey());

			for (var bag : REQUIRED_PARAMETERS.get(entry.getKey()).entrySet())
				for (String parameter : bag.getValue())
					if (!resource.hasParameter(bag.getKey(), parameter))
						throw new IllegalStateException("Missing event model template parameter " + bag.getKey() + "."
								+ parameter + " on " + entry.getKey());
			templates.put(entry.getKey(), resource);
		}
		return Map.copyOf(templates);
	}
}