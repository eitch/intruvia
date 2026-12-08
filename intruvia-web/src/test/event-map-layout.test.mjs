// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import EventMap from '../main/resources/META-INF/resources/js/components/EventMap.js';

function withLeaflet(action) {
    const originalLeaflet = globalThis.L;
    const mapRoot = {clientWidth: 0, clientHeight: 0};
    const state = {fitBoundsCalls: [], invalidateCalls: 0, viewport: null};
    const map = {
        fitBounds(bounds) {
            state.fitBoundsCalls.push(bounds);
            state.viewport = 'world';
        },
        getSize() {
            return {x: mapRoot.clientWidth, y: mapRoot.clientHeight};
        },
        invalidateSize() {
            state.invalidateCalls++;
        },
        remove() {
        }
    };
    const layer = {
        addTo() {
            return this;
        },
        clearLayers() {
        },
        removeLayer() {
        }
    };
    globalThis.L = {
        map: () => map,
        geoJSON: () => layer,
        layerGroup: () => layer
    };
    try {
        action({mapRoot, state, map});
    } finally {
        if (originalLeaflet === undefined) delete globalThis.L;
        else globalThis.L = originalLeaflet;
    }
}

test('hidden initialization fits the world after becoming visible and keeps later viewport changes', () =>
    withLeaflet(({mapRoot, state, map}) => {
        const eventMap = new EventMap(mapRoot, {type: 'FeatureCollection', features: []});
        try {
            assert.equal(state.fitBoundsCalls.length, 0);

            mapRoot.clientWidth = 1000;
            mapRoot.clientHeight = 600;
            eventMap.refreshLayout();
            assert.equal(state.invalidateCalls, 1);
            assert.deepEqual(state.fitBoundsCalls, [[[-60, -180], [85, 180]]]);

            state.viewport = 'user-selected';
            eventMap.refreshLayout();
            assert.equal(state.fitBoundsCalls.length, 1);
            assert.equal(state.viewport, 'user-selected');
        } finally {
            eventMap.destroy();
        }
    }));

test('visible initialization fits the world only once across later layout refreshes', () =>
    withLeaflet(({mapRoot, state}) => {
        mapRoot.clientWidth = 1000;
        mapRoot.clientHeight = 600;
        const eventMap = new EventMap(mapRoot, {type: 'FeatureCollection', features: []});
        try {
            assert.equal(state.fitBoundsCalls.length, 1);
            eventMap.refreshLayout();
            assert.equal(state.fitBoundsCalls.length, 1);
            assert.equal(state.invalidateCalls, 1);
        } finally {
            eventMap.destroy();
        }
    }));