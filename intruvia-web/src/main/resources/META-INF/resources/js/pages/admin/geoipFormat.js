// SPDX-License-Identifier: AGPL-3.0-only
const countFormat = new Intl.NumberFormat(undefined, {maximumFractionDigits: 0});

export function formatCount(value) {
    return Number.isFinite(value) && value >= 0 ? countFormat.format(value) : 'Unknown';
}

export function formatAge(seconds) {
    if (!Number.isFinite(seconds)) return 'Unknown';
    if (seconds < 0) return 'Clock skew';
    let remaining = Math.floor(seconds);
    const parts = [];
    for (const [unit, size] of [['day', 86400], ['hour', 3600], ['minute', 60]]) {
        const amount = Math.floor(remaining / size);
        if (amount > 0) {
            parts.push(`${amount} ${unit}${amount === 1 ? '' : 's'}`);
            remaining %= size;
        }
        if (parts.length === 2) break;
    }
    if (parts.length < 2 && remaining > 0) parts.push(`${remaining} second${remaining === 1 ? '' : 's'}`);
    return parts.join(' ') || '0 seconds';
}

export function statusLabel(status = {}) {
    if (!status.configured) return 'Not configured';
    if (!status.available) return 'Unavailable';
    if (status.updateFailed) return 'Available · update failed';
    if (status.stale) return 'Available · stale';
    return 'Available';
}