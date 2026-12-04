// SPDX-License-Identifier: AGPL-3.0-only
import {accountType, displayName, stateLabel} from './adminFormat.js';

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

export function renderUserTable(body, users, onManage) {
    const accounts = users.filter((user) => !user.roles.includes('Producer'));
    body.replaceChildren();
    if (accounts.length === 0) {
        const row = document.createElement('tr');
        const empty = cell(row, '', 'No user accounts have been created.');
        empty.colSpan = 5;
        empty.className = 'table-empty';
        body.append(row);
        return accounts.length;
    }
    for (const user of accounts) {
        const row = document.createElement('tr');
        cell(row, 'Name', displayName(user));
        cell(row, 'Username', user.username);
        cell(row, 'Account type', accountType(user.roles));
        const status = document.createElement('td');
        status.dataset.label = 'Status';
        badge(status, stateLabel(user.state), user.state);
        row.append(status);
        const actions = document.createElement('td');
        actions.dataset.label = 'Actions';
        const manage = document.createElement('button');
        manage.type = 'button';
        manage.className = 'button-ghost';
        manage.textContent = 'Manage';
        manage.setAttribute('aria-label', `Manage user ${user.username}`);
        manage.addEventListener('click', () => onManage(user));
        actions.append(manage);
        row.append(actions);
        body.append(row);
    }
    return accounts.length;
}
