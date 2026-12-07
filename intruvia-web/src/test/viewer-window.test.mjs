// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import EventList from '../main/resources/META-INF/resources/js/components/EventList.js';
import ViewerPage from '../main/resources/META-INF/resources/js/pages/ViewerPage.js';
import Recovery from '../main/resources/META-INF/resources/js/pages/viewer/Recovery.js';
import {applyFrame} from '../main/resources/META-INF/resources/js/utils/live.js';
import {snapshotModel, windowCutoff} from '../main/resources/META-INF/resources/js/utils/snapshot.js';

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.className = '';
        this.classNames = new Set();
        this.attributes = {};
        this.listeners = new Map();
        this.classList = {
            add: (name) => this.classNames.add(name),
            remove: (name) => this.classNames.delete(name)
        };
        this.dataset = {};
        this.hidden = false;
        this.textContent = '';
        this.value = '';
    }

    append(...children) {
        this.children.push(...children);
    }

    prepend(child) {
        this.children.unshift(child);
    }

    replaceChildren(...children) {
        this.children = children.flatMap((child) => child.tagName === '#fragment' ? child.children : [child]);
    }

    addEventListener(name, listener) {
        this.listeners.set(name, listener);
    }

    removeEventListener(name) {
        this.listeners.delete(name);
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    remove() {
    }
}

function withDocument(action) {
    const originalDocument = globalThis.document;
    globalThis.document = {
        hidden: false,
        addEventListener() {
        },
        removeEventListener() {
        },
        createElement: (tagName) => new FakeElement(tagName),
        createDocumentFragment: () => new FakeElement('#fragment'),
        createTextNode: (text) => ({textContent: text})
    };
    try {
        return action();
    } finally {
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

async function withAsyncDocument(action) {
    const originalDocument = globalThis.document;
    globalThis.document = {
        hidden: false,
        addEventListener() {
        },
        removeEventListener() {
        },
        createElement: (tagName) => new FakeElement(tagName),
        createDocumentFragment: () => new FakeElement('#fragment'),
        createTextNode: (text) => ({textContent: text})
    };
    try {
        return await action();
    } finally {
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

function makeEvent(sequence, occurredAt = '2026-12-07T08:00:00Z') {
    return {
        id: `event-${sequence}`,
        schemaVersion: 1,
        sequence: String(sequence),
        source: {type: 'fail2ban', instanceId: 'edge-node'},
        subject: {ip: '203.0.113.10'},
        occurredAt,
        receivedAt: '2026-12-07T08:00:01Z',
        geo: {status: 'NOT_FOUND'}
    };
}

function makeViewer() {
    const selectors = ['#recovery-notice', '#away-notice', '#events', '#refresh', '#window-days'];
    const elements = new Map(selectors.map((selector) => [selector, new FakeElement(selector === '#events' ? 'ol' : 'span')]));
    elements.get('#window-days').value = '1';
    const root = {querySelector: (selector) => elements.get(selector) ?? new FakeElement('span')};
    return {page: new ViewerPage(root, new FakeElement('p'), () => { }), elements};
}

test('all fixed-head history pages remain in the model and cutoffs cover 24 hours, 7 days, and 30 days', () => {
    const now = Date.parse('2026-12-07T08:00:00Z');
    const events = Array.from({length: 1505}, (_, index) => makeEvent(index + 1)).reverse();
    const model = snapshotModel({items: events, cursor: '1505'}, windowCutoff(7, now), 7);
    assert.equal(model.items.length, 1505);
    assert.equal(model.items[0].sequence, '1');
    assert.equal(model.items.at(-1).sequence, '1505');
    assert.equal(model.since, '2026-11-30T08:00:00.000Z');
    assert.equal(windowCutoff(1, now), '2026-12-06T08:00:00.000Z');
    assert.equal(windowCutoff(30, now), '2026-11-07T08:00:00.000Z');
});

test('live events outside the selected window advance the cursor without entering the map model', () => {
    const since = '2026-12-06T08:00:00.000Z';
    const model = {items: [makeEvent(1)], cursor: '1', since, windowDays: 1};
    const old = applyFrame(model, {version: 1, type: 'event.created', sequence: '2',
        event: makeEvent(2, '2026-12-06T07:59:59Z')}, since);
    assert.equal(old.model.cursor, '2');
    assert.equal(old.event, null);
    assert.equal(old.model.items.length, 1);
    const current = applyFrame(old.model, {version: 1, type: 'event.created', sequence: '3',
        event: makeEvent(3, since)}, since);
    assert.equal(current.model.cursor, '3');
    assert.equal(current.event.sequence, '3');
    assert.deepEqual(current.model.items.map((event) => event.sequence), ['1', '3']);
});

test('the selector supports the three rolling windows and defaults to 24 hours', () => withDocument(() => {
    const {page, elements} = makeViewer();
    const selected = [];
    page.load = () => selected.push(page.windowDays);
    try {
        assert.equal(page.windowDays, 1);
        for (const days of ['7', '30', '1']) {
            elements.get('#window-days').value = days;
            elements.get('#window-days').listeners.get('change')();
        }
        assert.deepEqual(selected, [7, 30, 1]);
    } finally {
        page.destroy();
    }
}));

test('rolling expiry removes events by occurrence time, independent of sequence order', () => withDocument(() => {
    const now = Date.parse('2026-12-07T08:00:00Z');
    const originalNow = Date.now;
    Date.now = () => now;
    const {page} = makeViewer();
    let mapEvents;
    let listEvents;
    page.model = {
        items: [makeEvent(1, '2026-12-07T07:00:00Z'), makeEvent(2, '2026-12-06T07:59:59Z'),
            makeEvent(3, '2026-12-06T08:00:00Z')],
        cursor: '3', since: '2026-12-06T08:00:00.000Z', windowDays: 1
    };
    page.map = {render: (events) => mapEvents = events, destroy() { }};
    page.list.render = (events) => listEvents = events;
    page.scheduleExpiry = () => { };
    page.renderSummary = () => { };
    try {
        page.expireWindow();
        assert.deepEqual(page.model.items.map((event) => event.sequence), ['1', '3']);
        assert.equal(mapEvents, page.model.items);
        assert.equal(listEvents, page.model.items);
    } finally {
        Date.now = originalNow;
        page.destroy();
    }
}));

test('live expiry scheduling avoids rescanning the window and advances for out-of-order occurrences', () =>
    withDocument(() => {
        const now = Date.parse('2026-12-07T08:00:00Z');
        const originalNow = Date.now;
        Date.now = () => now;
        const {page} = makeViewer();
        let occurrenceReads = 0;
        page.model = {
            items: [
                {get occurredAt() { occurrenceReads++; return '2026-12-06T20:00:00Z'; }},
                {get occurredAt() { occurrenceReads++; return '2026-12-06T12:00:00Z'; }}
            ],
            windowDays: 1
        };
        try {
            page.scheduleExpiry();
            assert.equal(occurrenceReads, 2);
            page.scheduleExpiry({occurredAt: '2026-12-06T09:00:00Z'});
            assert.equal(occurrenceReads, 2);
            assert.equal(page.expiryAt, Date.parse('2026-12-06T09:00:00Z') + 24 * 60 * 60 * 1000 + 10);
        } finally {
            Date.now = originalNow;
            page.destroy();
        }
    }));

test('the detailed event list stays capped at 100 while the map model can hold all events', () => withDocument(() => {
    const root = new FakeElement('ol');
    const list = new EventList(root, () => { });
    try {
        const events = Array.from({length: 1505}, (_, index) => makeEvent(index + 1));
        list.render(events);
        assert.equal(list.rows.size, 100);
        assert.equal(list.order[0], 'event-1406');
        list.apply(makeEvent(1506), null);
        assert.equal(list.rows.size, 100);
        assert.equal(list.order[0], 'event-1407');
        assert.equal(list.order.at(-1), 'event-1506');
    } finally {
        list.destroy();
    }
}));

test('viewer bootstraps every fixed-head page for the selected window before connecting live updates', async () =>
    withAsyncDocument(async () => {
        const originalFetch = globalThis.fetch;
        const originalLeaflet = globalThis.L;
        const originalStart = Recovery.prototype.start;
        const originalStop = Recovery.prototype.stop;
        const originalNow = Date.now;
        const now = Date.parse('2026-12-07T08:00:00Z');
        const requests = [];
        const days = 7;
        const pages = [
            {items: Array.from({length: 1000}, (_, index) => makeEvent(index + 1)), nextAfter: '1000', hasMore: true, through: '1505'},
            {items: Array.from({length: 505}, (_, index) => makeEvent(index + 1001)), nextAfter: '1505', hasMore: false, through: '1505'}
        ];
        const layer = {
            addTo() { return this; },
            fitBounds() { },
            clearLayers() { },
            invalidateSize() { },
            remove() { }
        };
        Recovery.prototype.start = function () { };
        Recovery.prototype.stop = function () { };
        globalThis.L = {map: () => layer, geoJSON: () => layer, layerGroup: () => layer};
        Date.now = () => now;
        globalThis.fetch = async (path) => {
            requests.push(String(path));
            let body;
            if (String(path).includes('/events/snapshot')) {
                body = {items: [], cursor: '1505', minAfter: '0', truncated: true};
            } else if (String(path).includes('/events?')) {
                body = pages[requests.filter((request) => request.includes('/events?')).length - 1];
            } else {
                body = {type: 'FeatureCollection', features: []};
            }
            return {ok: true, status: 200, json: async () => body};
        };
        const {page, elements} = makeViewer();
        page.windowDays = days;
        elements.get('#window-days').value = String(days);
        try {
            await page.load();
            const historyRequests = requests.filter((request) => request.includes('/events?'));
            assert.equal(page.model.items.length, 1505);
            assert.equal(page.model.cursor, '1505');
            assert.equal(page.list.rows.size, 100);
            assert.equal(historyRequests.length, 2);
            for (const request of historyRequests) {
                const query = new URLSearchParams(request.split('?')[1]);
                assert.equal(query.get('since'), windowCutoff(days, now));
                assert.equal(query.get('through'), '1505');
                assert.equal(query.get('limit'), '1000');
            }
            assert.equal(new URLSearchParams(historyRequests[1].split('?')[1]).get('after'), '1000');
        } finally {
            page.destroy();
            globalThis.fetch = originalFetch;
            if (originalLeaflet === undefined) delete globalThis.L;
            else globalThis.L = originalLeaflet;
            Recovery.prototype.start = originalStart;
            Recovery.prototype.stop = originalStop;
            Date.now = originalNow;
        }
    }));

test('a replaced window request cannot overwrite the newer selection when its snapshot resolves late', async () =>
    withAsyncDocument(async () => {
        const originalFetch = globalThis.fetch;
        const originalLeaflet = globalThis.L;
        const originalStart = Recovery.prototype.start;
        const originalStop = Recovery.prototype.stop;
        const originalNow = Date.now;
        const now = Date.parse('2026-12-07T08:00:00Z');
        let resolveOldSnapshot;
        let snapshotRequests = 0;
        const layer = {
            addTo() { return this; },
            fitBounds() { },
            clearLayers() { },
            invalidateSize() { },
            remove() { }
        };
        const response = (body) => ({ok: true, status: 200, json: async () => body});
        Recovery.prototype.start = function () { };
        Recovery.prototype.stop = function () { };
        globalThis.L = {map: () => layer, geoJSON: () => layer, layerGroup: () => layer};
        Date.now = () => now;
        globalThis.fetch = async (path) => {
            if (String(path).includes('/events/snapshot')) {
                snapshotRequests++;
                if (snapshotRequests === 1) return new Promise((resolve) => resolveOldSnapshot = resolve);
                return response({items: [], cursor: '1', minAfter: '0', truncated: false});
            }
            if (String(path).includes('/events?')) return response({items: [makeEvent(1)], nextAfter: '1',
                hasMore: false, through: '1'});
            return response({type: 'FeatureCollection', features: []});
        };
        const {page, elements} = makeViewer();
        try {
            const oldRequest = page.load();
            elements.get('#window-days').value = '7';
            page.windowDays = 7;
            await page.load();
            assert.equal(page.model.windowDays, 7);
            assert.equal(page.model.since, windowCutoff(7, now));
            resolveOldSnapshot(response({items: [], cursor: '2', minAfter: '0', truncated: false}));
            await oldRequest;
            assert.equal(page.model.windowDays, 7);
            assert.equal(page.model.cursor, '1');
        } finally {
            page.destroy();
            if (originalFetch === undefined) delete globalThis.fetch;
            else globalThis.fetch = originalFetch;
            if (originalLeaflet === undefined) delete globalThis.L;
            else globalThis.L = originalLeaflet;
            Recovery.prototype.start = originalStart;
            Recovery.prototype.stop = originalStop;
            Date.now = originalNow;
        }
    }));