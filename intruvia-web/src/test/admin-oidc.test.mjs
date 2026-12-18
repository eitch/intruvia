// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';

test('stale identity edits send the original version and require review before retrying', async t => {
    const version = '9007199254740993';
    const fetch = t.mock.method(globalThis, 'fetch', async () =>
        new Response(JSON.stringify({message: 'Access changed.'}), {status: 409}));
    const page = {
        controller: new AbortController(),
        activeExternalIdentity: {userId: 'subject', authorizationVersion: version},
        externalIdentityForm: {elements: {
            blocked: {checked: false}, override: {checked: true}, viewer: {checked: true},
            admin: {checked: false}, tokenOperator: {checked: false}
        }},
        externalIdentitySubmit: {},
        externalIdentityDialogStatus: {},
        handleError() {}
    };
    await AdminPage.prototype.saveExternalIdentity.call(page, {preventDefault() {}});
    assert.equal(fetch.mock.callCount(), 1);
    assert.equal(JSON.parse(fetch.mock.calls[0].arguments[1].body).authorizationVersion, version);
    assert.match(page.externalIdentityDialogStatus.textContent, /refresh identities/i);
    assert.equal(page.activeExternalIdentity.authorizationVersion, version);
});
