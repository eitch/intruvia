// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import MachineSearchPage from '../main/resources/META-INF/resources/js/pages/MachineSearchPage.js';

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.dataset = {};
        this.attributes = {};
        this.listeners = new Map();
        this.classNames = new Set();
        this.classList = {add: (name) => this.classNames.add(name)};
        this.textContent = '';
        this.hidden = false;
        this.disabled = false;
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

const SEARCH_FIELDS = [
    '#machine-search-form', '#machine-search-instance-id', '#machine-search-status', '#machine-search-empty',
    '#machine-search-overview', '#machine-search-overview-instance-id', '#machine-search-results',
    '#machine-search-results-body', '#machine-search-more'
];

function createPage(onSessionEnded = () => {
}, onSearchSubmitted = () => {
}, onIpSelected = () => {
}) {
    const elements = new Map(SEARCH_FIELDS.map((selector) => [selector,
        new FakeElement(selector.includes('results-body') ? 'tbody' : selector.includes('results') ? 'table' : 'div')]));
    const root = {hidden: false, querySelector: (selector) => elements.get(selector)};
    return {page: new MachineSearchPage(root, onSessionEnded, onSearchSubmitted, onIpSelected), elements, root};
}

function event(id, instanceId = 'edge.alpha_2-') {
    return {
        id,
        source: {type: 'fail2ban', instanceId},
        subject: {ip: '198.51.100.10'},
        attributes: {fail2ban: {jail: '</td><img src=x onerror=alert(1)>'}},
        occurredAt: '2026-01-01T00:00:00Z',
        receivedAt: '2026-01-01T00:00:01Z'
    };
}

function page(items, nextCursor, hasMore) {
    return {items, nextCursor, hasMore};
}

function jsonResponse(payload, status = 200) {
    return {
        ok: status >= 200 && status < 300, status, json: async () => payload,
        clone() {
            return {json: async () => payload};
        }
    };
}

async function withBrowser(run, fetchImpl) {
    const oldDocument = globalThis.document;
    const oldFetch = globalThis.fetch;
    globalThis.document = {
        createElement: (tagName) => new FakeElement(tagName),
        createTextNode: (text) => Object.assign(new FakeElement('#text'), {textContent: text})
    };
    globalThis.fetch = fetchImpl;
    try {
        await run();
    } finally {
        globalThis.document = oldDocument;
        globalThis.fetch = oldFetch;
    }
}

function textOf(element) {
    return `${element.textContent}${element.children.map(textOf).join('')}`;
}

function responseFor(payload, status = 200) {
    return async () => jsonResponse(payload, status);
}

test('machine-search form reports normalized and empty submissions for browser history', () => {
    const submitted = [];
    const searched = [];
    const {page, elements} = createPage(() => {
    }, (term) => submitted.push(term));
    page.search = (term) => searched.push(term);
    const form = elements.get('#machine-search-form');
    const input = elements.get('#machine-search-instance-id');

    input.value = '  edge-one  ';
    form.listeners.get('submit')({preventDefault() {
    }});
    input.value = '';
    form.listeners.get('submit')({preventDefault() {
    }});

    assert.deepEqual(submitted, ['edge-one', '']);
    assert.deepEqual(searched, ['edge-one', '']);
    page.destroy();
});

test('machine-search source IPs navigate and expose safe CrowdSec and Shodan links across pages', async () => {
    const selected = [];
    const fail2ban = event('fail2ban-ip');
    const crowdsec = event('crowdsec-ip');
    crowdsec.source.type = 'crowdsec';
    crowdsec.subject.ip = '2001:db8::8';
    const later = event('later-ip');
    later.subject.ip = '2001:db8::10';
    const replies = [page([fail2ban, crowdsec], 'opaque-cursor', true), page([later], null, false)];
    const requests = [];

    await withBrowser(async () => {
        const {page: view, elements} = createPage(() => {
        }, () => {
        }, (ip) => selected.push(ip));
        await view.search('edge.alpha_2-');
        const rows = elements.get('#machine-search-results-body');

        for (const [row, ip] of [[rows.children[0], '198.51.100.10'], [rows.children[1], '2001:db8::8']]) {
            const ipCell = row.children[1];
            const actions = ipCell.children[0];
            const [search, crowdsecLink, shodanLink] = actions.children;
            assert.equal(actions.className, 'machine-search-ip-actions');
            assert.equal(search.tagName, 'button');
            assert.equal(search.textContent, ip);
            assert.equal(search.attributes['aria-label'], `Search retained events for ${ip}`);
            assert.equal(crowdsecLink.textContent, 'CrowdSec CTI');
            assert.equal(crowdsecLink.href, `https://app.crowdsec.net/cti/${encodeURIComponent(ip)}`);
            assert.equal(shodanLink.textContent, 'Shodan');
            assert.equal(shodanLink.href, `https://shodan.io/host/${encodeURIComponent(ip)}`);
            for (const link of [crowdsecLink, shodanLink]) {
                assert.equal(link.target, '_blank');
                assert.equal(link.rel, 'noopener noreferrer');
            }
            search.listeners.get('click')({preventDefault() {
            }});
        }
        assert.deepEqual(selected, ['198.51.100.10', '2001:db8::8']);

        await view.loadMore();
        const laterActions = rows.children[2].children[1].children[0];
        assert.equal(laterActions.children[0].textContent, '2001:db8::10');
        laterActions.children[0].listeners.get('click')({preventDefault() {
        }});
        assert.deepEqual(selected, ['198.51.100.10', '2001:db8::8', '2001:db8::10']);
        assert.equal(requests.length, 2);
        assert.equal(requests.every((url) => url.origin === 'https://intruvia.example'), true);
        assert.equal(requests[0].searchParams.get('order'), 'occurred-desc');
        assert.equal(requests[0].searchParams.has('cursor'), false);
        assert.equal(requests[1].searchParams.get('order'), 'occurred-desc');
        assert.equal(requests[1].searchParams.get('cursor'), 'opaque-cursor');
        view.destroy();
    }, async (path) => {
        requests.push(new URL(path, 'https://intruvia.example'));
        return jsonResponse(replies.shift());
    });
});

test('machine-search malformed and missing source IPs remain text-only', async () => {
    const malformed = event('malformed-ip');
    malformed.subject.ip = '198.51.100.999<script>';
    const missing = event('missing-ip');
    delete missing.subject.ip;
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        await view.search('edge.alpha_2-');
        const rows = elements.get('#machine-search-results-body');
        assert.equal(rows.children[0].children[1].textContent, '198.51.100.999<script>');
        assert.equal(rows.children[0].children[1].children.length, 0);
        assert.equal(rows.children[1].children[1].textContent, 'Unknown IP');
        assert.equal(rows.children[1].children[1].children.length, 0);
        assert.equal(rows.children.some((row) => row.children[1].children.some((child) => child.tagName === 'a')), false);
        view.destroy();
    }, responseFor(page([malformed, missing], '2', false)));
});

test('searches and pages exact machine events in a text-safe table', async () => {
    const requests = [];
    const first = event('first');
    first.geo = {city: 'Zurich', countryName: 'Switzerland'};
    const second = event('second');
    second.source = {type: 'crowdsec', instanceId: 'edge.alpha_2-'};
    second.subject = {ip: '203.0.113.8'};
    second.attributes = {crowdsec: {scenario: 'crowdsec/ssh-bf', alertId: 12}};
    second.geo = {city: '<img src=x onerror=alert(1)>', countryName: 'Example'};
    const third = event('third');
    first.occurredAt = '2026-01-03T00:00:00Z';
    second.occurredAt = '2026-01-02T00:00:00Z';
    third.occurredAt = '2026-01-01T00:00:00Z';
    const replies = [page([first, second], 'opaque-cursor', true), page([third], null, false)];
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        await view.search(' edge.alpha_2- ');
        const results = elements.get('#machine-search-results');
        const rows = elements.get('#machine-search-results-body');
        assert.equal(results.hidden, false);
        assert.equal(rows.children.length, 2);
        assert.deepEqual(rows.children.map((row) => row.dataset.eventId), ['first', 'second']);
        assert.equal(rows.children[0].dataset.eventId, 'first');
        assert.equal(rows.children[0].children.length, 5);
        assert.deepEqual(rows.children[0].children.map((cell) => cell.attributes['data-label']),
            ['Source', 'Source IP', 'Location', 'Event details', 'Occurred']);
        assert.equal(textOf(rows.children[0].children[2]), 'Zurich, Switzerland');
        assert.match(textOf(rows.children[0]), /<\/td><img src=x onerror=alert\(1\)>/);
        assert.equal(rows.children[0].children[2].children.some((child) => child.tagName === 'img'), false);
        assert.equal(textOf(rows.children[1].children[2]), '<img src=x onerror=alert(1)>, Example');
        assert.equal(rows.children[1].children[2].children.length, 0);
        assert.match(textOf(rows.children[1]), /crowdsec\/ssh-bf/);
        assert.match(textOf(rows.children[1]), /203\.0\.113\.8/);
        assert.equal(elements.get('#machine-search-overview-instance-id').textContent, 'edge.alpha_2-');
        assert.equal(elements.get('#machine-search-more').hidden, false);
        assert.match(elements.get('#machine-search-status').textContent, /2 matching events loaded/);

        await view.loadMore();
        assert.equal(rows.children.length, 3);
        assert.deepEqual(rows.children.map((row) => row.dataset.eventId), ['first', 'second', 'third']);
        assert.equal(rows.children[2].dataset.eventId, 'third');
        assert.equal(textOf(rows.children[2].children[2]), 'Location unavailable');
        assert.deepEqual(rows.children[2].children.map((cell) => cell.attributes['data-label']),
            ['Source', 'Source IP', 'Location', 'Event details', 'Occurred']);
        assert.equal(elements.get('#machine-search-more').hidden, true);
        assert.equal(requests.length, 2);
        assert.equal(requests[0].url.searchParams.get('machine'), 'edge.alpha_2-');
        assert.equal(requests[0].url.searchParams.get('limit'), '100');
        assert.equal(requests[0].url.searchParams.get('order'), 'occurred-desc');
        assert.equal(requests[0].url.searchParams.has('cursor'), false);
        assert.equal(requests[0].url.searchParams.has('after'), false);
        assert.equal(requests[0].url.searchParams.has('through'), false);
        assert.equal(requests[1].url.searchParams.get('order'), 'occurred-desc');
        assert.equal(requests[1].url.searchParams.get('cursor'), 'opaque-cursor');
        assert.equal(requests[1].url.searchParams.has('after'), false);
        assert.equal(requests[1].url.searchParams.has('through'), false);
        assert.equal(requests[1].url.searchParams.get('machine'), 'edge.alpha_2-');
        view.destroy();
    }, (path, options) => {
        requests.push({url: new URL(path, 'https://intruvia.example'), signal: options.signal});
        return Promise.resolve(jsonResponse(replies.shift()));
    });
});

test('machine-search table headings match location and event-row columns', () => {
    const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');
    const table = html.match(/<table id="machine-search-results"[\s\S]*?<\/table>/)?.[0];
    assert.ok(table);
    const headings = [...table.matchAll(/<th scope="col">([^<]+)<\/th>/g)].map(([, heading]) => heading);
    assert.deepEqual(headings, ['Source', 'Source IP', 'Location', 'Event details', 'Occurred']);
});

test('clears stale results on empty searches and failures', async () => {
    const replies = [page([event('old')], '1', false), page([], null, false)];
    let call = 0;
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        await view.search('edge.alpha_2-');
        assert.equal(elements.get('#machine-search-results-body').children.length, 1);
        await view.search('edge.beta-3');
        assert.equal(elements.get('#machine-search-results-body').children.length, 0);
        assert.equal(elements.get('#machine-search-overview').hidden, true);
        assert.equal(elements.get('#machine-search-results').hidden, true);
        assert.equal(elements.get('#machine-search-empty').hidden, false);
        assert.match(elements.get('#machine-search-status').textContent, /No retained events/);
        await view.search('edge.gamma-4');
        assert.equal(elements.get('#machine-search-overview').hidden, true);
        assert.equal(elements.get('#machine-search-results-body').children.length, 0);
        assert.match(elements.get('#machine-search-status').textContent, /could not be reached/);
        view.destroy();
    }, () => {
        call++;
        if (call <= replies.length) return Promise.resolve(jsonResponse(replies[call - 1]));
        return Promise.reject(new Error('offline'));
    });
});

test('replacement aborts the older request and ignores its late response', async () => {
    let resolveOld;
    const requests = [];
    await withBrowser(async () => {
        const {page: view, elements} = createPage();
        const oldSearch = view.search('edge.old-1');
        const newSearch = view.search('edge.new-2');
        assert.equal(requests[0].signal.aborted, true);
        await newSearch;
        resolveOld(jsonResponse(page([event('stale', 'edge.old-1')], '1', false)));
        await oldSearch;
        assert.equal(elements.get('#machine-search-overview-instance-id').textContent, 'edge.new-2');
        assert.equal(elements.get('#machine-search-results-body').children.length, 1);
        assert.equal(elements.get('#machine-search-results-body').children[0].dataset.eventId, 'fresh');
        view.destroy();
    }, (path, options) => {
        requests.push({url: new URL(path, 'https://intruvia.example'), signal: options.signal});
        if (requests.length === 1) return new Promise((resolve) => {
            resolveOld = resolve;
        });
        return Promise.resolve(jsonResponse(page([event('fresh', 'edge.new-2')], '2', false)));
    });
});

test('retention expiry clears results and rejected viewer access ends the session', async () => {
    const replies = [page([event('retained')], '1', true)];
    let ended = 0;
    let requests = 0;
    await withBrowser(async () => {
        const {page: view, elements} = createPage(() => ended++);
        await view.search('edge.alpha_2-');
        await view.loadMore();
        assert.equal(elements.get('#machine-search-results-body').children.length, 0);
        assert.equal(elements.get('#machine-search-overview').hidden, true);
        assert.match(elements.get('#machine-search-status').textContent, /Retained history changed/);
        await view.search('edge.private-9');
        assert.equal(ended, 1);
        view.destroy();
    }, async () => {
        requests++;
        if (replies.length) return jsonResponse(replies.shift());
        return requests === 2 ? jsonResponse({error: {message: 'Search cursor expired'}}, 410) :
            jsonResponse({error: {message: 'Sign in again'}}, 401);
    });
});
