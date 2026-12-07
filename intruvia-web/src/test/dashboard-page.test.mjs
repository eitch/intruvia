// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import DashboardPage from '../main/resources/META-INF/resources/js/pages/DashboardPage.js';

const app = readFileSync(new URL('../main/resources/META-INF/resources/js/app.js', import.meta.url), 'utf8');
const css = readFileSync(new URL('../main/resources/META-INF/resources/viewer.css', import.meta.url), 'utf8');

class FakeElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.attributes = {};
        this.listeners = new Map();
        this.className = '';
        this.textContent = '';
        this.hidden = false;
        this.disabled = false;
    }

    addEventListener(type, listener) {
        this.listeners.set(type, listener);
    }

    removeEventListener(type) {
        this.listeners.delete(type);
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    append(...children) {
        this.children.push(...children);
    }

    replaceChildren(...children) {
        this.children = children;
    }

    click() {
        this.listeners.get('click')?.();
    }
}

function createDashboard(onIpSearch, onMachineSearch = () => {
}) {
    const ids = [
        'dashboard-status', 'dashboard-refresh', 'metric-events', 'metric-ips', 'metric-countries', 'metric-cities',
        'metric-servers', 'metric-source-fail2ban', 'metric-source-crowdsec', 'metric-jails', 'metric-mapped',
        'metric-failures', 'metric-last24h', 'metric-last7d', 'dashboard-range', 'dashboard-chart',
        'dashboard-hour-labels', 'top-ips', 'empty-top-ips', 'top-countries', 'empty-top-countries', 'top-cities',
        'empty-top-cities', 'top-jails', 'empty-top-jails', 'top-scenarios', 'empty-top-scenarios', 'top-servers',
        'empty-top-servers', 'geo-statuses'
    ];
    const elements = new Map(ids.map((id) => [`#${id}`, new FakeElement(id.startsWith('top-') ? 'ol' : 'div')]));
    const root = {hidden: false, querySelector: (selector) => elements.get(selector)};
    const previousDocument = globalThis.document;
    globalThis.document = {
        hidden: false,
        createElement: (tagName) => new FakeElement(tagName),
        createElementNS: (_namespace, tagName) => new FakeElement(tagName),
        addEventListener() {
        },
        removeEventListener() {
        }
    };
    const page = new DashboardPage(root, () => {
    }, () => {
    }, onIpSearch, onMachineSearch);
    return {
        page,
        elements,
        restoreDocument: () => {
            page.destroy();
            if (previousDocument === undefined) delete globalThis.document;
            else globalThis.document = previousDocument;
        }
    };
}

function dashboardData(topIps, topCountries = []) {
    return {
        events: 7, uniqueIps: 2, countries: 1, cities: 1, servers: 1, sourceCounts: {fail2ban: 4, crowdsec: 3},
        jails: 1, mapped: 2, failures: 4, last24h: 2, last7d: 7, hourlyActivity: [], topIps, topCountries,
        topCities: [], topJails: [], topScenarios: [], topServers: [], geoStatuses: {}
    };
}

function searchButton(item) {
    return item.children[0].children.find((child) => child.tagName === 'button');
}

test('dashboard IP rankings search the original IPv4 and IPv6 keys using accessible text-safe actions', () => {
    const searched = [];
    const {page, elements, restoreDocument} = createDashboard((ip) => searched.push(ip));
    try {
        const hostileLabel = '<script>alert(1)</script>';
        page.render(dashboardData([
            {key: '198.51.100.4', label: hostileLabel, count: 4, lastSeenAt: '2026-03-15T12:00:00Z'},
            {key: '2001:db8::4', label: 'IPv6 alias', count: 2},
            {label: 'Missing IP key', count: 1}
        ], [{key: 'CH', label: 'Switzerland', count: 3}]));

        const list = elements.get('#top-ips');
        assert.equal(list.children.length, 3);
        assert.equal(elements.get('#empty-top-ips').hidden, true);
        const ipv4 = searchButton(list.children[0]);
        const ipv6 = searchButton(list.children[1]);
        assert.equal(ipv4.type, 'button');
        assert.equal(ipv4.className, 'ranking-label dashboard-ip-link');
        assert.equal(ipv4.attributes['aria-label'], 'Search retained events for 198.51.100.4');
        assert.equal(ipv4.textContent, hostileLabel);
        assert.equal(ipv6.attributes['aria-label'], 'Search retained events for 2001:db8::4');
        assert.equal(ipv6.textContent, 'IPv6 alias');
        assert.equal(searchButton(list.children[2]), undefined);
        assert.match(list.children[0].children[1].textContent, /Last seen .* · 57\.1% of retained events/);
        assert.equal(list.children[0].children[0].children[1].textContent, '4');

        ipv4.click();
        ipv6.click();
        assert.deepEqual(searched, ['198.51.100.4', '2001:db8::4']);
    } finally {
        restoreDocument();
    }
});

test('dashboard ranking refresh replaces old actions and keeps non-IP rankings unchanged', () => {
    const searched = [];
    const {page, elements, restoreDocument} = createDashboard((ip) => searched.push(ip));
    try {
        page.render(dashboardData([{key: '198.51.100.4', label: 'old IP', count: 1}], [{
            key: 'CH',
            label: 'Switzerland',
            count: 1
        }]));
        const list = elements.get('#top-ips');
        page.render(dashboardData([{key: '2001:db8::9', label: 'new IP', count: 2}], [{
            key: 'CH',
            label: 'Switzerland',
            count: 2
        }]));
        assert.equal(list.children.length, 1);
        assert.equal(list.children[0].children[0].children[0].textContent, 'new IP');
        assert.equal(searchButton(list.children[0]).textContent, 'new IP');
        searchButton(list.children[0]).click();
        assert.deepEqual(searched, ['2001:db8::9']);

        const countryHeading = elements.get('#top-countries').children[0].children[0];
        assert.equal(countryHeading.children[0].tagName, 'strong');
        assert.equal(countryHeading.children[0].textContent, 'Switzerland');
        assert.equal(countryHeading.children.some((child) => child.tagName === 'button'), false);
        assert.deepEqual(searched, ['2001:db8::9']);
    } finally {
        restoreDocument();
    }
});

test('dashboard server rankings search original machine IDs with safe accessible actions', () => {
    const searched = [];
    const {page, elements, restoreDocument} = createDashboard(() => {
    }, (machine) => searched.push(machine));
    try {
        const data = dashboardData([]);
        data.topServers = [
            {key: 'edge-node_2-', label: '<script>edge display</script>', count: 4},
            {label: 'Missing machine ID', count: 1}
        ];
        page.render(data);
        const list = elements.get('#top-servers');
        assert.equal(list.children.length, 2);
        const button = searchButton(list.children[0]);
        assert.equal(button.type, 'button');
        assert.equal(button.className, 'ranking-label dashboard-machine-link');
        assert.equal(button.attributes['aria-label'], 'Search retained events for machine edge-node_2-');
        assert.equal(button.textContent, '<script>edge display</script>');
        assert.equal(searchButton(list.children[1]), undefined);
        button.click();
        assert.deepEqual(searched, ['edge-node_2-']);
        assert.match(list.children[0].children[1].textContent, /57\.1% of retained events/);
    } finally {
        restoreDocument();
    }
});

test('app passes IP and machine search navigation into the dashboard with visible keyboard focus', () => {
    assert.match(app, /new DashboardPage\(dashboardRoot,[\s\S]*?\(ip\) => navigateTo\('ip-search', ip\), \(machine\) => navigateTo\('machine-search', machine\)\)/);
    assert.match(app, /function showIpSearch\(ip\)/);
    assert.match(app, /ipSearchRoot\.hidden = false;[\s\S]*?void ipSearchPage\.search\(typeof ip === 'string' \? ip : ''\)/);
    assert.match(css, /\.dashboard-ip-link:focus-visible, \.dashboard-machine-link:focus-visible \{ outline:/);
});
