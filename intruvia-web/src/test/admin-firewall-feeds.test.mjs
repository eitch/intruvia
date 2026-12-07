// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import {createFirewallFeedToken, getFirewallFeedTokens, revokeFirewallFeedToken} from
    '../main/resources/META-INF/resources/js/api/viewer.js';
import {firewallFeedUrls} from '../main/resources/META-INF/resources/js/pages/admin/FirewallFeed.js';

const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');
const adminPage = readFileSync(new URL('../main/resources/META-INF/resources/js/pages/AdminPage.js', import.meta.url), 'utf8');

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
    assert.match(html, /Base64URL is encoding, not[\s\S]*encryption/);
    assert.match(html, /cannot be retrieved again/);
    assert.match(adminPage, /this\.firewallFeedToken\.value = ''/);

    const urls = firewallFeedUrls('https://intruvia.example.org');
    assert.equal(new URL(urls.ipv4).pathname, '/api/v1/firewall/ips/ipv4');
    assert.equal(new URL(urls.ipv6).pathname, '/api/v1/firewall/ips/ipv6');
    assert.equal(new URL(urls.ipv4).search, '');
    assert.equal(new URL(urls.ipv6).search, '');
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