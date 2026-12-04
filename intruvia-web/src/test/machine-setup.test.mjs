// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import MachineDialog from '../main/resources/META-INF/resources/js/pages/admin/MachineDialog.js';
import MachineSetup from '../main/resources/META-INF/resources/js/pages/admin/MachineSetup.js';

class FakeElement {
    constructor(tag) {
        this.tagName = tag;
        this.children = [];
        this.dataset = {};
        this.attributes = {};
        this.listeners = new Map();
        this.ownText = '';
    }

    set textContent(text) {
        this.ownText = String(text);
        this.children = [];
    }

    get textContent() {
        return this.ownText + this.children.map((child) => child.textContent).join('');
    }

    append(...children) {
        this.children.push(...children);
    }

    replaceChildren(...children) {
        this.ownText = '';
        this.children = [...children];
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    addEventListener(type, listener) {
        const listeners = this.listeners.get(type) ?? [];
        listeners.push(listener);
        this.listeners.set(type, listeners);
    }

    dispatch(type) {
        for (const listener of this.listeners.get(type) ?? []) listener({currentTarget: this, target: this});
    }

    find(predicate) {
        if (predicate(this)) return this;
        for (const child of this.children) {
            const found = child.find(predicate);
            if (found) return found;
        }
        return null;
    }

    findAll(predicate) {
        const values = predicate(this) ? [this] : [];
        for (const child of this.children) values.push(...child.findAll(predicate));
        return values;
    }
}

function withDocument(action) {
    const previous = globalThis.document;
    globalThis.document = {createElement: (tag) => new FakeElement(tag)};
    try {
        return action();
    } finally {
        if (previous === undefined) delete globalThis.document;
        else globalThis.document = previous;
    }
}

test('machine setup tabs separate quick and manual guidance and preserve CrowdSec follow-up', () => withDocument(() => {
    const changes = [];
    const copied = [];
    const setup = MachineSetup({
        origin: 'https://intruvia.example.org',
        onSourceChange: (source) => changes.push(source), onCopyCommand: (field) => copied.push(field)
    });
    const section = setup.element;
    const select = section.find((element) => element.tagName === 'select');
    assert.equal(setup.getSource(), 'fail2ban');
    assert.ok(section.find((element) => element.tagName === 'textarea').value.includes('/api/v1/fail2ban/setup.sh'));
    let tabs = section.findAll((element) => element.attributes.role === 'tab');
    assert.deepEqual(tabs.map((tab) => tab.textContent), ['Quick setup', 'Manual configuration']);
    assert.equal(tabs[0].attributes['aria-selected'], 'true');

    select.value = 'crowdsec';
    select.dispatch('change');
    assert.equal(setup.getSource(), 'crowdsec');
    assert.deepEqual(changes, ['crowdsec']);
    tabs = section.findAll((element) => element.attributes.role === 'tab');
    const command = section.find((element) => element.tagName === 'textarea');
    assert.equal(command.dataset.producer, 'crowdsec');
    assert.ok(command.value.includes('/etc/crowdsec/notifications/intruvia.yaml'));
    assert.match(section.textContent, /\/etc\/crowdsec\/notifications\/intruvia\.yaml/);
    const code = section.findAll((element) => element.tagName === 'code').map((element) => element.textContent);
    assert.match(code[0], /url: https:\/\/intruvia\.example\.org\/api\/v1\/crowdsec\/events/);
    assert.match(code[0], /Bearer <tokenId>:<tokenValue>/);
    assert.match(code[1], /Alert\.GetScope\(\) == "Ip"/);
    assert.match(code[1], /notifications:\n\s{2}- intruvia/);
    assert.match(section.textContent, /Required after either setup method/);
    assert.match(section.textContent, /does not perform these required steps/);
    tabs[1].dispatch('click');
    assert.equal(tabs[1].attributes['aria-selected'], 'true');
    const panels = section.findAll((element) => element.attributes.role === 'tabpanel');
    assert.equal(panels[0].hidden, true);
    assert.equal(panels[1].hidden, false);
    assert.match(panels[1].textContent, /Create or merge .*intruvia\.yaml manually/);
    section.find((element) => element.tagName === 'button' && element.textContent === 'Copy setup command').dispatch('click');
    assert.deepEqual(copied, [command]);
}));

test('CrowdSec manual configuration remains visible on HTTP but command is withheld', () => withDocument(() => {
    const setup = MachineSetup({origin: ['http:', '', 'intruvia.example.org'].join('/'), source: 'crowdsec'});
    const section = setup.element;
    assert.equal(setup.getSource(), 'crowdsec');
    assert.equal(section.find((element) => element.tagName === 'textarea'), null);
    assert.match(section.textContent, /Do not send a token over HTTP/);
    assert.match(section.textContent, /Required after either setup method/);
    assert.match(section.find((element) => element.tagName === 'code').textContent,
        /url: http:\/\/intruvia\.example\.org\/api\/v1\/crowdsec\/events/);
}));

test('machine details show declared producer and explicitly save a different selection', () => withDocument(() => {
    const saved = [];
    const dialog = MachineDialog({
        username: 'edge-node',
        instanceId: 'edge-node',
        producer: 'crowdsec',
        state: 'active',
        tokens: []
    }, {
        origin: 'https://intruvia.example.org', source: 'crowdsec', onSaveProducer: (producer) => saved.push(producer)
    });
    const setup = dialog.find((element) => element.dataset.machineSetup !== undefined);
    assert.ok(setup);
    assert.equal(setup.find((element) => element.tagName === 'select').value, 'crowdsec');
    assert.match(setup.textContent, /\/api\/v1\/crowdsec\/events/);
    assert.match(dialog.textContent, /Producer typeCrowdSec/);
    const save = setup.find((element) => element.tagName === 'button' && element.textContent === 'Save producer type');
    assert.equal(save.disabled, true);
    const select = setup.find((element) => element.tagName === 'select');
    select.value = 'fail2ban';
    select.dispatch('change');
    assert.equal(save.disabled, false);
    save.dispatch('click');
    assert.deepEqual(saved, ['fail2ban']);
}));

test('legacy machine setup does not infer a producer type', () => withDocument(() => {
    const dialog = MachineDialog({username: 'legacy', instanceId: 'legacy', state: 'active', tokens: []}, {
        origin: 'https://intruvia.example.org', source: ''
    });
    const setup = dialog.find((element) => element.dataset.machineSetup !== undefined);
    assert.equal(setup.find((element) => element.tagName === 'select').value, '');
    assert.match(dialog.textContent, /Producer typeNot specified/);
    assert.match(setup.textContent, /No producer type is declared/);
}));