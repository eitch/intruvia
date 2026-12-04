// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import ErrorDialog from '../main/resources/META-INF/resources/js/components/ErrorDialog.js';

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.attributes = new Map();
        this.listeners = new Map();
        this.isConnected = true;
        this.open = false;
        this.textContent = '';
    }

    append(...children) {
        for (const child of children) {
            this.children.push(child);
            child.parentNode = this;
        }
    }

    setAttribute(name, value) {
        this.attributes.set(name, value);
    }

    addEventListener(name, callback) {
        this.listeners.set(name, callback);
    }

    closest() {
        return null;
    }

    focus() {
        globalThis.document.activeElement = this;
    }

    showModal() {
        this.open = true;
    }

    close() {
        this.open = false;
        this.listeners.get('close')?.();
    }

    click() {
        this.listeners.get('click')?.();
    }

    remove() {
        this.isConnected = false;
    }
}

function withDocument(action) {
    const originalDocument = globalThis.document;
    globalThis.document = {
        activeElement: null,
        createElement: (tagName) => new FakeElement(tagName)
    };
    try {
        action();
    } finally {
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

test('error dialog renders text safely, queues distinct errors, and restores focus', () => withDocument(() => {
    const parent = new FakeElement('body');
    const existingModal = new FakeElement('dialog');
    existingModal.open = true;
    const previousFocus = new FakeElement('button');
    previousFocus.parentNode = existingModal;
    document.activeElement = previousFocus;
    const dialog = new ErrorDialog(parent);
    dialog.show('<img src=x onerror=alert(1)>', 'Save failed');
    assert.equal(dialog.dialog.open, true);
    assert.equal(existingModal.open, true);
    assert.equal(dialog.dialog.attributes.get('role'), 'alertdialog');
    assert.equal(dialog.message.textContent, '<img src=x onerror=alert(1)>');
    assert.equal(document.activeElement, dialog.closeButton);

    dialog.show('Second failure', 'Test failed');
    dialog.show('Second failure', 'Test failed');
    assert.equal(dialog.queue.length, 1);
    dialog.closeButton.click();
    assert.equal(dialog.dialog.open, true);
    assert.equal(dialog.message.textContent, 'Second failure');
    dialog.closeButton.click();
    assert.equal(dialog.dialog.open, false);
    assert.equal(document.activeElement, previousFocus);
    assert.equal(parent.children[0], dialog.dialog);
}));

test('destroy closes and removes the error dialog without restoring stale focus', () => withDocument(() => {
    const parent = new FakeElement('body');
    const dialog = new ErrorDialog(parent);
    dialog.show('Failure');
    dialog.destroy();
    assert.equal(dialog.dialog.open, false);
    assert.equal(dialog.dialog.isConnected, false);
    assert.deepEqual(dialog.queue, []);
}));