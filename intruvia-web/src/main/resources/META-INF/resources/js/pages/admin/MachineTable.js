// SPDX-License-Identifier: AGPL-3.0-only
import {stateLabel} from './adminFormat.js';

function cell(row, label, value) {
    const td = document.createElement('td');
    td.dataset.label = label;
    td.textContent = value;
    row.append(td);
    return td;
}

function badge(parent, label, kind) {
    const value = document.createElement('span');
    value.className = `status-badge status-${kind.toLowerCase()}`;
    value.textContent = label;
    parent.append(value);
}

export function renderMachineTable(body, machines, onManage, onSearchMachine = () => {
}) {
    body.replaceChildren();
    if (machines.length === 0) {
        const row = document.createElement('tr');
        const empty = cell(row, '', 'No machines have been configured.');
        empty.colSpan = 6;
        empty.className = 'table-empty';
        body.append(row);
        return machines.length;
    }
    for (const machine of machines) {
        const row = document.createElement('tr');
        cell(row, 'Machine', machine.username);
        const identity = document.createElement('td');
        identity.dataset.label = 'Instance ID';
        if (machine.instanceId) {
            const search = document.createElement('button');
            search.type = 'button';
            search.className = 'machine-search-link';
            search.textContent = machine.instanceId;
            search.setAttribute('aria-label', `Search retained events for machine ${machine.instanceId}`);
            search.addEventListener('click', () => onSearchMachine(machine.instanceId));
            identity.append(search);
        } else badge(identity, 'Not assigned', 'missing');
        row.append(identity);
        cell(row, 'Producer', producerLabel(machine.producer));
        const status = document.createElement('td');
        status.dataset.label = 'Status';
        badge(status, stateLabel(machine.state), machine.state);
        row.append(status);
        cell(row, 'Tokens', String(machine.tokens.length));
        const actions = document.createElement('td');
        actions.dataset.label = 'Actions';
        const manage = document.createElement('button');
        manage.type = 'button';
        manage.className = 'button-ghost';
        manage.textContent = 'Manage';
        manage.setAttribute('aria-label', `Manage machine ${machine.username}`);
        manage.addEventListener('click', () => onManage(machine));
        actions.append(manage);
        row.append(actions);
        body.append(row);
    }
    return machines.length;
}

function cellValue(parent, value) {
    parent.textContent = value;
}

function producerLabel(producer) {
    return producer === 'crowdsec' ? 'CrowdSec' : producer === 'fail2ban' ? 'Fail2ban' : 'Not specified';
}
