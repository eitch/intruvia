// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import {test} from 'node:test';

const app = readFileSync(new URL('../main/resources/META-INF/resources/js/app.js', import.meta.url), 'utf8')
    .replace(/^import .*;\n/gm, '');

class FakeElement {
    constructor(id) {
        this.id = id;
        this.hidden = false;
        this.disabled = false;
        this.value = '';
        this.textContent = '';
        this.attributes = {};
        this.listeners = new Map();
        this.focused = false;
        this.open = false;
    }

    addEventListener(type, listener) {
        this.listeners.set(type, listener);
    }

    setAttribute(name, value) {
        this.attributes[name] = value;
    }

    removeAttribute(name) {
        delete this.attributes[name];
    }

    focus() {
        this.focused = true;
    }

    click() {
        return this.dispatch('click');
    }

    dispatch(type, event = {}) {
        let defaultPrevented = false;
        this.listeners.get(type)?.({target: this, preventDefault() {
            defaultPrevented = true;
        }, ...event});
        return defaultPrevented;
    }

    showModal() {
        this.open = true;
    }

    close() {
        this.open = false;
        this.dispatch('close');
    }
}

class FakeHistory {
    constructor() {
        this.entries = [{state: {oneTimeSecret: 'unrelated-entry-state'}, url: '/app'}];
        this.index = 0;
    }

    get state() {
        return this.entries[this.index].state;
    }

    pushState(state, _title, url) {
        this.entries.splice(this.index + 1);
        this.entries.push({state, url: url ?? this.entries[this.index].url});
        this.index++;
    }

    replaceState(state, _title, url) {
        this.entries[this.index] = {state, url: url ?? this.entries[this.index].url};
    }

    back() {
        if (this.index === 0) return;
        this.index--;
        this.onPopState?.(this.state);
    }

    forward() {
        if (this.index >= this.entries.length - 1) return;
        this.index++;
        this.onPopState?.(this.state);
    }
}

function createApp({getUsers = () => Promise.resolve(), getSession = () => Promise.resolve({username: 'viewer'})} = {}) {
    const ids = [
        'status', 'login', 'account', 'logout', 'manage', 'admin', 'viewer', 'dashboard', 'ip-search',
        'machine-search', 'brand-home', 'nav-map', 'nav-dashboard', 'nav-ip-search', 'nav-machine-search',
        'account-actions', 'back-to-events', 'username', 'about', 'about-dialog', 'about-close', 'account-trigger',
        'about-app-version', 'about-strolch-version', 'meta[name="intruvia-version"]',
        'meta[name="strolch-version"]'
    ];
    const elements = new Map(ids.map((id) => [`#${id}`, new FakeElement(id)]));
    elements.get('#meta[name="intruvia-version"]').content = '@project.version@';
    elements.get('#meta[name="strolch-version"]').content = '@strolch.version@';
    elements.set('meta[name="intruvia-version"]', elements.get('#meta[name="intruvia-version"]'));
    elements.set('meta[name="strolch-version"]', elements.get('#meta[name="strolch-version"]'));
    for (const id of ['account', 'admin', 'viewer', 'dashboard', 'ip-search', 'machine-search'])
        elements.get(`#${id}`).hidden = true;
    const form = new FakeElement('login-form');
    form.elements = {username: Object.assign(new FakeElement('username-field'), {value: 'viewer'}),
        password: new FakeElement('password-field')};
    form.querySelector = () => new FakeElement('submit');
    elements.get('#login').querySelector = () => form;
    const document = {
        body: new FakeElement('body'),
        querySelector: (selector) => elements.get(selector)
    };
    const history = new FakeHistory();
    const windowListeners = new Map();
    const window = {
        history,
        location: {reload() {
        }},
        addEventListener(type, listener) {
            windowListeners.set(type, listener);
            if (type === 'popstate') history.onPopState = (state) => listener({state});
        }
    };
    const instances = {ipSearch: [], machineSearch: [], viewer: [], admin: []};
    const api = {
        getSession,
        getUsers,
        login: () => Promise.resolve({username: 'viewer'}),
        logout: () => Promise.resolve()
    };

    class FakeViewerPage {
        constructor(root, _status, onSessionEnded) {
            this.destroyed = false;
            this.loadCount = 0;
            this.layoutRefreshCount = 0;
            if (root === elements.get('#viewer')) {
                this.sessionEnded = onSessionEnded;
                instances.viewer.push(this);
            }
        }

        load() {
            this.loadCount++;
        }

        refreshMapLayout() {
            this.layoutRefreshCount++;
        }

        destroy() {
            this.destroyed = true;
        }
    }

    class FakeDashboardPage extends FakeViewerPage {
    }

    class FakeSearchPage extends FakeViewerPage {
        constructor(_root, _sessionEnded, onSearchSubmitted = () => {
        }) {
            super();
            this.onSearchSubmitted = onSearchSubmitted;
            this.searches = [];
        }

        search(term) {
            this.searches.push(term);
        }

        submit(term) {
            this.onSearchSubmitted(term);
            this.search(term);
        }
    }

    class FakeAdminPage extends FakeViewerPage {
        constructor(...args) {
            super();
            this.username = args[1];
            this.tokenManagementAvailable = args[5];
            instances.admin.push(this);
        }

        hideSecret() {
        }
    }

    class FakeErrorDialog {
        constructor() {
        }

        show() {
        }

        destroy() {
        }
    }

    class FakeAccountMenu {
        close() {
        }

        setActive() {
        }

        destroy() {
        }
    }

    class IpSearchPage extends FakeSearchPage {
        constructor(root, onSessionEnded, {onSearchSubmitted} = {}) {
            super(root, onSessionEnded, onSearchSubmitted);
            instances.ipSearch.push(this);
        }
    }

    class MachineSearchPage extends FakeSearchPage {
        constructor(root, onSessionEnded, onSearchSubmitted, onIpSelected) {
            super(root, onSessionEnded, onSearchSubmitted);
            this.onIpSelected = onIpSelected;
            this.selectIp = (ip) => this.onIpSelected?.(ip);
            instances.machineSearch.push(this);
        }
    }

    runInNewContext(app, {
        document, window, api,
        ViewerPage: FakeViewerPage,
        DashboardPage: FakeDashboardPage,
        IpSearchPage,
        MachineSearchPage,
        AdminPage: FakeAdminPage,
        ErrorDialog: FakeErrorDialog,
        AccountMenu: FakeAccountMenu,
        AbortController,
        showError() {
        }
    });
    return {elements, history, instances, windowListeners};
}

test('external display name is shown while the internal username remains available to administration', async () => {
    const externalUsername = 'oidc-abcdef0123456789abcdef012345';
    const {elements, instances} = createApp({getSession: () => Promise.resolve({
        username: externalUsername,
        displayName: 'Robert von Burg'
    })});
    await settle();

    assert.equal(elements.get('#username').textContent, 'Robert von Burg');
    assert.equal(instances.admin[0].username, externalUsername);
});

test('local session without a display name continues to show its username', async () => {
    const {elements} = createApp({getSession: () => Promise.resolve({username: 'local-viewer'})});
    await settle();

    assert.equal(elements.get('#username').textContent, 'local-viewer');
});

async function settle() {
    for (let index = 0; index < 5; index++)
        await new Promise((resolve) => setImmediate(resolve));
}

function viewState(history) {
    return history.state?.intruvia ?? null;
}

test('Back and Forward restore views and distinct IP and machine searches without changing the URL', async () => {
    const {elements, history, instances} = createApp();
    await settle();

    assert.equal(viewState(history)?.view, 'map');
    assert.deepEqual(Object.keys(history.state), ['intruvia']);
    assert.equal(history.state.oneTimeSecret, undefined);
    elements.get('#nav-dashboard').click();
    elements.get('#nav-ip-search').click();
    instances.ipSearch[0].submit('198.51.100.8');
    instances.ipSearch[0].submit('203.0.113.9');
    elements.get('#nav-machine-search').click();
    instances.machineSearch[0].submit('edge-one');

    assert.equal(viewState(history)?.view, 'machine-search');
    assert.equal(viewState(history)?.searchTerm, 'edge-one');
    assert.equal(history.entries.every((entry) => entry.url === '/app'), true);
    assert.equal(history.entries.some((entry) => entry.url.includes('198.51.100.8') ||
        entry.url.includes('edge-one')), false);

    history.back();
    assert.deepEqual(instances.machineSearch[0].searches.slice(-1), ['']);
    history.back();
    assert.deepEqual(instances.ipSearch[0].searches.slice(-1), ['203.0.113.9']);
    history.back();
    assert.deepEqual(instances.ipSearch[0].searches.slice(-1), ['198.51.100.8']);
    history.forward();
    assert.deepEqual(instances.ipSearch[0].searches.slice(-1), ['203.0.113.9']);
    history.forward();
    assert.deepEqual(instances.machineSearch[0].searches.slice(-1), ['']);
    history.forward();
    assert.deepEqual(instances.machineSearch[0].searches.slice(-1), ['edge-one']);
});

test('machine-result IP navigation restores machine search and IP search with Back and Forward', async () => {
    const {elements, history, instances} = createApp();
    await settle();

    elements.get('#nav-machine-search').click();
    instances.machineSearch[0].selectIp('2001:db8::8');
    assert.equal(viewState(history)?.view, 'ip-search');
    assert.equal(viewState(history)?.searchTerm, '2001:db8::8');
    assert.deepEqual(instances.ipSearch[0].searches.slice(-1), ['2001:db8::8']);

    history.back();
    assert.equal(viewState(history)?.view, 'machine-search');
    assert.deepEqual(instances.machineSearch[0].searches.slice(-1), ['']);
    history.forward();
    assert.equal(viewState(history)?.view, 'ip-search');
    assert.deepEqual(instances.ipSearch[0].searches.slice(-1), ['2001:db8::8']);
});

test('IP and machine search tables are mutually exclusive', async () => {
    const {elements} = createApp();
    await settle();

    elements.get('#nav-machine-search').click();
    assert.equal(elements.get('#machine-search').hidden, false);
    assert.equal(elements.get('#ip-search').hidden, true);

    elements.get('#nav-ip-search').click();
    assert.equal(elements.get('#ip-search').hidden, false);
    assert.equal(elements.get('#machine-search').hidden, true);
});

test('map navigation and history refresh layout without reloading the viewer', async () => {
    const {elements, history, instances} = createApp();
    await settle();

    const viewer = instances.viewer[0];
    assert.equal(viewer.layoutRefreshCount, 1);
    assert.equal(viewer.loadCount, 1);

    elements.get('#nav-dashboard').click();
    history.back();
    assert.equal(viewer.layoutRefreshCount, 2);

    elements.get('#nav-dashboard').click();
    elements.get('#nav-map').click();
    assert.equal(viewer.layoutRefreshCount, 3);
    assert.equal(viewer.loadCount, 1);
});

test('denied administrator history fallback refreshes the map layout', async () => {
    const denied = Object.assign(new Error('Forbidden'), {status: 403});
    const {history, instances} = createApp({getUsers: () => Promise.reject(denied)});
    await settle();

    const viewer = instances.viewer[0];
    history.replaceState({intruvia: {version: 1, id: 'denied-admin', view: 'admin'}}, '');
    history.onPopState?.(history.state);

    assert.equal(viewState(history)?.view, 'map');
    assert.equal(viewer.layoutRefreshCount, 2);
});

test('duplicate view and empty-search states do not add redundant history entries', async () => {
    const {elements, history, instances} = createApp();
    await settle();

    elements.get('#nav-dashboard').click();
    const dashboardLength = history.entries.length;
    elements.get('#nav-dashboard').click();
    assert.equal(history.entries.length, dashboardLength);

    elements.get('#nav-ip-search').click();
    instances.ipSearch[0].submit('');
    const emptySearchLength = history.entries.length;
    instances.ipSearch[0].submit('');
    assert.equal(history.entries.length, emptySearchLength);
    assert.equal(viewState(history)?.searchTerm, '');
});

test('brand home records the map view without following its hash link', async () => {
    const {elements, history} = createApp();
    await settle();

    elements.get('#nav-dashboard').click();
    assert.equal(elements.get('#brand-home').click(), true);
    assert.equal(viewState(history)?.view, 'map');
    assert.equal(history.entries.length, 3);
    assert.equal(history.entries.every((entry) => entry.url === '/app'), true);
});

test('admin history waits for authorization and restores only after the check succeeds', async () => {
    let resolveUsers;
    const {elements, history, instances} = createApp({getUsers: () => new Promise((resolve) => {
        resolveUsers = resolve;
    })});
    await settle();

    history.replaceState({intruvia: {version: 1, id: 'pending-admin', view: 'admin'}}, '');
    history.onPopState?.(history.state);
    assert.equal(elements.get('#admin').hidden, true);
    assert.equal(elements.get('#viewer').hidden, false);

    resolveUsers({users: [], tokenManagementAvailable: false});
    await settle();
    assert.equal(elements.get('#admin').hidden, false);
    assert.equal(viewState(history)?.view, 'admin');
    assert.equal(instances.admin[0].tokenManagementAvailable, false);

    elements.get('#nav-dashboard').click();
    elements.get('#manage').click();
    assert.equal(viewState(history)?.view, 'admin');
    history.back();
    assert.equal(elements.get('#dashboard').hidden, false);
    assert.equal(elements.get('#admin').hidden, true);
    history.forward();
    assert.equal(elements.get('#admin').hidden, false);
});

test('admin capability from the authorization response reaches the page', async () => {
    const {instances} = createApp({getUsers: () => Promise.resolve({users: [], tokenManagementAvailable: true})});
    await settle();

    assert.equal(instances.admin[0].tokenManagementAvailable, true);
});

test('popstate during session validation waits for login and then for admin authorization', async () => {
    let resolveSession;
    const {elements, history} = createApp({getSession: () => new Promise((resolve) => {
        resolveSession = resolve;
    })});

    history.replaceState({intruvia: {version: 1, id: 'session-pending-admin', view: 'admin'}}, '');
    history.onPopState?.(history.state);
    assert.equal(elements.get('#admin').hidden, true);
    assert.equal(elements.get('#viewer').hidden, true);

    resolveSession({username: 'viewer'});
    await settle();
    assert.equal(elements.get('#admin').hidden, false);
    assert.equal(viewState(history)?.view, 'admin');
});

test('denied admin history falls back safely, and logout cannot restore a previous viewer view', async () => {
    const denied = Object.assign(new Error('Forbidden'), {status: 403});
    const {elements, history} = createApp({getUsers: () => Promise.reject(denied)});
    await settle();

    history.replaceState({intruvia: {version: 1, id: 'denied-admin', view: 'admin'}}, '');
    history.onPopState?.(history.state);
    await settle();
    assert.equal(elements.get('#admin').hidden, true);
    assert.equal(viewState(history)?.view, 'map');

    elements.get('#nav-dashboard').click();
    elements.get('#logout').click();
    await settle();
    assert.equal(elements.get('#login').hidden, false);
    history.back();
    assert.equal(elements.get('#login').hidden, false);
    assert.equal(elements.get('#viewer').hidden, true);
    assert.equal(viewState(history)?.view, 'login');
});

test('About is available to viewers and administrators without changing navigation history', async () => {
    const forbidden = Object.assign(new Error('Forbidden'), {status: 403});
    for (const [getUsers, administrator] of [
        [() => Promise.reject(forbidden), false],
        [() => Promise.resolve([]), true]
    ]) {
        const {elements, history} = createApp({getUsers});
        await settle();
        assert.equal(elements.get('#account').hidden, false);
        assert.equal(elements.get('#about').hidden, false);
        assert.equal(elements.get('#manage').hidden, !administrator);
        assert.equal(elements.get('#about-app-version').textContent, 'Development build');
        assert.equal(elements.get('#about-strolch-version').textContent, 'Development build');

        const entryCount = history.entries.length;
        const navigationState = history.state;
        elements.get('#about').click();
        assert.equal(elements.get('#about-dialog').open, true);
        assert.equal(elements.get('#about-close').focused, true);
        assert.equal(history.entries.length, entryCount);
        assert.equal(history.state, navigationState);

        assert.equal(elements.get('#about-dialog').dispatch('cancel'), true);
        assert.equal(elements.get('#about-dialog').open, false);
        assert.equal(elements.get('#account-trigger').focused, true);
        assert.equal(history.entries.length, entryCount);
    }
});

test('About closes through its button and backdrop and restores focus to the account trigger', async () => {
    const {elements} = createApp();
    await settle();

    elements.get('#about').click();
    elements.get('#about-close').click();
    assert.equal(elements.get('#about-dialog').open, false);
    assert.equal(elements.get('#account-trigger').focused, true);

    elements.get('#account-trigger').focused = false;
    elements.get('#about').click();
    elements.get('#about-dialog').click();
    assert.equal(elements.get('#about-dialog').open, false);
    assert.equal(elements.get('#account-trigger').focused, true);
});

test('About closes on logout and session expiry without restoring focus to the hidden account', async () => {
    for (const loseSession of [
        ({elements}) => elements.get('#logout').click(),
        ({instances}) => instances.viewer[0].sessionEnded()
    ]) {
        const {elements, instances} = createApp();
        await settle();
        elements.get('#about').click();
        elements.get('#account-trigger').focused = false;

        loseSession({elements, instances});
        await settle();

        assert.equal(elements.get('#about-dialog').open, false);
        assert.equal(elements.get('#account').hidden, true);
        assert.equal(elements.get('#login').hidden, false);
        assert.equal(elements.get('#account-trigger').focused, false);
    }
});