// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import AccountMenu from '../main/resources/META-INF/resources/js/components/AccountMenu.js';

class FakeElement {
    constructor(ownerDocument) {
        this.ownerDocument = ownerDocument;
        this.attributes = new Map();
        this.dataset = {};
        this.isConnected = true;
        this.open = false;
        this.inside = new Set();
    }

    querySelector() {
        return this.trigger;
    }

    contains(element) {
        return this.inside.has(element);
    }

    setAttribute(name, value) {
        this.attributes.set(name, value);
    }

    removeAttribute(name) {
        this.attributes.delete(name);
    }

    focus() {
        this.ownerDocument.activeElement = this;
    }
}

class FakeDocument {
    constructor() {
        this.listeners = new Map();
        this.activeElement = null;
    }

    addEventListener(type, listener, options) {
        const listeners = this.listeners.get(type) ?? [];
        listeners.push({listener, options});
        this.listeners.set(type, listeners);
    }

    removeEventListener(type, listener, options) {
        const listeners = this.listeners.get(type) ?? [];
        this.listeners.set(type, listeners.filter((entry) => entry.listener !== listener || entry.options !== options));
    }

    dispatch(type, event) {
        for (const {listener} of this.listeners.get(type) ?? []) listener(event);
    }
}

function withAccountMenu(action) {
    const documentRef = new FakeDocument();
    const root = new FakeElement(documentRef);
    const trigger = new FakeElement(documentRef);
    const manageButton = new FakeElement(documentRef);
    root.trigger = trigger;
    root.inside.add(trigger);
    const originalDocument = globalThis.document;
    globalThis.document = documentRef;
    try {
        const menu = new AccountMenu(root, manageButton);
        action({documentRef, root, trigger, manageButton, menu});
    } finally {
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

test('outside pointer and click interactions close the disclosure without closing for inside targets', () => withAccountMenu(({
                                                                                                                                  documentRef,
                                                                                                                                  root,
                                                                                                                                  trigger
                                                                                                                              }) => {
    const outside = new FakeElement(documentRef);
    root.open = true;
    documentRef.dispatch('pointerdown', {target: trigger});
    assert.equal(root.open, true);
    root.inside.delete(trigger);
    root.open = true;
    documentRef.dispatch('pointerdown', {target: outside});
    assert.equal(root.open, false);
    root.open = true;
    documentRef.dispatch('click', {target: outside});
    assert.equal(root.open, false);
}));

test('Escape closes the disclosure and restores trigger focus while active administration remains indicated', () => withAccountMenu(({
                                                                                                                                         documentRef,
                                                                                                                                         root,
                                                                                                                                         trigger,
                                                                                                                                         manageButton,
                                                                                                                                         menu
                                                                                                                                     }) => {
    root.open = true;
    menu.setActive(true);
    assert.equal(root.dataset.page, 'admin');
    assert.equal(manageButton.attributes.get('aria-current'), 'page');
    let prevented = false;
    documentRef.dispatch('keydown', {
        key: 'Escape', preventDefault: () => {
            prevented = true;
        }
    });
    assert.equal(prevented, true);
    assert.equal(root.open, false);
    assert.equal(documentRef.activeElement, trigger);
    assert.equal(manageButton.attributes.get('aria-current'), 'page');
    menu.setActive(false);
    assert.equal(root.dataset.page, undefined);
    assert.equal(manageButton.attributes.has('aria-current'), false);
}));

test('close is safe for session changes and destroy removes global listeners', () => withAccountMenu(({
                                                                                                          documentRef,
                                                                                                          root,
                                                                                                          menu
                                                                                                      }) => {
    root.open = true;
    menu.close();
    assert.equal(root.open, false);
    assert.equal(documentRef.activeElement, null);
    menu.destroy();
    assert.deepEqual([...documentRef.listeners.values()].map((listeners) => listeners.length), [0, 0, 0]);
}));