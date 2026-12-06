// SPDX-License-Identifier: AGPL-3.0-only
export function firewallFeedUrls(origin = globalThis.location.origin) {
    const base = new URL('/api/v1/firewall/ips/', origin);
    return {
        ipv4: new URL('ipv4', base).href,
        ipv6: new URL('ipv6', base).href
    };
}

export function renderFirewallFeedTokens(body, tokens, onRevoke) {
    body.replaceChildren();
    if (tokens.length === 0) {
        const row = document.createElement('tr');
        const empty = document.createElement('td');
        empty.colSpan = 4;
        empty.className = 'table-empty';
        empty.textContent = 'No firewall feed tokens have been issued.';
        row.append(empty);
        body.append(row);
        return;
    }
    for (const token of tokens) {
        const row = document.createElement('tr');
        cell(row, 'Client', token.name);
        cell(row, 'Valid until', practicalNonExpiry(token.validTo) ? 'Practical non-expiry' : token.validTo);
        cell(row, 'Last used', token.lastUsed || 'Never');
        const actions = document.createElement('td');
        actions.dataset.label = 'Actions';
        const revoke = document.createElement('button');
        revoke.type = 'button';
        revoke.className = 'button-danger';
        revoke.textContent = 'Revoke';
        revoke.setAttribute('aria-label', `Revoke firewall feed token ${token.name}`);
        revoke.addEventListener('click', () => onRevoke(token, revoke));
        actions.append(revoke);
        row.append(actions);
        body.append(row);
    }
}

function cell(row, label, value) {
    const item = document.createElement('td');
    item.dataset.label = label;
    item.textContent = value;
    row.append(item);
}

function practicalNonExpiry(value) {
    return Number.isFinite(Date.parse(value)) && new Date(value).getUTCFullYear() >= 9999;
}