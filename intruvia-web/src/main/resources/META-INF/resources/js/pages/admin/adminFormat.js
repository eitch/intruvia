// SPDX-License-Identifier: AGPL-3.0-only
import {formatTime} from '../../utils/format.js';

const PRACTICAL_NON_EXPIRY = '9999-12-31T23:59:59Z';

export function accountType(roles = []) {
    if (roles.includes('Admin')) return 'Administrator';
    return roles.includes('Viewer') ? 'Viewer' : 'Unknown';
}

export function displayName(user) {
    const name = [user.firstName, user.lastName].filter((part) => typeof part === 'string' && part.trim())
        .map((part) => part.trim()).join(' ');
    return name || user.username;
}

export function tokenExpiry(token) {
    return token.validTo === PRACTICAL_NON_EXPIRY ?
        'Practically does not expire (through 9999-12-31 UTC)' : `Expires ${formatTime(token.validTo)}`;
}

export function lastUsed(token) {
    return token.lastUsed ? `Last used ${formatTime(token.lastUsed)}` : 'Never used';
}

export function stateLabel(state) {
    return ({ENABLED: 'Enabled', DISABLED: 'Disabled', MISSING: 'Missing account'})[state] || 'Unknown';
}
