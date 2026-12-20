// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import ConfirmDialog from '../components/ConfirmDialog.js';
import {firewallFeedUrls, renderFirewallFeedTokens} from './admin/FirewallFeed.js';
import GeoIpPanel from './admin/GeoIpPanel.js';
import MachineDialog from './admin/MachineDialog.js';
import MachineSetup from './admin/MachineSetup.js';
import {renderMachineTable} from './admin/MachineTable.js';
import UserDialog from './admin/UserDialog.js';
import {renderUserTable} from './admin/UserTable.js';
import {renderAllowlistedIps} from './admin/AllowlistedIps.js';

export default class AdminPage {
    constructor(root, username, sessionEnded, showError = () => {
    }, showMachineSearch = () => {
    }, tokenManagementAvailable = false) {
        this.root = root;
        this.username = username;
        this.sessionEnded = sessionEnded;
        this.showError = showError;
        this.showMachineSearch = showMachineSearch;
        this.controller = new AbortController();
        this.status = root.querySelector('#admin-status');
        this.users = root.querySelector('#admin-users');
        this.externalIdentities = root.querySelector('#admin-external-identities');
        this.externalIdentitiesStatus = root.querySelector('#external-identities-status');
        this.externalIdentitiesCount = root.querySelector('#external-identities-count');
        this.externalIdentityDialog = root.querySelector('#external-identity-dialog');
        this.externalIdentityDescription = root.querySelector('#external-identity-description');
        this.externalIdentityForm = root.querySelector('#external-identity-form');
        this.externalIdentityDialogStatus = root.querySelector('#external-identity-dialog-status');
        this.externalIdentitySubmit = root.querySelector('#external-identity-submit');
        this.activeExternalIdentity = null;
        this.machines = root.querySelector('#admin-machines');
        this.userCount = root.querySelector('#users-count');
        this.machineCount = root.querySelector('#machines-count');
        this.secret = root.querySelector('#issued-secret');
        this.secretValue = root.querySelector('#issued-token');
        this.issuedSetup = root.querySelector('#issued-setup');
        this.createUserDialog = root.querySelector('#create-user-dialog');
        this.createMachineDialog = root.querySelector('#create-machine-dialog');
        this.detailDialog = root.querySelector('#admin-detail-dialog');
        this.confirmDialog = new ConfirmDialog(root);
        this.usersTab = root.querySelector('#users-tab');
        this.machinesTab = root.querySelector('#machines-tab');
        this.machinesPanel = root.querySelector('#machines-panel');
        this.geoIpTab = root.querySelector('#geoip-tab');
        this.firewallFeedsTab = root.querySelector('#firewall-feeds-tab');
        this.firewallFeedsPanel = root.querySelector('#firewall-feeds-panel');
        this.allowlistTab = root.querySelector('#allowlist-tab');
        this.allowlistStatus = root.querySelector('#allowlist-status');
        this.allowlistedIps = root.querySelector('#allowlisted-ips');
        this.allowlistAddButton = root.querySelector('#add-allowlist-entry');
        this.allowlistEntryForm = root.querySelector('#allowlist-entry-form');
        this.allowlistEntryTitle = root.querySelector('#allowlist-entry-title');
        this.allowlistEntryStatus = root.querySelector('#allowlist-entry-status');
        this.allowlistIpInput = root.querySelector('#allowlist-entry-ip');
        this.allowlistCommentInput = root.querySelector('#allowlist-entry-comment');
        this.allowlistEntrySubmit = root.querySelector('#allowlist-entry-submit');
        this.allowlistOriginalIp = null;
        this.allowlistEntryTrigger = null;
        this.firewallFeedPanel = root.querySelector('#firewall-feeds-panel');
        this.firewallFeedStatus = root.querySelector('#firewall-feed-status');
        this.firewallFeedForm = root.querySelector('#firewall-feed-form');
        this.firewallFeedTokens = root.querySelector('#firewall-feed-tokens');
        this.firewallFeedIssued = root.querySelector('#firewall-feed-issued');
        this.firewallFeedToken = root.querySelector('#firewall-feed-token');
        this.firewallFeedIpv4Url = root.querySelector('#firewall-feed-ipv4-url');
        this.firewallFeedIpv6Url = root.querySelector('#firewall-feed-ipv6-url');
        this.initializeFirewallFeedUrls();
        this.firewallFeedsLoaded = false;
        this.alertsTab = root.querySelector('#alerts-tab');
        this.alertingForm = root.querySelector('#alerting-form');
        this.alertingStatus = root.querySelector('#alerting-status');
        this.alertingAuthState = root.querySelector('#alerting-auth-state');
        this.alertingEndpointsTable = root.querySelector('#alerting-endpoints');
        this.alertingEndpoints = [];
        this.geoIpRefresh = root.querySelector('#geoip-refresh');
        this.geoIpPanel = new GeoIpPanel(root.querySelector('#geoip-panel'));
        this.geoIpLoaded = false;
        this.geoIpLoading = false;
        this.setTokenManagementAvailable(tokenManagementAvailable);
        this.selectTab(this.usersTab);
        this.userData = [];
        this.machineData = [];
        this.machineSources = new Map();
        this.activeDetail = null;
        this.detailMessage = '';
        this.dialogGeneration = 0;
        for (const tab of this.tabs) {
            tab.addEventListener('click', () => this.selectTab(tab), {signal: this.controller.signal});
            tab.addEventListener('keydown', (event) => this.tabKeydown(event), {signal: this.controller.signal});
        }
        this.geoIpRefresh.addEventListener('click', () => this.loadGeoIp(), {signal: this.controller.signal});
        root.querySelector('#refresh-allowlist').addEventListener('click', () => this.loadAllowlistedIps(),
            {signal: this.controller.signal});
        this.allowlistAddButton.addEventListener('click', () =>
            this.openAllowlistEntry(null, this.allowlistAddButton), {signal: this.controller.signal});
        this.allowlistEntryForm.addEventListener('submit', (event) => this.saveAllowlistEntry(event),
            {signal: this.controller.signal});
        root.querySelector('#allowlist-entry-cancel').addEventListener('click', () => this.cancelAllowlistEntry(),
            {signal: this.controller.signal});
        this.alertingForm.addEventListener('submit', (event) => this.updateAlerting(event),
            {signal: this.controller.signal});
        this.firewallFeedForm.addEventListener('submit', (event) => this.createFirewallFeedToken(event),
            {signal: this.controller.signal});
        root.querySelector('#copy-firewall-feed-ipv4').addEventListener('click', () =>
            this.copyFirewallFeedUrl(this.firewallFeedIpv4Url), {signal: this.controller.signal});
        root.querySelector('#copy-firewall-feed-ipv6').addEventListener('click', () =>
            this.copyFirewallFeedUrl(this.firewallFeedIpv6Url), {signal: this.controller.signal});
        root.querySelector('#copy-firewall-feed-token').addEventListener('click', () =>
            this.copyFirewallFeedToken(), {signal: this.controller.signal});
        root.querySelector('#dismiss-firewall-feed').addEventListener('click', () => this.hideFirewallFeedSecret(),
            {signal: this.controller.signal});
        root.querySelector('#add-alerting-endpoint').addEventListener('click', () => this.openAlertingEditor(),
            {signal: this.controller.signal});
        root.querySelector('#alerting-cancel').addEventListener('click', () => {
            this.alertingForm.reset();
            this.alertingForm.hidden = true;
            this.alertingStatus.textContent = '';
        }, {signal: this.controller.signal});
        root.querySelector('#alerting-test').addEventListener('click', () => this.testAlerting(),
            {signal: this.controller.signal});
        this.alertingForm.elements.clearAuthentication.addEventListener('change', () => {
            if (this.alertingForm.elements.clearAuthentication.checked) {
                this.alertingForm.elements.authenticationHeaderName.value = '';
                this.alertingForm.elements.authenticationHeaderValue.value = '';
            }
        }, {signal: this.controller.signal});
        root.querySelector('#create-user').addEventListener('click', () => this.openCreateDialog(this.createUserDialog),
            {signal: this.controller.signal});
        root.querySelector('#create-machine').addEventListener('click', () => this.openCreateDialog(this.createMachineDialog),
            {signal: this.controller.signal});
        root.querySelectorAll('[data-close-dialog]').forEach((button) => {
            button.addEventListener('click', () => button.closest('dialog').close(), {signal: this.controller.signal});
        });
        root.querySelector('#create-user-form').addEventListener('submit', (event) => this.createUser(event),
            {signal: this.controller.signal});
        root.querySelector('#refresh-external-identities').addEventListener('click', () => this.loadExternalIdentities(),
            {signal: this.controller.signal});
        this.externalIdentityForm.addEventListener('submit', (event) => this.saveExternalIdentity(event),
            {signal: this.controller.signal});
        this.externalIdentityForm.elements.override.addEventListener('change', () => this.updateExternalIdentityForm(),
            {signal: this.controller.signal});
        this.externalIdentityForm.elements.admin.addEventListener('change', () => {
            if (this.externalIdentityForm.elements.admin.checked)
                this.externalIdentityForm.elements.viewer.checked = true;
        }, {signal: this.controller.signal});
        this.externalIdentityForm.elements.tokenOperator.addEventListener('change', () => {
            if (this.externalIdentityForm.elements.tokenOperator.checked)
                this.externalIdentityForm.elements.viewer.checked = true;
        }, {signal: this.controller.signal});
        root.querySelector('#create-machine-form').addEventListener('submit', (event) => this.createMachine(event),
            {signal: this.controller.signal});
        this.detailDialog.addEventListener('cancel', () => {
            this.activeDetail = null;
        }, {signal: this.controller.signal});
        this.externalIdentityDialog.addEventListener('cancel', () => {
            this.activeExternalIdentity = null;
        }, {signal: this.controller.signal});
        root.querySelector('#copy-token').addEventListener('click', () => this.copyToken(), {signal: this.controller.signal});
        root.querySelector('#dismiss-token').addEventListener('click', () => this.hideSecret(), {signal: this.controller.signal});
    }

    setTokenManagementAvailable(available) {
        this.tokenManagementAvailable = available === true;
        this.machinesTab.hidden = !this.tokenManagementAvailable;
        this.firewallFeedsTab.hidden = !this.tokenManagementAvailable;
        if (!this.tokenManagementAvailable) {
            this.machinesTab.setAttribute('aria-selected', 'false');
            this.machinesTab.tabIndex = -1;
            this.firewallFeedsTab.setAttribute('aria-selected', 'false');
            this.firewallFeedsTab.tabIndex = -1;
            this.machinesPanel.hidden = true;
            this.firewallFeedsPanel.hidden = true;
        }
        this.tabs = [this.usersTab,
            ...(this.tokenManagementAvailable ? [this.machinesTab, this.firewallFeedsTab] : []),
            this.allowlistTab, this.alertsTab, this.geoIpTab];
    }

    selectTab(selected, focus = false) {
        if (!this.tabs.includes(selected)) return;
        for (const tab of this.tabs) {
            const active = tab === selected;
            tab.setAttribute('aria-selected', String(active));
            tab.tabIndex = active ? 0 : -1;
            this.root.querySelector(`#${tab.getAttribute('aria-controls')}`).hidden = !active;
        }
        if (focus) selected.focus();
        if (selected === this.firewallFeedsTab && !this.firewallFeedsLoaded) this.loadFirewallFeedTokens();
        if (selected === this.allowlistTab) this.loadAllowlistedIps();
        if (selected === this.geoIpTab && !this.geoIpLoaded) this.loadGeoIp();
    }

    async loadAllowlistedIps() {
        this.allowlistStatus.textContent = 'Loading allowlisted IPs…';
        try {
            const result = await api.getAllowlistedIpStates(this.controller.signal);
            if (this.controller.signal.aborted) return false;
            renderAllowlistedIps(this.allowlistedIps, result.items, (item, button) =>
                this.removeAllowlistedIp(item, button), (item, button) => this.openAllowlistEntry(item, button));
            this.allowlistStatus.textContent = result.items.length === 0 ? 'No IP addresses are currently allowlisted.' :
                `${result.items.length} IP address${result.items.length === 1 ? ' is' : 'es are'} currently allowlisted.`;
            return true;
        } catch (error) {
            if (error.name === 'AbortError') return false;
            if (error.status === 401) this.sessionEnded();
            else {
                this.allowlistStatus.textContent = error.status === 403 ? 'Administrator access is required.' :
                    error.message || 'The allowlist could not be loaded. Refresh to try again.';
                this.handleError(error);
            }
            return false;
        }
    }

    async removeAllowlistedIp(item, button) {
        if (!await this.confirmDialog.confirm({
            title: 'Remove IP from allowlist?',
            message: `Remove ${item.ip} from the allowlist?`,
            details: 'Both firewall feeds will include this address on their next refresh. This does not change its ' +
                'map visibility setting or unban it from an external firewall.',
            confirmLabel: 'Remove from allowlist',
            danger: true
        }) || this.controller.signal.aborted) return;
        button.disabled = true;
        this.allowlistStatus.textContent = `Removing ${item.ip} from the allowlist…`;
        try {
            await api.removeAllowlistedIp(item.ip, this.controller.signal);
            if (this.controller.signal.aborted) return;
            if (!await this.loadAllowlistedIps()) return;
            this.allowlistStatus.textContent = `${item.ip} removed from the allowlist. Firewall feeds update when ` +
                'clients next refresh.';
        } catch (error) {
            if (error.name === 'AbortError') return;
            if (error.status === 401) this.sessionEnded();
            else {
                this.allowlistStatus.textContent = error.status === 403 ? 'Administrator access is required.' :
                    error.message || `Could not remove ${item.ip} from the allowlist. Refresh to try again.`;
                this.handleError(error);
            }
        } finally {
            if (button.isConnected) button.disabled = false;
        }
    }

    openAllowlistEntry(item, trigger) {
        this.allowlistOriginalIp = item?.ip ?? null;
        this.allowlistEntryTrigger = trigger;
        this.allowlistEntryTitle.textContent = item ? 'Edit allowlisted IP' : 'Add an allowlisted IP';
        this.allowlistEntrySubmit.textContent = item ? 'Save changes' : 'Add to allowlist';
        this.allowlistEntryStatus.textContent = '';
        this.allowlistIpInput.value = item?.ip ?? '';
        this.allowlistCommentInput.value = item?.comment ?? '';
        this.allowlistEntryForm.hidden = false;
        this.allowlistIpInput.focus();
    }

    cancelAllowlistEntry() {
        this.closeAllowlistEntry();
    }

    async saveAllowlistEntry(event) {
        event.preventDefault();
        const entry = {
            ip: this.allowlistIpInput.value.trim(),
            comment: this.allowlistCommentInput.value.trim()
        };
        if (this.allowlistOriginalIp !== null) entry.originalIp = this.allowlistOriginalIp;
        const editing = this.allowlistOriginalIp !== null;
        this.allowlistEntrySubmit.disabled = true;
        this.allowlistEntryStatus.textContent = editing ? 'Saving allowlist changes…' : 'Adding IP to the allowlist…';
        try {
            const saved = await api.saveAllowlistedIp(entry, this.controller.signal);
            if (this.controller.signal.aborted) return;
            if (!await this.loadAllowlistedIps()) {
                if (!this.controller.signal.aborted) this.closeAllowlistEntry();
                return;
            }
            this.closeAllowlistEntry();
            this.allowlistStatus.textContent = `${saved.ip} ${editing ? 'updated' : 'added'} in the allowlist. ` +
                'Firewall feeds update when clients next refresh.';
        } catch (error) {
            if (error.name === 'AbortError') return;
            if (error.status === 401) this.sessionEnded();
            else {
                this.allowlistEntryStatus.textContent = error.status === 403 ? 'Administrator access is required.' :
                    error.status === 409 ? 'The entry is already allowlisted or has changed. Refresh and try again.' :
                        error.message || 'Could not save the allowlist entry. Check the IP and description and try again.';
                this.handleError(error);
            }
        } finally {
            if (!this.controller.signal.aborted) this.allowlistEntrySubmit.disabled = false;
        }
    }

    closeAllowlistEntry() {
        this.allowlistEntryForm.hidden = true;
        this.allowlistEntryStatus.textContent = '';
        this.allowlistIpInput.value = '';
        this.allowlistCommentInput.value = '';
        this.allowlistOriginalIp = null;
        const trigger = this.allowlistEntryTrigger;
        this.allowlistEntryTrigger = null;
        if (trigger?.isConnected) trigger.focus();
        else this.allowlistAddButton.focus();
    }

    async loadFirewallFeedTokens() {
        this.firewallFeedStatus.textContent = 'Loading firewall feed tokens…';
        try {
            const result = await api.getFirewallFeedTokens(this.controller.signal);
            if (this.controller.signal.aborted) return;
            renderFirewallFeedTokens(this.firewallFeedTokens, result.tokens, (token, button) =>
                this.revokeFirewallFeedToken(token, button));
            this.firewallFeedsLoaded = true;
            this.firewallFeedStatus.textContent = result.tokens.length === 0 ?
                'No firewall feed tokens have been issued.' : `${result.tokens.length} firewall feed token(s) configured.`;
        } catch (error) {
            if (error.status === 401) this.sessionEnded();
            else this.handleError(error);
        }
    }

    initializeFirewallFeedUrls(origin) {
        const urls = firewallFeedUrls(origin);
        this.firewallFeedIpv4Url.value = urls.ipv4;
        this.firewallFeedIpv6Url.value = urls.ipv6;
    }

    async createFirewallFeedToken(event) {
        event.preventDefault();
        if (!this.firewallFeedIssued.hidden && !await this.confirmDialog.confirm({
            title: 'Issue another firewall feed token?',
            message: 'The current one-time token will be cleared after the new token is issued; ' +
                'the feed URLs remain available.',
            details: 'Copy and securely store the current token before continuing. ' +
                'Its secret cannot be retrieved after it is cleared.',
            confirmLabel: 'Issue another token',
            danger: true
        })) return;
        const fields = new FormData(this.firewallFeedForm);
        const button = this.firewallFeedForm.querySelector('button[type="submit"]');
        button.disabled = true;
        this.firewallFeedStatus.textContent = 'Issuing firewall feed token…';
        try {
            const result = await api.createFirewallFeedToken({
                name: fields.get('name').trim(), validDays: Number(fields.get('validDays'))
            }, this.controller.signal);
            if (this.controller.signal.aborted) return;
            this.firewallFeedToken.value = result.token;
            this.firewallFeedIssued.hidden = false;
            this.firewallFeedForm.reset();
            await this.loadFirewallFeedTokens();
            this.firewallFeedStatus.textContent = 'Token issued. Copy the token and configure it as a Bearer header; it cannot be retrieved again.';
            this.firewallFeedToken.focus();
            this.firewallFeedToken.select();
        } catch (error) {
            this.handleError(error);
        } finally {
            if (button.isConnected) button.disabled = false;
        }
    }

    async revokeFirewallFeedToken(token, button) {
        if (!await this.confirmDialog.confirm({
            title: 'Revoke firewall feed token?',
            message: `Revoke the token ${token.name}?`,
            details: 'This token stops working immediately. The feed URLs remain available and can be used with any other active token.',
            confirmLabel: 'Revoke token',
            danger: true
        }) || this.controller.signal.aborted) return;
        button.disabled = true;
        try {
            await api.revokeFirewallFeedToken(token.tokenId, this.controller.signal);
            this.firewallFeedsLoaded = false;
            await this.loadFirewallFeedTokens();
            this.firewallFeedStatus.textContent = `Token ${token.name} revoked.`;
        } catch (error) {
            this.handleError(error);
        } finally {
            if (button.isConnected) button.disabled = false;
        }
    }

    async copyFirewallFeedUrl(field) {
        try {
            await navigator.clipboard.writeText(field.value);
            this.firewallFeedStatus.textContent = 'Feed URL copied.';
        } catch {
            field.focus();
            field.select();
            this.firewallFeedStatus.textContent = 'Select and copy the feed URL.';
        }
    }

    async copyFirewallFeedToken() {
        try {
            await navigator.clipboard.writeText(this.firewallFeedToken.value);
            this.firewallFeedStatus.textContent = 'Token copied. Store it securely; it cannot be shown again.';
        } catch {
            this.firewallFeedToken.focus();
            this.firewallFeedToken.select();
            this.firewallFeedStatus.textContent = 'Select and copy the token, then store it securely.';
        }
    }

    hideFirewallFeedSecret() {
        this.firewallFeedToken.value = '';
        this.firewallFeedIssued.hidden = true;
    }

    tabKeydown(event) {
        let index = this.tabs.indexOf(event.currentTarget);
        if (event.key === 'ArrowRight') index = (index + 1) % this.tabs.length;
        else if (event.key === 'ArrowLeft') index = (index + this.tabs.length - 1) % this.tabs.length;
        else if (event.key === 'Home') index = 0;
        else if (event.key === 'End') index = this.tabs.length - 1;
        else return;
        event.preventDefault();
        this.selectTab(this.tabs[index], true);
    }

    async load(message = null, {updateDetailMessage = true} = {}) {
        this.status.textContent = 'Loading administration settings…';
        try {
            const [users, machines, alerting] = await Promise.all([
                api.getUsers(this.controller.signal),
                this.tokenManagementAvailable ? api.getMachines(this.controller.signal) : Promise.resolve(null),
                api.getAlertingSettings(this.controller.signal)
            ]);
            if (this.controller.signal.aborted) return;
            this.renderUsers(users.users);
            if (this.tokenManagementAvailable) this.renderMachines(machines.machines);
            this.renderAlerting(alerting);
            await this.loadExternalIdentities();
            if (this.controller.signal.aborted) return;
            this.status.textContent = message ?? 'Changes take effect immediately. Ingestion tokens are shown only when created.';
            if (message && updateDetailMessage) this.detailMessage = message;
            this.refreshOpenDetail();
        } catch (error) {
            this.handleError(error);
        }
    }

    async loadExternalIdentities() {
        this.externalIdentitiesStatus.textContent = 'Loading verified identities…';
        try {
            const result = await api.getExternalIdentities(this.controller.signal);
            if (this.controller.signal.aborted) return false;
            const identities = result.identities ?? [];
            this.externalIdentitiesCount.textContent = String(identities.length);
            this.externalIdentities.replaceChildren();
            if (identities.length === 0) {
                const row = document.createElement('tr');
                const cell = document.createElement('td');
                cell.className = 'table-empty';
                cell.colSpan = 6;
                cell.textContent = 'No verified external identities have signed in.';
                row.append(cell);
                this.externalIdentities.append(row);
            }
            for (const identity of identities) {
                const row = document.createElement('tr');
                const name = document.createElement('td');
                name.dataset.label = 'Identity';
                name.textContent = identity.displayName || identity.username;
                const issuer = document.createElement('td');
                issuer.dataset.label = 'Issuer';
                issuer.textContent = identity.issuer;
                const subject = document.createElement('td');
                subject.dataset.label = 'Subject';
                subject.textContent = identity.subject;
                const roles = document.createElement('td');
                roles.dataset.label = 'Roles';
                roles.textContent = identity.roles.length ? identity.roles.join(', ') : 'None';
                const access = document.createElement('td');
                access.dataset.label = 'Access';
                access.textContent = identity.blocked ? 'Blocked' : identity.override === null ?
                    (identity.roles.length ? 'Group mapping' : 'Pending approval') : 'Manual override';
                const actions = document.createElement('td');
                actions.dataset.label = 'Actions';
                const edit = document.createElement('button');
                edit.type = 'button';
                edit.className = 'button-ghost';
                edit.textContent = 'Manage access';
                edit.addEventListener('click', () => this.openExternalIdentity(identity));
                actions.append(edit);
                row.append(name, issuer, subject, roles, access, actions);
                this.externalIdentities.append(row);
            }
            this.externalIdentitiesStatus.textContent = identities.length === 0 ?
                'Unmatched identities remain pending and receive no viewer session.' :
                    `${identities.length} verified external identit${identities.length === 1 ? 'y' : 'ies'} listed.`;
            return true;
        } catch (error) {
            if (error.name === 'AbortError') return false;
            if (error.status === 401) this.sessionEnded();
            else {
                this.externalIdentitiesStatus.textContent = error.status === 403 ? 'Administrator access is required.' :
                    error.message || 'External identities could not be loaded. Refresh to try again.';
                this.handleError(error);
            }
            return false;
        }
    }

    openExternalIdentity(identity) {
        this.activeExternalIdentity = identity;
        const fields = this.externalIdentityForm.elements;
        fields.blocked.checked = identity.blocked;
        fields.override.checked = identity.override !== null;
        const overrides = new Set(identity.override ?? []);
        fields.viewer.checked = overrides.has('Viewer');
        fields.admin.checked = overrides.has('Admin');
        fields.tokenOperator.checked = overrides.has('TokenOperator');
        this.externalIdentityDescription.textContent = `${identity.displayName || identity.username} · ${identity.issuer} · subject ${identity.subject}`;
        this.externalIdentityDialogStatus.textContent = '';
        this.updateExternalIdentityForm();
        this.externalIdentityDialog.showModal();
    }

    updateExternalIdentityForm() {
        const enabled = this.externalIdentityForm.elements.override.checked;
        for (const name of ['viewer', 'admin', 'tokenOperator'])
            this.externalIdentityForm.elements[name].disabled = !enabled;
        if (!enabled) {
            this.externalIdentityForm.elements.viewer.checked = false;
            this.externalIdentityForm.elements.admin.checked = false;
            this.externalIdentityForm.elements.tokenOperator.checked = false;
        }
    }

    async saveExternalIdentity(event) {
        event.preventDefault();
        const identity = this.activeExternalIdentity;
        if (!identity) return;
        const fields = this.externalIdentityForm.elements;
        this.externalIdentitySubmit.disabled = true;
        this.externalIdentityDialogStatus.textContent = 'Saving external identity access…';
        try {
            const updated = await api.updateExternalIdentity(identity.userId, {
                authorizationVersion: identity.authorizationVersion,
                blocked: fields.blocked.checked,
                override: fields.override.checked,
                viewer: fields.viewer.checked,
                admin: fields.admin.checked,
                tokenOperator: fields.tokenOperator.checked
            }, this.controller.signal);
            if (this.controller.signal.aborted) return;
            this.activeExternalIdentity = null;
            this.externalIdentityDialog.close();
            await this.loadExternalIdentities();
            this.status.textContent = 'External identity access saved. Affected sessions were revoked immediately.';
            return updated;
        } catch (error) {
            if (error.name === 'AbortError') return;
            if (error.status === 401) this.sessionEnded();
            else {
                this.externalIdentityDialogStatus.textContent = error.status === 409 ?
                    'Access changed. Close this dialog, refresh identities and review the current settings.' :
                    error.status === 400 ?
                    error.message || 'The selected role combination is not valid.' : error.status === 403 ?
                        'Administrator access is required.' : error.message || 'Could not save external identity access.';
                this.handleError(error);
            }
        } finally {
            if (!this.controller.signal.aborted) this.externalIdentitySubmit.disabled = false;
        }
    }

    renderAlerting(settings) {
        this.alertingEndpoints = settings.endpoints ?? [];
        this.alertingEndpointsTable.replaceChildren();
        if (this.alertingEndpoints.length === 0) {
            const row = document.createElement('tr');
            const cell = document.createElement('td');
            cell.className = 'table-empty';
            cell.colSpan = 4;
            cell.textContent = 'No HTTP notification endpoints configured.';
            row.append(cell);
            this.alertingEndpointsTable.append(row);
            return;
        }
        for (const endpoint of this.alertingEndpoints) {
            const row = document.createElement('tr');
            const address = document.createElement('td');
            address.dataset.label = 'Endpoint';
            address.textContent = endpoint.endpoint;
            const delivery = document.createElement('td');
            delivery.dataset.label = 'Delivery';
            delivery.textContent = [
                endpoint.pushEnabled ? 'Each event' : null,
                endpoint.summaryEnabled ? `Summary every ${endpoint.summaryIntervalHours} hours` : null
            ].filter(Boolean).join(' · ') || 'Disabled';
            const authentication = document.createElement('td');
            authentication.dataset.label = 'Authentication';
            authentication.textContent = endpoint.authenticationConfigured ?
                `${endpoint.authenticationHeaderName} (secret stored)` : 'None';
            const actions = document.createElement('td');
            actions.dataset.label = 'Actions';
            const edit = document.createElement('button');
            edit.type = 'button';
            edit.className = 'button-ghost';
            edit.textContent = 'Edit';
            edit.addEventListener('click', () => this.openAlertingEditor(endpoint));
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'button-danger';
            remove.textContent = 'Delete';
            remove.addEventListener('click', () => this.deleteAlerting(endpoint));
            actions.append(edit, remove);
            row.append(address, delivery, authentication, actions);
            this.alertingEndpointsTable.append(row);
        }
    }

    openAlertingEditor(endpoint = null) {
        const fields = this.alertingForm.elements;
        this.alertingForm.reset();
        fields.id.value = endpoint?.id ?? '';
        fields.endpoint.value = endpoint?.endpoint ?? '';
        fields.authenticationHeaderName.value = endpoint?.authenticationHeaderName ?? '';
        fields.authenticationHeaderValue.value = '';
        fields.clearAuthentication.checked = false;
        fields.pushEnabled.checked = endpoint?.pushEnabled ?? false;
        fields.pushTitle.value = endpoint?.pushTitle ?? 'Intruvia event';
        fields.pushPriority.value = String(endpoint?.pushPriority ?? 5);
        fields.summaryEnabled.checked = endpoint?.summaryEnabled ?? false;
        fields.summaryTitle.value = endpoint?.summaryTitle ?? 'Intruvia summary';
        fields.summaryPriority.value = String(endpoint?.summaryPriority ?? 5);
        fields.summaryIntervalHours.value = String(endpoint?.summaryIntervalHours ?? 24);
        fields.pollIntervalSeconds.value = String(endpoint?.pollIntervalSeconds ?? 5);
        this.alertingForm.querySelector('#alerting-form-title').textContent = endpoint ?
            'Edit notification endpoint' : 'Add notification endpoint';
        this.alertingForm.querySelector('button[type="submit"]').textContent = endpoint ? 'Save changes' : 'Save endpoint';
        this.alertingAuthState.textContent = endpoint?.authenticationConfigured ?
            'A secret is stored and will not be returned to the browser. Leave it blank to keep it with the same header name, enter a value to replace it, or select clear to remove it.' :
            'No secret is stored. Enter an authentication header name and secret if the endpoint requires them.';
        this.alertingStatus.textContent = '';
        this.alertingForm.hidden = false;
        fields.endpoint.focus();
    }

    alertingPayload(includeId = false) {
        const fields = this.alertingForm.elements;
        const clearAuthentication = fields.clearAuthentication.checked;
        const settings = {
            endpoint: fields.endpoint.value,
            authenticationHeaderName: clearAuthentication ? '' : fields.authenticationHeaderName.value,
            authenticationHeaderValue: clearAuthentication ? '' : fields.authenticationHeaderValue.value,
            clearAuthentication,
            pushEnabled: fields.pushEnabled.checked,
            pushTitle: fields.pushTitle.value,
            pushPriority: fields.pushPriority.value,
            summaryEnabled: fields.summaryEnabled.checked,
            summaryTitle: fields.summaryTitle.value,
            summaryPriority: fields.summaryPriority.value,
            summaryIntervalHours: fields.summaryIntervalHours.value,
            pollIntervalSeconds: fields.pollIntervalSeconds.value
        };
        if (includeId && fields.id.value) settings.id = fields.id.value;
        return settings;
    }

    async updateAlerting(event) {
        event.preventDefault();
        const id = this.alertingForm.elements.id.value;
        const settings = this.alertingPayload();
        const button = this.alertingForm.querySelector('button[type="submit"]');
        button.disabled = true;
        this.alertingStatus.textContent = '';
        try {
            const result = id ? await api.updateAlertingSettings(id, settings, this.controller.signal) :
                await api.createAlertingSettings(settings, this.controller.signal);
            if (this.controller.signal.aborted) return;
            this.alertingEndpoints = id ? this.alertingEndpoints.map((item) => item.id === id ? result : item) :
                [...this.alertingEndpoints, result];
            this.renderAlerting({endpoints: this.alertingEndpoints});
            this.alertingForm.reset();
            this.alertingForm.hidden = true;
            this.status.textContent = 'Alert settings saved and applied immediately.';
            this.alertingStatus.textContent = result.pushEnabled || result.summaryEnabled ?
                'Endpoint saved and active.' : 'Endpoint saved with delivery disabled.';
        } catch (error) {
            this.showAlertingError(error, 'save');
        } finally {
            if (button.isConnected) button.disabled = false;
        }
    }

    async testAlerting() {
        const button = this.alertingForm.querySelector('#alerting-test');
        button.disabled = true;
        this.alertingStatus.textContent = 'Sending a test notification…';
        try {
            const result = await api.testAlertingSettings(this.alertingPayload(true), this.controller.signal);
            if (this.controller.signal.aborted) return;
            this.alertingStatus.textContent = result.message || (result.delivered ?
                'Test notification delivered.' : 'The destination did not accept the test notification.');
            if (!result.delivered)
                this.showError(this.alertingStatus.textContent, 'Test notification was not delivered');
        } catch (error) {
            this.showAlertingError(error, 'test');
        } finally {
            if (button.isConnected) button.disabled = false;
        }
    }

    async deleteAlerting(endpoint) {
        const accepted = await this.confirmDialog.confirm({
            title: 'Delete notification endpoint?',
            message: `Remove ${endpoint.endpoint} and stop sending alerts to it?`,
            confirmLabel: 'Delete endpoint',
            danger: true
        });
        if (!accepted || this.controller.signal.aborted) return;
        this.alertingStatus.textContent = 'Deleting notification endpoint…';
        try {
            await api.deleteAlertingSettings(endpoint.id, this.controller.signal);
            if (this.controller.signal.aborted) return;
            this.alertingEndpoints = this.alertingEndpoints.filter((item) => item.id !== endpoint.id);
            this.renderAlerting({endpoints: this.alertingEndpoints});
            this.alertingStatus.textContent = 'Notification endpoint deleted.';
        } catch (error) {
            this.showAlertingError(error, 'delete');
        }
    }

    showAlertingError(error, action) {
        if (error.name === 'AbortError') return;
        if (error.status === 401) {
            this.sessionEnded();
            return;
        }
        const fallback = error.status === 403 ? 'Administrator access is required.' :
            error.status === 400 ? 'Check the endpoint URL, authentication header and value, and the displayed numeric ranges.' :
                error.status === 502 ? 'No response was received. Check that the endpoint is reachable and its TLS certificate is valid.' :
                    error.status === 503 ? 'Intruvia could not persist or apply this change. Check runtime storage permissions; existing settings were retained.' :
                        `Intruvia could not ${action} this notification. Check the service connection and try again.`;
        const message = error.message && error.message !== 'Request failed. Check the service and try again.' ?
            error.message : fallback;
        const labels = {save: 'save', test: 'send a test notification to', delete: 'delete'};
        const titles = {
            save: 'Notification could not be saved', test: 'Test notification failed',
            delete: 'Notification could not be deleted'
        };
        const actionLabel = labels[action] ?? action;
        this.alertingStatus.textContent = `Unable to ${actionLabel} this notification: ${message}`;
        this.status.textContent = this.alertingStatus.textContent;
        this.showError(message, titles[action] ?? 'Notification action failed');
    }

    async loadGeoIp() {
        if (this.geoIpLoading || this.controller.signal.aborted) return;
        this.geoIpLoading = true;
        this.geoIpRefresh.disabled = true;
        this.geoIpPanel.loading();
        try {
            const status = await api.getGeoIp(this.controller.signal);
            if (this.controller.signal.aborted) return;
            this.geoIpPanel.render(status);
            this.geoIpLoaded = true;
        } catch (error) {
            if (error.name === 'AbortError') return;
            if (error.status === 401) {
                this.sessionEnded();
                return;
            }
            const message = error.status === 403 ? 'Administrator access is required.' :
                error.message || 'Unable to load GeoIP status. Check the connection and try again.';
            this.geoIpPanel.renderError(message);
            this.showError(message, 'GeoIP status could not be loaded');
        } finally {
            this.geoIpLoading = false;
            if (this.geoIpRefresh.isConnected) this.geoIpRefresh.disabled = false;
        }
    }

    renderUsers(users) {
        this.userData = users.filter((user) => !user.roles.includes('Producer'));
        this.userCount.textContent = String(renderUserTable(this.users, users, (user) => this.openUser(user)));
    }

    renderMachines(machines) {
        this.machineData = machines;
        this.machineCount.textContent = String(renderMachineTable(this.machines, machines, (machine) => this.openMachine(machine),
            (instanceId) => this.showMachineSearch(instanceId)));
    }

    openCreateDialog(dialog) {
        const status = dialog.querySelector('[data-dialog-status]');
        status.textContent = '';
        dialog.showModal();
    }

    openUser(user) {
        this.activeDetail = {type: 'user', key: user.username};
        this.detailMessage = '';
        this.renderDetail(user);
        this.detailDialog.showModal();
    }

    openMachine(machine) {
        this.activeDetail = {type: 'machine', key: machine.username};
        this.detailMessage = '';
        this.renderDetail(machine);
        this.detailDialog.showModal();
    }

    refreshOpenDetail() {
        if (!this.activeDetail) return;
        const data = this.activeDetail.type === 'user' ?
            this.userData.find((user) => user.username === this.activeDetail.key) :
            this.machineData.find((machine) => machine.username === this.activeDetail.key);
        if (!data) {
            this.closeDetail();
            return;
        }
        this.renderDetail(data);
    }

    renderDetail(data) {
        const close = () => this.closeDetail();
        const content = this.activeDetail.type === 'user' ? UserDialog(data, {
            currentUsername: this.username,
            onClose: close,
            onSetPassword: (password, button, clear) => this.setUserPassword(data.username, password, button, clear),
            onSetState: (state, button) => this.setUserState(data.username, state, button),
            onDelete: (button) => this.deleteUser(data.username, button)
        }) : MachineDialog(data, {
            origin: window.location.origin,
            source: this.machineSources.get(data.username) ?? data.producer ?? '',
            onSourceChange: (source) => this.machineSources.set(data.username, source),
            onClose: close,
            onSaveIdentity: (instanceId, button) => this.setMachineIdentity(data.username, instanceId, button),
            onSaveProducer: (producer, button) => this.setMachineProducer(data.username, producer, button),
            onCopyInstall: (field) => this.copyInstallCommand(field),
            onCreateToken: (token, button, source) => this.createMachineToken(data.username, token, button, source),
            onRevokeToken: (token, button) => this.revokeMachineToken(data.username, token, button),
            onRemove: (button) => this.removeMachine(data.username, button)
        });
        this.detailDialog.replaceChildren(content);
        this.detailDialog.querySelector('[data-dialog-status]').textContent = this.detailMessage;
    }

    async createUser(event) {
        event.preventDefault();
        const form = event.currentTarget;
        const values = new FormData(form);
        const button = form.querySelector('button[type="submit"]');
        await this.runDialogAction(button, async () => {
            await api.createUser(Object.fromEntries(values), this.controller.signal);
            form.reset();
            this.createUserDialog.close();
            this.setStatus('Account created.');
            await this.load('Account created.');
        }, this.createUserDialog);
    }

    async createMachine(event) {
        event.preventDefault();
        const form = event.currentTarget;
        if (!await this.confirmReplaceSecret(this.createMachineDialog)) return;
        const values = new FormData(form);
        const button = form.querySelector('button[type="submit"]');
        await this.runDialogAction(button, async () => {
            const machineId = values.get('machineId');
            const source = values.get('producer') || 'fail2ban';
            const result = await api.createMachine({
                username: values.get('username') || machineId,
                instanceId: values.get('instanceId') || machineId,
                producer: source,
                tokenName: values.get('tokenName') || machineId.slice(0, 64),
                validDays: Number(values.get('validDays'))
            }, this.controller.signal);
            form.reset();
            form.querySelector('details').open = false;
            this.createMachineDialog.close();
            this.machineSources.set(result.username, source);
            this.revealToken(result.token, source, result.username);
            const message = `Machine ${result.username} is ready. Copy its token now; it cannot be shown again.`;
            this.setStatus(message);
            await this.load(message);
        }, this.createMachineDialog);
    }

    async setUserPassword(username, password, button, clear) {
        await this.runDialogAction(button, async () => {
            await api.setUserPassword(username, password, this.controller.signal);
            clear();
            await this.load(`Password updated for ${username}.`);
        });
    }

    async setUserState(username, state, button) {
        await this.runDialogAction(button, async () => {
            await api.setUserState(username, state, this.controller.signal);
            await this.load(`Account ${username} updated.`);
        });
    }

    async deleteUser(username, button) {
        if (!await this.confirmDetail({
            title: 'Delete user account?', message: `Delete the account ${username}?`,
            confirmLabel: 'Delete account', danger: true
        })) return;
        await this.runDialogAction(button, async () => {
            await api.deleteUser(username, this.controller.signal);
            await this.load(`Account ${username} deleted.`);
        });
    }

    async setMachineIdentity(username, instanceId, button) {
        await this.runDialogAction(button, async () => {
            await api.setMachineIdentity(username, instanceId, this.controller.signal);
            await this.load(`Identity updated for ${username}; ingestion uses it immediately.`);
        });
    }

    async setMachineProducer(username, producer, button) {
        await this.runDialogAction(button, async () => {
            await api.setMachineProducer(username, producer, this.controller.signal);
            this.machineSources.set(username, producer);
            await this.load(`Producer type updated for ${username}.`);
        });
    }

    async createMachineToken(username, token, button, source = 'fail2ban') {
        if (!await this.confirmReplaceSecret(this.detailDialog)) return;
        await this.runDialogAction(button, async () => {
            const result = await api.createMachineToken(username, token, this.controller.signal);
            this.closeDetail();
            this.revealToken(result.token, source, username);
            const message = `New token for ${username} created. Copy it now; it cannot be shown again.`;
            this.setStatus(message);
            await this.load(message);
        });
    }

    async revokeMachineToken(username, token, button) {
        if (!await this.confirmDetail({
            title: 'Revoke ingestion token?',
            message: `Revoke the token ${token.name} for ${username}?`,
            details: 'This immediately prevents the token from authenticating new events.',
            confirmLabel: 'Revoke token',
            danger: true
        }))
            return;
        await this.runDialogAction(button, async () => {
            await api.revokeMachineToken(username, token.tokenId, this.controller.signal);
            await this.load(`Token ${token.name} revoked.`);
        });
    }

    async removeMachine(username, button) {
        if (!await this.confirmDetail({
            title: 'Remove machine?', message: `Remove machine ${username}?`,
            details: 'This machine has no active tokens and its identity mapping will be removed.',
            confirmLabel: 'Remove machine', danger: true
        })) return;
        const spinner = document.createElement('span');
        spinner.className = 'machine-removal-spinner';
        spinner.setAttribute('aria-hidden', 'true');
        try {
            await this.runDialogAction(button, async () => {
                button.prepend(spinner);
                button.setAttribute('aria-busy', 'true');
                const status = this.detailDialog.querySelector('[data-dialog-status]');
                if (status) status.textContent = `Removing machine ${username}…`;
                await api.deleteMachine(username, this.controller.signal);
                const removedDetailIsOpen = this.activeDetail?.type === 'machine' && this.activeDetail.key === username;
                if (removedDetailIsOpen) this.closeDetail();
                await this.load(`Machine ${username} removed.`, {updateDetailMessage: removedDetailIsOpen || !this.activeDetail});
            });
        } finally {
            spinner.remove();
            button.removeAttribute('aria-busy');
        }
    }

    async confirmDetail(options) {
        return this.confirmWithDialog(this.detailDialog, options);
    }

    async confirmReplaceSecret(dialog) {
        if (this.secret.hidden) return true;
        return this.confirmWithDialog(dialog, {
            title: 'Replace the token shown?',
            message: 'Issuing a new token will discard the token currently displayed. Have you saved it securely?',
            confirmLabel: 'Replace token',
            danger: true
        });
    }

    async confirmWithDialog(dialog, options) {
        const generation = this.dialogGeneration;
        if (dialog.open) dialog.close();
        const accepted = await this.confirmDialog.confirm(options);
        if (this.controller.signal.aborted || generation !== this.dialogGeneration) return false;
        if (dialog.isConnected) dialog.showModal();
        return accepted;
    }

    async runDialogAction(button, action, dialog = this.detailDialog) {
        button.disabled = true;
        const status = dialog.querySelector('[data-dialog-status]');
        if (status) status.textContent = '';
        try {
            await action();
        } catch (error) {
            this.handleError(error);
        } finally {
            if (button.isConnected) button.disabled = false;
        }
    }

    setStatus(message) {
        this.status.textContent = message;
        const dialog = this.openDialog();
        const status = dialog?.querySelector('[data-dialog-status]');
        if (status) status.textContent = message;
    }

    openDialog() {
        return [this.detailDialog, this.createUserDialog, this.createMachineDialog, this.externalIdentityDialog]
            .find((dialog) => dialog.open) ?? null;
    }

    revealToken(token, source = 'fail2ban', username = null) {
        this.secretValue.value = token;
        const setup = MachineSetup({
            origin: window.location.origin, source,
            onSourceChange: (selectedSource) => {
                if (username) this.machineSources.set(username, selectedSource);
            },
            onCopyCommand: (field) => this.copyInstallCommand(field)
        });
        this.issuedSetup.replaceChildren(setup.element);
        this.secret.hidden = false;
        this.secretValue.focus();
        this.secretValue.select();
    }

    hideSecret() {
        this.secretValue.value = '';
        this.issuedSetup.replaceChildren();
        this.secret.hidden = true;
        this.closeDialogs();
    }

    closeDetail() {
        if (this.detailDialog.open) this.detailDialog.close();
        this.activeDetail = null;
    }

    closeDialogs() {
        this.dialogGeneration++;
        for (const dialog of [this.detailDialog, this.createUserDialog, this.createMachineDialog,
            this.externalIdentityDialog])
            if (dialog.open) dialog.close();
        this.activeDetail = null;
        this.confirmDialog.cancel();
    }

    async copyInstallCommand(field) {
        const producer = field.dataset.producer === 'crowdsec' ? 'CrowdSec' : 'Fail2ban';
        try {
            await navigator.clipboard.writeText(field.value);
            this.setStatus(`Setup command copied. Run it on the ${producer} host.`);
        } catch {
            field.focus();
            field.select();
            this.setStatus('Select and copy the setup command.');
        }
    }

    async copyToken() {
        try {
            await navigator.clipboard.writeText(this.secretValue.value);
            this.setStatus('Token copied. Store it securely; it will not be shown again.');
        } catch {
            this.secretValue.focus();
            this.secretValue.select();
            this.setStatus('Select and copy the token, then store it securely.');
        }
    }

    handleError(error) {
        if (error.name === 'AbortError') return;
        if (error.status === 401) {
            this.sessionEnded();
            return;
        }
        const message = error.status === 403 ? 'Administrator access is required.' :
            error.status === 409 ? 'That username or machine identity may already be in use, or the password may not meet the configured policy.' :
                error.message || 'Intruvia could not complete the request. Check the values and connection, then try again.';
        this.setStatus(message);
        this.showError(message, 'Administration request failed');
    }

    destroy() {
        this.controller.abort();
        this.alertingForm.elements.authenticationHeaderValue.value = '';
        this.hideFirewallFeedSecret();
        this.hideSecret();
        this.confirmDialog.destroy();
        this.root.hidden = true;
    }
}
