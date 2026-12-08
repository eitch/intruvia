// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import Recovery from './viewer/Recovery.js';
import {applyFrame} from '../utils/live.js';
import EventMap from '../components/EventMap.js';
import EventList from '../components/EventList.js';
import {snapshotModel, windowCutoff} from '../utils/snapshot.js';
import {formatNumber, hasCoordinates} from '../utils/format.js';

export default class ViewerPage {
    constructor(root, status, onSessionEnded, showError = () => {
    }, searchIp, searchMachine) {
        this.root = root;
        this.status = status;
        this.onSessionEnded = onSessionEnded;
        this.showError = showError;
        this.searchIp = searchIp;
        this.searchMachine = searchMachine;
        this.controller = null;
        this.map = null;
        this.model = null;
        this.recovery = null;
        this.retry = null;
        this.expiry = null;
        this.expiryAt = null;
        this.summary = null;
        this.loadAttempt = 0;
        this.destroyed = false;
        this.hiddenCount = 0;
        this.notice = root.querySelector('#recovery-notice');
        this.visibility = () => {
            if (document.hidden) {
                this.hiddenCount = 0;
                this.root.querySelector('#away-notice').textContent = '';
            } else if (this.hiddenCount) this.root.querySelector('#away-notice').textContent = `${formatNumber(this.hiddenCount)} new events received while away.`;
        };
        document.addEventListener('visibilitychange', this.visibility);
        this.list = new EventList(root.querySelector('#events'), (event) => this.map?.show(event), this.searchIp, this.searchMachine);
        this.refreshButton = root.querySelector('#refresh');
        this.windowSelector = root.querySelector('#window-days');
        this.windowDays = Number(this.windowSelector?.value) || 1;
        this.windowChanged = () => {
            const days = Number(this.windowSelector.value);
            if ([1, 7, 30].includes(days)) {
                this.windowDays = days;
                void this.load();
            }
        };
        this.refresh = () => this.load();
        this.refreshButton.addEventListener('click', this.refresh);
        this.windowSelector?.addEventListener('change', this.windowChanged);
    }

    async load(isRecovery = false) {
        if (this.destroyed) return;
        clearTimeout(this.retry);
        this.recovery?.stop();
        this.recovery = null;
        if (isRecovery) this.notice.textContent = 'Some older live updates are no longer available.';
        this.controller?.abort();
        const controller = new AbortController();
        this.controller = controller;
        let timedOut = false;
        const deadline = setTimeout(() => {
            timedOut = true;
            controller.abort();
        }, 60000);
        this.refreshButton.disabled = true;
        const days = this.windowDays;
        const since = windowCutoff(days);
        const throughPattern = /^(0|[1-9][0-9]*)$/;
        this.status.textContent = 'Loading events in the selected window…';
        try {
            const [snapshot, boundaries] = await Promise.all([
                api.getSnapshot(controller.signal), this.map ? null : api.getWorldBoundaries(controller.signal)
            ]);
            if (controller.signal.aborted) return;
            if (!throughPattern.test(snapshot.cursor) || !throughPattern.test(snapshot.minAfter) ||
                BigInt(snapshot.minAfter) > BigInt(snapshot.cursor)) throw new Error('Unsupported snapshot bounds.');
            const items = [];
            let after = snapshot.minAfter;
            let page;
            do {
                page = await api.getEventPage(after, snapshot.cursor, since, controller.signal);
                if (controller.signal.aborted) return;
                if (!Array.isArray(page.items) || typeof page.hasMore !== 'boolean' ||
                    !throughPattern.test(page.nextAfter) || page.through !== snapshot.cursor) {
                    throw new Error('Unsupported history page.');
                }
                items.push(...page.items);
                if (page.hasMore) {
                    if (page.items.length === 0 || BigInt(page.nextAfter) <= BigInt(after) ||
                        BigInt(page.nextAfter) > BigInt(snapshot.cursor)) throw new Error('History cursor did not advance.');
                    after = page.nextAfter;
                }
            } while (page.hasMore);
            clearTimeout(this.expiry);
            this.expiry = null;
            this.expiryAt = null;
            this.model = snapshotModel({...snapshot, items}, since, days);
            if (!this.map) this.map = new EventMap(this.root.querySelector('#map'), boundaries);
            this.map.render(this.model.items);
            this.list.render(this.model.items);
            this.renderSummary();
            this.scheduleExpiry();
            this.status.textContent = 'Connecting live updates…';
            this.loadAttempt = 0;
            this.recovery = new Recovery({
                cursor: () => this.model.cursor, receive: (frame) => this.receive(frame),
                resnapshot: () => {
                    this.status.textContent = 'Resynchronizing · Reloading recent events.';
                    this.notice.textContent = 'Some older live updates are no longer available.';
                    this.retry = setTimeout(() => this.load(true), 1000 + Math.random() * 1000);
                },
                status: (message) => {
                    this.status.textContent = message;
                }, sessionEnded: this.onSessionEnded
            });
            this.recovery.start();
        } catch (error) {
            if ((controller.signal.aborted && !timedOut) || this.destroyed || this.controller !== controller) return;
            if (error.status === 401 || error.status === 403) {
                this.onSessionEnded();
                return;
            }
            if (error.status === 410) {
                this.status.textContent = 'History changed while loading · Reloading retained events.';
                this.notice.textContent = 'Some history expired during loading. Reloading from the latest retained events.';
                this.retry = setTimeout(() => this.load(true), 1000 + Math.random() * 1000);
                return;
            }
            const message = timedOut ? 'The event request timed out. Check the connection and try again.' :
                this.model ? 'Refresh failed. Showing the previous snapshot. Try again.' :
                    'Unable to load the snapshot or local map. Check the connection and try again.';
            if (this.model) {
                this.windowDays = this.model.windowDays;
                if (this.windowSelector) this.windowSelector.value = String(this.windowDays);
            }
            this.status.textContent = message;
            if (!isRecovery) this.showError(message, 'Events could not be loaded');
            if (isRecovery) {
                this.status.textContent = 'Offline · Retrying snapshot recovery. Previously received events remain visible.';
                const ceiling = Math.min(30000, 2000 * 2 ** Math.min(this.loadAttempt++, 4));
                this.retry = setTimeout(() => this.load(true), ceiling / 2 + Math.random() * ceiling / 2);
            }
        } finally {
            clearTimeout(deadline);
            if (this.controller === controller) this.refreshButton.disabled = false;
        }
    }

    receive(frame) {
        if (frame.type !== 'event.created') throw new Error('Stream requires a new snapshot.');
        const since = windowCutoff(this.model.windowDays);
        const change = applyFrame(this.model, frame, since);
        if (!change) return;
        this.model = change.model;
        if (!change.event) return;
        this.map.apply(change.event, change.evicted);
        this.list.apply(change.event, change.evicted);
        if (document.hidden) this.hiddenCount++;
        this.renderSummary(change.event);
        this.scheduleExpiry(change.event);
    }

    refreshMapLayout() {
        this.map?.refreshLayout();
    }

    scheduleExpiry(event = null) {
        if (this.destroyed) return;
        if (!this.model?.items.length) {
            clearTimeout(this.expiry);
            this.expiry = null;
            this.expiryAt = null;
            return;
        }
        const duration = this.model.windowDays * 24 * 60 * 60 * 1000;
        const next = event ? Date.parse(event.occurredAt) + duration + 10 :
            this.expiryAt ?? this.model.items.reduce((expiry, item) =>
                Math.min(expiry, Date.parse(item.occurredAt) + duration + 10), Infinity);
        if (this.expiry != null && next >= this.expiryAt) return;
        clearTimeout(this.expiry);
        this.expiryAt = next;
        this.expiry = setTimeout(() => {
            this.expiry = null;
            this.expiryAt = null;
            this.expireWindow();
        }, Math.max(0, Math.min(next - Date.now(), 2147483647)));
    }

    expireWindow() {
        if (!this.model || this.destroyed) return;
        const since = windowCutoff(this.model.windowDays);
        const cutoff = Date.parse(since);
        const items = this.model.items.filter((event) => Date.parse(event.occurredAt) >= cutoff);
        const expired = items.length !== this.model.items.length;
        this.model = {...this.model, items, since};
        if (expired) {
            this.map.render(items);
            this.list.render(items);
            this.renderSummary();
        }
        this.scheduleExpiry();
    }

    renderSummary(event = null) {
        if (event && this.summary) {
            if (hasCoordinates(event)) this.summary.mapped++;
            if (event.subject?.ip) this.summary.ips.add(event.subject.ip);
            if (event.source?.instanceId) this.summary.servers.add(event.source.instanceId);
        } else {
            const summary = {mapped: 0, ips: new Set(), servers: new Set()};
            for (const item of this.model.items) {
                if (hasCoordinates(item)) summary.mapped++;
                if (item.subject?.ip) summary.ips.add(item.subject.ip);
                if (item.source?.instanceId) summary.servers.add(item.source.instanceId);
            }
            this.summary = summary;
        }
        const {mapped, ips, servers} = this.summary;
        this.root.querySelector('#stat-events').textContent = formatNumber(this.model.items.length);
        this.root.querySelector('#stat-mapped').textContent = formatNumber(mapped);
        this.root.querySelector('#stat-ips').textContent = formatNumber(ips.size);
        this.root.querySelector('#stat-servers').textContent = formatNumber(servers.size);
        const unmapped = this.model.items.length - mapped;
        const days = this.model.windowDays || this.windowDays;
        const label = days === 1 ? '24 hours' : `${days} days`;
        this.root.querySelector('#window').textContent =
            `Rolling window · ${label} · ${formatNumber(this.model.items.length)} retained events · ` +
            `${formatNumber(unmapped)} unmapped. Counts include retained observations only.`;
        this.root.querySelector('#empty').hidden = this.model.items.length !== 0;
    }

    destroy() {
        this.destroyed = true;
        clearTimeout(this.retry);
        clearTimeout(this.expiry);
        this.expiry = null;
        this.expiryAt = null;
        this.recovery?.stop();
        document.removeEventListener('visibilitychange', this.visibility);
        this.notice.textContent = '';
        this.root.querySelector('#away-notice').textContent = '';
        this.controller?.abort();
        this.refreshButton.removeEventListener('click', this.refresh);
        this.windowSelector?.removeEventListener('change', this.windowChanged);
        this.map?.destroy();
        this.list.destroy();
        this.root.hidden = true;
    }
}
