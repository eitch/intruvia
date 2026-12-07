// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import EventList from '../main/resources/META-INF/resources/js/components/EventList.js';

const css = readFileSync(new URL('../main/resources/META-INF/resources/viewer.css', import.meta.url), 'utf8');
const map = readFileSync(new URL('../main/resources/META-INF/resources/js/components/EventMap.js', import.meta.url), 'utf8');
const app = readFileSync(new URL('../main/resources/META-INF/resources/js/app.js', import.meta.url), 'utf8');
const viewerPage = readFileSync(new URL('../main/resources/META-INF/resources/js/pages/ViewerPage.js', import.meta.url), 'utf8');

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.dataset = {};
        this.className = '';
        this.classNames = new Set();
        this.attributes = {};
        this.listeners = new Map();
        this.classList = {
            add: (name) => this.classNames.add(name),
            remove: (name) => this.classNames.delete(name)
        };
        this.textContent = '';
    }

    append(...children) {
        this.children.push(...children);
    }

    prepend(child) {
        this.children.unshift(child);
    }

    replaceChildren(...children) {
        this.children = children.flatMap((child) => child.tagName === '#fragment' ? child.children : [child]);
    }

    addEventListener(name, listener) {
        this.listeners.set(name, listener);
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    click() {
        this.listeners.get('click')?.();
    }

    remove() {
    }
}

function withDocument(action) {
    const originalDocument = globalThis.document;
    globalThis.document = {
        createElement: (tagName) => new FakeElement(tagName),
        createDocumentFragment: () => new FakeElement('#fragment'),
        createTextNode: (text) => ({textContent: text})
    };
    try {
        return action();
    } finally {
        if (originalDocument === undefined) delete globalThis.document;
        else globalThis.document = originalDocument;
    }
}

function event(type, id = type) {
    return {
        id,
        source: {type, instanceId: 'edge-node'},
        subject: {ip: '198.51.100.8'},
        attributes: {crowdsec: {scenario: 'crowdsecurity/test'}},
        occurredAt: '2026-01-01T00:00:00Z',
        geo: {status: 'NOT_FOUND'}
    };
}

function ipButton(row) {
    return row.children.find((child) => child.className === 'event-title')?.children.find((child) => child.className === 'event-ip-link');
}

function machineButton(row) {
    return row.children.find((child) => child.className === 'event-title')?.children.find((child) => child.className === 'event-machine-link');
}

function sourceLabel(row) {
    const summary = row.children.find((child) => child.className === 'event-meta');
    return summary.children[0];
}

function renderSnapshotAndLive(sourceType, sourceClass, sourceText) {
    const snapshotRoot = new FakeElement('ul');
    const snapshotList = new EventList(snapshotRoot, () => {
    });
    snapshotList.render([event(sourceType, `${sourceType}-snapshot`)]);
    const snapshotRow = snapshotRoot.children[0];

    const liveRoot = new FakeElement('ul');
    const liveList = new EventList(liveRoot, () => {
    });
    const liveEvent = event(sourceType, `${sourceType}-live`);
    liveList.apply(liveEvent, null);
    const liveRow = liveRoot.children[0];
    liveList.destroy();

    for (const row of [snapshotRow, liveRow]) {
        const label = sourceLabel(row);
        assert.equal(label.textContent, sourceText);
        assert.equal(label.className, 'event-source');
        assert.equal(label.classNames.has(sourceClass), true);
        assert.match(row.children.find((child) => child.className === 'event-meta').children[1].textContent,
            / · crowdsecurity\/test · /);
    }
    assert.equal(liveRow.classNames.has('event-new'), true);
}

test('Fail2ban and CrowdSec labels use allowlisted source classes for snapshot and live events', () => withDocument(() => {
    renderSnapshotAndLive('fail2ban', 'source-fail2ban', 'Fail2ban');
    renderSnapshotAndLive('crowdsec', 'source-crowdsec', 'CrowdSec');
}));

test('unknown and missing sources retain fallback text with neutral label styling', () => withDocument(() => {
    for (const [type, expected] of [['<img src=x>', '<img src=x>'], [undefined, 'Unknown source']]) {
        const root = new FakeElement('ul');
        const list = new EventList(root, () => {
        });
        const unknown = event(type ?? 'fail2ban', `unknown-${String(type)}`);
        if (type === undefined) delete unknown.source.type;
        else unknown.source.type = type;
        list.render([unknown]);
        const label = sourceLabel(root.children[0]);
        assert.equal(label.textContent, expected);
        assert.equal(label.className, 'event-source');
        assert.deepEqual([...label.classNames], []);
    }
}));

test('snapshot and live IP actions search exact IPv4 and IPv6 values and render IPs as text', () => withDocument(() => {
    const searched = [];
    const unsafeText = ['<img', 'src=x onerror=alert(1)>'].join(' ');
    for (const [index, ip] of ['198.51.100.8', '2001:db8::8', unsafeText].entries()) {
        const snapshotRoot = new FakeElement('ul');
        const snapshotList = new EventList(snapshotRoot, () => {
        }, (value) => {
            searched.push(value);
        });
        const snapshotEvent = event('fail2ban', `snapshot-${index}`);
        snapshotEvent.subject.ip = ip;
        snapshotList.render([snapshotEvent]);
        const snapshotButton = ipButton(snapshotRoot.children[0]);
        assert.equal(snapshotButton.textContent, ip);
        assert.equal(snapshotButton.attributes['aria-label'], `Search retained events for ${ip}`);
        snapshotButton.click();

        const liveRoot = new FakeElement('ul');
        const liveList = new EventList(liveRoot, () => {
        }, (value) => {
            searched.push(value);
        });
        const liveEvent = event('crowdsec', `live-${index}`);
        liveEvent.subject.ip = ip;
        liveList.apply(liveEvent, null);
        const liveButton = ipButton(liveRoot.children[0]);
        assert.equal(liveButton.textContent, ip);
        liveButton.click();
        liveList.destroy();
    }
    assert.deepEqual(searched, [
        '198.51.100.8', '198.51.100.8', '2001:db8::8', '2001:db8::8',
        unsafeText, unsafeText
    ]);

    const missingRoot = new FakeElement('ul');
    const missingList = new EventList(missingRoot, () => {
    }, () => assert.fail('Missing IP must not be searchable'));
    const missing = event('fail2ban', 'missing-ip');
    delete missing.subject.ip;
    missingList.render([missing]);
    const title = missingRoot.children[0].children.find((child) => child.className === 'event-title');
    assert.equal(ipButton(missingRoot.children[0]), undefined);
    assert.equal(title.children[0].textContent, 'Unknown IP');
    missingList.destroy();
}));

test('snapshot and live machine actions search original instance IDs and leave missing IDs noninteractive', () => withDocument(() => {
    const searched = [];
    for (const [index, instanceId] of ['edge-node_2-', 'server.<script>alert(1)</script>'].entries()) {
        const snapshotRoot = new FakeElement('ul');
        const snapshotList = new EventList(snapshotRoot, () => {
        }, undefined, (value) => searched.push(value));
        const snapshotEvent = event('fail2ban', `snapshot-machine-${index}`);
        snapshotEvent.source.instanceId = instanceId;
        snapshotList.render([snapshotEvent]);
        const snapshotButton = machineButton(snapshotRoot.children[0]);
        assert.equal(snapshotButton.type, 'button');
        assert.equal(snapshotButton.textContent, instanceId);
        assert.equal(snapshotButton.attributes['aria-label'], `Search retained events for machine ${instanceId}`);
        snapshotButton.click();

        const liveRoot = new FakeElement('ul');
        const liveList = new EventList(liveRoot, () => {
        }, undefined, (value) => searched.push(value));
        const liveEvent = event('crowdsec', `live-machine-${index}`);
        liveEvent.source.instanceId = instanceId;
        liveList.apply(liveEvent, null);
        const liveButton = machineButton(liveRoot.children[0]);
        assert.equal(liveButton.textContent, instanceId);
        liveButton.click();
        liveList.destroy();
    }
    assert.deepEqual(searched, ['edge-node_2-', 'edge-node_2-', 'server.<script>alert(1)</script>', 'server.<script>alert(1)</script>']);

    for (const instanceId of [undefined, '   ']) {
        const root = new FakeElement('ul');
        const list = new EventList(root, () => {
        }, undefined, () => assert.fail('Missing machine ID must not be searchable'));
        const missing = event('fail2ban', `missing-machine-${String(instanceId)}`);
        missing.source.instanceId = instanceId;
        list.render([missing]);
        const title = root.children[0].children.find((child) => child.className === 'event-title');
        assert.equal(machineButton(root.children[0]), undefined);
        assert.equal(title.children.at(-1).textContent, 'Unknown server');
        list.destroy();
    }
}));

test('viewer and app wire event IP actions to navigation and an immediate retained search', () => {
    assert.match(viewerPage, /new EventList\(root\.querySelector\('#events'\), \(event\) => this\.map\?\.show\(event\), this\.searchIp, this\.searchMachine\)/);
    assert.match(app, /new ViewerPage\(viewerRoot, status, [\s\S]*?\(ip\) => navigateTo\('ip-search', ip\), \(machine\) => navigateTo\('machine-search', machine\)\)/);
    assert.match(app, /new DashboardPage\(dashboardRoot, [\s\S]*?\(ip\) => navigateTo\('ip-search', ip\), \(machine\) => navigateTo\('machine-search', machine\)\)/);
    assert.match(app, /function showIpSearch\(ip\)/);
    assert.match(app, /ipSearchRoot\.hidden = false;[\s\S]*?void ipSearchPage\.search\(typeof ip === 'string' \? ip : ''\)/);
    assert.match(app, /ipSearchNavigation\.addEventListener\('click', \(\) => navigateTo\('ip-search'\)\)/);
    assert.match(app, /function showMachineSearch\(machine\)/);
    assert.match(app, /machineSearchRoot\.hidden = false;[\s\S]*?void machineSearchPage\.search\(typeof machine === 'string' \? machine : ''\)/);
    assert.match(app, /viewerRoot\.hidden = false;/);
    assert.doesNotMatch(viewerPage, /this\.root\.hidden = false;/);
    assert.match(css, /#events \.event-ip-link:focus-visible \{ outline:/);
    assert.match(css, /#events \.event-machine-link:focus-visible \{ outline:/);
});

test('source labels and legend swatches match the map marker fill colors', () => {
    assert.match(map, /fillColor: crowdsec \? '#ec8b43' : '#42d4c2'/);
    for (const [source, fill, border] of [
        ['fail2ban', '#42d4c2', '#b8fff5'],
        ['crowdsec', '#ec8b43', '#ffe0ae']
    ]) {
        assert.match(css, new RegExp(`\\.event-source\\.source-${source} \\{ color: ${fill}; \\}`));
        assert.match(css, new RegExp(`\\.map-source-swatch\\.source-${source} \\{ background: ${fill}; border-color: ${border}; \\}`));
    }
    assert.doesNotMatch(css, /^\.source-(?:fail2ban|crowdsec) \{/m);
});
