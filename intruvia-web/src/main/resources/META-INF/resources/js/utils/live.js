// SPDX-License-Identifier: AGPL-3.0-only
// Cursor stays a decimal string; only advance after the view has applied the candidate model.
export function applyFrame(model, frame, since = model.since) {
    if (frame.version !== 1 || frame.type !== 'event.created' || typeof frame.sequence !== 'string' ||
        !(/^[1-9][0-9]*$/).test(frame.sequence) || frame.event?.schemaVersion !== 1 ||
        frame.event.sequence !== frame.sequence || typeof frame.event.id !== 'string' || !frame.event.id ||
        !Number.isFinite(Date.parse(frame.event.occurredAt))) {
        throw new Error('Unsupported live event.');
    }
    if (BigInt(frame.sequence) <= BigInt(model.cursor)) return null;
    if (model.items.some((event) => event.id === frame.event.id)) throw new Error('Inconsistent live event identity.');
    const included = since == null || Date.parse(frame.event.occurredAt) >= Date.parse(since);
    const items = included ? [...model.items, frame.event] : model.items;
    return {
        model: {...model, items, cursor: frame.sequence, since},
        event: included ? frame.event : null,
        evicted: null
    };
}
