// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import EventList from '../main/resources/META-INF/resources/js/components/EventList.js';
import ViewerPage from '../main/resources/META-INF/resources/js/pages/ViewerPage.js';
import Recovery from '../main/resources/META-INF/resources/js/pages/viewer/Recovery.js';

const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');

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

    click() {
        this.listeners.get('click')?.();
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

function makeEvent(id, geo) {
    return {
        id,
        schemaVersion: 1,
        sequence: String(Number(id)),
        source: {type: 'fail2ban', instanceId: 'edge-node'},
        subject: {ip: `203.0.113.${Number(id)}`},
        occurredAt: '2026-01-01T00:00:00Z',
        receivedAt: '2026-01-01T00:00:01Z',
        geo
    };
}

function makeViewer(items) {
    const elements = new Map(['#stat-events', '#stat-mapped', '#stat-ips', '#stat-servers', '#window', '#empty']
        .map((selector) => [selector, new FakeElement('span')]));
    const root = {querySelector: (selector) => elements.get(selector) ?? null};
    const listRoot = new FakeElement('ul');
    const list = new EventList(listRoot, () => {
    });
    const page = Object.create(ViewerPage.prototype);
    page.root = root;
    page.model = {items, cursor: String(items.length), truncated: false, windowDays: 1,
        since: '2025-12-31T00:00:00Z'};
    page.map = {
        apply() {
        }
    };
    page.scheduleExpiry = () => {
    };
    page.list = list;
    page.renderSummary();
    list.render(items);
    return {page, elements, list, listRoot};
}

function assertUnmappedReason(row, reason) {
    assert.equal(row.children.find((child) => child.className.split(' ').includes('event-unmapped')).textContent,
        `Unmapped: ${reason}`);
    const details = row.children.find((child) => child.tagName === 'details');
    const mapStatusIndex = details.children[1].children.findIndex((child) => child.textContent === 'Map status');
    assert.equal(details.children[1].children[mapStatusIndex + 1].textContent, reason);
}

test('snapshot keeps degraded per-event reasons and rolling metrics without a map-wide notice', () => withDocument(() => {
    const events = [
        makeEvent('1', {status: 'UNAVAILABLE'}),
        makeEvent('2', {status: 'ERROR'}),
        makeEvent('3', {status: 'FOUND', latitude: 10, longitude: 20})
    ];
    const {page, elements, list, listRoot} = makeViewer(events);
    try {
        assert.doesNotMatch(html, /id="geo-notice"/);
        assert.equal(elements.get('#stat-events').textContent, '3');
        assert.equal(elements.get('#stat-mapped').textContent, '1');
        assert.match(elements.get('#window').textContent, /2 unmapped/);
        assert.equal(page.root.querySelector('#geo-notice'), null);
        assertUnmappedReason(listRoot.children[2], 'GeoIP database unavailable');
        assertUnmappedReason(listRoot.children[1], 'GeoIP lookup failed');
    } finally {
        list.destroy();
    }
}));

test('live degraded events remain visible and counted without a map-wide notice', () => withDocument(() => {
    const events = [makeEvent('1', {status: 'FOUND', latitude: 10, longitude: 20})];
    const {page, elements, list, listRoot} = makeViewer(events);
    let appliedEvent;
    page.map.apply = (event) => {
        appliedEvent = event;
    };
    const liveEvent = makeEvent('2', {status: 'UNAVAILABLE'});
    const originalNow = Date.now;
    Date.now = () => Date.parse('2026-01-01T00:00:02Z');
    try {
        page.receive({version: 1, type: 'event.created', sequence: '2', event: liveEvent});
        assert.equal(appliedEvent, liveEvent);
        assert.equal(page.model.items.length, 2);
        assert.equal(elements.get('#stat-events').textContent, '2');
        assert.equal(elements.get('#stat-mapped').textContent, '1');
        assert.match(elements.get('#window').textContent, /1 unmapped/);
        assert.equal(page.root.querySelector('#geo-notice'), null);
        assertUnmappedReason(listRoot.children[0], 'GeoIP database unavailable');
    } finally {
        Date.now = originalNow;
        list.destroy();
    }
}));

test('viewer routes IP actions from snapshot and live events to retained search', () => withDocument(() => {
    const elements = new Map(['#recovery-notice', '#events', '#refresh', '#away-notice']
        .map((selector) => [selector, new FakeElement(selector === '#events' ? 'ol' : 'span')]));
    const root = {hidden: false, querySelector: (selector) => elements.get(selector) ?? null};
    const searched = [];
    const page = new ViewerPage(root, new FakeElement('p'), () => {
    }, () => {
    }, (ip) => {
        searched.push(ip);
    });
    const snapshot = makeEvent('5', {status: 'NOT_FOUND'});
    page.list.render([snapshot]);
    elements.get('#events').children[0].children[0].children[0].click();
    const live = makeEvent('6', {status: 'NOT_FOUND'});
    page.list.apply(live, null);
    elements.get('#events').children[0].children[0].children[0].click();
    assert.deepEqual(searched, ['203.0.113.5', '203.0.113.6']);
    page.destroy();
}));

test('a delayed map snapshot cannot unhide the IP search view', async () => withAsyncDocument(async () => {
    const originalFetch = globalThis.fetch;
    const originalStart = Recovery.prototype.start;
    let resolveFetch;
    globalThis.fetch = () => new Promise((resolve) => {
        resolveFetch = resolve;
    });
    Recovery.prototype.start = function () {
    };
    const selectors = ['#recovery-notice', '#events', '#refresh', '#away-notice', '#stat-events', '#stat-mapped',
        '#stat-ips', '#stat-servers', '#window', '#empty'];
    const elements = new Map(selectors.map((selector) => [selector,
        new FakeElement(selector === '#events' ? 'ol' : 'span')]));
    const root = {hidden: false, querySelector: (selector) => elements.get(selector) ?? null};
    const page = new ViewerPage(root, new FakeElement('p'), () => {
    }, () => {
    });
    page.map = {
        render() {
        }, destroy() {
        }
    };
    try {
        const loading = page.load();
        root.hidden = true;
        resolveFetch({ok: true, status: 200, json: async () => ({items: [], cursor: '0', truncated: false})});
        await loading;
        assert.equal(root.hidden, true);
    } finally {
        page.destroy();
        Recovery.prototype.start = originalStart;
        if (originalFetch === undefined) delete globalThis.fetch;
        else globalThis.fetch = originalFetch;
    }
}));