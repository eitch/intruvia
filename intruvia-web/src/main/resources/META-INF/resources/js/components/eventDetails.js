// SPDX-License-Identifier: AGPL-3.0-only
import {formatNumber, formatTime, hasCoordinates, locationText, unmappedReason} from '../utils/format.js';

export function eventSourceName(event) {
    if (event.source?.type === 'crowdsec') return 'CrowdSec';
    if (event.source?.type === 'fail2ban') return 'Fail2ban';
    return event.source?.type || 'Unknown source';
}

export function eventDetails(event) {
    const details = document.createElement('dl');
    const geo = event.geo || {};
    const ip = event.subject?.ip;
    const fields = [
        ['IP', ip || 'Unknown'], ['Server', event.source?.instanceId || 'Unknown'],
        ['Source', eventSourceName(event)]
    ];
    if (event.source?.type === 'crowdsec') {
        fields.push(['Scenario', event.attributes?.crowdsec?.scenario || 'Unknown']);
        if (event.attributes?.crowdsec?.alertId != null)
            fields.push(['Alert ID', String(event.attributes.crowdsec.alertId)]);
    } else if (event.source?.type === 'fail2ban') {
        fields.push(['Jail', event.attributes?.fail2ban?.jail || 'Unknown']);
    }
    fields.push(['Occurred', formatTime(event.occurredAt)],
        ['Received', formatTime(event.receivedAt)], ['Location', locationText(geo)],
        ['Map status', hasCoordinates(event) ? 'Mapped' : unmappedReason(event)]);
    if (Number.isFinite(geo.accuracyRadiusKm)) fields.push(['Accuracy radius', `${formatNumber(geo.accuracyRadiusKm)} km`]);
    for (const [label, value] of fields) {
        const term = document.createElement('dt');
        term.textContent = label;
        const description = document.createElement('dd');
        description.textContent = value;
        details.append(term, description);
    }
    for (const link of ipThreatLinks(ip))
        appendLink(details, 'Threat intelligence', link);
    return details;
}

export function ipThreatLinks(ip) {
    if (!isIpLiteral(ip)) return [];
    const pathIp = encodeURIComponent(ip);
    return [
        ['CrowdSec CTI', `https://app.crowdsec.net/cti/${pathIp}`],
        ['Shodan', `https://shodan.io/host/${pathIp}`]
    ].map(([text, href]) => {
        const link = document.createElement('a');
        link.href = href;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        link.textContent = text;
        return link;
    });
}

function appendLink(details, label, link) {
    const term = document.createElement('dt');
    term.textContent = label;
    const description = document.createElement('dd');
    description.append(link);
    details.append(term, description);
}

function isIpLiteral(value) {
    return typeof value === 'string' && (isIpv4(value) || isIpv6(value));
}

function isIpv4(value) {
    const parts = value.split('.');
    return parts.length === 4 && parts.every((part) => /^(0|[1-9]\d{0,2})$/.test(part) && Number(part) <= 255);
}

function isIpv6(value) {
    if (value.length > 45 || !value.includes(':') || !/^[\da-f:.]+$/i.test(value)) return false;
    let address = value;
    if (address.includes('.')) {
        const lastColon = address.lastIndexOf(':');
        if (lastColon < 0 || !isIpv4(address.slice(lastColon + 1))) return false;
        address = `${address.slice(0, lastColon)}:0:0`;
    }
    const compression = address.indexOf('::');
    if (compression !== address.lastIndexOf('::')) return false;
    const groupList = (part) => {
        if (!part) return [];
        const groups = part.split(':');
        return groups.every((group) => /^[\da-f]{1,4}$/i.test(group)) ? groups : null;
    };
    if (compression >= 0) {
        const left = groupList(address.slice(0, compression));
        const right = groupList(address.slice(compression + 2));
        return left !== null && right !== null && left.length + right.length < 8;
    }
    const groups = groupList(address);
    return groups !== null && groups.length === 8;
}
