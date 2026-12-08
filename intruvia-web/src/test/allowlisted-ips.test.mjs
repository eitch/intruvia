// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';
import {renderAllowlistedIps} from '../main/resources/META-INF/resources/js/pages/admin/AllowlistedIps.js';

class FakeElement {
    constructor(tagName = '') {
        this.tagName = tagName;
        this.children = [];
        this.dataset = {};
        this.attributes = {};
        this.listeners = {};
        this.disabled = false;
        this.isConnected = true;
        this.textContent = '';
    }

    append(child) {
        this.children.push(child);
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    addEventListener(type, listener) {
        this.listeners[type] = listener;
    }

    click() {
        return this.listeners.click?.({currentTarget: this});
    }

    replaceChildren(...children) {
        this.children = children;
    }
}

async function withFakeDocument(action) {
    const previous = globalThis.document;
    globalThis.document = {createElement: (tagName) => new FakeElement(tagName)};
    try {
        await action();
    } finally {
        if (previous === undefined) delete globalThis.document;
        else globalThis.document = previous;
    }
}

async function withFetch(fetchImpl, action) {
    const previous = globalThis.fetch;
    globalThis.fetch = fetchImpl;
    try {
        await action();
    } finally {
        globalThis.fetch = previous;
    }
}

test('allowlisted IP table renders empty state and safely displays attribution', async () => withFakeDocument(() => {
    const body = new FakeElement('tbody');
    renderAllowlistedIps(body, [], () => {});
    assert.equal(body.children[0].children[0].textContent, 'No IP addresses are currently allowlisted.');
    assert.equal(body.children[0].children[0].colSpan, 5);

    const hostileText = '<img src=x onerror=alert(1)>';
    const actions = [];
    const item = {
        ip: '203.0.113.10', comment: hostileText, allowlistedAt: '2026-12-08T08:12:00Z', allowlistedBy: 'admin'
    };
    renderAllowlistedIps(body, [item], (entry, button) => actions.push({entry, button}));
    const row = body.children[0];
    assert.deepEqual(row.children.slice(0, 4).map((cell) => cell.textContent), [
        '203.0.113.10', hostileText, '2026-12-08T08:12:00.000Z', 'admin'
    ]);
    assert.deepEqual(row.children.map((cell) => cell.dataset.label), [
        'IP address', 'Comment', 'Allowlisted at (UTC)', 'Administrator'
    ].concat('Actions'));
    const removeButton = row.children[4].children[0];
    assert.equal(removeButton.textContent, 'Remove');
    assert.equal(removeButton.attributes['aria-label'], 'Remove 203.0.113.10 from allowlist');
    removeButton.click();
    assert.deepEqual(actions, [{entry: item, button: removeButton}]);

    renderAllowlistedIps(body, [{ip: '2001:db8::1', comment: '', allowlistedAt: null, allowlistedBy: null}]);
    assert.deepEqual(body.children[0].children.slice(0, 4).map((cell) => cell.textContent), [
        '2001:db8::1', '—', 'Unknown', 'Unknown'
    ]);
}));

test('allowlist panel loads current entries and reports request failures', async () => withFakeDocument(async () => {
    const page = Object.create(AdminPage.prototype);
    page.allowlistStatus = {textContent: ''};
    page.allowlistedIps = new FakeElement('tbody');
    page.controller = new AbortController();
    page.sessionEnded = () => assert.fail('Unexpected session end');
    const errors = [];
    page.handleError = (error) => errors.push(error);

    await withFetch(async (path, options) => {
        assert.equal(path, '/api/v1/admin/ip-state/allowlisted');
        assert.equal(options.method, 'GET');
        return new Response(JSON.stringify({items: [{
            ip: '203.0.113.10', comment: 'Reviewed', allowlistedAt: '2026-12-08T08:12:00Z', allowlistedBy: 'admin'
        }]}), {status: 200});
    }, async () => page.loadAllowlistedIps());
    assert.equal(page.allowlistedIps.children.length, 1);
    assert.equal(page.allowlistStatus.textContent, '1 IP address is currently allowlisted.');

    await withFetch(async () => new Response(null, {status: 503}), async () => page.loadAllowlistedIps());
    assert.equal(page.allowlistStatus.textContent,
        'Intruvia is temporarily unable to complete this request. Try again later.');
    assert.equal(errors.length, 1);
    page.controller.abort();
}));

test('allowlist removal confirms, sends a protected request, and refreshes the list', async () => withFakeDocument(async () => {
    const page = Object.create(AdminPage.prototype);
    page.allowlistStatus = new FakeElement();
    page.allowlistedIps = new FakeElement('tbody');
    page.controller = new AbortController();
    page.sessionEnded = () => assert.fail('Unexpected session end');
    page.handleError = (error) => assert.fail(error.message);
    const confirmations = [];
    page.confirmDialog = {confirm: async (options) => {
        confirmations.push(options);
        return true;
    }};
    let listRequests = 0;
    const requests = [];
    const item = {ip: '2001:db8::1', comment: 'Reviewed', allowlistedAt: null, allowlistedBy: null};

    await withFetch(async (path, options) => {
        requests.push({path, options});
        if (options.method === 'DELETE') return new Response(null, {status: 204});
        listRequests++;
        const items = listRequests === 1 ? [item] : [];
        return new Response(JSON.stringify({items}), {status: 200});
    }, async () => {
        await page.loadAllowlistedIps();
        const button = page.allowlistedIps.children[0].children[4].children[0];
        await button.click();
    });

    assert.equal(confirmations.length, 1);
    assert.match(confirmations[0].message, /2001:db8::1/);
    assert.equal(confirmations[0].danger, true);
    assert.deepEqual(requests.map(({options}) => options.method), ['GET', 'DELETE', 'GET']);
    assert.equal(requests[1].path, '/api/v1/admin/ip-state/allowlisted?ip=2001%3Adb8%3A%3A1');
    assert.equal(requests[1].options.headers['X-Intruvia-CSRF'], '1');
    assert.equal(page.allowlistedIps.children[0].children[0].textContent,
        'No IP addresses are currently allowlisted.');
    assert.match(page.allowlistStatus.textContent, /removed from the allowlist/);
    assert.match(page.allowlistStatus.textContent, /next refresh/);
    page.controller.abort();
}));

test('allowlist removal cancellation skips the request and failures remain actionable', async () => withFakeDocument(async () => {
    const item = {ip: '203.0.113.10', comment: 'Reviewed', allowlistedAt: null, allowlistedBy: null};
    const button = new FakeElement('button');
    let requests = 0;
    const page = Object.create(AdminPage.prototype);
    page.allowlistStatus = new FakeElement();
    page.allowlistedIps = new FakeElement('tbody');
    page.controller = new AbortController();
    page.sessionEnded = () => assert.fail('Unexpected session end');
    const errors = [];
    page.handleError = (error) => errors.push(error);
    page.confirmDialog = {confirm: async () => false};

    await withFetch(async () => {
        requests++;
        return new Response(null, {status: 204});
    }, async () => {
        await page.removeAllowlistedIp(item, button);
        assert.equal(requests, 0);

        page.confirmDialog = {confirm: async () => true};
        globalThis.fetch = async (path, options) => {
            requests++;
            if (options.method === 'DELETE') return new Response(null, {status: 503});
            return new Response(JSON.stringify({items: [item]}), {status: 200});
        };
        await page.loadAllowlistedIps();
        await page.removeAllowlistedIp(item, button);
    });

    assert.equal(requests, 2);
    assert.equal(button.disabled, false);
    assert.equal(errors.length, 1);
    assert.match(page.allowlistStatus.textContent, /temporarily unable/);
    page.controller.abort();
}));