// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import EventList from '../main/resources/META-INF/resources/js/components/EventList.js';

const css = readFileSync(new URL('../main/resources/META-INF/resources/viewer.css', import.meta.url), 'utf8');
const map = readFileSync(new URL('../main/resources/META-INF/resources/js/components/EventMap.js', import.meta.url), 'utf8');

class FakeElement {
	constructor(tagName) {
		this.tagName = tagName;
		this.children = [];
		this.dataset = {};
		this.className = '';
		this.classNames = new Set();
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

	addEventListener() {}

	remove() {}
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

function sourceLabel(row) {
	const summary = row.children.find((child) => child.className === 'event-meta');
	return summary.children[0];
}

function renderSnapshotAndLive(sourceType, sourceClass, sourceText) {
	const snapshotRoot = new FakeElement('ul');
	const snapshotList = new EventList(snapshotRoot, () => {});
	snapshotList.render([event(sourceType, `${sourceType}-snapshot`)]);
	const snapshotRow = snapshotRoot.children[0];

	const liveRoot = new FakeElement('ul');
	const liveList = new EventList(liveRoot, () => {});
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
		const list = new EventList(root, () => {});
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
