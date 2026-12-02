// SPDX-License-Identifier: AGPL-3.0-only
import {formatTime, formatNumber, locationText, hasCoordinates, unmappedReason} from '../utils/format.js';

export function eventSourceName(event) {
	if (event.source?.type === 'crowdsec') return 'CrowdSec';
	if (event.source?.type === 'fail2ban') return 'Fail2ban';
	return event.source?.type || 'Unknown source';
}

export function eventDetails(event) {
	const details = document.createElement('dl');
	const geo = event.geo || {};
	const fields = [
		['IP', event.subject?.ip || 'Unknown'], ['Server', event.source?.instanceId || 'Unknown'],
		['Source', eventSourceName(event)]
	];
	if (event.source?.type === 'crowdsec') {
		fields.push(['Scenario', event.attributes?.crowdsec?.scenario || 'Unknown']);
		if (event.attributes?.crowdsec?.alertId != null)
			fields.push(['Alert ID', String(event.attributes.crowdsec.alertId)]);
	} else if (event.source?.type === 'fail2ban') {
		fields.push(['Jail', event.attributes?.fail2ban?.jail || 'Unknown']);
	}
	fields.push(['Occurred', formatTime(event.occurredAt)],
		['Received', formatTime(event.receivedAt)], ['Location', locationText(geo)],
		['Map status', hasCoordinates(event) ? 'Mapped' : unmappedReason(event)]);
	if (Number.isFinite(geo.accuracyRadiusKm)) fields.push(['Accuracy radius', `${formatNumber(geo.accuracyRadiusKm)} km`]);
	for (const [label, value] of fields) {
		const term = document.createElement('dt');
		term.textContent = label;
		const description = document.createElement('dd');
		description.textContent = value;
		details.append(term, description);
	}
	return details;
}
