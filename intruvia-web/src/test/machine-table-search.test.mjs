// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import {renderMachineTable} from '../main/resources/META-INF/resources/js/pages/admin/MachineTable.js';

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.dataset = {};
        this.attributes = {};
        this.listeners = new Map();
        this.textContent = '';
    }

    append(...children) {
        this.children.push(...children);
    }

    replaceChildren(...children) {
        this.children = children;
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    addEventListener(name, listener) {
        this.listeners.set(name, listener);
    }

    click() {
        this.listeners.get('click')?.();
    }
}

test('configured machine identities search by original instance ID and missing IDs remain text-only', () => {
    const oldDocument = globalThis.document;
    globalThis.document = {createElement: (tagName) => new FakeElement(tagName)};
    try {
        const body = new FakeElement('tbody');
        const searched = [];
        const machines = [
            {
                username: 'producer-account',
                instanceId: 'edge-node_2-',
                producer: 'fail2ban',
                state: 'ACTIVE',
                tokens: []
            },
            {username: 'unassigned', producer: 'crowdsec', state: 'ACTIVE', tokens: []}
        ];
        renderMachineTable(body, machines, () => {
        }, (machine) => searched.push(machine));
        const identity = body.children[0].children[1].children[0];
        assert.equal(identity.type, 'button');
        assert.equal(identity.textContent, 'edge-node_2-');
        assert.equal(identity.attributes['aria-label'], 'Search retained events for machine edge-node_2-');
        identity.click();
        assert.deepEqual(searched, ['edge-node_2-']);
        const missingIdentity = body.children[1].children[1].children[0];
        assert.equal(missingIdentity.tagName, 'span');
        assert.equal(missingIdentity.textContent, 'Not assigned');
    } finally {
        if (oldDocument === undefined) delete globalThis.document;
        else globalThis.document = oldDocument;
    }
});
