// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import {formatAge, formatCount, statusLabel} from '../main/resources/META-INF/resources/js/pages/admin/geoipFormat.js';

test('network counts are grouped and missing values stay explicit', () => {
    assert.equal(formatCount(0), '0');
    assert.equal(formatCount(1234), new Intl.NumberFormat(undefined, {maximumFractionDigits: 0}).format(1234));
    assert.equal(formatCount(null), 'Unknown');
    assert.equal(formatCount(-1), 'Unknown');
});

test('database age uses readable units and handles unknown or future timestamps', () => {
    assert.equal(formatAge(0), '0 seconds');
    assert.equal(formatAge(86461), '1 day 1 minute');
    assert.equal(formatAge(null), 'Unknown');
    assert.equal(formatAge(-1), 'Clock skew');
});

test('database status distinguishes setup, availability and update health', () => {
    assert.equal(statusLabel({configured: false, available: false}), 'Not configured');
    assert.equal(statusLabel({configured: true, available: false}), 'Unavailable');
    assert.equal(statusLabel({configured: true, available: true, stale: true}), 'Available · stale');
    assert.equal(statusLabel({configured: true, available: true, updateFailed: true}), 'Available · update failed');
    assert.equal(statusLabel({configured: true, available: true}), 'Available');
});