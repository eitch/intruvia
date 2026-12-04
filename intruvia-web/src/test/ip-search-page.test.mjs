// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {test} from 'node:test';
import IpSearchPage from '../main/resources/META-INF/resources/js/pages/IpSearchPage.js';

const HOSTILE_INSTANCE_ID = ['<', 'img onerror=alert(1)', '>'].join('');

class FakeElement {
	constructor(tagName) {
		this.tagName = tagName;
		this.children = [];
		this.dataset = {};
		this.attributes = {};
		this.listeners = new Map();
		this.classNames = new Set();
		this.classList = {add: (name) => this.classNames.add(name)};
		this.textContent = '';
		this.hidden = false;
		this.disabled = false;
		this.value = '';
	}
	set innerHTML(value) { throw new Error(`Unsafe HTML rendering is forbidden: ${value}`); }
	get innerHTML() { return ''; }
	addEventListener(name, listener) { this.listeners.set(name, listener); }
	removeEventListener(name) { this.listeners.delete(name); }
	append(...children) { this.children.push(...children); }
	replaceChildren(...children) { this.children = [...children]; }
	setAttribute(name, value) { this.attributes[name] = value; }
}

function createPage(onSessionEnded = () => {}) {
	const elements = new Map([
		['#ip-search-form', new FakeElement('form')],
		['#ip-search-address', new FakeElement('input')],
		['#ip-search-status', new FakeElement('p')],
		['#ip-search-empty', new FakeElement('p')],
		['#ip-search-results', new FakeElement('ol')],
		['#ip-search-more', new FakeElement('button')]
	]);
	const root = {hidden: false, querySelector: (selector) => elements.get(selector)};
	return {page: new IpSearchPage(root, onSessionEnded), elements, root};
}

function event(id, ip = '198.51.100.1') {
	return {
		id,
		source: {type: 'fail2ban', instanceId: HOSTILE_INSTANCE_ID},
		subject: {ip},
		attributes: {fail2ban: {jail: '<script>alert(1)</script>'}},
		occurredAt: '2026-01-01T00:00:00Z',
		receivedAt: '2026-01-01T00:00:01Z',
		geo: {status: 'NOT_FOUND'}
	};
}

function page(items, nextAfter, hasMore, through = '50') {
	return {items, nextAfter, hasMore, through};
}

function jsonResponse(payload, status = 200) {
	return {ok: status >= 200 && status < 300, status, clone() { return this; }, async json() { return payload; }};
}

async function withBrowser(action, fetch) {
	const previousDocument = globalThis.document;
	const previousFetch = globalThis.fetch;
	globalThis.document = {
		createElement: (tagName) => new FakeElement(tagName),
		createTextNode: (text) => Object.assign(new FakeElement('#text'), {textContent: text})
	};
	globalThis.fetch = fetch;
	try {
		await action();
	} finally {
		if (previousDocument === undefined) delete globalThis.document;
		else globalThis.document = previousDocument;
		if (previousFetch === undefined) delete globalThis.fetch;
		else globalThis.fetch = previousFetch;
	}
}

test('searches and paginates retained events without map controls or unsafe HTML rendering', async () => {
	const requests = [];
	const replies = [page([event('first')], '1', true), page([event('second')], '2', false)];
	await withBrowser(async () => {
		const {page: view, elements} = createPage();
		await view.search(' 2001:0db8:0:0:0:0:0:1 ');
		assert.equal(elements.get('#ip-search-results').children.length, 1);
		assert.match(elements.get('#ip-search-status').textContent, /1 matching event loaded/);
		assert.equal(elements.get('#ip-search-more').hidden, false);
		const firstRow = elements.get('#ip-search-results').children[0];
		assert.equal(firstRow.children[0].textContent, `198.51.100.1 · ${HOSTILE_INSTANCE_ID}`);
		assert.equal(firstRow.children.some((child) => child.tagName === 'button'), false);
		await view.loadMore();
		assert.equal(elements.get('#ip-search-results').children.length, 2);
		assert.match(elements.get('#ip-search-status').textContent, /2 matching events loaded/);
		assert.equal(elements.get('#ip-search-more').hidden, true);
		assert.equal(requests[0].url.searchParams.get('ip'), '2001:0db8:0:0:0:0:0:1');
		assert.equal(requests[0].url.searchParams.get('limit'), '100');
		assert.equal(requests[0].url.searchParams.has('after'), false);
		assert.equal(requests[0].url.searchParams.has('through'), false);
		assert.equal(requests[1].url.searchParams.get('after'), '1');
		assert.equal(requests[1].url.searchParams.get('through'), '50');
		view.destroy();
	}, async (path, options) => {
		requests.push({url: new URL(path, 'https://intruvia.example'), signal: options.signal});
		return jsonResponse(replies.shift());
	});
});

test('shows no-results and API error states', async () => {
	const replies = [page([], '0', false, '10'),
		{error: {code: 'unavailable', message: 'Search service is unavailable', requestId: 'request-id'}}];
	await withBrowser(async () => {
		const {page: view, elements} = createPage();
		await view.search('203.0.113.1');
		assert.equal(elements.get('#ip-search-empty').hidden, false);
		assert.equal(elements.get('#ip-search-status').textContent, 'No retained events found for 203.0.113.1.');
		await view.search('198.51.100.1');
		assert.equal(elements.get('#ip-search-status').textContent, 'Search service is unavailable');
		assert.equal(elements.get('#ip-search-more').hidden, true);
		view.destroy();
	}, async () => jsonResponse(replies.shift(), replies.length === 1 ? 200 : 503));
});

test('retention expiry stops pagination and asks for a fresh search', async () => {
	const replies = [page([event('first')], '1', true),
		{error: {code: 'resync_required', message: 'Search cursor expired; start a new search', requestId: 'request-id'}}];
	await withBrowser(async () => {
		const {page: view, elements} = createPage();
		await view.search('198.51.100.1');
		await view.loadMore();
		assert.equal(elements.get('#ip-search-results').children.length, 1);
		assert.equal(elements.get('#ip-search-more').hidden, true);
		assert.match(elements.get('#ip-search-status').textContent, /Retained history changed/);
		view.destroy();
	}, async () => jsonResponse(replies.shift(), replies.length === 1 ? 200 : 410));
});

test('replacing a pending search aborts it and ignores its late response', async () => {
	let resolveFirst;
	const requests = [];
	await withBrowser(async () => {
		const {page: view, elements} = createPage();
		const first = view.search('198.51.100.1');
		const second = view.search('203.0.113.2');
		assert.equal(requests[0].signal.aborted, true);
		await second;
		resolveFirst(jsonResponse(page([event('stale')], '1', false)));
		await first;
		assert.equal(elements.get('#ip-search-results').children.length, 1);
		assert.equal(elements.get('#ip-search-results').children[0].dataset.eventId, 'fresh');
		assert.match(elements.get('#ip-search-status').textContent, /203\.0\.113\.2/);
		view.destroy();
	}, (path, options) => {
		requests.push({url: new URL(path, 'https://intruvia.example'), signal: options.signal});
		if (requests.length === 1) return new Promise((resolve) => { resolveFirst = resolve; });
		return Promise.resolve(jsonResponse(page([event('fresh')], '2', false)));
	});
});

test('ends the session when the search API rejects viewer access', async () => {
	let ended = 0;
	await withBrowser(async () => {
		const {page: view} = createPage(() => ended++);
		await view.search('198.51.100.1');
		assert.equal(ended, 1);
		view.destroy();
	}, async () => jsonResponse({error: {code: 'unauthenticated', message: 'Sign in again', requestId: 'request-id'}}, 401));
});