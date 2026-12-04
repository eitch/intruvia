// SPDX-License-Identifier: AGPL-3.0-only
import {crowdsecInstallCommand} from '../crowdsecInstall.js';
import {fail2banInstallCommand} from '../fail2banInstall.js';

let setupSequence = 0;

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

function setupTabs(producer) {
    const prefix = `machine-setup-${++setupSequence}`;
    const tabs = element('div', '', 'machine-setup-tabs');
    tabs.setAttribute('role', 'tablist');
    tabs.setAttribute('aria-label', `${producer === 'crowdsec' ? 'CrowdSec' : 'Fail2ban'} setup method`);
    const quickTab = element('button', 'Quick setup', 'button-ghost');
    const manualTab = element('button', 'Manual configuration', 'button-ghost');
    const quickPanel = element('div', '', 'machine-setup-panel');
    const manualPanel = element('div', '', 'machine-setup-panel');
    quickTab.id = `${prefix}-quick-tab`;
    manualTab.id = `${prefix}-manual-tab`;
    quickPanel.id = `${prefix}-quick-panel`;
    manualPanel.id = `${prefix}-manual-panel`;
    quickTab.type = 'button';
    manualTab.type = 'button';
    quickTab.setAttribute('role', 'tab');
    manualTab.setAttribute('role', 'tab');
    quickTab.setAttribute('aria-controls', quickPanel.id);
    manualTab.setAttribute('aria-controls', manualPanel.id);
    quickPanel.setAttribute('role', 'tabpanel');
    manualPanel.setAttribute('role', 'tabpanel');
    quickPanel.setAttribute('aria-labelledby', quickTab.id);
    manualPanel.setAttribute('aria-labelledby', manualTab.id);
    quickPanel.tabIndex = 0;
    manualPanel.tabIndex = 0;
    tabs.append(quickTab, manualTab);

    function activate(name, focus = false) {
        const quickSelected = name === 'quick';
        quickTab.setAttribute('aria-selected', String(quickSelected));
        manualTab.setAttribute('aria-selected', String(!quickSelected));
        quickTab.tabIndex = quickSelected ? 0 : -1;
        manualTab.tabIndex = quickSelected ? -1 : 0;
        quickPanel.hidden = !quickSelected;
        manualPanel.hidden = quickSelected;
        if (focus) (quickSelected ? quickTab : manualTab).focus?.();
    }

    quickTab.addEventListener('click', () => activate('quick'));
    manualTab.addEventListener('click', () => activate('manual'));
    for (const [tab, index] of [[quickTab, 0], [manualTab, 1]]) {
        tab.addEventListener('keydown', (event) => {
            if (['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) event.preventDefault();
            else return;
            const next = event.key === 'Home' ? 'quick' : event.key === 'End' ? 'manual' :
                event.key === 'ArrowRight' ? (index === 0 ? 'manual' : 'quick') : (index === 0 ? 'manual' : 'quick');
            activate(next, true);
        });
    }
    activate('quick');
    return {tabs, quickPanel, manualPanel};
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

export default function MachineSetup({
                                         origin, source = 'fail2ban', declaredSource = '',
                                         onSourceChange = (_value) => {
                                         }, onSaveProducer, onCopyCommand = (_field) => {
    }
                                     }) {
    const section = element('section', '', 'dialog-section machine-setup');
    section.dataset.machineSetup = '';
    section.append(element('h3', 'Configure producer'));
    const sourceLabel = element('label', 'Show setup instructions for');
    const select = element('select');
    select.name = 'producer';
    select.setAttribute('aria-label', 'Show setup instructions for producer');
    for (const [value, label] of [['', 'Select producer'], ['fail2ban', 'Fail2ban'], ['crowdsec', 'CrowdSec']]) {
        const option = element('option', label);
        option.value = value;
        select.append(option);
    }
    select.value = source === 'crowdsec' || source === 'fail2ban' ? source : '';
    sourceLabel.append(select);
    const instructions = element('div', '', 'machine-setup-instructions');
    section.append(sourceLabel, instructions);
    let saveProducer;
    if (onSaveProducer) {
        saveProducer = element('button', 'Save producer type', 'button-primary');
        saveProducer.type = 'button';
        saveProducer.disabled = !select.value || select.value === declaredSource;
        saveProducer.addEventListener('click', () => onSaveProducer(select.value, saveProducer));
        section.append(saveProducer);
    }

    function render() {
        instructions.replaceChildren();
        if (saveProducer) saveProducer.disabled = !select.value || select.value === declaredSource;
        if (!select.value) {
            instructions.append(element('p', 'No producer type is declared for this machine. Select a producer to view its setup instructions, then save the declaration explicitly.',
                'caption'));
            return;
        }
        const {tabs, quickPanel, manualPanel} = setupTabs(select.value);
        instructions.append(tabs, quickPanel, manualPanel);
        if (select.value === 'crowdsec') {
            quickPanel.append(element('p', 'Run the command on the CrowdSec host. It prompts for the token privately and creates ' +
                '/etc/crowdsec/notifications/intruvia.yaml only if that file does not already exist. It does not change profiles or restart CrowdSec.', 'caption'));
            const command = crowdsecInstallCommand(origin);
            if (command) quickPanel.append(commandField(command, 'crowdsec', onCopyCommand));
            else quickPanel.append(element('p', 'Connect to Intruvia using HTTPS to generate a secure setup command. Do not send a token over HTTP.',
                'notice notice-warning'));
            manualPanel.append(element('p', 'Create or merge /etc/crowdsec/notifications/intruvia.yaml manually. Replace the origin and token placeholders, ' +
                'protect the token-containing file (for example, root-owned mode 0600), and keep TLS verification enabled.', 'caption'));
            manualPanel.append(configuration('HTTP plugin configuration',
                `type: http\nname: intruvia\nlog_level: info\nformat: |\n  {{ . | toJson }}\nurl: ${origin}/api/v1/crowdsec/events\nmethod: POST\nheaders:\n  Authorization: "Bearer <tokenId>:<tokenValue>"\n  Content-Type: application/json`));
            manualPanel.append(element('p', 'The plugin configuration alone does not deliver alerts; the profile and reload steps below are required with either setup method.', 'caption'));
            const followup = element('div', '', 'machine-setup-follow-up');
            followup.append(element('h4', 'Required after either setup method'),
                element('p', 'Add the notification and IP-scope condition to the profile that should send alerts. Merge these into the existing profile without replacing its filters, decisions, or other notifications.', 'caption'),
                configuration('Existing profile additions', 'filter: Alert.GetScope() == "Ip"\nnotifications:\n  - intruvia'),
                element('p', 'Then validate with cscli notifications test intruvia and reload or restart CrowdSec using your distribution’s service procedure. The one-line setup does not perform these required steps.', 'caption'));
            instructions.append(followup);
            return;
        }

        quickPanel.append(element('p', 'Run the command on the Fail2ban host with Bash, curl, Python 3, sudo, and an active event:ingest token for this machine. The command prompts for the token privately.',
            'caption'));
        const command = fail2banInstallCommand(origin);
        if (command) quickPanel.append(commandField(command, 'fail2ban', onCopyCommand));
        else quickPanel.append(element('p', 'Connect to Intruvia using HTTPS to generate a secure setup command.',
            'notice notice-warning'));
        manualPanel.append(element('p', 'Use this path when the quick installer does not fit your jail or service account. Preserve the jail’s existing actions and keep the PAT in a protected file, never in the jail configuration.', 'caption'),
            configuration('Install the action files', 'sudo install -d -o root -g root -m 0755 /usr/local/lib/intruvia\nsudo install -o root -g root -m 0644 intruvia_notify.py /usr/local/lib/intruvia/intruvia_notify.py\nsudo install -o root -g root -m 0644 intruvia.py /etc/fail2ban/action.d/intruvia.py'),
            configuration('Add Intruvia to the existing jail actions', `[sshd]\naction = %(action_)s\n         intruvia.py[endpoint="${origin}/api/v1/fail2ban/events"]`),
            element('p', 'Keep the actual existing action list (for example, %(action_mwl)s or custom actions) instead of replacing it with the example. Store tokenId:tokenValue in /etc/fail2ban/intruvia.pat with owner root and mode 0600; preserve TLS verification.', 'caption'),
            configuration('Validate and reload', 'sudo fail2ban-client -t\nsudo fail2ban-client reload\nsudo fail2ban-client get sshd actions'));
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
            select.value = value === 'crowdsec' || value === 'fail2ban' ? value : '';
            render();
            onSourceChange(select.value);
        }
    };
}