// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import AdminPage from '../main/resources/META-INF/resources/js/pages/AdminPage.js';

const html = readFileSync(new URL('../main/resources/META-INF/resources/index.html', import.meta.url), 'utf8');

function tab(id, panel) {
    return {
        id,
        panel,
        hidden: false,
        tabIndex: 0,
        attributes: {},
        getAttribute(name) {
            return name === 'aria-controls' ? this.panel : this.attributes[name];
        },
        setAttribute(name, value) {
            this.attributes[name] = value;
        }
    };
}

function createPage(available, previousPage = null) {
    const page = Object.create(AdminPage.prototype);
    page.usersTab = previousPage?.usersTab ?? tab('users-tab', 'users-panel');
    page.machinesTab = previousPage?.machinesTab ?? tab('machines-tab', 'machines-panel');
    page.firewallFeedsTab = previousPage?.firewallFeedsTab ?? tab('firewall-feeds-tab', 'firewall-feeds-panel');
    page.allowlistTab = previousPage?.allowlistTab ?? tab('allowlist-tab', 'allowlist-panel');
    page.alertsTab = previousPage?.alertsTab ?? tab('alerts-tab', 'alerts-panel');
    page.geoIpTab = previousPage?.geoIpTab ?? tab('geoip-tab', 'geoip-panel');
    const panels = previousPage?.panels ?? new Map([
        ['#users-panel', {hidden: false}],
        ['#machines-panel', {hidden: true}],
        ['#firewall-feeds-panel', {hidden: true}],
        ['#allowlist-panel', {hidden: true}],
        ['#alerts-panel', {hidden: true}],
        ['#geoip-panel', {hidden: true}]
    ]);
    page.machinesPanel = panels.get('#machines-panel');
    page.firewallFeedsPanel = panels.get('#firewall-feeds-panel');
    page.panels = panels;
    page.root = {querySelector: (selector) => panels.get(selector)};
    page.setTokenManagementAvailable(available);
    page.selectTab(page.usersTab);
    return page;
}

async function withFetch(fetchImpl, action) {
    const previousFetch = globalThis.fetch;
    globalThis.fetch = fetchImpl;
    try {
        await action();
    } finally {
        globalThis.fetch = previousFetch;
    }
}

test('token-dependent tabs default hidden and are omitted from keyboard navigation', () => {
    assert.match(html, /id="machines-tab"[^>]*hidden/);
    assert.match(html, /id="firewall-feeds-tab"[^>]*hidden/);

    const page = createPage(false);
    assert.equal(page.machinesTab.hidden, true);
    assert.equal(page.firewallFeedsTab.hidden, true);
    assert.equal(page.machinesPanel.hidden, true);
    assert.equal(page.firewallFeedsPanel.hidden, true);
    assert.deepEqual(page.tabs.map((item) => item.id),
        ['users-tab', 'allowlist-tab', 'alerts-tab', 'geoip-tab']);

    let selected;
    page.selectTab = (next) => {
        selected = next;
    };
    let prevented = false;
    page.tabKeydown({currentTarget: page.usersTab, key: 'ArrowRight', preventDefault() {
        prevented = true;
    }});
    assert.equal(prevented, true);
    assert.equal(selected.id, 'allowlist-tab');
});

test('new administrator sessions reset a previously selected restricted tab', () => {
    const previousSession = createPage(true);
    previousSession.selectTab(previousSession.machinesTab);
    assert.equal(previousSession.machinesPanel.hidden, false);

    const nextSession = createPage(false, previousSession);
    assert.equal(nextSession.machinesTab.hidden, true);
    assert.equal(nextSession.firewallFeedsTab.hidden, true);
    assert.equal(nextSession.machinesTab.getAttribute('aria-selected'), 'false');
    assert.equal(nextSession.firewallFeedsTab.getAttribute('aria-selected'), 'false');
    assert.equal(nextSession.machinesPanel.hidden, true);
    assert.equal(nextSession.firewallFeedsPanel.hidden, true);
});

test('administrators without token management do not request machine data', async () => {
    const requests = [];
    await withFetch(async (path) => {
        requests.push(path);
        const response = path.endsWith('/admin/users') ? {users: []} : {endpoints: []};
        return new Response(JSON.stringify(response), {headers: {'Content-Type': 'application/json'}});
    }, async () => {
        const page = Object.create(AdminPage.prototype);
        page.tokenManagementAvailable = false;
        page.controller = new AbortController();
        page.status = {textContent: ''};
        page.renderUsers = () => {};
        page.renderAlerting = () => {};
        page.loadExternalIdentities = async () => true;
        page.refreshOpenDetail = () => {};
        page.handleError = (error) => assert.fail(error.message);

        await page.load();
        assert.equal(requests.some((path) => path.endsWith('/admin/machines')), false);
    });
});

test('administrators with token management continue to load machine data', async () => {
    const requests = [];
    await withFetch(async (path) => {
        requests.push(path);
        const response = path.endsWith('/admin/users') ? {users: []} :
            path.endsWith('/admin/machines') ? {machines: []} : {endpoints: []};
        return new Response(JSON.stringify(response), {headers: {'Content-Type': 'application/json'}});
    }, async () => {
        const page = Object.create(AdminPage.prototype);
        page.tokenManagementAvailable = true;
        page.controller = new AbortController();
        page.status = {textContent: ''};
        page.renderUsers = () => {};
        page.renderMachines = () => {};
        page.renderAlerting = () => {};
        page.loadExternalIdentities = async () => true;
        page.refreshOpenDetail = () => {};
        page.handleError = (error) => assert.fail(error.message);

        await page.load();
        assert.equal(requests.some((path) => path.endsWith('/admin/machines')), true);
    });
});