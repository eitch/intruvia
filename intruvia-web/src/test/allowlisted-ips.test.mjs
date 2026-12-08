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
        this.textContent = '';
    }

    append(child) {
        this.children.push(child);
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
    renderAllowlistedIps(body, []);
    assert.equal(body.children[0].children[0].textContent, 'No IP addresses are currently allowlisted.');
    assert.equal(body.children[0].children[0].colSpan, 4);

    const hostileText = '<img src=x onerror=alert(1)>';
    renderAllowlistedIps(body, [{
        ip: '203.0.113.10', comment: hostileText, allowlistedAt: '2026-12-08T08:12:00Z', allowlistedBy: 'admin'
    }]);
    assert.deepEqual(body.children[0].children.map((cell) => cell.textContent), [
        '203.0.113.10', hostileText, '2026-12-08T08:12:00.000Z', 'admin'
    ]);
    assert.deepEqual(body.children[0].children.map((cell) => cell.dataset.label), [
        'IP address', 'Comment', 'Allowlisted at (UTC)', 'Administrator'
    ]);

    renderAllowlistedIps(body, [{ip: '2001:db8::1', comment: '', allowlistedAt: null, allowlistedBy: null}]);
    assert.deepEqual(body.children[0].children.map((cell) => cell.textContent), [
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