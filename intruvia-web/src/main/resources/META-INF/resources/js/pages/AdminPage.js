// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import ConfirmDialog from '../components/ConfirmDialog.js';
import {fail2banInstallCommand} from './fail2banInstall.js';
import GeoIpPanel from './admin/GeoIpPanel.js';
import MachineDialog from './admin/MachineDialog.js';
import {renderMachineTable} from './admin/MachineTable.js';
import UserDialog from './admin/UserDialog.js';
import {renderUserTable} from './admin/UserTable.js';

export default class AdminPage {
	constructor(root, username, sessionEnded) {
		this.root = root;
		this.username = username;
		this.sessionEnded = sessionEnded;
		this.controller = new AbortController();
		this.status = root.querySelector('#admin-status');
		this.users = root.querySelector('#admin-users');
		this.machines = root.querySelector('#admin-machines');
		this.userCount = root.querySelector('#users-count');
		this.machineCount = root.querySelector('#machines-count');
		this.secret = root.querySelector('#issued-secret');
		this.secretValue = root.querySelector('#issued-token');
		this.installCommand = root.querySelector('#install-command');
		this.installContainer = root.querySelector('#install-command-container');
		this.installUnavailable = root.querySelector('#install-unavailable');
		this.createUserDialog = root.querySelector('#create-user-dialog');
		this.createMachineDialog = root.querySelector('#create-machine-dialog');
		this.detailDialog = root.querySelector('#admin-detail-dialog');
		this.confirmDialog = new ConfirmDialog(root);
		this.geoIpTab = root.querySelector('#geoip-tab');
		this.geoIpRefresh = root.querySelector('#geoip-refresh');
		this.geoIpPanel = new GeoIpPanel(root.querySelector('#geoip-panel'));
		this.geoIpLoaded = false;
		this.geoIpLoading = false;
		this.tabs = [root.querySelector('#users-tab'), root.querySelector('#machines-tab'), this.geoIpTab];
		this.userData = [];
		this.machineData = [];
		this.activeDetail = null;
		this.detailMessage = '';
		this.dialogGeneration = 0;
		for (const tab of this.tabs) {
			tab.addEventListener('click', () => this.selectTab(tab), {signal: this.controller.signal});
			tab.addEventListener('keydown', (event) => this.tabKeydown(event), {signal: this.controller.signal});
		}
		this.geoIpRefresh.addEventListener('click', () => this.loadGeoIp(), {signal: this.controller.signal});
		root.querySelector('#create-user').addEventListener('click', () => this.openCreateDialog(this.createUserDialog),
			{signal: this.controller.signal});
		root.querySelector('#create-machine').addEventListener('click', () => this.openCreateDialog(this.createMachineDialog),
			{signal: this.controller.signal});
		root.querySelectorAll('[data-close-dialog]').forEach((button) => {
			button.addEventListener('click', () => button.closest('dialog').close(), {signal: this.controller.signal});
		});
		root.querySelector('#create-user-form').addEventListener('submit', (event) => this.createUser(event),
			{signal: this.controller.signal});
		root.querySelector('#create-machine-form').addEventListener('submit', (event) => this.createMachine(event),
			{signal: this.controller.signal});
		this.detailDialog.addEventListener('cancel', () => { this.activeDetail = null; }, {signal: this.controller.signal});
		root.querySelector('#copy-token').addEventListener('click', () => this.copyToken(), {signal: this.controller.signal});
		root.querySelector('#dismiss-token').addEventListener('click', () => this.hideSecret(), {signal: this.controller.signal});
		root.querySelector('#copy-install-command').addEventListener('click', () => this.copyInstallCommand(),
			{signal: this.controller.signal});
	}

	selectTab(selected, focus = false) {
		for (const tab of this.tabs) {
			const active = tab === selected;
			tab.setAttribute('aria-selected', String(active));
			tab.tabIndex = active ? 0 : -1;
			this.root.querySelector(`#${tab.getAttribute('aria-controls')}`).hidden = !active;
		}
		if (focus) selected.focus();
		if (selected === this.geoIpTab && !this.geoIpLoaded) this.loadGeoIp();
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

	async load(message = null) {
		this.status.textContent = 'Loading users and machines…';
		try {
			const [users, machines] = await Promise.all([
				api.getUsers(this.controller.signal), api.getMachines(this.controller.signal)
			]);
			if (this.controller.signal.aborted) return;
			this.renderUsers(users.users);
			this.renderMachines(machines.machines);
			this.status.textContent = message ?? 'Changes take effect immediately. Ingestion tokens are shown only when created.';
			if (message) this.detailMessage = message;
			this.refreshOpenDetail();
		} catch (error) {
			this.handleError(error);
		}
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
			this.geoIpPanel.renderError(error.status === 403 ? 'Administrator access is required.' :
				'Unable to load GeoIP status. Try again.');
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
		this.machineCount.textContent = String(renderMachineTable(this.machines, machines, (machine) => this.openMachine(machine)));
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
			command: fail2banInstallCommand(window.location.origin),
			onClose: close,
			onSaveIdentity: (instanceId, button) => this.setMachineIdentity(data.username, instanceId, button),
			onCopyInstall: (field) => this.copyInstallCommand(field),
			onCreateToken: (token, button) => this.createMachineToken(data.username, token, button),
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
			const result = await api.createMachine({
				username: values.get('username') || machineId,
				instanceId: values.get('instanceId') || machineId,
				tokenName: values.get('tokenName') || machineId.slice(0, 64),
				validDays: Number(values.get('validDays'))
			}, this.controller.signal);
			form.reset();
			form.querySelector('details').open = false;
			this.createMachineDialog.close();
			this.revealToken(result.token);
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
		if (!await this.confirmDetail({title: 'Delete user account?', message: `Delete the account ${username}?`,
			confirmLabel: 'Delete account', danger: true})) return;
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

	async createMachineToken(username, token, button) {
		if (!await this.confirmReplaceSecret(this.detailDialog)) return;
		await this.runDialogAction(button, async () => {
			const result = await api.createMachineToken(username, token, this.controller.signal);
			this.closeDetail();
			this.revealToken(result.token);
			const message = `New token for ${username} created. Copy it now; it cannot be shown again.`;
			this.setStatus(message);
			await this.load(message);
		});
	}

	async revokeMachineToken(username, token, button) {
		if (!await this.confirmDetail({title: 'Revoke ingestion token?', message: `Revoke the token ${token.name} for ${username}?`,
			details: 'This immediately prevents the token from authenticating new events.', confirmLabel: 'Revoke token', danger: true}))
			return;
		await this.runDialogAction(button, async () => {
			await api.revokeMachineToken(username, token.tokenId, this.controller.signal);
			await this.load(`Token ${token.name} revoked.`);
		});
	}

	async removeMachine(username, button) {
		if (!await this.confirmDetail({title: 'Remove machine?', message: `Remove machine ${username}?`,
			details: 'This machine has no active tokens and its identity mapping will be removed.',
			confirmLabel: 'Remove machine', danger: true})) return;
		await this.runDialogAction(button, async () => {
			await api.deleteMachine(username, this.controller.signal);
			await this.load(`Machine ${username} removed.`);
		});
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
		return [this.detailDialog, this.createUserDialog, this.createMachineDialog].find((dialog) => dialog.open) ?? null;
	}

	revealToken(token) {
		this.secretValue.value = token;
		const command = fail2banInstallCommand(window.location.origin);
		this.installCommand.value = command ?? '';
		this.installContainer.hidden = !command;
		this.installUnavailable.hidden = !!command;
		this.secret.hidden = false;
		this.secretValue.focus();
		this.secretValue.select();
	}

	hideSecret() {
		this.secretValue.value = '';
		this.installCommand.value = '';
		this.secret.hidden = true;
		this.closeDialogs();
	}

	closeDetail() {
		if (this.detailDialog.open) this.detailDialog.close();
		this.activeDetail = null;
	}

	closeDialogs() {
		this.dialogGeneration++;
		for (const dialog of [this.detailDialog, this.createUserDialog, this.createMachineDialog])
			if (dialog.open) dialog.close();
		this.activeDetail = null;
		this.confirmDialog.cancel();
	}

	async copyInstallCommand(field = this.installCommand) {
		try {
			await navigator.clipboard.writeText(field.value);
			this.setStatus('Installation command copied. Run it on the Fail2ban host.');
		} catch {
			field.focus();
			field.select();
			this.setStatus('Select and copy the installation command.');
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
			'Unable to complete the request. Check the values and try again.';
		this.setStatus(message);
	}

	destroy() {
		this.controller.abort();
		this.hideSecret();
		this.confirmDialog.destroy();
		this.root.hidden = true;
	}
}
