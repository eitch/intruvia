// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import {eventDetails, eventSourceName} from '../components/eventDetails.js';
import {formatNumber, formatTime, locationText} from '../utils/format.js';

const PAGE_SIZE = 100;

export default class IpSearchPage {
	constructor(root, onSessionEnded) {
		this.root = root;
		this.onSessionEnded = onSessionEnded;
		this.form = root.querySelector('#ip-search-form');
		this.input = root.querySelector('#ip-search-address');
		this.status = root.querySelector('#ip-search-status');
		this.empty = root.querySelector('#ip-search-empty');
		this.results = root.querySelector('#ip-search-results');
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
		if (!ip) {
			this.status.textContent = 'Enter an IPv4 or IPv6 address.';
			return;
		}
		this.input.value = ip;
		this.searchIp = ip;
		this.total = 0;
		this.page = null;
		this.results.replaceChildren();
		this.empty.hidden = true;
		this.moreButton.hidden = true;
		this.status.textContent = `Searching retained events for ${ip}…`;
		await this.loadPage(false);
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
			for (const event of page.items)
				this.results.append(this.renderEvent(event));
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
				this.page = this.page ? {...this.page, hasMore: false} : null;
				this.moreButton.hidden = true;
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

	renderEvent(event) {
		const row = document.createElement('li');
		row.dataset.eventId = event.id;
		const title = document.createElement('strong');
		title.className = 'event-title';
		title.textContent = `${event.subject?.ip || 'Unknown IP'} · ${event.source?.instanceId || 'Unknown server'}`;
		const summary = document.createElement('p');
		summary.className = 'event-meta';
		const source = document.createElement('span');
		source.className = 'event-source';
		if (event.source?.type === 'fail2ban' || event.source?.type === 'crowdsec')
			source.classList.add(`source-${event.source.type}`);
		source.textContent = eventSourceName(event);
		const scenario = event.attributes?.crowdsec?.scenario;
		summary.append(source, document.createTextNode(
			`${scenario ? ` · ${scenario}` : ''} · ${formatTime(event.occurredAt)} · ${locationText(event.geo)}`));
		const details = document.createElement('details');
		const toggle = document.createElement('summary');
		toggle.textContent = 'Event details';
		details.append(toggle, eventDetails(event));
		row.append(title, summary, details);
		return row;
	}

	destroy() {
		this.destroyed = true;
		this.generation++;
		this.controller?.abort();
		this.form.removeEventListener('submit', this.submit);
		this.moreButton.removeEventListener('click', this.more);
		this.results.replaceChildren();
		this.root.hidden = true;
	}
}