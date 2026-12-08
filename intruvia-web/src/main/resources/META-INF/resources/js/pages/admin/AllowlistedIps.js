// SPDX-License-Identifier: AGPL-3.0-only
export function renderAllowlistedIps(body, items) {
    body.replaceChildren();
    if (items.length === 0) {
        const row = document.createElement('tr');
        const empty = document.createElement('td');
        empty.colSpan = 4;
        empty.className = 'table-empty';
        empty.textContent = 'No IP addresses are currently allowlisted.';
        row.append(empty);
        body.append(row);
        return;
    }
    for (const item of items) {
        const row = document.createElement('tr');
        cell(row, 'IP address', item.ip);
        cell(row, 'Comment', item.comment || '—');
        cell(row, 'Allowlisted at (UTC)', formatTimestamp(item.allowlistedAt));
        cell(row, 'Administrator', item.allowlistedBy || 'Unknown');
        body.append(row);
    }
}

function cell(row, label, value) {
    const item = document.createElement('td');
    item.dataset.label = label;
    item.textContent = value;
    row.append(item);
}

function formatTimestamp(value) {
    const date = new Date(value);
    return value && Number.isFinite(date.getTime()) ? date.toISOString() : 'Unknown';
}