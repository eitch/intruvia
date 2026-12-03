// SPDX-License-Identifier: AGPL-3.0-only
import {crowdsecInstallCommand} from '../crowdsecInstall.js';
import {fail2banInstallCommand} from '../fail2banInstall.js';

function element(tag, text = '', className = '') {
	const value = document.createElement(tag);
	if (text) value.textContent = text;
	if (className) value.className = className;
	return value;
}

function configuration(title, text) {
	const wrapper = element('div', '', 'machine-setup-configuration');
	wrapper.append(element('h4', title));
	const code = element('pre');
	code.append(element('code', text));
	wrapper.append(code);
	return wrapper;
}

function commandField(command, producer, onCopyCommand) {
	const wrapper = element('div', '', 'machine-setup-command');
	const field = element('textarea');
	field.readOnly = true;
	field.rows = producer === 'crowdsec' ? 3 : 4;
	field.value = command;
	field.dataset.producer = producer;
	field.setAttribute('aria-label', `${producer === 'crowdsec' ? 'CrowdSec' : 'Fail2ban'} setup command`);
	const copy = element('button', 'Copy setup command', 'button-ghost');
	copy.type = 'button';
	copy.addEventListener('click', () => onCopyCommand(field));
	wrapper.append(field, copy);
	return wrapper;
}

export default function MachineSetup({origin, source = 'fail2ban', onSourceChange = (_value) => {},
	onCopyCommand = (_field) => {}}) {
	const section = element('section', '', 'dialog-section machine-setup');
	section.dataset.machineSetup = '';
	section.append(element('h3', 'Configure producer'));
	const sourceLabel = element('label', 'Producer');
	const select = element('select');
	select.name = 'producer';
	select.setAttribute('aria-label', 'Ingestion producer');
	for (const [value, label] of [['fail2ban', 'Fail2ban'], ['crowdsec', 'CrowdSec']]) {
		const option = element('option', label);
		option.value = value;
		select.append(option);
	}
	select.value = source === 'crowdsec' ? 'crowdsec' : 'fail2ban';
	sourceLabel.append(select);
	const instructions = element('div', '', 'machine-setup-instructions');
	section.append(sourceLabel, instructions);

	function render() {
		instructions.replaceChildren();
		if (select.value === 'crowdsec') {
			instructions.append(element('p', 'Run the command on the CrowdSec host. It prompts for the token privately and creates ' +
				'/etc/crowdsec/notifications/http.yaml only if that file does not already exist. It does not change profiles or restart CrowdSec.', 'caption'));
			const command = crowdsecInstallCommand(origin);
			if (command) instructions.append(commandField(command, 'crowdsec', onCopyCommand));
			else instructions.append(element('p', 'Connect to Intruvia using HTTPS to generate a secure setup command. Do not send a token over HTTP.',
				'notice notice-warning'));
			instructions.append(configuration('HTTP plugin configuration',
				`type: http\nname: intruvia\nlog_level: info\nformat: |\n  {{ . | toJson }}\nurl: ${origin}/api/v1/crowdsec/events\nmethod: POST\nheaders:\n  Authorization: "Bearer <tokenId>:<tokenValue>"\n  Content-Type: application/json`));
			instructions.append(element('p', 'The command writes the token into this file with mode 0600. Keep TLS verification enabled and replace the placeholder only when configuring manually.',
				'caption'));
			instructions.append(configuration('Add to an existing profile',
				'filter: Alert.GetScope() == "Ip"\nnotifications:\n  - intruvia'));
			instructions.append(element('p', 'Merge the IP-scope condition and notification into the existing profile; preserve its current filter, decisions, and other notifications. Validate with cscli notifications test intruvia, then reload CrowdSec manually.',
				'caption'));
			return;
		}

		instructions.append(element('p', 'Run the command on the Fail2ban host with Bash, curl, Python 3, sudo, and an active event:ingest token for this machine. The command prompts for the token privately.',
			'caption'));
		const command = fail2banInstallCommand(origin);
		if (command) instructions.append(commandField(command, 'fail2ban', onCopyCommand));
		else instructions.append(element('p', 'Connect to Intruvia using HTTPS to generate a secure setup command.',
			'notice notice-warning'));
	}

	select.addEventListener('change', () => {
		render();
		onSourceChange(select.value);
	});
	render();
	return {
		element: section,
		getSource: () => select.value,
		setSource: (value) => {
			select.value = value === 'crowdsec' ? 'crowdsec' : 'fail2ban';
			render();
			onSourceChange(select.value);
		}
	};
}