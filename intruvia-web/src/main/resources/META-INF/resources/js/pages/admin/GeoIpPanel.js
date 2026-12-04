// SPDX-License-Identifier: AGPL-3.0-only
import {formatTime} from '../../utils/format.js';
import {formatAge, formatCount, statusLabel} from './geoipFormat.js';

const OUTCOMES = ['FOUND', 'NOT_FOUND', 'NON_PUBLIC', 'UNAVAILABLE', 'ERROR'];

export default class GeoIpPanel {
    constructor(root) {
        this.root = root;
        this.message = root.querySelector('#geoip-message');
        this.state = root.querySelector('#geoip-state');
        this.networkCount = root.querySelector('#geoip-network-count');
        this.age = root.querySelector('#geoip-age');
        this.loadedAt = root.querySelector('#geoip-loaded-at');
        this.lookups = root.querySelector('#geoip-lookups');
    }

    loading() {
        this.message.textContent = 'Loading live GeoIP database status…';
    }

    render(status) {
        const label = statusLabel(status);
        this.state.textContent = label;
        this.networkCount.textContent = status.networkCount == null ?
            status.available ? 'Counting…' : '—' : formatCount(status.networkCount);
        this.age.textContent = formatAge(status.databaseAgeSeconds);
        this.loadedAt.textContent = formatTime(status.lastSuccessfulLoadAt);
        this.setText('#geoip-edition', status.databaseEdition || '—');
        this.setText('#geoip-description', status.description || '—');
        this.setText('#geoip-ip-version', status.ipVersion === 4 || status.ipVersion === 6 ? `IPv${status.ipVersion}` : 'Unknown');
        this.setText('#geoip-languages', status.languages?.length ? status.languages.join(', ') : '—');
        this.setText('#geoip-node-count', formatCount(status.nodeCount));
        this.setText('#geoip-built-at', formatTime(status.databaseBuildAt));
        this.setText('#geoip-stale-after', formatAge(status.staleAfterSeconds));
        this.setText('#geoip-update-interval', `Every ${formatAge(status.updateIntervalSeconds)}`);
        this.setText('#geoip-update-state', status.updateFailed ? 'Latest update failed' : 'No update currently failing');
        this.setText('#geoip-last-update-failure', formatTime(status.lastUpdateFailureAt));
        this.message.textContent = !status.configured ?
            'No GeoIP database is configured. Event viewing remains available without location enrichment.' :
            !status.available ? 'The configured GeoIP database is unavailable. Event viewing remains available.' :
                status.updateFailed ? 'The latest update failed; the active database is still in use.' :
                    status.stale ? 'The database is older than its freshness threshold.' : 'GeoIP database is available.';
        this.renderLookups(status.lookups || {});
    }

    renderError(message) {
        this.state.textContent = 'Unavailable';
        this.message.textContent = message;
    }

    setText(selector, value) {
        this.root.querySelector(selector).textContent = String(value);
    }

    renderLookups(lookups) {
        this.lookups.replaceChildren();
        for (const outcome of OUTCOMES) {
            const item = document.createElement('li');
            const label = document.createElement('span');
            const count = document.createElement('strong');
            label.textContent = outcome.replaceAll('_', ' ');
            count.textContent = formatCount(lookups[outcome]);
            item.append(label, count);
            this.lookups.append(item);
        }
    }
}