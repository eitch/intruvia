// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import {eventSourceName, ipThreatLinks} from '../components/eventDetails.js';
import {formatNumber, formatTime, hasCoordinates, locationText, unmappedReason} from '../utils/format.js';

const PAGE_SIZE = 100;

export default class IpSearchPage {
	constructor(root, onSessionEnded) {
		this.root = root;
		this.onSessionEnded = onSessionEnded;
		this.form = root.querySelector('#ip-search-form');
		this.input = root.querySelector('#ip-search-address');
		this.status = root.querySelector('#ip-search-status');
		this.empty = root.querySelector('#ip-search-empty');
		this.overview = root.querySelector('#ip-search-overview');
		this.overviewAddress = root.querySelector('#ip-search-overview-address');
		this.overviewGeo = root.querySelector('#ip-search-overview-geo');
		this.overviewLinks = root.querySelector('#ip-search-overview-links');
		this.resultsTable = root.querySelector('#ip-search-results');
		this.results = root.querySelector('#ip-search-results-body');
		this.moreButton = root.querySelector('#ip-search-more');
		this.controller = null;
		this.page = null;
		this.searchIp = '';
		this.total = 0;
		this.generation = 0;
		this.destroyed = false;
		this.submit = (event) => {
			event.preventDefault();
			void this.search(this.input.value);
		};
		this.more = () => this.loadMore();
		this.form.addEventListener('submit', this.submit);
		this.moreButton.addEventListener('click', this.more);
	}

	async search(value) {
		const ip = String(value ?? '').trim();
		this.input.value = ip;
		this.clearResults();
		if (!ip) {
			this.generation++;
			this.controller?.abort();
			this.controller = null;
			this.searchIp = '';
			this.status.textContent = 'Enter an IPv4 or IPv6 address.';
			return;
		}
		this.searchIp = ip;
		this.status.textContent = `Searching retained events for ${ip}…`;
		await this.loadPage(false);
	}

	clearResults() {
		this.total = 0;
		this.page = null;
		this.overview.hidden = true;
		this.overviewAddress.textContent = '';
		this.overviewGeo.replaceChildren();
		this.overviewLinks.replaceChildren();
		this.overviewLinks.hidden = true;
		this.resultsTable.hidden = true;
		this.results.replaceChildren();
		this.empty.hidden = true;
		this.moreButton.hidden = true;
		this.moreButton.disabled = false;
	}

	async loadMore() {
		if (!this.page?.hasMore)
			return;
		await this.loadPage(true);
	}

	async loadPage(append) {
		if (this.destroyed)
			return;
		const generation = append ? this.generation : ++this.generation;
		this.controller?.abort();
		const controller = new AbortController();
		this.controller = controller;
		let timedOut = false;
		const deadline = setTimeout(() => { timedOut = true; controller.abort(); }, 10000);
		const cursor = append ? this.page : null;
		if (append) {
			this.moreButton.disabled = true;
			this.status.textContent = `Loading more events for ${this.searchIp}…`;
		}
		try {
			const page = await api.searchEvents(this.searchIp, {
				limit: PAGE_SIZE,
				...(cursor ? {after: cursor.after, through: cursor.through} : {})
			}, controller.signal);
			if (controller.signal.aborted || generation !== this.generation || this.destroyed)
				return;
			if (!append && page.items.length > 0)
				this.renderOverview(page.items[0]);
			for (const event of page.items)
				this.results.append(this.renderEvent(event));
			if (page.items.length > 0)
				this.resultsTable.hidden = false;
			this.total += page.items.length;
			this.page = {after: page.nextAfter, through: page.through, hasMore: page.hasMore};
			this.moreButton.hidden = !page.hasMore;
			this.empty.hidden = this.total > 0;
			if (this.total === 0) {
				this.empty.textContent = `No retained events found for ${this.searchIp}.`;
				this.status.textContent = this.empty.textContent;
			} else {
				const count = formatNumber(this.total);
				this.status.textContent = `${count} matching event${this.total === 1 ? '' : 's'} loaded for ${this.searchIp}.` +
					(page.hasMore ? ' More results are available.' : '');
			}
		} catch (error) {
			if (this.destroyed || generation !== this.generation || controller.signal.aborted && !timedOut)
				return;
			if (error.status === 401 || error.status === 403) {
				this.onSessionEnded();
			} else if (error.status === 410) {
				this.clearResults();
				this.status.textContent = 'Retained history changed during this search. Start a new search to continue.';
			} else {
				this.status.textContent = timedOut ? 'The IP search timed out. Check the connection and try again.' :
					error.message || 'Unable to search retained events. Check the connection and try again.';
			}
		} finally {
			clearTimeout(deadline);
			if (this.controller === controller) {
				this.controller = null;
				this.moreButton.disabled = false;
			}
		}
	}

	renderOverview(event) {
		const ip = event.subject?.ip || this.searchIp;
		this.overviewAddress.textContent = ip;
		const geo = event.geo || {};
		const observations = [
			['Reference location', locationText(geo)],
			['Reference map status', hasCoordinates(event) ? 'Mapped' : unmappedReason(event)]
		];
		if (Number.isFinite(geo.accuracyRadiusKm))
			observations.push(['Reference accuracy radius', `${formatNumber(geo.accuracyRadiusKm)} km`]);
		for (const [label, value] of observations)
			appendDefinition(this.overviewGeo, label, value);
		for (const link of ipThreatLinks(ip)) {
			const item = document.createElement('li');
			item.append(link);
			this.overviewLinks.append(item);
		}
		this.overviewLinks.hidden = this.overviewLinks.children.length === 0;
		this.overview.hidden = false;
	}

	renderEvent(event) {
		const row = document.createElement('tr');
		row.dataset.eventId = event.id;
		const sourceCell = document.createElement('td');
		sourceCell.setAttribute('data-label', 'Source');
		const source = document.createElement('span');
		source.className = 'event-source';
		if (event.source?.type === 'fail2ban' || event.source?.type === 'crowdsec')
			source.classList.add(`source-${event.source.type}`);
		source.textContent = eventSourceName(event);
		sourceCell.append(source);
		const serverCell = textCell('Server', event.source?.instanceId || 'Unknown server');
		const details = document.createElement('div');
		details.className = 'ip-search-event-details';
		for (const [label, value] of sourceDetails(event))
			appendFact(details, label, value);
		const detailsCell = document.createElement('td');
		detailsCell.setAttribute('data-label', 'Event details');
		detailsCell.append(details);
		const occurredCell = textCell('Occurred', formatTime(event.occurredAt));
		const receivedCell = textCell('Received', formatTime(event.receivedAt));
		const geo = document.createElement('div');
		geo.className = 'ip-search-geo-observation';
		appendFact(geo, 'Location', locationText(event.geo || {}));
		appendFact(geo, 'Map status', hasCoordinates(event) ? 'Mapped' : unmappedReason(event));
		if (Number.isFinite(event.geo?.accuracyRadiusKm))
			appendFact(geo, 'Accuracy radius', `${formatNumber(event.geo.accuracyRadiusKm)} km`);
		const geoCell = document.createElement('td');
		geoCell.setAttribute('data-label', 'GeoIP observation');
		geoCell.append(geo);
		row.append(sourceCell, serverCell, detailsCell, occurredCell, receivedCell, geoCell);
		return row;
	}

	destroy() {
		this.destroyed = true;
		this.generation++;
		this.controller?.abort();
		this.clearResults();
		this.form.removeEventListener('submit', this.submit);
		this.moreButton.removeEventListener('click', this.more);
		this.root.hidden = true;
	}
}

function textCell(label, value) {
	const cell = document.createElement('td');
	cell.setAttribute('data-label', label);
	cell.textContent = value;
	return cell;
}

function appendDefinition(target, label, value) {
	const term = document.createElement('dt');
	term.textContent = label;
	const description = document.createElement('dd');
	description.textContent = value;
	target.append(term, description);
}

function appendFact(target, label, value) {
	const fact = document.createElement('p');
	fact.className = 'ip-search-fact';
	const term = document.createElement('strong');
	term.textContent = `${label}:`;
	fact.append(term, document.createTextNode(` ${value}`));
	target.append(fact);
}

function sourceDetails(event) {
	if (event.source?.type === 'crowdsec') {
		const details = [['Scenario', event.attributes?.crowdsec?.scenario || 'Unknown']];
		if (event.attributes?.crowdsec?.alertId != null)
			details.push(['Alert ID', String(event.attributes.crowdsec.alertId)]);
		return details;
	}
	if (event.source?.type === 'fail2ban') {
		return [['Jail', event.attributes?.fail2ban?.jail || 'Unknown']];
	}
	return [['Details', 'No source-specific details']];
}