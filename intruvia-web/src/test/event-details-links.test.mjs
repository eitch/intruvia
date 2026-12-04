// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import {eventDetails} from '../main/resources/META-INF/resources/js/components/eventDetails.js';

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.textContent = '';
    }

    append(...children) {
        this.children.push(...children);
    }
}

function withDocument(action) {
    const originalDocument = globalThis.document;
    globalThis.document = {createElement: (tagName) => new FakeElement(tagName)};
    try {
        return action();
    } finally {
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

function createEvent(ip) {
    return {
        source: {type: 'crowdsec', instanceId: 'edge-node'},
        subject: {ip},
        attributes: {crowdsec: {scenario: 'crowdsecurity/test', alertId: 7}},
        occurredAt: '2026-01-01T00:00:00Z', receivedAt: '2026-01-01T00:00:01Z',
        geo: {status: 'NOT_FOUND'}
    };
}

function links(details) {
    return details.children.flatMap((child) => child.children).filter((child) => child.tagName === 'a');
}

test('valid IPv4 event details include fixed external lookup anchors', () => withDocument(() => {
    const anchors = links(eventDetails(createEvent('198.51.100.8')));
    assert.deepEqual(anchors.map((anchor) => [anchor.textContent, anchor.href]), [
        ['CrowdSec CTI', 'https://app.crowdsec.net/cti/198.51.100.8'],
        ['Shodan', 'https://shodan.io/host/198.51.100.8']
    ]);
    for (const anchor of anchors) {
        assert.equal(anchor.target, '_blank');
        assert.equal(anchor.rel, 'noopener noreferrer');
    }
}));

test('valid IPv6 addresses are encoded as path segments in external links', () => withDocument(() => {
    const anchors = links(eventDetails(createEvent('2001:db8::8')));
    assert.deepEqual(anchors.map((anchor) => anchor.href), [
        'https://app.crowdsec.net/cti/2001%3Adb8%3A%3A8',
        'https://shodan.io/host/2001%3Adb8%3A%3A8'
    ]);
}));

test('missing and invalid IP values do not create external links', () => withDocument(() => {
    for (const ip of [undefined, 'not-an-ip', '256.0.0.1', '2001:::1', '198.051.100.8'])
        assert.deepEqual(links(eventDetails(createEvent(ip))), []);
}));
