// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import IpSearchPage from '../main/resources/META-INF/resources/js/pages/IpSearchPage.js';

const HOSTILE_INSTANCE_ID = ['<', 'img onerror=alert(1)', '>'].join('');

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.dataset = {};
        this.attributes = {};
        this.listeners = new Map();
        this.classNames = new Set();
        this.className = '';
        this.classList = {add: (name) => this.classNames.add(name)};
        this.textContent = '';
        this.hidden = false;
        this.disabled = false;
        this.checked = false;
        this.value = '';
    }

    set innerHTML(value) {
        throw new Error(`Unsafe HTML rendering is forbidden: ${value}`);
    }

    get innerHTML() {
        return '';
    }

    addEventListener(name, listener) {
        this.listeners.set(name, listener);
    }

    removeEventListener(name) {
        this.listeners.delete(name);
    }

    append(...children) {
        this.children.push(...children);
    }

    replaceChildren(...children) {
        this.children = [...children];
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }
}

function createPage(onSessionEnded = () => {
}, onSearchSubmitted = () => {
}, isAdministrator = () => false) {
    const elements = new Map([
        ['#ip-search-form', new FakeElement('form')],
        ['#ip-search-address', new FakeElement('input')],
        ['#ip-search-status', new FakeElement('p')],
        ['#ip-search-empty', new FakeElement('p')],
        ['#ip-search-overview', new FakeElement('section')],
        ['#ip-search-overview-address', new FakeElement('p')],
        ['#ip-search-overview-geo', new FakeElement('dl')],
        ['#ip-search-overview-links', new FakeElement('ul')],
        ['#ip-management-panel', new FakeElement('section')],
        ['#ip-management-status', new FakeElement('p')],
        ['#ip-management-form', new FakeElement('form')],
        ['#ip-state-comment', new FakeElement('textarea')],
        ['#ip-state-removed', new FakeElement('input')],
        ['#ip-state-allowlisted', new FakeElement('input')],
        ['#ip-state-submit', new FakeElement('button')],
        ['#ip-search-results', new FakeElement('table')],
        ['#ip-search-results-body', new FakeElement('tbody')],
        ['#ip-search-more', new FakeElement('button')]
    ]);
    const root = {hidden: false, querySelector: (selector) => elements.get(selector)};
    return {page: new IpSearchPage(root, onSessionEnded, {onSearchSubmitted, isAdministrator}), elements, root};
}

function textOf(element) {
    return `${element.textContent}${element.children.map(textOf).join('')}`;
}

function definitionPairs(element) {
    const pairs = new Map();
    for (let index = 0; index < element.children.length; index += 2)
        pairs.set(textOf(element.children[index]), textOf(element.children[index + 1]));
    return pairs;
}

function event(id, ip = '198.51.100.1') {
    return {
        id,
        source: {type: 'fail2ban', instanceId: HOSTILE_INSTANCE_ID},
        subject: {ip},
        attributes: {fail2ban: {jail: '<script>alert(1)</script>'}},
        occurredAt: '2026-01-01T00:00:00Z',
        receivedAt: '2026-01-01T00:00:01Z',
        geo: {status: 'NOT_FOUND'}
    };
}

function page(items, nextCursor, hasMore) {
    return {items, nextCursor, hasMore};
}

function assertEventRowColumns(row) {
    assert.deepEqual(row.children.map((cell) => cell.attributes['data-label']),
        ['Source', 'Server', 'Event details', 'Occurred']);
}

function jsonResponse(payload, status = 200) {
    return {
        ok: status >= 200 && status < 300, status, clone() {
            return this;
        }, async json() {
            return payload;
        }
    };
}

test('IP-search form reports normalized and empty submissions for browser history', () => {
    const submitted = [];
    const searched = [];
    const {page, elements} = createPage(() => {
    }, (term) => submitted.push(term));
    page.search = (term) => searched.push(term);
    const form = elements.get('#ip-search-form');
    const input = elements.get('#ip-search-address');

    input.value = '  198.51.100.8  ';
    form.listeners.get('submit')({preventDefault() {
    }});
    input.value = '';
    form.listeners.get('submit')({preventDefault() {
    }});

    assert.deepEqual(submitted, ['198.51.100.8', '']);
    assert.deepEqual(searched, ['198.51.100.8', '']);
    page.destroy();
});

async function withBrowser(action, fetch) {
    const previousDocument = globalThis.document;
    const previousFetch = globalThis.fetch;
    globalThis.document = {
        createElement: (tagName) => new FakeElement(tagName),
        createTextNode: (text) => Object.assign(new FakeElement('#text'), {textContent: text})
    };
    globalThis.fetch = fetch;
    try {
        await action();
    } finally {
        if (previousDocument === undefined) delete globalThis.document;
        else globalThis.document = previousDocument;
        if (previousFetch === undefined) delete globalThis.fetch;
        else globalThis.fetch = previousFetch;
    }
}

test('shows shared IP context and event-specific table details while paging retained events', async () => {
    const requests = [];
    const first = event('first', '2001:db8::1');
    first.attributes.fail2ban = {jail: '<script>alert(1)</script>', failures: 4};
    first.geo = {
        status: 'FOUND', city: 'Zurich', countryName: 'Switzerland', latitude: 47.37, longitude: 8.54,
        accuracyRadiusKm: 20
    };
    const crowdSec = event('crowdsec', '2001:db8::1');
    crowdSec.source = {type: 'crowdsec', instanceId: 'edge-2'};
    crowdSec.attributes = {crowdsec: {scenario: 'crowdsec/ssh-bf', alertId: 87}};
    crowdSec.geo = {status: 'UNAVAILABLE'};
    const later = event('later', '2001:db8::1');
    first.occurredAt = '2026-01-03T00:00:00Z';
    crowdSec.occurredAt = '2026-01-02T00:00:00Z';
    later.occurredAt = '2026-01-01T00:00:00Z';
    const replies = [page([first, crowdSec], 'opaque-cursor', true), page([later], null, false)];
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        await view.search(' 2001:0db8:0:0:0:0:0:1 ');
        const overview = elements.get('#ip-search-overview');
        assert.equal(overview.hidden, false);
        assert.equal(elements.get('#ip-search-overview-address').textContent, '2001:db8::1');
        assert.deepEqual([...definitionPairs(elements.get('#ip-search-overview-geo'))], [
            ['Reference location', 'Zurich, Switzerland'], ['Reference map status', 'Mapped'], ['Reference accuracy radius', '20 km']
        ]);
        const links = elements.get('#ip-search-overview-links').children;
        assert.deepEqual(links.map((item) => item.children[0].textContent), ['CrowdSec CTI', 'Shodan']);
        assert.equal(links[0].children[0].href, 'https://app.crowdsec.net/cti/2001%3Adb8%3A%3A1');
        assert.equal(links[1].children[0].href, 'https://shodan.io/host/2001%3Adb8%3A%3A1');
        for (const item of links) {
            assert.equal(item.children[0].target, '_blank');
            assert.equal(item.children[0].rel, 'noopener noreferrer');
        }
        const table = elements.get('#ip-search-results');
        const rows = elements.get('#ip-search-results-body').children;
        assert.equal(table.hidden, false);
        assert.equal(rows.length, 2);
        assert.deepEqual(rows.map((row) => row.dataset.eventId), ['first', 'crowdsec']);
        for (const row of rows)
            assertEventRowColumns(row);
        assert.match(elements.get('#ip-search-status').textContent, /2 matching events loaded/);
        assert.equal(elements.get('#ip-search-more').hidden, false);
        const [fail2banRow, crowdSecRow] = rows;
        assert.equal(fail2banRow.tagName, 'tr');
        assert.equal(fail2banRow.dataset.eventId, 'first');
        assert.match(textOf(fail2banRow.children[0]), /Fail2ban/);
        assert.ok(textOf(fail2banRow.children[1]).includes(HOSTILE_INSTANCE_ID));
        assert.match(textOf(fail2banRow.children[2]), /Jail: <script>alert\(1\)<\/script>/);
        assert.match(textOf(fail2banRow.children[3]), /Jan 3, 2026/);
        assert.match(textOf(crowdSecRow.children[3]), /Jan 2, 2026/);
        assert.doesNotMatch(textOf(fail2banRow), /Zurich|Switzerland|Mapped|Accuracy radius/);
        assert.match(textOf(crowdSecRow.children[0]), /CrowdSec/);
        assert.match(textOf(crowdSecRow.children[2]), /Scenario: crowdsec\/ssh-bf/);
        assert.match(textOf(crowdSecRow.children[2]), /Alert ID: 87/);
        assert.doesNotMatch(textOf(crowdSecRow), /GeoIP database unavailable/);
        assert.equal(fail2banRow.children.flatMap((cell) => cell.children).some((child) => child.tagName === 'img'), false);
        await view.loadMore();
        assert.equal(rows.length, 3);
        assert.deepEqual(rows.map((row) => row.dataset.eventId), ['first', 'crowdsec', 'later']);
        for (const row of rows)
            assertEventRowColumns(row);
        assert.equal(elements.get('#ip-search-overview-address').textContent, '2001:db8::1');
        assert.equal(definitionPairs(elements.get('#ip-search-overview-geo')).get('Reference location'), 'Zurich, Switzerland');
        assert.match(elements.get('#ip-search-status').textContent, /3 matching events loaded/);
        assert.equal(elements.get('#ip-search-more').hidden, true);
        assert.equal(requests[0].url.searchParams.get('ip'), '2001:0db8:0:0:0:0:0:1');
        assert.equal(requests[0].url.searchParams.get('limit'), '100');
        assert.equal(requests[0].url.searchParams.get('order'), 'occurred-desc');
        assert.equal(requests[0].url.searchParams.has('cursor'), false);
        assert.equal(requests[0].url.searchParams.has('after'), false);
        assert.equal(requests[0].url.searchParams.has('through'), false);
        assert.equal(requests[1].url.searchParams.get('order'), 'occurred-desc');
        assert.equal(requests[1].url.searchParams.get('cursor'), 'opaque-cursor');
        assert.equal(requests[1].url.searchParams.has('after'), false);
        assert.equal(requests[1].url.searchParams.has('through'), false);
        view.destroy();
    }, async (path, options) => {
        requests.push({url: new URL(path, 'https://intruvia.example'), signal: options.signal});
        return jsonResponse(replies.shift());
    });
});

test('administrator can manage a searched IP and safely render saved comments', async () => {
    const saved = [];
    const currentState = {
        ip: '198.51.100.8', comment: '<img onerror=alert(1)>', removed: false, allowlisted: false
    };
    await withBrowser(async () => {
        const {page: view, elements} = createPage(() => {
        }, () => {
        }, () => true);
        await view.search('198.51.100.8');
        await new Promise((resolve) => setImmediate(resolve));

        assert.equal(elements.get('#ip-search-overview').hidden, false);
        assert.equal(elements.get('#ip-management-panel').hidden, false);
        assert.equal(elements.get('#ip-state-comment').value, currentState.comment);
        assert.equal(elements.get('#ip-management-status').textContent, 'No IP restrictions are active.');

        elements.get('#ip-state-removed').checked = true;
        elements.get('#ip-state-allowlisted').checked = true;
        elements.get('#ip-state-comment').value = 'Confirmed false positive';
        await view.saveIpManagementState();

        assert.deepEqual(saved, [{
            ip: '198.51.100.8', comment: 'Confirmed false positive', removed: true, allowlisted: true
        }]);
        assert.equal(elements.get('#ip-management-status').textContent,
            'Hidden from map and live view; Excluded from firewall feeds. Events remain searchable. Connected map viewers are refreshing.');
        assert.equal(elements.get('#ip-state-comment').value, 'Confirmed false positive');
        view.destroy();
    }, async (url, options) => {
        const path = new URL(url, 'http://intruvia.example').pathname;
        if (path === '/api/v1/events/search')
            return jsonResponse({items: [event('searched', currentState.ip)], nextCursor: null, hasMore: false});
        if (path === '/api/v1/admin/ip-state' && options.method === 'GET')
            return jsonResponse(currentState);
        if (path === '/api/v1/admin/ip-state' && options.method === 'PUT') {
            const state = JSON.parse(options.body);
            saved.push(state);
            Object.assign(currentState, state);
            return jsonResponse(currentState);
        }
        throw new Error(`Unexpected request: ${options.method} ${url}`);
    });
});

test('IP-search table headings match the four event-row columns', () => {
    const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');
    const table = html.match(/<table id="ip-search-results"[\s\S]*?<\/table>/)?.[0];
    assert.ok(table);
    const headings = [...table.matchAll(/<th scope="col">([^<]+)<\/th>/g)].map(([, heading]) => heading);
    assert.deepEqual(headings, ['Source', 'Server', 'Event details', 'Occurred']);
    assert.doesNotMatch(table, /GeoIP observation/);
});

test('shows no-results and API error states', async () => {
    const replies = [page([event('existing')], '1', false, '10'), page([], '0', false, '10'),
        {error: {code: 'unavailable', message: 'Search service is unavailable', requestId: 'request-id'}}];
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        await view.search('198.51.100.1');
        assert.equal(elements.get('#ip-search-overview').hidden, false);
        assert.equal(elements.get('#ip-search-results-body').children.length, 1);
        await view.search('');
        assert.equal(elements.get('#ip-search-overview').hidden, true);
        assert.equal(elements.get('#ip-search-results').hidden, true);
        assert.equal(elements.get('#ip-search-results-body').children.length, 0);
        assert.match(elements.get('#ip-search-status').textContent, /Enter an IPv4 or IPv6 address/);
        await view.search('203.0.113.1');
        assert.equal(elements.get('#ip-search-empty').hidden, false);
        assert.equal(elements.get('#ip-search-overview').hidden, true);
        assert.equal(elements.get('#ip-search-results-body').children.length, 0);
        assert.equal(elements.get('#ip-search-status').textContent, 'No retained events found for 203.0.113.1.');
        await view.search('198.51.100.1');
        assert.equal(elements.get('#ip-search-status').textContent, 'Search service is unavailable');
        assert.equal(elements.get('#ip-search-more').hidden, true);
        assert.equal(elements.get('#ip-search-overview').hidden, true);
        assert.equal(elements.get('#ip-search-results').hidden, true);
        assert.equal(elements.get('#ip-search-results-body').children.length, 0);
        view.destroy();
    }, async () => {
        const response = replies.shift();
        return jsonResponse(response, response.error ? 503 : 200);
    });
});

test('retention expiry stops pagination and asks for a fresh search', async () => {
    const replies = [page([event('first')], '1', true),
        {
            error: {
                code: 'resync_required',
                message: 'Search cursor expired; start a new search',
                requestId: 'request-id'
            }
        }];
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        await view.search('198.51.100.1');
        await view.loadMore();
        assert.equal(elements.get('#ip-search-results-body').children.length, 0);
        assert.equal(elements.get('#ip-search-overview').hidden, true);
        assert.equal(elements.get('#ip-search-results').hidden, true);
        assert.equal(elements.get('#ip-search-more').hidden, true);
        assert.match(elements.get('#ip-search-status').textContent, /Retained history changed/);
        view.destroy();
    }, async () => jsonResponse(replies.shift(), replies.length === 1 ? 200 : 410));
});

test('replacing a pending search aborts it and ignores its late response', async () => {
    let resolveFirst;
    const requests = [];
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        const first = view.search('198.51.100.1');
        assert.equal(elements.get('#ip-search-overview').hidden, true);
        const second = view.search('203.0.113.2');
        assert.equal(requests[0].signal.aborted, true);
        assert.equal(elements.get('#ip-search-results-body').children.length, 0);
        await second;
        resolveFirst(jsonResponse(page([event('stale')], '1', false)));
        await first;
        assert.equal(elements.get('#ip-search-results-body').children.length, 1);
        assert.equal(elements.get('#ip-search-results-body').children[0].dataset.eventId, 'fresh');
        assert.equal(elements.get('#ip-search-overview-address').textContent, '203.0.113.2');
        assert.match(elements.get('#ip-search-status').textContent, /203\.0\.113\.2/);
        view.destroy();
    }, (path, options) => {
        requests.push({url: new URL(path, 'https://intruvia.example'), signal: options.signal});
        if (requests.length === 1) return new Promise((resolve) => {
            resolveFirst = resolve;
        });
        return Promise.resolve(jsonResponse(page([event('fresh', '203.0.113.2')], '2', false)));
    });
});

test('ends the session when the search API rejects viewer access', async () => {
    let ended = 0;
    await withBrowser(async () => {
        const {page: view} = createPage(() => ended++);
        await view.search('198.51.100.1');
        assert.equal(ended, 1);
        view.destroy();
    }, async () => jsonResponse({
        error: {
            code: 'unauthenticated',
            message: 'Sign in again',
            requestId: 'request-id'
        }
    }, 401));
});