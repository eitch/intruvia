// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import {formatNumber, formatTime} from '../utils/format.js';
import {activityBars, rankingRows} from './dashboard/dashboardFormat.js';

const SVG_NS = 'http://www.w3.org/2000/svg';

export default class DashboardPage {
    constructor(root, onSessionEnded, showError = () => {
    }, showIpSearch = () => {
    }, showMachineSearch = () => {
    }) {
        this.root = root;
        this.onSessionEnded = onSessionEnded;
        this.showError = showError;
        this.showIpSearch = showIpSearch;
        this.showMachineSearch = showMachineSearch;
        this.controller = null;
        this.data = null;
        this.destroyed = false;
        this.status = root.querySelector('#dashboard-status');
        this.refreshButton = root.querySelector('#dashboard-refresh');
        this.refresh = () => this.load({reportError: true});
        this.visibility = () => {
            if (!document.hidden && !this.root.hidden) this.load();
        };
        this.refreshButton.addEventListener('click', this.refresh);
        document.addEventListener('visibilitychange', this.visibility);
        this.refreshTimer = setInterval(() => {
            if (!document.hidden && !this.root.hidden) this.load();
        }, 60000);
    }

    async load({reportError = false} = {}) {
        if (this.destroyed) return;
        this.controller?.abort();
        const controller = new AbortController();
        this.controller = controller;
        let timedOut = false;
        const deadline = setTimeout(() => {
            timedOut = true;
            controller.abort();
        }, 10000);
        this.refreshButton.disabled = true;
        this.status.textContent = this.data ? 'Refreshing dashboard metrics…' : 'Loading dashboard metrics…';
        try {
            const data = await api.getMetrics(controller.signal);
            if (controller.signal.aborted) return;
            this.data = data;
            this.render(data);
            this.status.textContent = `Updated ${formatTime(new Date().toISOString())}. Refreshes every minute while this page is visible.`;
        } catch (error) {
            if (this.destroyed || this.controller !== controller || controller.signal.aborted && !timedOut) return;
            if (error.status === 401 || error.status === 403) {
                this.onSessionEnded();
                return;
            }
            const message = timedOut ? 'The dashboard request timed out. Check the connection and try refreshing.' :
                this.data ? 'Refresh failed. Showing the previous metrics. Try again.' : 'Unable to load dashboard metrics. Try refreshing.';
            this.status.textContent = message;
            if (reportError) this.showError(message, 'Dashboard could not be loaded');
        } finally {
            clearTimeout(deadline);
            if (this.controller === controller) this.refreshButton.disabled = false;
        }
    }

    render(data) {
        for (const [id, value] of Object.entries({
            'metric-events': data.events,
            'metric-ips': data.uniqueIps,
            'metric-countries': data.countries,
            'metric-cities': data.cities,
            'metric-servers': data.servers,
            'metric-source-fail2ban': data.sourceCounts?.fail2ban,
            'metric-source-crowdsec': data.sourceCounts?.crowdsec,
            'metric-jails': data.jails,
            'metric-mapped': data.mapped,
            'metric-failures': data.failures,
            'metric-last24h': data.last24h,
            'metric-last7d': data.last7d
        })) this.root.querySelector(`#${id}`).textContent = formatNumber(value ?? 0);
        const first = data.firstOccurredAt ? formatTime(data.firstOccurredAt) : 'No events yet';
        const last = data.lastOccurredAt ? formatTime(data.lastOccurredAt) : 'No events yet';
        this.root.querySelector('#dashboard-range').textContent = `First event: ${first} · Latest event: ${last}. Totals reflect all retained events.`;
        this.renderActivity(data.hourlyActivity);
        this.renderRankings('top-ips', 'empty-top-ips', data.topIps, data.events, 'retained events', 'ip');
        this.renderRankings('top-countries', 'empty-top-countries', data.topCountries, data.events);
        this.renderRankings('top-cities', 'empty-top-cities', data.topCities, data.events);
        this.renderRankings('top-jails', 'empty-top-jails', data.topJails, data.events);
        this.renderRankings('top-scenarios', 'empty-top-scenarios', data.topScenarios, data.sourceCounts?.crowdsec ?? 0,
            'CrowdSec alerts');
        this.renderRankings('top-servers', 'empty-top-servers', data.topServers, data.events, 'retained events', 'machine');
        this.renderGeoStatuses(data.geoStatuses);
    }

    renderActivity(buckets) {
        const bars = activityBars(buckets);
        const chart = this.root.querySelector('#dashboard-chart');
        const descriptions = this.root.querySelector('#dashboard-hour-labels');
        chart.replaceChildren();
        descriptions.replaceChildren();
        const svg = document.createElementNS(SVG_NS, 'svg');
        svg.setAttribute('viewBox', '0 0 720 156');
        svg.setAttribute('aria-hidden', 'true');
        const title = document.createElementNS(SVG_NS, 'title');
        title.textContent = 'Events by UTC hour';
        svg.append(title);
        bars.forEach((bar, index) => {
            const height = bar.count ? Math.max(2, Math.round(bar.height * .88)) : 0;
            const x = index * 30 + 6;
            const rect = document.createElementNS(SVG_NS, 'rect');
            rect.setAttribute('x', String(x));
            rect.setAttribute('y', String(118 - height));
            rect.setAttribute('width', '18');
            rect.setAttribute('height', String(height));
            rect.setAttribute('rx', '4');
            rect.setAttribute('class', 'activity-bar');
            svg.append(rect);
            if (index % 4 === 0) {
                const label = document.createElementNS(SVG_NS, 'text');
                label.setAttribute('x', String(x + 9));
                label.setAttribute('y', '145');
                label.setAttribute('text-anchor', 'middle');
                label.setAttribute('class', 'activity-hour');
                label.textContent = bar.label.slice(0, 2);
                svg.append(label);
            }
            const description = document.createElement('li');
            description.textContent = `${bar.label} UTC: ${formatNumber(bar.count)} events`;
            descriptions.append(description);
        });
        chart.setAttribute('role', 'img');
        chart.setAttribute('aria-label', 'Hourly event activity for the last 24 UTC hours');
        chart.append(svg);
    }

    renderRankings(listId, emptyId, entries, total, shareLabel = 'retained events', searchKind = null) {
        const list = this.root.querySelector(`#${listId}`);
        const empty = this.root.querySelector(`#${emptyId}`);
        const rows = rankingRows(entries, total);
        list.replaceChildren();
        empty.hidden = rows.length > 0;
        for (const [index, row] of rows.entries()) {
            const item = document.createElement('li');
            const heading = document.createElement('div');
            heading.className = 'ranking-heading';
            const kind = searchKind === true ? 'ip' : searchKind;
            const searchKey = (kind === 'ip' || kind === 'machine') &&
            typeof entries?.[index]?.key === 'string' && entries[index].key ? entries[index].key : null;
            const label = document.createElement(searchKey ? 'button' : 'strong');
            label.className = searchKey ? `ranking-label dashboard-${kind}-link` : 'ranking-label';
            if (searchKey) {
                label.type = 'button';
                label.setAttribute('aria-label', `Search retained events for ${kind === 'machine' ? 'machine ' : ''}${searchKey}`);
                label.addEventListener('click', () => kind === 'machine' ? this.showMachineSearch(searchKey) : this.showIpSearch(searchKey));
            }
            label.textContent = row.label;
            const count = document.createElement('span');
            count.className = 'ranking-count';
            count.textContent = formatNumber(row.count);
            heading.append(label, count);
            const details = document.createElement('p');
            details.className = 'ranking-details';
            const parts = [];
            if (row.country) parts.push(row.country);
            if (row.lastSeenAt) parts.push(`Last seen ${formatTime(row.lastSeenAt)}`);
            parts.push(`${row.share}% of ${shareLabel}`);
            details.textContent = parts.join(' · ');
            item.append(heading, details);
            list.append(item);
        }
    }

    renderGeoStatuses(statuses) {
        const list = this.root.querySelector('#geo-statuses');
        list.replaceChildren();
        for (const [status, count] of Object.entries(statuses ?? {})) {
            const item = document.createElement('li');
            const label = document.createElement('span');
            label.textContent = status.replaceAll('_', ' ');
            const value = document.createElement('strong');
            value.textContent = formatNumber(count);
            item.append(label, value);
            list.append(item);
        }
    }

    destroy() {
        this.destroyed = true;
        clearInterval(this.refreshTimer);
        document.removeEventListener('visibilitychange', this.visibility);
        this.controller?.abort();
        this.refreshButton.removeEventListener('click', this.refresh);
        this.root.hidden = true;
    }
}
