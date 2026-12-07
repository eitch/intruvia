// SPDX-License-Identifier: AGPL-3.0-only
import {formatTime, hasCoordinates, locationText, unmappedReason} from '../utils/format.js';
import {eventDetails, eventSourceName} from './eventDetails.js';

const MAX_RECENT_EVENTS = 100;

export default class EventList {
    constructor(root, showOnMap, searchIp, searchMachine) {
        this.root = root;
        this.showOnMap = showOnMap;
        this.searchIp = searchIp;
        this.searchMachine = searchMachine;
        this.rows = new Map();
        this.timers = new Map();
        this.order = [];
    }

    render(events) {
        this.destroy();
        const fragment = document.createDocumentFragment();
        const recent = events.slice(-MAX_RECENT_EVENTS);
        for (const event of [...recent].reverse()) {
            const row = this.createRow(event);
            fragment.append(row);
        }
        this.order = recent.map((event) => event.id);
        this.root.replaceChildren(fragment);
    }

    createRow(event) {
        const row = document.createElement('li');
        row.dataset.eventId = event.id;
        this.rows.set(event.id, row);
        const title = document.createElement('strong');
        title.className = 'event-title';
        const ip = typeof event.subject?.ip === 'string' ? event.subject.ip.trim() : '';
        if (ip) {
            const ipButton = document.createElement('button');
            ipButton.type = 'button';
            ipButton.className = 'event-ip-link';
            ipButton.textContent = ip;
            ipButton.setAttribute('aria-label', `Search retained events for ${ip}`);
            ipButton.addEventListener('click', () => this.searchIp?.(ip));
            title.append(ipButton);
        } else {
            title.append(document.createTextNode('Unknown IP'));
        }
        title.append(document.createTextNode(' · '));
        const machine = typeof event.source?.instanceId === 'string' && event.source.instanceId.trim() ? event.source.instanceId : '';
        if (machine) {
            const machineButton = document.createElement('button');
            machineButton.type = 'button';
            machineButton.className = 'event-machine-link';
            machineButton.textContent = machine;
            machineButton.setAttribute('aria-label', `Search retained events for machine ${machine}`);
            machineButton.addEventListener('click', () => this.searchMachine?.(machine));
            title.append(machineButton);
        } else {
            title.append(document.createTextNode('Unknown server'));
        }
        const summary = document.createElement('p');
        summary.className = 'event-meta';
        const scenario = event.attributes?.crowdsec?.scenario;
        const source = document.createElement('span');
        source.className = 'event-source';
        if (event.source?.type === 'fail2ban' || event.source?.type === 'crowdsec')
            source.classList.add(`source-${event.source.type}`);
        source.textContent = eventSourceName(event);
        summary.append(source, document.createTextNode(`${scenario ? ` · ${scenario}` : ''} · ${formatTime(event.occurredAt)} · ${locationText(event.geo)}`));
        const details = document.createElement('details');
        const toggle = document.createElement('summary');
        toggle.textContent = 'Event details';
        details.append(toggle, eventDetails(event));
        row.append(title, summary);
        if (hasCoordinates(event)) {
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'button-ghost';
            button.textContent = 'Show on map';
            button.addEventListener('click', () => this.showOnMap(event));
            row.append(button);
        } else {
            const reason = document.createElement('p');
            reason.className = 'event-meta event-unmapped';
            reason.textContent = `Unmapped: ${unmappedReason(event)}`;
            row.append(reason);
        }
        row.append(details);
        return row;
    }

    apply(event, evicted) {
        if (evicted) {
            this.rows.get(evicted.id)?.remove();
            this.rows.delete(evicted.id);
            this.order = this.order.filter((id) => id !== evicted.id);
            clearTimeout(this.timers.get(evicted.id));
            this.timers.delete(evicted.id);
        }
        const row = this.createRow(event);
        this.order.push(event.id);
        row.classList.add('event-new');
        this.root.prepend(row);
        if (this.order.length > MAX_RECENT_EVENTS) {
            const oldestId = this.order.shift();
            this.rows.get(oldestId)?.remove();
            this.rows.delete(oldestId);
            clearTimeout(this.timers.get(oldestId));
            this.timers.delete(oldestId);
        }
        this.timers.set(event.id, setTimeout(() => {
            row.classList.remove('event-new');
            this.timers.delete(event.id);
        }, 3000));
    }

    destroy() {
        for (const timer of this.timers.values()) clearTimeout(timer);
        this.timers.clear();
        this.rows.clear();
        this.order = [];
        this.root.replaceChildren();
    }
}
