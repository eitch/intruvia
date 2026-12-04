// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';
import {renderMachineTable} from '../main/resources/META-INF/resources/js/pages/admin/MachineTable.js';

const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');
const createDialog = html.match(/<dialog id="create-machine-dialog"[\s\S]*?<\/dialog>/)?.[0] ?? '';

class FakeFormData {
    constructor(form) {
        this.values = form.values;
    }

    get(name) {
        return this.values[name] ?? null;
    }
}

function createForm(source) {
    const button = {disabled: false, isConnected: true};
    const details = {open: true};
    return {
        button,
        details,
        values: {
            machineId: 'edge-node',
            username: '',
            instanceId: '',
            tokenName: '',
            validDays: '365',
            producer: source
        },
        resetCalled: false,
        querySelector(selector) {
            return selector === 'details' ? details : button;
        },
        reset() {
            this.resetCalled = true;
            this.values.producer = 'fail2ban';
        }
    };
}

function createPage() {
    const page = Object.create(AdminPage.prototype);
    page.controller = new AbortController();
    page.createMachineDialog = {
        open: true, close() {
            this.open = false;
        }
    };
    page.machineSources = new Map();
    page.handledErrors = [];
    page.revealedTokens = [];
    page.statusMessages = [];
    page.confirmReplaceSecret = async () => true;
    page.runDialogAction = async (button, action) => {
        button.disabled = true;
        try {
            await action();
        } catch (error) {
            page.handledErrors.push(error);
        } finally {
            button.disabled = false;
        }
    };
    page.revealToken = (...args) => page.revealedTokens.push(args);
    page.setStatus = (message) => page.statusMessages.push(message);
    page.load = async () => {
    };
    return page;
}

async function withGlobals(fetchImpl, action) {
    const previousFetch = globalThis.fetch;
    const previousFormData = globalThis.FormData;
    globalThis.fetch = fetchImpl;
    globalThis.FormData = FakeFormData;
    try {
        await action();
    } finally {
        globalThis.fetch = previousFetch;
        globalThis.FormData = previousFormData;
    }
}

test('add-machine dialog shows only a producer selector, not host configuration', () => {
    assert.match(createDialog, /<select name="producer">[\s\S]*?value="fail2ban"[\s\S]*?value="crowdsec"/);
    assert.doesNotMatch(createDialog, /create-machine-setup|machine-setup|setup command|notifications\/http\.yaml|api\/v1\/crowdsec\/events/);
});

for (const source of ['fail2ban', 'crowdsec']) {
    test(`successful ${source} machine creation reveals setup for the selected producer`, async () => withGlobals(
        (path, options) => {
            assert.equal(path, '/api/v1/admin/machines');
            assert.equal(options.method, 'POST');
            assert.deepEqual(JSON.parse(options.body), {
                username: 'edge-node', instanceId: 'edge-node', producer: source, tokenName: 'edge-node', validDays: 365
            });
            return new Response(JSON.stringify({username: 'edge-node', token: 'new-token'}), {
                status: 201, headers: {'Content-Type': 'application/json'}
            });
        }, async () => {
            const page = createPage();
            const form = createForm(source);
            await page.createMachine({
                preventDefault() {
                }, currentTarget: form
            });
            assert.equal(form.resetCalled, true);
            assert.equal(form.values.producer, 'fail2ban');
            assert.equal(form.details.open, false);
            assert.equal(page.createMachineDialog.open, false);
            assert.deepEqual(page.revealedTokens, [['new-token', source, 'edge-node']]);
            assert.equal(page.machineSources.get('edge-node'), source);
            assert.deepEqual(page.handledErrors, []);
        }
    ));
}

test('cancelled machine creation does not request, reset, or reveal setup', async () => withGlobals(
    () => assert.fail('machine request should not be sent'), async () => {
        const page = createPage();
        page.confirmReplaceSecret = async () => false;
        const form = createForm('crowdsec');
        await page.createMachine({
            preventDefault() {
            }, currentTarget: form
        });
        assert.equal(form.resetCalled, false);
        assert.deepEqual(page.revealedTokens, []);
        assert.equal(page.createMachineDialog.open, true);
    }
));

test('failed machine creation does not reset or reveal setup', async () => withGlobals(
    () => new Response(null, {status: 409}), async () => {
        const page = createPage();
        const form = createForm('crowdsec');
        await page.createMachine({
            preventDefault() {
            }, currentTarget: form
        });
        assert.equal(form.resetCalled, false);
        assert.deepEqual(page.revealedTokens, []);
        assert.equal(page.createMachineDialog.open, true);
        assert.equal(page.handledErrors.length, 1);
        assert.equal(page.handledErrors[0].status, 409);
    }
));

test('saving a producer type uses the explicit admin update endpoint', async () => withGlobals(
    (path, options) => {
        assert.equal(path, '/api/v1/admin/machines/edge-node/producer');
        assert.equal(options.method, 'PUT');
        assert.deepEqual(JSON.parse(options.body), {producer: 'crowdsec'});
        return new Response(JSON.stringify({username: 'edge-node', producer: 'crowdsec'}), {
            status: 200, headers: {'Content-Type': 'application/json'}
        });
    }, async () => {
        const page = createPage();
        await page.setMachineProducer('edge-node', 'crowdsec', {disabled: false});
        assert.equal(page.machineSources.get('edge-node'), 'crowdsec');
        assert.deepEqual(page.handledErrors, []);
    }
));

test('machine table includes the declared producer and identifies legacy machines', () => {
    class FakeNode {
        constructor(tag) {
            this.tagName = tag;
            this.children = [];
            this.dataset = {};
            this.listeners = new Map();
        }

        set textContent(value) {
            this.text = String(value);
            this.children = [];
        }

        get textContent() {
            return (this.text ?? '') + this.children.map((child) => child.textContent).join('');
        }

        append(child) {
            this.children.push(child);
        }

        replaceChildren(...children) {
            this.children = children;
        }

        setAttribute(name, value) {
            this.attributes ??= {};
            this.attributes[name] = value;
        }

        addEventListener(type, listener) {
            this.listeners.set(type, listener);
        }
    }

    const previous = globalThis.document;
    globalThis.document = {createElement: (tag) => new FakeNode(tag)};
    try {
        const body = new FakeNode('tbody');
        assert.equal(renderMachineTable(body, [
            {username: 'legacy', instanceId: 'legacy-id', producer: '', state: 'ACTIVE', tokens: []},
            {username: 'crowdsec-machine', instanceId: 'cs-id', producer: 'crowdsec', state: 'ACTIVE', tokens: []}
        ], () => {
        }), 2);
        assert.deepEqual(body.children.map((row) => row.children[2].textContent), ['Not specified', 'CrowdSec']);
        assert.deepEqual(body.children.map((row) => row.children[2].dataset.label), ['Producer', 'Producer']);
    } finally {
        if (previous === undefined) delete globalThis.document;
        else globalThis.document = previous;
    }
});