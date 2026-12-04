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
const account = document.querySelector('#account');
const logoutButton = document.querySelector('#logout');
const manageButton = document.querySelector('#manage');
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

function activateNavigation(selected) {
    for (const item of [mapNavigation, dashboardNavigation, ipSearchNavigation, machineSearchNavigation]) {
        if (item === selected) item.setAttribute('aria-current', 'page');
        else item.removeAttribute('aria-current');
    }
    accountMenu.setActive(!selected && !adminRoot.hidden);
}

function showLogin(message) {
    loginAttempt++;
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
    status.textContent = message;
    form.elements.username.focus();
}

function showViewer(session) {
    const attempt = ++loginAttempt;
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
    page = new ViewerPage(viewerRoot, status, () => showLogin('Your session ended. Please sign in.'), showError, showIpSearch, showMachineSearch);
    dashboardPage = new DashboardPage(dashboardRoot, () => showLogin('Your session ended. Please sign in.'), showError, showIpSearch, showMachineSearch);
    ipSearchPage = new IpSearchPage(ipSearchRoot, () => showLogin('Your session ended. Please sign in.'));
    machineSearchPage = new MachineSearchPage(machineSearchRoot, () => showLogin('Your session ended. Please sign in.'));
    page.load();
    api.getUsers(controller.signal).then(() => {
        if (attempt !== loginAttempt) return;
        manageButton.hidden = false;
        adminPage = new AdminPage(adminRoot, session.username, () => showLogin('Your session ended. Please sign in.'), showError, showMachineSearch);
    }).catch((error) => {
        if (attempt !== loginAttempt || error.name === 'AbortError') return;
        if (error.status === 401) showLogin('Your session ended. Please sign in.');
        else if (error.status !== 403) showError(error.message ||
            'Intruvia could not load administration access. Check the connection and try again.', 'Administration access unavailable');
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

async function signOut() {
    accountMenu.close({restoreFocus: true});
    logoutButton.disabled = true;
    try {
        await api.logout(controller.signal);
        showLogin('Signed out.');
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
    try {
        showViewer(await api.getSession(controller.signal));
    } catch (error) {
        if (error.name !== 'AbortError') {
            const message = error.status === 401 ? 'Sign in with your viewer account.' :
                error.message || 'Intruvia could not be reached. Check the connection and try again.';
            showLogin(message);
            if (error.status !== 401) showError(message, 'Intruvia could not be reached');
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
    activateNavigation(ipSearchNavigation);
    if (typeof ip === 'string' && ip) void ipSearchPage.search(ip);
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
    if (typeof machine === 'string' && machine) void machineSearchPage.search(machine);
}

form.addEventListener('submit', signIn);
logoutButton.addEventListener('click', signOut);
manageButton.addEventListener('click', showAdministration);
document.querySelector('#back-to-events').addEventListener('click', showEvents);
brandHome.addEventListener('click', showEvents);
mapNavigation.addEventListener('click', showEvents);
dashboardNavigation.addEventListener('click', showDashboard);
ipSearchNavigation.addEventListener('click', () => showIpSearch());
machineSearchNavigation.addEventListener('click', () => showMachineSearch());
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
