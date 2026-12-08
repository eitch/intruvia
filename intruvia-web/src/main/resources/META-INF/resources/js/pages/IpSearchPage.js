// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import {eventSourceName, ipThreatLinks} from '../components/eventDetails.js';
import {formatNumber, formatTime, hasCoordinates, locationText, unmappedReason} from '../utils/format.js';

const PAGE_SIZE = 100;

export default class IpSearchPage {
    constructor(root, onSessionEnded, {machineSearch = false, onSearchSubmitted = () => {
    }, onIpSelected = () => {
    }, isAdministrator = () => false} = {}) {
        this.root = root;
        this.onSessionEnded = onSessionEnded;
        this.machineSearch = machineSearch;
        this.onSearchSubmitted = onSearchSubmitted;
        this.onIpSelected = onIpSelected;
        this.isAdministrator = isAdministrator;
        const prefix = machineSearch ? '#machine-search' : '#ip-search';
        this.form = root.querySelector(`${prefix}-form`);
        this.input = root.querySelector(`${prefix}-${machineSearch ? 'instance-id' : 'address'}`);
        this.status = root.querySelector(`${prefix}-status`);
        this.empty = root.querySelector(`${prefix}-empty`);
        this.overview = root.querySelector(`${prefix}-overview`);
        this.overviewAddress = root.querySelector(`${prefix}-overview-${machineSearch ? 'instance-id' : 'address'}`);
        this.overviewGeo = machineSearch ? null : root.querySelector('#ip-search-overview-geo');
        this.overviewLinks = machineSearch ? null : root.querySelector('#ip-search-overview-links');
        this.ipManagementPanel = machineSearch ? null : root.querySelector('#ip-management-panel');
        this.ipManagementStatus = machineSearch ? null : root.querySelector('#ip-management-status');
        this.ipManagementForm = machineSearch ? null : root.querySelector('#ip-management-form');
        this.ipManagementComment = machineSearch ? null : root.querySelector('#ip-state-comment');
        this.ipManagementRemoved = machineSearch ? null : root.querySelector('#ip-state-removed');
        this.ipManagementAllowlisted = machineSearch ? null : root.querySelector('#ip-state-allowlisted');
        this.ipManagementSubmit = machineSearch ? null : root.querySelector('#ip-state-submit');
        this.resultsTable = root.querySelector(`${prefix}-results`);
        this.results = root.querySelector(`${prefix}-results-body`);
        this.moreButton = root.querySelector(`${prefix}-more`);
        this.controller = null;
        this.ipManagementController = null;
        this.page = null;
        this.searchTerm = '';
        this.total = 0;
        this.generation = 0;
        this.destroyed = false;
        this.submit = (event) => {
            event.preventDefault();
            const searchTerm = String(this.input.value ?? '').trim();
            this.onSearchSubmitted(searchTerm);
            void this.search(searchTerm);
        };
        this.more = () => this.loadMore();
        this.form.addEventListener('submit', this.submit);
        this.moreButton.addEventListener('click', this.more);
        this.ipStateSubmit = (event) => {
            event.preventDefault();
            void this.saveIpManagementState();
        };
        this.ipManagementForm?.addEventListener('submit', this.ipStateSubmit);
    }

    async search(value) {
        const ip = String(value ?? '').trim();
        this.input.value = ip;
        this.clearResults();
        if (!ip) {
            this.generation++;
            this.controller?.abort();
            this.controller = null;
            this.searchTerm = '';
            this.status.textContent = this.machineSearch ? 'Enter a machine instance ID.' : 'Enter an IPv4 or IPv6 address.';
            return;
        }
        this.searchTerm = ip;
        this.status.textContent = `Searching retained events for ${this.searchLabel()}…`;
        await this.loadPage(false);
    }

    clearResults() {
        this.total = 0;
        this.page = null;
        this.overview.hidden = true;
        this.overviewAddress.textContent = '';
        this.overviewGeo?.replaceChildren();
        this.overviewLinks?.replaceChildren();
        if (this.overviewLinks) this.overviewLinks.hidden = true;
        this.ipManagementController?.abort();
        this.ipManagementController = null;
        if (this.ipManagementPanel) this.ipManagementPanel.hidden = true;
        if (this.ipManagementStatus) this.ipManagementStatus.textContent = '';
        if (this.ipManagementComment) this.ipManagementComment.value = '';
        if (this.ipManagementRemoved) this.ipManagementRemoved.checked = false;
        if (this.ipManagementAllowlisted) this.ipManagementAllowlisted.checked = false;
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
        const deadline = setTimeout(() => {
            timedOut = true;
            controller.abort();
        }, 10000);
        const cursor = append ? this.page : null;
        if (append) {
            this.moreButton.disabled = true;
            this.status.textContent = `Loading more events for ${this.searchLabel()}…`;
        }
        try {
            const searchEvents = this.machineSearch ? api.searchMachineEvents : api.searchEvents;
            const page = await searchEvents(this.searchTerm, {
                limit: PAGE_SIZE,
                order: 'occurred-desc',
                ...(cursor?.nextCursor ? {cursor: cursor.nextCursor} : {})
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
            this.page = {nextCursor: page.nextCursor, hasMore: page.hasMore};
            this.moreButton.hidden = !page.hasMore;
            this.empty.hidden = this.total > 0;
            if (this.total === 0) {
                this.empty.textContent = `No retained events found for ${this.searchLabel()}.`;
                this.status.textContent = this.empty.textContent;
            } else {
                const count = formatNumber(this.total);
                this.status.textContent = `${count} matching event${this.total === 1 ? '' : 's'} loaded for ${this.searchLabel()}.` +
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
                this.status.textContent = timedOut ? `The ${this.machineSearch ? 'machine' : 'IP'} search timed out. Check the connection and try again.` :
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

    searchLabel() {
        return this.machineSearch ? `machine ${this.searchTerm}` : this.searchTerm;
    }

    renderOverview(event) {
        if (this.machineSearch) {
            this.overviewAddress.textContent = this.searchTerm;
            this.overview.hidden = false;
            return;
        }
        const ip = event.subject?.ip || this.searchTerm;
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
        void this.loadIpManagementState(ip);
    }

    async loadIpManagementState(ip) {
        if (!this.ipManagementPanel || !this.isAdministrator()) {
            if (this.ipManagementPanel) this.ipManagementPanel.hidden = true;
            return;
        }
        this.ipManagementController?.abort();
        const controller = new AbortController();
        this.ipManagementController = controller;
        const generation = this.generation;
        this.ipManagementPanel.hidden = false;
        this.ipManagementStatus.textContent = 'Loading administrator IP state…';
        this.ipManagementSubmit.disabled = true;
        try {
            const state = await api.getIpManagementState(ip, controller.signal);
            if (controller.signal.aborted || generation !== this.generation || this.destroyed)
                return;
            this.overviewAddress.textContent = state.ip;
            this.ipManagementComment.value = state.comment;
            this.ipManagementRemoved.checked = state.removed;
            this.ipManagementAllowlisted.checked = state.allowlisted;
            this.ipManagementStatus.textContent = stateSummary(state);
        } catch (error) {
            if (controller.signal.aborted || this.destroyed)
                return;
            if (error.status === 401) this.onSessionEnded();
            else if (error.status === 403) this.ipManagementPanel.hidden = true;
            else this.ipManagementStatus.textContent = error.message || 'Unable to load administrator IP state.';
        } finally {
            if (this.ipManagementController === controller) {
                this.ipManagementController = null;
                this.ipManagementSubmit.disabled = false;
            }
        }
    }

    async saveIpManagementState() {
        if (!this.ipManagementPanel || this.ipManagementPanel.hidden || this.destroyed)
            return;
        this.ipManagementController?.abort();
        const controller = new AbortController();
        this.ipManagementController = controller;
        this.ipManagementSubmit.disabled = true;
        this.ipManagementStatus.textContent = 'Saving administrator IP state…';
        try {
            const state = await api.setIpManagementState({
                ip: this.overviewAddress.textContent,
                comment: this.ipManagementComment.value,
                removed: this.ipManagementRemoved.checked,
                allowlisted: this.ipManagementAllowlisted.checked
            }, controller.signal);
            if (controller.signal.aborted || this.destroyed)
                return;
            this.overviewAddress.textContent = state.ip;
            this.ipManagementComment.value = state.comment;
            this.ipManagementRemoved.checked = state.removed;
            this.ipManagementAllowlisted.checked = state.allowlisted;
            this.ipManagementStatus.textContent = `${stateSummary(state)} Connected map viewers are refreshing.`;
        } catch (error) {
            if (controller.signal.aborted || this.destroyed)
                return;
            if (error.status === 401) this.onSessionEnded();
            else if (error.status === 403) this.ipManagementPanel.hidden = true;
            else this.ipManagementStatus.textContent = error.message || 'Unable to save administrator IP state.';
        } finally {
            if (this.ipManagementController === controller) {
                this.ipManagementController = null;
                this.ipManagementSubmit.disabled = false;
            }
        }
    }

    refreshIpManagement() {
        if (!this.machineSearch && !this.overview.hidden)
            void this.loadIpManagementState(this.overviewAddress.textContent);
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
        const identityCell = this.machineSearch ? this.machineIpCell(event.subject?.ip) :
            textCell('Server', event.source?.instanceId || 'Unknown server');
        const details = document.createElement('div');
        details.className = 'ip-search-event-details';
        for (const [label, value] of sourceDetails(event))
            appendFact(details, label, value);
        const detailsCell = document.createElement('td');
        detailsCell.setAttribute('data-label', 'Event details');
        detailsCell.append(details);
        const occurredCell = textCell('Occurred', formatTime(event.occurredAt));
        if (this.machineSearch)
            row.append(sourceCell, identityCell, textCell('Location', locationText(event.geo || {})), detailsCell, occurredCell);
        else
            row.append(sourceCell, identityCell, detailsCell, occurredCell);
        return row;
    }

    machineIpCell(ip) {
        const cell = document.createElement('td');
        cell.setAttribute('data-label', 'Source IP');
        const links = ipThreatLinks(ip);
        if (links.length === 0) {
            cell.textContent = ip || 'Unknown IP';
            return cell;
        }

        const actions = document.createElement('div');
        actions.className = 'machine-search-ip-actions';
        const search = document.createElement('button');
        search.type = 'button';
        search.className = 'machine-search-ip-link';
        search.textContent = ip;
        search.setAttribute('aria-label', `Search retained events for ${ip}`);
        search.addEventListener('click', () => this.onIpSelected(ip));
        for (const link of links) link.className = 'machine-search-ip-threat-link';
        actions.append(search, ...links);
        cell.append(actions);
        return cell;
    }

    destroy() {
        this.destroyed = true;
        this.generation++;
        this.controller?.abort();
        this.ipManagementController?.abort();
        this.clearResults();
        this.form.removeEventListener('submit', this.submit);
        this.moreButton.removeEventListener('click', this.more);
        this.ipManagementForm?.removeEventListener('submit', this.ipStateSubmit);
        this.root.hidden = true;
    }
}

function stateSummary(state) {
    const active = [];
    if (state.removed) active.push('Hidden from map and live view');
    if (state.allowlisted) active.push('Excluded from firewall feeds');
    return active.length ? `${active.join('; ')}. Events remain searchable.` : 'No IP restrictions are active.';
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