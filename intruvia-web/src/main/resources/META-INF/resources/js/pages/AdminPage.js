// SPDX-License-Identifier: AGPL-3.0-only
import * as api from '../api/viewer.js';
import {fail2banInstallCommand} from './fail2banInstall.js';

export default class AdminPage {
	constructor(root, username, sessionEnded) {
		this.root = root;
		this.username = username;
		this.sessionEnded = sessionEnded;
		this.controller = new AbortController();
		this.status = root.querySelector('#admin-status');
		this.users = root.querySelector('#admin-users');
		this.machines = root.querySelector('#admin-machines');
		this.secret = root.querySelector('#issued-secret');
		this.secretValue = root.querySelector('#issued-token');
		this.installCommand = root.querySelector('#install-command');
		this.installContainer = root.querySelector('#install-command-container');
		this.installUnavailable = root.querySelector('#install-unavailable');
		this.tabs = [root.querySelector('#users-tab'), root.querySelector('#machines-tab')];
		for (const tab of this.tabs) {
			tab.addEventListener('click', () => this.selectTab(tab), {signal: this.controller.signal});
			tab.addEventListener('keydown', (event) => this.tabKeydown(event), {signal: this.controller.signal});
		}
		root.querySelector('#create-user-form').addEventListener('submit', (event) => this.createUser(event),
			{signal: this.controller.signal});
		root.querySelector('#create-machine-form').addEventListener('submit', (event) => this.createMachine(event),
			{signal: this.controller.signal});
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
			const [users, machines] = await Promise.all([api.getUsers(this.controller.signal), api.getMachines(this.controller.signal)]);
			if (this.controller.signal.aborted) return;
			this.renderUsers(users.users);
			this.renderMachines(machines.machines);
			this.status.textContent = message ?? 'Changes take effect immediately. Ingestion tokens are shown only when created.';
		} catch (error) {
			this.handleError(error);
		}
	}

	async createUser(event) {
		event.preventDefault();
		const form = event.currentTarget;
		const values = new FormData(form);
		const button = form.querySelector('button[type="submit"]');
		button.disabled = true;
		try {
			await api.createUser(Object.fromEntries(values), this.controller.signal);
			form.reset();
			form.closest('details').open = false;
			this.status.textContent = 'Account created.';
			await this.load('Account created.');
		} catch (error) {
			this.handleError(error);
		} finally {
			button.disabled = false;
		}
	}

	async createMachine(event) {
		event.preventDefault();
		if (!this.confirmReplaceSecret()) return;
		const form = event.currentTarget;
		const values = new FormData(form);
		const button = form.querySelector('button[type="submit"]');
		button.disabled = true;
		try {
			const machineId = values.get('machineId');
			const result = await api.createMachine({
				username: values.get('username') || machineId, instanceId: values.get('instanceId') || machineId,
				tokenName: values.get('tokenName') || machineId.slice(0, 64),
				validDays: Number(values.get('validDays'))
			}, this.controller.signal);
			form.reset();
			form.querySelector('details').open = false;
			form.closest('details').open = false;
			this.revealToken(result.token);
			this.status.textContent = `Machine ${result.username} is ready. Copy its token now.`;
			await this.load(`Machine ${result.username} is ready. Copy its token now; it cannot be shown again.`);
		} catch (error) {
			this.handleError(error);
		} finally {
			button.disabled = false;
		}
	}

	renderUsers(users) {
		this.users.replaceChildren();
		const accounts = users.filter((entry) => !entry.roles.includes('Producer'));
		if (accounts.length === 0) {
			const empty = document.createElement('li');
			empty.textContent = 'No viewer accounts have been created.';
			this.users.append(empty);
		}
		for (const user of accounts) {
			const item = document.createElement('li');
			const details = document.createElement('p');
			details.textContent = `${user.username} · ${user.firstName ?? ''} ${user.lastName ?? ''} · ${user.roles.join(', ')} · ${user.state}`;
			item.append(details);

			const passwordForm = document.createElement('form');
			const password = document.createElement('input');
			password.type = 'password';
			password.autocomplete = 'new-password';
			password.required = true;
			password.maxLength = 1024;
			password.setAttribute('aria-label', `New password for ${user.username}`);
			const savePassword = this.button('Set password');
			savePassword.type = 'submit';
			passwordForm.append(password, savePassword);
			passwordForm.addEventListener('submit', async (event) => {
				event.preventDefault();
				savePassword.disabled = true;
				try {
					await api.setUserPassword(user.username, password.value, this.controller.signal);
					password.value = '';
					this.status.textContent = `Password updated for ${user.username}.`;
				} catch (error) {
					this.handleError(error);
				} finally { savePassword.disabled = false; }
			});
			const management = this.details('Manage user');
			management.append(passwordForm);

			if (user.username !== this.username) {
				const state = user.state === 'ENABLED' ? 'DISABLED' : 'ENABLED';
				const changeState = this.button(user.state === 'ENABLED' ? 'Disable account' : 'Enable account');
				changeState.addEventListener('click', () => this.perform(async () => {
					await api.setUserState(user.username, state, this.controller.signal);
					await this.load(`Account ${user.username} updated.`);
				}));
				management.append(changeState);
			}
			if (!user.roles.includes('Admin') && user.username !== this.username) {
				const remove = this.button('Delete account', 'danger');
				remove.addEventListener('click', () => this.perform(async () => {
					if (!window.confirm(`Delete the account ${user.username}?`)) return;
					await api.deleteUser(user.username, this.controller.signal);
					await this.load(`Account ${user.username} deleted.`);
				}));
				management.append(remove);
			}
			item.append(management);
			this.users.append(item);
		}
	}

	renderMachines(machines) {
		this.machines.replaceChildren();
		if (machines.length === 0) {
			const empty = document.createElement('li');
			empty.textContent = 'No machines have been configured.';
			this.machines.append(empty);
		}
		for (const machine of machines) {
			const item = document.createElement('li');
			const title = document.createElement('p');
			title.textContent = `${machine.username} · ${machine.state}${machine.instanceId ? ` · ${machine.instanceId}` : ' · not assigned'}`;
			item.append(title);

			const mappingForm = document.createElement('form');
			const instance = document.createElement('input');
			instance.required = true;
			instance.maxLength = 128;
			instance.value = machine.instanceId;
			instance.setAttribute('aria-label', `Instance ID for ${machine.username}`);
			const saveMapping = this.button('Save machine identity');
			saveMapping.type = 'submit';
			mappingForm.append(instance, saveMapping);
			mappingForm.addEventListener('submit', async (event) => {
				event.preventDefault();
				saveMapping.disabled = true;
				try {
					await api.setMachineIdentity(machine.username, instance.value, this.controller.signal);
					await this.load(`Identity updated for ${machine.username}; ingestion uses it immediately.`);
				} catch (error) {
					this.handleError(error);
				} finally { saveMapping.disabled = false; }
			});
			const identity = this.details('Edit machine identity');
			identity.append(mappingForm);
			item.append(identity);

			const install = this.details('Install Fail2ban');
			install.className = 'admin-install';
			const guidance = document.createElement('p');
			guidance.className = 'caption';
			guidance.textContent = 'Run on the Fail2ban host with an active token for this machine. Tokens cannot be recovered; ' +
				'if you no longer have one, rotate the token and copy the new one.';
			install.append(guidance);
			const command = fail2banInstallCommand(window.location.origin);
			if (command) {
				const field = document.createElement('textarea');
				field.readOnly = true;
				field.rows = 4;
				field.value = command;
				field.setAttribute('aria-label', `Fail2ban installation command for ${machine.username}`);
				const copy = this.button('Copy installation command');
				copy.addEventListener('click', () => this.copyInstallCommand(field));
				install.append(field, copy);
			} else {
				const unavailable = document.createElement('p');
				unavailable.textContent = 'Connect to Intruvia using HTTPS to generate a secure installation command.';
				install.append(unavailable);
			}
			item.append(install);

			const tokens = document.createElement('ul');
			if (machine.tokens.length === 0) {
				const empty = document.createElement('li');
				empty.textContent = 'No active tokens.';
				tokens.append(empty);
			}
			for (const token of machine.tokens) {
				const tokenItem = document.createElement('li');
				const tokenDetails = document.createElement('span');
				const expiry = token.validTo === '9999-12-31T23:59:59Z' ?
					'practically does not expire (through 9999-12-31 UTC)' : `expires ${new Date(token.validTo).toLocaleString()}`;
				tokenDetails.textContent = `${token.name} · ${expiry} · ${token.privileges.join(', ')}`;
				const revoke = this.button('Revoke token', 'danger');
				revoke.addEventListener('click', () => this.perform(async () => {
					if (!window.confirm(`Revoke the token ${token.name} for ${machine.username}?`)) return;
					await api.revokeMachineToken(machine.username, token.tokenId, this.controller.signal);
					await this.load(`Token ${token.name} revoked.`);
				}));
				tokenItem.append(tokenDetails, revoke);
				tokens.append(tokenItem);
			}
			item.append(tokens);

			const rotateForm = document.createElement('form');
			const name = document.createElement('input');
			name.required = true;
			name.maxLength = 64;
			name.value = 'rotation';
			name.setAttribute('aria-label', `New token name for ${machine.username}`);
			const days = document.createElement('input');
			days.type = 'number';
			days.required = true;
			days.min = '0';
			days.max = '3650';
			days.value = '365';
			days.title = 'Enter 0 for practical non-expiry; maximum 3650 days.';
			days.setAttribute('aria-label', `New token validity in days for ${machine.username}`);
			const rotate = this.button('Create new token');
			rotate.type = 'submit';
			const nameLabel = document.createElement('label');
			nameLabel.textContent = 'Token name';
			nameLabel.append(name);
			const daysLabel = document.createElement('label');
			daysLabel.textContent = 'Validity in days (0 = practical non-expiry)';
			daysLabel.append(days);
			rotateForm.append(nameLabel, daysLabel, rotate);
			rotateForm.addEventListener('submit', async (event) => {
				event.preventDefault();
				if (!this.confirmReplaceSecret()) return;
				rotate.disabled = true;
				try {
					const result = await api.createMachineToken(machine.username,
						{name: name.value, validDays: Number(days.value)}, this.controller.signal);
					this.revealToken(result.token);
					await this.load(`New token for ${machine.username} created. Copy it now; it cannot be shown again.`);
				} catch (error) {
					this.handleError(error);
				} finally { rotate.disabled = false; }
			});
			const rotation = this.details('Rotate token');
			const rotationGuidance = document.createElement('p');
			rotationGuidance.className = 'caption';
			rotationGuidance.textContent = 'Create and install a new token first, then revoke the old token above. ' +
				'Existing tokens remain active until revoked or expired.';
			rotation.append(rotationGuidance, rotateForm);
			item.append(rotation);

			if (machine.tokens.length === 0) {
				const remove = this.button('Remove machine', 'danger');
				remove.addEventListener('click', () => this.perform(async () => {
					if (!window.confirm(`Remove machine ${machine.username}?`)) return;
					await api.deleteMachine(machine.username, this.controller.signal);
					await this.load(`Machine ${machine.username} removed.`);
				}));
				item.append(remove);
			}
			this.machines.append(item);
		}
	}

	async perform(action) {
		try { await action(); }
		catch (error) { this.handleError(error); }
	}

	confirmReplaceSecret() {
		return this.secret.hidden || window.confirm('Issuing a new token will discard the token currently displayed. Have you saved it securely?');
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
	}

	async copyInstallCommand(field = this.installCommand) {
		try {
			await navigator.clipboard.writeText(field.value);
			this.status.textContent = 'Installation command copied. Run it on the Fail2ban host.';
		} catch {
			field.focus();
			field.select();
			this.status.textContent = 'Select and copy the installation command.';
		}
	}

	async copyToken() {
		try {
			await navigator.clipboard.writeText(this.secretValue.value);
			this.status.textContent = 'Token copied. Store it securely; it will not be shown again.';
		} catch {
			this.secretValue.focus();
			this.secretValue.select();
			this.status.textContent = 'Select and copy the token, then store it securely.';
		}
	}

	button(label, variant = 'ghost') {
		const button = document.createElement('button');
		button.type = 'button';
		button.className = `button-${variant}`;
		button.textContent = label;
		return button;
	}

	details(label) {
		const details = document.createElement('details');
		const summary = document.createElement('summary');
		summary.textContent = label;
		details.append(summary);
		return details;
	}

	handleError(error) {
		if (error.name === 'AbortError') return;
		if (error.status === 401) {
			this.sessionEnded();
			return;
		}
		this.status.textContent = error.status === 403 ? 'Administrator access is required.' :
			error.status === 409 ? 'That username or machine identity may already be in use, or the password may not meet the configured policy.' :
			'Unable to complete the request. Check the values and try again.';
	}

	destroy() {
		this.controller.abort();
		this.hideSecret();
		this.root.hidden = true;
	}
}
