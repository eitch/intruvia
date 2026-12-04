// SPDX-License-Identifier: AGPL-3.0-only
function safeCount(value) {
    return Number.isFinite(value) && value >= 0 ? value : 0;
}

export function sharePercent(count, total) {
    return total > 0 ? Math.round(safeCount(count) / safeCount(total) * 1000) / 10 : 0;
}

export function rankingRows(entries, total) {
    if (!Array.isArray(entries)) return [];
    return entries.map((entry, index) => {
        const key = typeof entry?.key === 'string' && entry.key ? entry.key : `unknown-${index + 1}`;
        const label = typeof entry?.label === 'string' && entry.label ? entry.label : key;
        return {
            key,
            label,
            count: safeCount(entry?.count),
            share: sharePercent(entry?.count, total),
            country: typeof entry?.country === 'string' ? entry.country : '',
            lastSeenAt: typeof entry?.lastSeenAt === 'string' ? entry.lastSeenAt : ''
        };
    });
}

export function hourLabel(value) {
    const date = new Date(value);
    return Number.isFinite(date.getTime()) ? `${String(date.getUTCHours()).padStart(2, '0')}:00` : 'Unknown hour';
}

export function activityBars(buckets) {
    if (!Array.isArray(buckets)) return [];
    const counts = buckets.map((bucket) => safeCount(bucket?.count));
    const maximum = Math.max(0, ...counts);
    return buckets.map((bucket, index) => ({
        hour: typeof bucket?.hour === 'string' ? bucket.hour : '',
        label: hourLabel(bucket?.hour),
        count: counts[index],
        height: maximum ? counts[index] / maximum * 100 : 0
    }));
}
