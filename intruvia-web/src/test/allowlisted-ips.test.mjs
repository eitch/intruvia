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
        this.value = '';
        this.hidden = false;
        this.focusCount = 0;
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

    focus() {
        this.focusCount++;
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
    const editActions = [];
    const item = {
        ip: '203.0.113.10', comment: hostileText, allowlistedAt: '2026-12-08T08:12:00Z', allowlistedBy: 'admin'
    };
    renderAllowlistedIps(body, [item], (entry, button) => actions.push({entry, button}),
        (entry, button) => editActions.push({entry, button}));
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
    const editButton = row.children[4].children[1];
    assert.equal(editButton.textContent, 'Edit');
    assert.equal(editButton.attributes['aria-label'], 'Edit 203.0.113.10 allowlist entry');
    editButton.click();
    assert.deepEqual(editActions, [{entry: item, button: editButton}]);

    renderAllowlistedIps(body, [{ip: '2001:db8::1', comment: '', allowlistedAt: null, allowlistedBy: null}]);
    assert.deepEqual(body.children[0].children.slice(0, 4).map((cell) => cell.textContent), [
        '2001:db8::1', '—', 'Unknown', 'Unknown'
    ]);
}));

test('allowlisted table preserves server IP order with each entry metadata and actions', async () => withFakeDocument(() => {
    const body = new FakeElement('tbody');
    const items = [
        {ip: '10.0.0.1', comment: 'First', allowlistedAt: '2026-12-08T08:12:00Z', allowlistedBy: 'admin-a'},
        {ip: '192.0.2.2', comment: 'Second', allowlistedAt: '2026-12-09T08:12:00Z', allowlistedBy: 'admin-b'},
        {ip: '2001:db8::2', comment: 'Third', allowlistedAt: '2026-12-10T08:12:00Z', allowlistedBy: 'admin-c'}
    ];
    const removed = [];
    const edited = [];

    renderAllowlistedIps(body, items, (item) => removed.push(item), (item) => edited.push(item));

    assert.deepEqual(body.children.map((row) => row.children[0].textContent), items.map((item) => item.ip));
    assert.deepEqual(body.children.map((row) => row.children[1].textContent), items.map((item) => item.comment));
    assert.deepEqual(body.children.map((row) => row.children[2].textContent),
        items.map((item) => new Date(item.allowlistedAt).toISOString()));
    assert.deepEqual(body.children.map((row) => row.children[3].textContent), items.map((item) => item.allowlistedBy));
    body.children[1].children[4].children[0].click();
    body.children[2].children[4].children[1].click();
    assert.deepEqual(removed, [items[1]]);
    assert.deepEqual(edited, [items[2]]);
}));

function allowlistPage() {
    const page = Object.create(AdminPage.prototype);
    page.allowlistStatus = new FakeElement('p');
    page.allowlistedIps = new FakeElement('tbody');
    page.allowlistEntryForm = new FakeElement('form');
    page.allowlistEntryForm.hidden = true;
    page.allowlistIpInput = new FakeElement('input');
    page.allowlistCommentInput = new FakeElement('input');
    page.allowlistEntryTitle = new FakeElement('h4');
    page.allowlistEntrySubmit = new FakeElement('button');
    page.allowlistEntryStatus = new FakeElement('p');
    page.allowlistAddButton = new FakeElement('button');
    page.controller = new AbortController();
    page.sessionEnded = () => assert.fail('Unexpected session end');
    page.handleError = (error) => assert.fail(error.message);
    return page;
}

test('allowlist editor supports adding, editing, cancellation, protected saves, and refresh', async () =>
    withFakeDocument(async () => {
        const page = allowlistPage();
        const added = {
            ip: '203.0.113.15', comment: 'New description', removed: false, allowlisted: true,
            allowlistedAt: '2026-12-14T09:00:00Z', allowlistedBy: 'admin'
        };
        const edited = {...added, ip: '2001:db8::15', comment: '<b>Updated</b>'};
        const requests = [];
        let listRequests = 0;

        await withFetch(async (path, options) => {
            requests.push({path, options});
            if (options.method === 'PUT') {
                return new Response(JSON.stringify(JSON.parse(options.body).originalIp ? edited : added), {status: 200});
            }
            listRequests++;
            return new Response(JSON.stringify({items: [listRequests === 1 ? added : edited]}), {status: 200});
        }, async () => {
            page.openAllowlistEntry(null, page.allowlistAddButton);
            assert.equal(page.allowlistEntryForm.hidden, false);
            assert.equal(page.allowlistEntryTitle.textContent, 'Add an allowlisted IP');
            page.allowlistIpInput.value = '203.0.113.15';
            page.allowlistCommentInput.value = 'New description';
            await page.saveAllowlistEntry({preventDefault() {}});
            assert.equal(page.allowlistEntryForm.hidden, true);

            const editButton = new FakeElement('button');
            page.openAllowlistEntry(added, editButton);
            assert.equal(page.allowlistEntryTitle.textContent, 'Edit allowlisted IP');
            assert.equal(page.allowlistIpInput.value, added.ip);
            assert.equal(page.allowlistCommentInput.value, added.comment);
            page.allowlistIpInput.value = '2001:db8::15';
            page.allowlistCommentInput.value = '<b>Updated</b>';
            await page.saveAllowlistEntry({preventDefault() {}});
        });

        assert.deepEqual(requests.map(({options}) => options.method), ['PUT', 'GET', 'PUT', 'GET']);
        assert.deepEqual(JSON.parse(requests[0].options.body), {ip: '203.0.113.15', comment: 'New description'});
        assert.deepEqual(JSON.parse(requests[2].options.body), {
            ip: '2001:db8::15', comment: '<b>Updated</b>', originalIp: '203.0.113.15'
        });
        for (const {options} of [requests[0], requests[2]])
            assert.equal(options.headers['X-Intruvia-CSRF'], '1');
        assert.equal(page.allowlistedIps.children[0].children[0].textContent, edited.ip);
        assert.equal(page.allowlistedIps.children[0].children[1].textContent, edited.comment);
        assert.match(page.allowlistStatus.textContent, /updated in the allowlist/);
        page.controller.abort();
    }));

test('allowlist editor cancellation clears prefilled fields and restores focus', async () => withFakeDocument(() => {
    const page = allowlistPage();
    const trigger = new FakeElement('button');
    page.openAllowlistEntry({ip: '203.0.113.15', comment: 'Review note'}, trigger);
    page.cancelAllowlistEntry();
    assert.equal(page.allowlistEntryForm.hidden, true);
    assert.equal(page.allowlistIpInput.value, '');
    assert.equal(page.allowlistCommentInput.value, '');
    assert.equal(trigger.focusCount, 1);
    page.controller.abort();
}));

test('allowlist editor keeps input visible and actionable after a stale-entry conflict', async () =>
    withFakeDocument(async () => {
        const page = allowlistPage();
        const errors = [];
        page.handleError = (error) => errors.push(error);
        page.openAllowlistEntry(null, page.allowlistAddButton);
        page.allowlistIpInput.value = '203.0.113.15';
        page.allowlistCommentInput.value = 'Review note';

        await withFetch(async (path, options) => {
            assert.equal(path, '/api/v1/admin/ip-state/allowlisted');
            assert.equal(options.method, 'PUT');
            assert.equal(options.headers['X-Intruvia-CSRF'], '1');
            return new Response(JSON.stringify({message: 'Conflict'}), {status: 409});
        }, async () => page.saveAllowlistEntry({preventDefault() {}}));

        assert.equal(page.allowlistEntryForm.hidden, false);
        assert.equal(page.allowlistIpInput.value, '203.0.113.15');
        assert.equal(page.allowlistCommentInput.value, 'Review note');
        assert.equal(page.allowlistEntrySubmit.disabled, false);
        assert.match(page.allowlistEntryStatus.textContent, /already allowlisted|changed/i);
        assert.equal(errors.length, 1);
        page.controller.abort();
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