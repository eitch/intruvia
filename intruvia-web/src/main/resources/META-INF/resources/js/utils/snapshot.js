// SPDX-License-Identifier: AGPL-3.0-only
export function snapshotModel(snapshot, since = null, windowDays = 1) {
    if (!Array.isArray(snapshot.items) || !/^(0|[1-9][0-9]*)$/.test(snapshot.cursor)) throw new Error('Unsupported snapshot response.');
    if (![1, 7, 30].includes(windowDays) || since != null && !Number.isFinite(Date.parse(since))) {
        throw new Error('Unsupported event window.');
    }
    const items = [...snapshot.items];
    for (const event of items) {
        if (event.schemaVersion !== 1 || typeof event.sequence !== 'string' || !/^[1-9][0-9]*$/.test(event.sequence)) {
            throw new Error('Unsupported event version or sequence.');
        }
    }
    items.sort((left, right) => {
        const a = BigInt(left.sequence), b = BigInt(right.sequence);
        return a < b ? -1 : a > b ? 1 : 0;
    });
    return {items, cursor: snapshot.cursor, since, windowDays, truncated: false};
}

export function windowCutoff(days, now = Date.now()) {
    if (![1, 7, 30].includes(days)) throw new Error('Unsupported event window.');
    return new Date(now - days * 24 * 60 * 60 * 1000).toISOString();
}
