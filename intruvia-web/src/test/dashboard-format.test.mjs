// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import {
    activityBars,
    hourLabel,
    rankingRows,
    sharePercent
} from '../main/resources/META-INF/resources/js/pages/dashboard/dashboardFormat.js';

test('rankings preserve labels, format shares and use safe fallbacks', () => {
    const rows = rankingRows([
        {
            key: '198.51.100.1',
            label: '198.51.100.1',
            count: 3,
            country: 'United States',
            lastSeenAt: '2026-03-15T12:00:00Z'
        },
        {key: '', label: '', count: NaN}
    ], 4);
    assert.deepEqual(rows.map(({key, label, count, share, country}) => ({key, label, count, share, country})), [
        {key: '198.51.100.1', label: '198.51.100.1', count: 3, share: 75, country: 'United States'},
        {key: 'unknown-2', label: 'unknown-2', count: 0, share: 0, country: ''}
    ]);
    assert.equal(sharePercent(1, 3), 33.3);
    assert.equal(sharePercent(1, 0), 0);
});

test('activity bars scale to the busiest hour and label UTC hours', () => {
    assert.deepEqual(activityBars([
        {hour: '2026-03-15T10:00:00Z', count: 0},
        {hour: '2026-03-15T11:00:00Z', count: 2},
        {hour: '2026-03-15T12:00:00Z', count: 4}
    ]), [
        {hour: '2026-03-15T10:00:00Z', label: '10:00', count: 0, height: 0},
        {hour: '2026-03-15T11:00:00Z', label: '11:00', count: 2, height: 50},
        {hour: '2026-03-15T12:00:00Z', label: '12:00', count: 4, height: 100}
    ]);
    assert.equal(hourLabel('not-a-date'), 'Unknown hour');
});

test('empty dashboard data has stable empty fallbacks', () => {
    assert.deepEqual(rankingRows([], 0), []);
    assert.deepEqual(activityBars([]), []);
    assert.deepEqual(activityBars([{hour: '2026-03-15T12:00:00Z', count: 0}]), [
        {hour: '2026-03-15T12:00:00Z', label: '12:00', count: 0, height: 0}
    ]);
});
