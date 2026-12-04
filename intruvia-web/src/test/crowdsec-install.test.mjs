// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
import * as fs from 'node:fs';
import * as path from 'node:path';
import {test} from 'node:test';
import {
    crowdsecInstallCommand,
    crowdsecSetupPython
} from '../main/resources/META-INF/resources/js/pages/crowdsecInstall.js';

const origin = 'https://intruvia.example.org';

function runSetup(configPath, token) {
    const source = 'import getpass,sys\ngetpass.getpass=lambda prompt: sys.stdin.readline().rstrip("\\n")\n' + crowdsecSetupPython();
    return spawnSync('python3', ['-c', source, origin, configPath], {input: `${token}\n`, encoding: 'utf8'});
}

test('only canonical HTTPS origins produce a one-line token-free CrowdSec command', () => {
    const command = crowdsecInstallCommand(origin);
    assert.equal(crowdsecInstallCommand(['http:', '', 'intruvia.example.org'].join('/')), null);
    assert.equal(crowdsecInstallCommand(`${origin}/path`), null);
    assert.equal(crowdsecInstallCommand('https://user@intruvia.example.org'), null);
    assert.ok(command.includes('sudo python3 -c'));
    assert.ok(command.includes('/etc/crowdsec/notifications/intruvia.yaml'));
    assert.ok(command.includes('getpass.getpass'));
    assert.ok(!command.includes('sample-token'));
    assert.equal(command.split('\n').length, 1);
    assert.equal(spawnSync('bash', ['-n'], {input: command}).status, 0);
});

test('setup writes the plugin configuration with restrictive permissions and never overwrites', () => {
    fs.mkdirSync('target', {recursive: true});
    const dir = fs.mkdtempSync(path.resolve('target/crowdsec-install-'));
    const notificationsDir = path.join(dir, 'notifications');
    fs.mkdirSync(notificationsDir, {recursive: true});
    const httpConfigPath = path.join(notificationsDir, 'http.yaml');
    fs.writeFileSync(httpConfigPath, 'operator-owned HTTP plugin configuration\n');
    const configPath = path.join(notificationsDir, 'intruvia.yaml');
    try {
        const result = runSetup(configPath, 'machine-id:private-token');
        assert.equal(result.status, 0, result.stderr);
        assert.equal(fs.readFileSync(httpConfigPath, 'utf8'), 'operator-owned HTTP plugin configuration\n');
        const configuration = fs.readFileSync(configPath, 'utf8');
        assert.match(configuration, /type: http\nname: intruvia\n/);
        assert.match(configuration, new RegExp(`url: ${origin}/api/v1/crowdsec/events`));
        assert.match(configuration, /Authorization: "Bearer machine-id:private-token"/);
        assert.equal(fs.statSync(configPath).mode & 0o777, 0o600);

        fs.writeFileSync(configPath, 'operator-owned configuration\n');
        const existing = runSetup(configPath, 'machine-id:replacement-token');
        assert.equal(existing.status, 1);
        assert.match(existing.stderr, /Refusing to overwrite existing/);
        assert.ok(!existing.stderr.includes('replacement-token'));
        assert.equal(fs.readFileSync(configPath, 'utf8'), 'operator-owned configuration\n');
    } finally {
        fs.rmSync(dir, {recursive: true, force: true});
    }
});

test('setup rejects malformed tokens without creating a configuration', () => {
    fs.mkdirSync('target', {recursive: true});
    const dir = fs.mkdtempSync(path.resolve('target/crowdsec-invalid-token-'));
    const configPath = path.join(dir, 'intruvia.yaml');
    try {
        const result = runSetup(configPath, 'missing-separator');
        assert.equal(result.status, 2);
        assert.ok(!fs.existsSync(configPath));
        assert.ok(!result.stderr.includes('missing-separator'));
    } finally {
        fs.rmSync(dir, {recursive: true, force: true});
    }
});

test('setup refuses to read a token when the private terminal prompt is unavailable', () => {
    fs.mkdirSync('target', {recursive: true});
    const dir = fs.mkdtempSync(path.resolve('target/crowdsec-no-terminal-'));
    const configPath = path.join(dir, 'intruvia.yaml');
    const source = 'import getpass\ndef no_terminal(prompt):\n\traise getpass.GetPassWarning("no terminal")\n' +
        'getpass.getpass=no_terminal\n' + crowdsecSetupPython();
    try {
        const result = spawnSync('python3', ['-c', source, origin, configPath], {
            input: 'machine-id:secret-token\n', encoding: 'utf8'
        });
        assert.equal(result.status, 2);
        assert.match(result.stderr, /interactive terminal/i);
        assert.ok(!result.stderr.includes('secret-token'));
        assert.ok(!fs.existsSync(configPath));
    } finally {
        fs.rmSync(dir, {recursive: true, force: true});
    }
});