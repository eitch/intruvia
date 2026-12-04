// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';

async function withFetch(fetchImpl, action) {
    const originalFetch = globalThis.fetch;
    globalThis.fetch = fetchImpl;
    try {
        await action();
    } finally {
        globalThis.fetch = originalFetch;
    }
}

test('alert save sends native checkbox values and shows useful failure without clearing the form', async () => withFetch(
    (_path, options) => {
        const payload = JSON.parse(options.body);
        assert.equal(payload.pushEnabled, true);
        assert.equal(payload.summaryEnabled, false);
        assert.equal(payload.clearAuthentication, false);
        return new Response(JSON.stringify({error: {message: 'pushEnabled must be true or false.'}}), {
            status: 400, headers: {'Content-Type': 'application/json'}
        });
    }, async () => {
        const button = {disabled: false, isConnected: true};
        const form = {
            elements: {id: {value: ''}, authenticationHeaderValue: {value: 'entered-secret'}},
            hidden: false,
            querySelector: () => button,
            reset() {
                assert.fail('form must remain filled after a failed save');
            }
        };
        const page = Object.create(AdminPage.prototype);
        page.controller = new AbortController();
        page.alertingForm = form;
        page.alertingStatus = {textContent: ''};
        page.status = {textContent: ''};
        page.alertingEndpoints = [];
        page.alertingPayload = () => ({pushEnabled: true, summaryEnabled: false, clearAuthentication: false});
        page.renderAlerting = () => assert.fail('failed saves must not rerender endpoints');
        const errors = [];
        page.showError = (message, title) => errors.push({message, title});

        await page.updateAlerting({
            preventDefault() {
            }
        });
        assert.equal(button.disabled, false);
        assert.equal(form.hidden, false);
        assert.equal(form.elements.authenticationHeaderValue.value, 'entered-secret');
        assert.match(page.alertingStatus.textContent, /Unable to save this notification/);
        assert.deepEqual(errors, [{
            message: 'pushEnabled must be true or false.',
            title: 'Notification could not be saved'
        }]);
    }));

test('an unsuccessful test send is promoted from inline status to an error dialog', async () => withFetch(
    (_path, options) => {
        assert.equal(options.method, 'POST');
        return new Response(JSON.stringify({
            delivered: false,
            message: 'Destination rejected the test; check its token.'
        }), {
            status: 200, headers: {'Content-Type': 'application/json'}
        });
    }, async () => {
        const button = {disabled: false, isConnected: true};
        const page = Object.create(AdminPage.prototype);
        page.controller = new AbortController();
        page.alertingForm = {querySelector: () => button};
        page.alertingStatus = {textContent: ''};
        page.alertingPayload = () => ({endpoint: 'https://gotify.example.org/message'});
        const errors = [];
        page.showError = (message, title) => errors.push({message, title});

        await page.testAlerting();
        assert.equal(page.alertingStatus.textContent, 'Destination rejected the test; check its token.');
        assert.deepEqual(errors, [{
            message: page.alertingStatus.textContent,
            title: 'Test notification was not delivered'
        }]);
        assert.equal(button.disabled, false);
    }));