// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.attributes = new Map();
        this.className = '';
        this.disabled = false;
        this.isConnected = true;
        this.textContent = '';
    }

    prepend(child) {
        this.children.unshift(child);
        child.parentNode = this;
    }

    setAttribute(name, value) {
        this.attributes.set(name, value);
    }

    removeAttribute(name) {
        this.attributes.delete(name);
    }

    remove() {
        if (this.parentNode) this.parentNode.children = this.parentNode.children.filter((child) => child !== this);
        this.isConnected = false;
    }
}

function createPage({
                        load = async () => {
                        }, activeDetail = {type: 'machine', key: 'edge-node'}
                    } = {}) {
    const status = {textContent: ''};
    const page = Object.create(AdminPage.prototype);
    page.controller = new AbortController();
    page.detailDialog = {
        open: true, querySelector: () => status, close() {
            this.open = false;
        }
    };
    page.activeDetail = activeDetail;
    page.confirmDetail = async () => true;
    page.load = load;
    page.closeCount = 0;
    page.closeDetail = function () {
        this.closeCount++;
        this.detailDialog.close();
        this.activeDetail = null;
    };
    page.handledErrors = [];
    page.handleError = (error) => page.handledErrors.push(error);
    return {page, status, button: new FakeElement('button')};
}

async function withFetch(fetchImpl, action) {
    const originalFetch = globalThis.fetch;
    const originalDocument = globalThis.document;
    globalThis.fetch = fetchImpl;
    globalThis.document = {createElement: (tagName) => new FakeElement(tagName)};
    try {
        await action();
    } finally {
        globalThis.fetch = originalFetch;
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

function assertProgress(button, status) {
    assert.equal(button.disabled, true);
    assert.equal(button.attributes.get('aria-busy'), 'true');
    assert.equal(button.children[0].className, 'machine-removal-spinner');
    assert.equal(status.textContent, 'Removing machine edge-node…');
}

function assertProgressCleared(button) {
    assert.equal(button.disabled, false);
    assert.equal(button.attributes.has('aria-busy'), false);
    assert.deepEqual(button.children, []);
}

test('machine removal shows progress and closes the matching detail after success', async () => withFetch(
    (_path, options) => {
        assert.equal(options.method, 'DELETE');
        return new Response(null, {status: 204});
    }, async () => {
        const {page, status, button} = createPage();
        let refreshed = false;
        page.load = async (message) => {
            refreshed = true;
            assert.equal(message, 'Machine edge-node removed.');
        };
        await page.removeMachine('edge-node', button);
        assert.equal(page.closeCount, 1);
        assert.equal(page.detailDialog.open, false);
        assert.equal(page.activeDetail, null);
        assert.equal(refreshed, true);
        assertProgressCleared(button);
    }));


test('machine removal keeps progress visible while the delete request is pending', async () => {
    let finishRequest;
    await withFetch((_path, _options) => new Promise((resolve) => {
        finishRequest = resolve;
    }), async () => {
        const {page, status, button} = createPage();
        const removal = page.removeMachine('edge-node', button);
        await new Promise((resolve) => setImmediate(resolve));
        assertProgress(button, status);
        finishRequest(new Response(null, {status: 204}));
        await removal;
        assert.equal(page.closeCount, 1);
        assertProgressCleared(button);
    });
});

test('machine detail closes after successful deletion even if refresh fails', async () => withFetch(
    () => new Response(null, {status: 204}), async () => {
        const refreshError = new Error('refresh failed');
        const {page, button} = createPage({
            load: async () => {
                throw refreshError;
            }
        });
        await page.removeMachine('edge-node', button);
        assert.equal(page.closeCount, 1);
        assert.deepEqual(page.handledErrors, [refreshError]);
        assertProgressCleared(button);
    }));

test('cancelled machine removal does not show progress or send a delete request', async () => withFetch(
    () => assert.fail('delete request should not be sent'), async () => {
        const {page, button} = createPage();
        page.confirmDetail = async () => false;
        await page.removeMachine('edge-node', button);
        assert.equal(page.closeCount, 0);
        assertProgressCleared(button);
    }));

test('failed machine deletion leaves its detail open and clears progress', async () => withFetch(
    () => new Response(null, {status: 500}), async () => {
        const {page, status, button} = createPage();
        let refreshed = false;
        page.load = async () => {
            refreshed = true;
        };
        await page.removeMachine('edge-node', button);
        assert.equal(page.closeCount, 0);
        assert.equal(page.detailDialog.open, true);
        assert.equal(refreshed, false);
        assert.equal(page.handledErrors.length, 1);
        assert.equal(page.handledErrors[0].status, 500);
        assertProgressCleared(button);
    }));


test('machine removal does not close a different detail opened during the request', async () => {
    let finishRequest;
    await withFetch((_path, _options) => new Promise((resolve) => {
        finishRequest = resolve;
    }), async () => {
        const {page, button} = createPage();
        let refreshOptions;
        page.load = async (_message, options) => {
            refreshOptions = options;
        };
        const removal = page.removeMachine('edge-node', button);
        await new Promise((resolve) => setImmediate(resolve));
        page.activeDetail = {type: 'machine', key: 'other-node'};
        finishRequest(new Response(null, {status: 204}));
        await removal;
        assert.equal(page.closeCount, 0);
        assert.deepEqual(page.activeDetail, {type: 'machine', key: 'other-node'});
        assert.equal(page.detailDialog.open, true);
        assert.deepEqual(refreshOptions, {updateDetailMessage: false});
        assertProgressCleared(button);
    });
});