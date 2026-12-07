// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';
import {createFirewallFeedToken, getFirewallFeedTokens, revokeFirewallFeedToken} from
    '../main/resources/META-INF/resources/js/api/viewer.js';
import {firewallFeedUrls} from '../main/resources/META-INF/resources/js/pages/admin/FirewallFeed.js';

const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');
const adminPage = readFileSync(new URL('../main/resources/META-INF/resources/js/pages/AdminPage.js', import.meta.url), 'utf8');
const css = readFileSync(new URL('../main/resources/META-INF/resources/viewer.css', import.meta.url), 'utf8');

async function withFetch(fetchImpl, action) {
    const previousFetch = globalThis.fetch;
    globalThis.fetch = fetchImpl;
    try {
        await action();
    } finally {
        globalThis.fetch = previousFetch;
    }
}

test('firewall administration provides Bearer credentials separately from family URLs', () => {
    assert.match(html, /Authorization:[\s\S]*Bearer/);
    assert.match(html, /id="firewall-feeds-tab"/);
    assert.match(html, /IPv4 feed URL/);
    assert.match(html, /IPv6 feed URL/);
    assert.match(html, /Firewall feed token/);
    assert.match(html, /Authorization: Bearer/);
    assert.match(html, /URL-safe Base64URL encoding for OPNsense/);
    assert.match(html, /do not add the <code>Bearer <\/code> prefix/);
    assert.match(html, /Base64URL is[\s\S]*encoding, not[\s\S]*encryption/);
    assert.match(html, /cannot be retrieved again/);
    assert.match(html, /id="firewall-feed-urls" class="firewall-feed-urls"/);
    assert.match(css, /\.dialog-form, \.firewall-feed-urls/);
    assert.match(css, /\.firewall-feed-urls textarea/);
    assert.match(adminPage, /this\.initializeFirewallFeedUrls\(\);/);
    assert.match(adminPage, /this\.firewallFeedToken\.value = ''/);
    assert.match(adminPage, /feed URLs remain available/);
    assert.match(adminPage, /can be used with any other active token/);

    const urlsStart = html.indexOf('<section id="firewall-feed-urls"');
    const urlsEnd = html.indexOf('</section>', urlsStart);
    const issuedStart = html.indexOf('<section id="firewall-feed-issued"');
    const issuedEnd = html.indexOf('</section>', issuedStart);
    assert.ok(urlsStart >= 0 && urlsEnd > urlsStart && urlsStart < issuedStart);
    assert.doesNotMatch(html.slice(urlsStart, urlsEnd), /\shidden(?:\s|>)/);
    assert.match(html.slice(urlsStart, urlsEnd), /IPv4 feed URL[\s\S]*IPv6 feed URL/);
    assert.doesNotMatch(html.slice(issuedStart, issuedEnd), /IPv[46] feed URL/);

    const urls = firewallFeedUrls('https://intruvia.example.org');
    assert.equal(new URL(urls.ipv4).pathname, '/api/v1/firewall/ips/ipv4');
    assert.equal(new URL(urls.ipv6).pathname, '/api/v1/firewall/ips/ipv6');
    assert.equal(new URL(urls.ipv4).search, '');
    assert.equal(new URL(urls.ipv6).search, '');
});

test('firewall feed URLs initialize on each admin visit and remain after dismissing the one-time token', () => {
    const page = Object.create(AdminPage.prototype);
    page.firewallFeedIpv4Url = {value: ''};
    page.firewallFeedIpv6Url = {value: ''};

    page.initializeFirewallFeedUrls('https://first.example.org');
    assert.equal(page.firewallFeedIpv4Url.value, 'https://first.example.org/api/v1/firewall/ips/ipv4');
    assert.equal(page.firewallFeedIpv6Url.value, 'https://first.example.org/api/v1/firewall/ips/ipv6');

    page.firewallFeedToken = {value: 'one-time-secret'};
    page.firewallFeedIssued = {hidden: false};
    page.hideFirewallFeedSecret();
    assert.equal(page.firewallFeedToken.value, '');
    assert.equal(page.firewallFeedIssued.hidden, true);
    assert.equal(page.firewallFeedIpv4Url.value, 'https://first.example.org/api/v1/firewall/ips/ipv4');
    assert.equal(page.firewallFeedIpv6Url.value, 'https://first.example.org/api/v1/firewall/ips/ipv6');

    const laterVisit = Object.create(AdminPage.prototype);
    laterVisit.firewallFeedIpv4Url = {value: ''};
    laterVisit.firewallFeedIpv6Url = {value: ''};
    laterVisit.initializeFirewallFeedUrls('https://second.example.org');
    assert.equal(laterVisit.firewallFeedIpv4Url.value, 'https://second.example.org/api/v1/firewall/ips/ipv4');
    assert.equal(laterVisit.firewallFeedIpv6Url.value, 'https://second.example.org/api/v1/firewall/ips/ipv6');
});

test('firewall feed URL copy uses the clipboard and selects the URL when clipboard access fails', async () => {
    const descriptor = Object.getOwnPropertyDescriptor(globalThis, 'navigator');
    const page = Object.create(AdminPage.prototype);
    const field = {
        value: 'https://intruvia.example.org/api/v1/firewall/ips/ipv4',
        focused: false,
        selected: false,
        focus() {
            this.focused = true;
        },
        select() {
            this.selected = true;
        }
    };
    page.firewallFeedStatus = {textContent: ''};
    try {
        const copied = [];
        Object.defineProperty(globalThis, 'navigator', {
            configurable: true, value: {clipboard: {writeText: async (value) => copied.push(value)}}
        });
        await page.copyFirewallFeedUrl(field);
        assert.deepEqual(copied, [field.value]);
        assert.equal(page.firewallFeedStatus.textContent, 'Feed URL copied.');

        Object.defineProperty(globalThis, 'navigator', {
            configurable: true, value: {clipboard: {writeText: async () => { throw new Error('denied'); }}}
        });
        await page.copyFirewallFeedUrl(field);
        assert.equal(field.focused, true);
        assert.equal(field.selected, true);
        assert.equal(page.firewallFeedStatus.textContent, 'Select and copy the feed URL.');
    } finally {
        if (descriptor === undefined) delete globalThis.navigator;
        else Object.defineProperty(globalThis, 'navigator', descriptor);
    }
});

test('firewall feed administration uses only the admin token routes', async () => withFetch(async (path, options) => {
    assert.equal(options.credentials, 'same-origin');
    assert.equal(options.cache, 'no-store');
    if (path === '/api/v1/admin/firewall-feeds/tokens' && options.method === 'GET')
        return new Response('{"tokens":[]}', {status: 200});
    if (path === '/api/v1/admin/firewall-feeds/tokens' && options.method === 'POST') {
        assert.equal(options.headers['X-Intruvia-CSRF'], '1');
        assert.deepEqual(JSON.parse(options.body), {name: 'edge-firewall', validDays: 365});
        return new Response('{"tokenId":"token-id","token":"dG9rZW4taWQ6c2VjcmV0"}', {status: 201});
    }
    if (path === '/api/v1/admin/firewall-feeds/tokens/token-id' && options.method === 'DELETE') {
        assert.equal(options.headers['X-Intruvia-CSRF'], '1');
        return new Response(null, {status: 204});
    }
    assert.fail(`Unexpected request ${options.method} ${path}`);
}, async () => {
    assert.deepEqual(await getFirewallFeedTokens(), {tokens: []});
    assert.deepEqual(await createFirewallFeedToken({name: 'edge-firewall', validDays: 365}),
        {tokenId: 'token-id', token: 'dG9rZW4taWQ6c2VjcmV0'});
    assert.equal(await revokeFirewallFeedToken('token-id'), null);
}));