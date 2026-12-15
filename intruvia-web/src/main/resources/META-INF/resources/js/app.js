// SPDX-License-Identifier: AGPL-3.0-only
import * as api from './api/viewer.js';
import ViewerPage from './pages/ViewerPage.js';
import DashboardPage from './pages/DashboardPage.js';
import IpSearchPage from './pages/IpSearchPage.js';
import MachineSearchPage from './pages/MachineSearchPage.js';
import AdminPage from './pages/AdminPage.js';
import ErrorDialog from './components/ErrorDialog.js';
import AccountMenu from './components/AccountMenu.js';

const status = document.querySelector('#status');
const loginPanel = document.querySelector('#login');
const form = loginPanel.querySelector('form');
const ssoPanel = document.querySelector('#sso');
const ssoStart = document.querySelector('#sso-start');
const localSignInButton = document.querySelector('#local-sign-in');
const account = document.querySelector('#account');
const logoutButton = document.querySelector('#logout');
const manageButton = document.querySelector('#manage');
const aboutButton = document.querySelector('#about');
const aboutDialog = document.querySelector('#about-dialog');
const aboutCloseButton = document.querySelector('#about-close');
const accountTrigger = document.querySelector('#account-trigger');
const accountMenu = new AccountMenu(document.querySelector('#account-actions'), manageButton);
const adminRoot = document.querySelector('#admin');
const viewerRoot = document.querySelector('#viewer');
const dashboardRoot = document.querySelector('#dashboard');
const ipSearchRoot = document.querySelector('#ip-search');
const machineSearchRoot = document.querySelector('#machine-search');
const brandHome = document.querySelector('#brand-home');
const mapNavigation = document.querySelector('#nav-map');
const dashboardNavigation = document.querySelector('#nav-dashboard');
const ipSearchNavigation = document.querySelector('#nav-ip-search');
const machineSearchNavigation = document.querySelector('#nav-machine-search');
const controller = new AbortController();
const errorDialog = new ErrorDialog(document.body);
const showError = (message, title) => errorDialog.show(message, title);
let page = null;
let dashboardPage = null;
let ipSearchPage = null;
let machineSearchPage = null;
let adminPage = null;
let loginAttempt = 0;
let sessionReady = false;
let authenticated = false;
let adminAccessResolved = false;
let pendingNavigationState = null;
let signInMethods = null;
let localSignInRequested = false;
const SSO_ERRORS = {
    denied: 'Single sign-on was refused. Your account may have no access to Intruvia; ask your administrator.',
    expired: 'The single sign-on attempt expired or was interrupted. Try again.',
    unavailable: 'The identity provider could not be reached. Try again later.'
};

function readBuildVersion(name) {
    const version = document.querySelector(`meta[name="${name}"]`)?.content?.trim();
    return version && !version.includes('@') && !version.includes('${') ? version : 'Development build';
}

document.querySelector('#about-app-version').textContent = readBuildVersion('intruvia-version');
document.querySelector('#about-strolch-version').textContent = readBuildVersion('strolch-version');

function closeAboutDialog({restoreFocus = true} = {}) {
    if (!aboutDialog.open) return;
    aboutDialog.returnValue = restoreFocus ? 'restore-focus' : 'no-focus';
    aboutDialog.close();
}

const NAVIGATION_KEY = 'intruvia';
const SEARCH_VIEWS = new Set(['ip-search', 'machine-search']);
const NAVIGATION_VIEWS = new Set(['login', 'map', 'dashboard', 'ip-search', 'machine-search', 'admin']);

function activateNavigation(selected) {
    for (const item of [mapNavigation, dashboardNavigation, ipSearchNavigation, machineSearchNavigation]) {
        if (item === selected) item.setAttribute('aria-current', 'page');
        else item.removeAttribute('aria-current');
    }
    accountMenu.setActive(!selected && !adminRoot.hidden);
}

function readNavigationState(state = window.history.state) {
    const navigation = state?.[NAVIGATION_KEY];
    if (!navigation || navigation.version !== 1 || !NAVIGATION_VIEWS.has(navigation.view)) return null;
    if (SEARCH_VIEWS.has(navigation.view) && typeof navigation.searchTerm !== 'string') return null;
    if (!SEARCH_VIEWS.has(navigation.view) && navigation.searchTerm !== undefined) return null;
    return navigation;
}

function sameNavigationState(first, second) {
    return first?.view === second.view &&
        (SEARCH_VIEWS.has(second.view) ? first.searchTerm === second.searchTerm : true);
}

function writeNavigationState(view, searchTerm = '', replace = false) {
    const current = readNavigationState();
    const next = {version: 1, view};
    if (SEARCH_VIEWS.has(view)) next.searchTerm = searchTerm;
    if (!replace && sameNavigationState(current, next)) return current;

    const nextHistoryState = {[NAVIGATION_KEY]: next};
    if (replace) window.history.replaceState(nextHistoryState, '');
    else window.history.pushState(nextHistoryState, '');
    return next;
}

function renderNavigationState(navigation) {
    if (!authenticated) return;
    switch (navigation.view) {
        case 'map':
            showEvents();
            break;
        case 'dashboard':
            showDashboard();
            break;
        case 'ip-search':
            showIpSearch(navigation.searchTerm);
            break;
        case 'machine-search':
            showMachineSearch(navigation.searchTerm);
            break;
        case 'admin':
            if (!adminAccessResolved) return;
            if (adminPage) showAdministration();
            else {
                writeNavigationState('map', '', true);
                showEvents();
            }
            break;
    }
}

function navigateTo(view, searchTerm = '', render = true) {
    if (!authenticated || view === 'admin' && (!adminAccessResolved || !adminPage)) return;
    const navigation = writeNavigationState(view, searchTerm);
    if (render) renderNavigationState(navigation);
}

function restoreNavigation(event) {
    if (!sessionReady) {
        pendingNavigationState = event.state;
        return;
    }
    if (!authenticated) {
        showLogin('Please sign in to continue.');
        return;
    }

    const navigation = readNavigationState(event.state);
    if (!navigation || navigation.view === 'login') {
        const fallback = writeNavigationState('map', '', true);
        renderNavigationState(fallback);
        return;
    }
    renderNavigationState(navigation);
}

function showUnauthorizedAdminFallback() {
    const navigation = readNavigationState();
    if (navigation?.view !== 'admin') return;
    const fallback = writeNavigationState('map', '', true);
    renderNavigationState(fallback);
}

function showLogin(message) {
    loginAttempt++;
    sessionReady = true;
    authenticated = false;
    adminAccessResolved = false;
    pendingNavigationState = null;
    closeAboutDialog({restoreFocus: false});
    accountMenu.close();
    page?.destroy();
    page = null;
    dashboardPage?.destroy();
    dashboardPage = null;
    ipSearchPage?.destroy();
    ipSearchPage = null;
    machineSearchPage?.destroy();
    machineSearchPage = null;
    adminPage?.destroy();
    adminPage = null;
    adminRoot.hidden = true;
    viewerRoot.hidden = true;
    dashboardRoot.hidden = true;
    ipSearchRoot.hidden = true;
    machineSearchRoot.hidden = true;
    activateNavigation(null);
    manageButton.hidden = true;
    account.hidden = true;
    loginPanel.hidden = false;
    renderSignInMethods();
    status.textContent = message;
    if (form.hidden) ssoStart.focus();
    else form.elements.username.focus();
    writeNavigationState('login', '', true);
}

function showViewer(session, restoreHistory = false) {
    const attempt = ++loginAttempt;
    sessionReady = true;
    authenticated = true;
    adminAccessResolved = false;
    closeAboutDialog({restoreFocus: false});
    accountMenu.close();
    page?.destroy();
    dashboardPage?.destroy();
    ipSearchPage?.destroy();
    machineSearchPage?.destroy();
    adminPage?.destroy();
    adminPage = null;
    ipSearchPage = null;
    machineSearchPage = null;
    dashboardRoot.hidden = true;
    ipSearchRoot.hidden = true;
    machineSearchRoot.hidden = true;
    manageButton.hidden = true;
    adminRoot.hidden = true;
    viewerRoot.hidden = false;
    loginPanel.hidden = true;
    account.hidden = false;
    activateNavigation(mapNavigation);
    document.querySelector('#username').textContent = session.username;
    page = new ViewerPage(viewerRoot, status, () => showLogin('Your session ended. Please sign in.'), showError,
        (ip) => navigateTo('ip-search', ip), (machine) => navigateTo('machine-search', machine));
    dashboardPage = new DashboardPage(dashboardRoot, () => showLogin('Your session ended. Please sign in.'), showError,
        (ip) => navigateTo('ip-search', ip), (machine) => navigateTo('machine-search', machine));
    ipSearchPage = new IpSearchPage(ipSearchRoot, () => showLogin('Your session ended. Please sign in.'), {
        onSearchSubmitted: (searchTerm) => navigateTo('ip-search', searchTerm, false),
        isAdministrator: () => adminPage !== null
    });
    machineSearchPage = new MachineSearchPage(machineSearchRoot, () => showLogin('Your session ended. Please sign in.'),
        (searchTerm) => navigateTo('machine-search', searchTerm, false),
        (ip) => navigateTo('ip-search', ip));
    page.load();
    const savedState = readNavigationState(pendingNavigationState ?? window.history.state);
    pendingNavigationState = null;
    const initialNavigation = restoreHistory && savedState && savedState.view !== 'login' ? savedState :
        writeNavigationState('map', '', true);
    if (initialNavigation.view === 'admin') showEvents();
    else renderNavigationState(initialNavigation);
    api.getUsers(controller.signal).then(() => {
        if (attempt !== loginAttempt) return;
        adminAccessResolved = true;
        manageButton.hidden = false;
        adminPage = new AdminPage(adminRoot, session.username, () => showLogin('Your session ended. Please sign in.'),
            showError, (machine) => navigateTo('machine-search', machine));
        ipSearchPage?.refreshIpManagement?.();
        const currentNavigation = readNavigationState();
        if (currentNavigation?.view === 'admin') renderNavigationState(currentNavigation);
    }).catch((error) => {
        if (attempt !== loginAttempt || error.name === 'AbortError') return;
        if (error.status === 401) showLogin('Your session ended. Please sign in.');
        else {
            adminAccessResolved = true;
            showUnauthorizedAdminFallback();
            if (error.status !== 403) showError(error.message ||
                'Intruvia could not load administration access. Check the connection and try again.', 'Administration access unavailable');
        }
    });
}

async function signIn(event) {
    event.preventDefault();
    const button = form.querySelector('button');
    button.disabled = true;
    try {
        const session = await api.login(form.elements.username.value, form.elements.password.value, controller.signal);
        form.elements.password.value = '';
        showViewer(session);
    } catch (error) {
        if (error.name !== 'AbortError') {
            const message = error.status === 401 ? 'Sign-in failed. Check your username and password.' :
                error.message || 'Intruvia could not sign you in. Check the connection and try again.';
            status.textContent = message;
            showError(message, 'Sign-in failed');
        }
    } finally {
        button.disabled = false;
    }
}

function renderSignInMethods() {
    const oidc = signInMethods?.oidc === true;
    ssoPanel.hidden = !oidc;
    if (oidc) ssoStart.textContent = `Sign in with ${signInMethods.label}`;
    // Without local sign-in the password form is break-glass access for administrators, shown on request.
    const passwordHidden = oidc && signInMethods.localLogin === false && !localSignInRequested;
    form.hidden = passwordHidden;
    localSignInButton.hidden = !passwordHidden;
}

async function loadSignInMethods() {
    try {
        signInMethods = await api.getSignInMethods(controller.signal);
    } catch {
        // 404: single sign-on is not configured; any other failure falls back to password sign-in.
        signInMethods = null;
    }
    if (!authenticated) renderSignInMethods();
}

function takeSsoError() {
    const query = new URLSearchParams(window.location.search ?? '');
    const reason = query.get('sso_error');
    if (reason === null) return null;
    query.delete('sso_error');
    const rest = query.toString();
    window.history.replaceState(window.history.state, '',
        `${window.location.pathname}${rest ? `?${rest}` : ''}${window.location.hash}`);
    return SSO_ERRORS[reason] ?? SSO_ERRORS.expired;
}

function providerLogoutUrl(result) {
    try {
        const url = new URL(result?.logoutUrl);
        return url.protocol === 'https:' || url.protocol === 'http:' ? url.href : null;
    } catch {
        return null;
    }
}

async function signOut() {
    accountMenu.close({restoreFocus: true});
    logoutButton.disabled = true;
    try {
        const result = await api.logout(controller.signal);
        showLogin('Signed out.');
        // A single sign-on session also ends at the identity provider, which then returns to Intruvia.
        const logoutUrl = providerLogoutUrl(result);
        if (logoutUrl) window.location.assign(logoutUrl);
    } catch (error) {
        if (error.status === 401) showLogin('Your session ended. Please sign in.');
        else if (error.name !== 'AbortError') {
            const message = error.message || 'Your session may still be active. Check the connection and try again.';
            status.textContent = `Sign-out failed. ${message}`;
            showError(message, 'Sign-out failed');
        }
    } finally {
        logoutButton.disabled = false;
    }
}

async function start() {
    const ssoError = takeSsoError();
    const methods = loadSignInMethods();
    try {
        showViewer(await api.getSession(controller.signal), true);
    } catch (error) {
        if (error.name !== 'AbortError') {
            await methods;
            const message = error.status === 401 ? ssoError ?? 'Sign in with your viewer account.' :
                error.message || 'Intruvia could not be reached. Check the connection and try again.';
            showLogin(message);
            if (error.status !== 401) showError(message, 'Intruvia could not be reached');
            else if (ssoError) showError(ssoError, 'Single sign-on failed');
        }
    }
}

function showAdministration() {
    if (!adminPage) return;
    accountMenu.close({restoreFocus: true});
    viewerRoot.hidden = true;
    dashboardRoot.hidden = true;
    adminRoot.hidden = false;
    activateNavigation(null);
    ipSearchRoot.hidden = true;
    machineSearchRoot.hidden = true;
    adminPage.load();
}

function showEvents(event) {
    event?.preventDefault();
    if (!page) return;
    accountMenu.close();
    adminPage?.hideSecret();
    adminRoot.hidden = true;
    dashboardRoot.hidden = true;
    viewerRoot.hidden = false;
    activateNavigation(mapNavigation);
    ipSearchRoot.hidden = true;
    machineSearchRoot.hidden = true;
    page.refreshMapLayout();
}

function showDashboard() {
    if (!dashboardPage) return;
    accountMenu.close();
    adminPage?.hideSecret();
    adminRoot.hidden = true;
    viewerRoot.hidden = true;
    dashboardRoot.hidden = false;
    ipSearchRoot.hidden = true;
    machineSearchRoot.hidden = true;
    activateNavigation(dashboardNavigation);
    dashboardPage.load({reportError: true});
}

function showIpSearch(ip) {
    if (!ipSearchPage) return;
    accountMenu.close();
    adminPage?.hideSecret();
    adminRoot.hidden = true;
    viewerRoot.hidden = true;
    dashboardRoot.hidden = true;
    ipSearchRoot.hidden = false;
    machineSearchRoot.hidden = true;
    activateNavigation(ipSearchNavigation);
    void ipSearchPage.search(typeof ip === 'string' ? ip : '');
}

function showMachineSearch(machine) {
    if (!machineSearchPage) return;
    accountMenu.close();
    adminPage?.hideSecret();
    adminRoot.hidden = true;
    viewerRoot.hidden = true;
    dashboardRoot.hidden = true;
    ipSearchRoot.hidden = true;
    machineSearchRoot.hidden = false;
    activateNavigation(machineSearchNavigation);
    void machineSearchPage.search(typeof machine === 'string' ? machine : '');
}

form.addEventListener('submit', signIn);
logoutButton.addEventListener('click', signOut);
localSignInButton.addEventListener('click', () => {
    localSignInRequested = true;
    renderSignInMethods();
    form.elements.username.focus();
});
aboutButton.addEventListener('click', () => {
    accountMenu.close();
    aboutDialog.returnValue = 'restore-focus';
    aboutDialog.showModal();
    aboutCloseButton.focus();
});
aboutCloseButton.addEventListener('click', () => closeAboutDialog());
aboutDialog.addEventListener('cancel', (event) => {
    event.preventDefault();
    closeAboutDialog();
});
aboutDialog.addEventListener('click', (event) => {
    if (event.target === aboutDialog) closeAboutDialog();
});
aboutDialog.addEventListener('close', () => {
    if (aboutDialog.returnValue === 'restore-focus' && !account.hidden) accountTrigger.focus();
});
manageButton.addEventListener('click', () => navigateTo('admin'));
document.querySelector('#back-to-events').addEventListener('click', () => navigateTo('map'));
brandHome.addEventListener('click', (event) => {
    event.preventDefault();
    navigateTo('map');
});
mapNavigation.addEventListener('click', () => navigateTo('map'));
dashboardNavigation.addEventListener('click', () => navigateTo('dashboard'));
ipSearchNavigation.addEventListener('click', () => navigateTo('ip-search'));
machineSearchNavigation.addEventListener('click', () => navigateTo('machine-search'));
window.addEventListener('popstate', restoreNavigation);
window.addEventListener('pagehide', () => {
    controller.abort();
    accountMenu.destroy();
    page?.destroy();
    dashboardPage?.destroy();
    ipSearchPage?.destroy();
    machineSearchPage?.destroy();
    adminPage?.destroy();
    errorDialog.destroy();
});
window.addEventListener('pageshow', (event) => {
    if (event.persisted) window.location.reload();
});
start();
