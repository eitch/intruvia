// SPDX-License-Identifier: AGPL-3.0-only
import {lastUsed, stateLabel, tokenExpiry} from './adminFormat.js';
import MachineSetup from './MachineSetup.js';

function element(tag, text = '', className = '') {
    const value = document.createElement(tag);
    if (text) value.textContent = text;
    if (className) value.className = className;
    return value;
}

function button(label, variant = 'ghost') {
    const value = element('button', label, `button-${variant}`);
    value.type = 'button';
    return value;
}

function addInfo(list, label, value) {
    list.append(element('dt', label), element('dd', value));
}

export default function MachineDialog(machine, {
    origin, source, onSourceChange, onClose, onCopyInstall, onSaveProducer,
    onCreateToken, onRevokeToken, onRemove
}) {
    const content = element('div', '', 'dialog-content');
    const heading = element('div', '', 'dialog-heading');
    const title = element('div');
    title.append(element('p', 'INGESTION SOURCE', 'eyebrow'));
    const titleHeading = element('h2', `Manage ${machine.username}`);
    titleHeading.id = 'admin-detail-title';
    title.append(titleHeading);
    const close = button('Close');
    close.setAttribute('aria-label', 'Close machine details');
    close.addEventListener('click', onClose);
    heading.append(title, close);
    content.append(heading);

    const info = element('dl', '', 'dialog-info');
    addInfo(info, 'Machine username', machine.username);
    addInfo(info, 'Instance ID', machine.instanceId || 'Not assigned');
    addInfo(info, 'Producer type', machine.producer ? producerLabel(machine.producer) : 'Not specified');
    addInfo(info, 'Status', stateLabel(machine.state));
    addInfo(info, 'Active tokens', String(machine.tokens.length));
    content.append(info);
    const status = element('p', '', 'dialog-status');
    status.dataset.dialogStatus = '';
    status.setAttribute('role', 'status');
    status.setAttribute('aria-live', 'polite');
    content.append(status);

    const identity = element('form', '', 'dialog-form');
    const identityLabel = element('label', 'Instance ID');
    const instance = element('input');
    instance.required = true;
    instance.maxLength = 128;
    instance.value = machine.instanceId || '';
    instance.setAttribute('aria-label', `Instance ID for ${machine.username}`);
    identityLabel.append(instance);
    const saveIdentity = button('Save machine identity', 'primary');
    saveIdentity.type = 'submit';
    identity.append(identityLabel, element('p', 'Identity changes affect newly ingested events immediately.', 'caption'), saveIdentity);
    identity.addEventListener('submit', (event) => {
        event.preventDefault();
        onSaveIdentity(instance.value, saveIdentity);
    });
    content.append(identity);

    const setup = MachineSetup({
        origin, source, declaredSource: machine.producer || '', onSourceChange, onSaveProducer,
        onCopyCommand: onCopyInstall
    });
    content.append(setup.element);

    const tokensSection = element('section', '', 'dialog-section');
    tokensSection.append(element('h3', 'Active tokens'));
    const tokenTable = element('table', '', 'admin-table token-table');
    const head = element('thead');
    const headerRow = element('tr');
    for (const label of ['Name', 'Expiry', 'Last used', 'Scope', 'Actions']) headerRow.append(element('th', label));
    head.append(headerRow);
    const body = element('tbody');
    if (machine.tokens.length === 0) {
        const row = element('tr');
        const empty = element('td', 'No active tokens.');
        empty.colSpan = 5;
        empty.className = 'table-empty';
        row.append(empty);
        body.append(row);
    }
    for (const token of machine.tokens) {
        const row = element('tr');
        const tokenName = element('td', token.name);
        tokenName.dataset.label = 'Name';
        const expiry = element('td', tokenExpiry(token));
        expiry.dataset.label = 'Expiry';
        const used = element('td', lastUsed(token));
        used.dataset.label = 'Last used';
        const scope = element('td', token.privileges.join(', '));
        scope.dataset.label = 'Scope';
        row.append(tokenName, expiry, used, scope);
        const actions = element('td');
        actions.dataset.label = 'Actions';
        const revoke = button('Revoke token', 'danger');
        revoke.addEventListener('click', () => onRevokeToken(token, revoke));
        actions.append(revoke);
        row.append(actions);
        body.append(row);
    }
    tokenTable.append(head, body);
    tokensSection.append(tokenTable);
    content.append(tokensSection);

    const rotation = element('section', '', 'dialog-section');
    rotation.append(element('h3', 'Issue another token'));
    rotation.append(element('p', 'Create and install a new token first, then revoke the old token above. ' +
        'Existing tokens remain active until revoked or expired.', 'caption'));
    const rotateForm = element('form', '', 'dialog-form token-create-form');
    const nameLabel = element('label', 'Token name');
    const name = element('input');
    name.required = true;
    name.maxLength = 64;
    name.value = 'rotation';
    name.setAttribute('aria-label', `New token name for ${machine.username}`);
    nameLabel.append(name);
    const daysLabel = element('label', 'Validity in days (0 = practical non-expiry)');
    const days = element('input');
    days.type = 'number';
    days.required = true;
    days.min = '0';
    days.max = '3650';
    days.value = '365';
    days.title = 'Enter 0 for practical non-expiry; maximum 3650 days.';
    days.setAttribute('aria-label', `New token validity in days for ${machine.username}`);
    daysLabel.append(days);
    const createToken = button('Create new token', 'primary');
    createToken.type = 'submit';
    rotateForm.append(nameLabel, daysLabel, createToken);
    rotateForm.addEventListener('submit', (event) => {
        event.preventDefault();
        onCreateToken({name: name.value, validDays: Number(days.value)}, createToken, setup.getSource());
    });
    rotation.append(rotateForm);
    content.append(rotation);

    if (machine.tokens.length === 0) {
        const removeSection = element('section', '', 'dialog-section dialog-danger-zone');
        const remove = button('Remove machine', 'danger');
        remove.addEventListener('click', () => onRemove(remove));
        removeSection.append(element('h3', 'Remove machine'), element('p', 'This machine has no active tokens and can be safely removed.', 'caption'), remove);
        content.append(removeSection);
    } else {
        content.append(element('p', 'Revoke all active tokens before removing this machine.', 'notice notice-muted'));
    }
    return content;
}

function producerLabel(producer) {
    return producer === 'crowdsec' ? 'CrowdSec' : producer === 'fail2ban' ? 'Fail2ban' : 'Not specified';
}
