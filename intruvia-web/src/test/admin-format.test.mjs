// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import {formatTime} from '../main/resources/META-INF/resources/js/utils/format.js';
import {
    accountType,
    displayName,
    lastUsed,
    tokenExpiry
} from '../main/resources/META-INF/resources/js/pages/admin/adminFormat.js';

test('account type and display name are human readable', () => {
    assert.equal(accountType(['Viewer']), 'Viewer');
    assert.equal(accountType(['Admin', 'Viewer']), 'Administrator');
    assert.equal(displayName({username: 'river', firstName: '  Ada ', lastName: 'Lovelace'}), 'Ada Lovelace');
    assert.equal(displayName({username: 'river', firstName: '', lastName: ''}), 'river');
});

test('token expiry distinguishes practical non-expiry from a finite date', () => {
    assert.equal(tokenExpiry({validTo: '9999-12-31T23:59:59Z'}),
        'Practically does not expire (through 9999-12-31 UTC)');
    const expiry = '2030-05-06T07:08:09Z';
    assert.equal(tokenExpiry({validTo: expiry}), `Expires ${formatTime(expiry)}`);
});

test('last-used label explains tokens that have never been used', () => {
    assert.equal(lastUsed({lastUsed: ''}), 'Never used');
    const used = '2026-12-01T10:11:12Z';
    assert.equal(lastUsed({lastUsed: used}), `Last used ${formatTime(used)}`);
});
