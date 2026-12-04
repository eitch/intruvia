// SPDX-License-Identifier: AGPL-3.0-only
import {accountType, displayName, stateLabel} from './adminFormat.js';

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

function infoList(fields) {
    const list = element('dl', '', 'dialog-info');
    for (const [label, value] of fields) {
        list.append(element('dt', label), element('dd', value));
    }
    return list;
}

export default function UserDialog(user, {currentUsername, onClose, onSetPassword, onSetState, onDelete}) {
    const content = element('div', '', 'dialog-content');
    const heading = element('div', '', 'dialog-heading');
    const title = element('div');
    title.append(element('p', 'VIEWER ACCESS', 'eyebrow'));
    const titleHeading = element('h2', `Manage ${displayName(user)}`);
    titleHeading.id = 'admin-detail-title';
    title.append(titleHeading);
    const close = button('Close');
    close.setAttribute('aria-label', 'Close user details');
    close.addEventListener('click', onClose);
    heading.append(title, close);
    content.append(heading, infoList([
        ['Username', user.username], ['Account type', accountType(user.roles)], ['Roles', user.roles.join(', ')],
        ['Status', stateLabel(user.state)]
    ]));
    const status = element('p', '', 'dialog-status');
    status.dataset.dialogStatus = '';
    status.setAttribute('role', 'status');
    status.setAttribute('aria-live', 'polite');
    content.append(status);

    const passwordForm = element('form', '', 'dialog-form');
    const passwordLabel = element('label', `New password for ${user.username}`);
    const password = element('input');
    password.type = 'password';
    password.autocomplete = 'new-password';
    password.required = true;
    password.maxLength = 1024;
    password.setAttribute('aria-label', `New password for ${user.username}`);
    passwordLabel.append(password);
    const passwordActions = element('div', '', 'dialog-actions');
    const savePassword = button('Set password', 'primary');
    savePassword.type = 'submit';
    passwordActions.append(savePassword);
    passwordForm.append(passwordLabel, passwordActions);
    passwordForm.addEventListener('submit', (event) => {
        event.preventDefault();
        onSetPassword(password.value, savePassword, () => {
            password.value = '';
        });
    });
    content.append(passwordForm);

    const actions = element('div', '', 'dialog-actions');
    if (user.username !== currentUsername) {
        const enabled = user.state === 'ENABLED';
        const changeState = button(enabled ? 'Disable account' : 'Enable account');
        changeState.addEventListener('click', () => onSetState(enabled ? 'DISABLED' : 'ENABLED', changeState));
        actions.append(changeState);
        if (!user.roles.includes('Admin')) {
            const remove = button('Delete account', 'danger');
            remove.addEventListener('click', () => onDelete(remove));
            actions.append(remove);
        }
    }
    if (actions.childElementCount) content.append(actions);
    return content;
}
