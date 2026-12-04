// SPDX-License-Identifier: AGPL-3.0-only
import assert from 'node:assert/strict';
import {execFileSync, spawn, spawnSync} from 'node:child_process';
import * as fs from 'node:fs';
import * as https from 'node:https';
import * as path from 'node:path';
import {test} from 'node:test';
import {fail2banInstallCommand} from '../main/resources/META-INF/resources/js/pages/fail2banInstall.js';

const origin = 'https://intruvia.example.org';

test('only secure origins produce a token-free command matching the documentation', () => {
    const command = fail2banInstallCommand(origin);
    assert.equal(fail2banInstallCommand('http://localhost'), null);
    assert.equal(fail2banInstallCommand('https://intruvia.example.org/path'), null);
    assert.ok(!command.includes('sample-token'));
    assert.ok(command.length < 380);
    assert.ok(command.includes(`${origin}/api/v1/fail2ban/setup.sh`));
    assert.ok(!command.includes('install.py'));
    assert.ok(!command.includes('Bearer'));
    assert.ok(fs.readFileSync('integrations/fail2ban/README.md', 'utf8').includes(command));
    assert.equal(spawnSync('bash', ['-n'], {input: command}).status, 0);
});

test('command downloads the complete launcher over HTTPS and requires HTTP 200', () => {
    fs.mkdirSync('target', {recursive: true});
    const dir = fs.mkdtempSync(path.resolve('target/fail2ban-command-'));
    try {
        const bin = path.join(dir, 'bin');
        const tmp = path.join(dir, 'tmp');
        fs.mkdirSync(bin);
        fs.mkdirSync(tmp);
        fs.writeFileSync(path.join(bin, 'curl'), `#!/bin/bash
printf '%s\n' "$@" > "$TEST_DIR/curl-args"
while [ "$#" -gt 0 ]; do case "$1" in --output|-o) shift; output=$1;; esac; shift; done
printf '#!/bin/bash\nprintf "%%s" "$1" > "$LAUNCHER_ORIGIN"\n' > "$output"
stat -c '%a' "$output" > "$TEST_DIR/mode"
printf '%s' "$CURL_STATUS"
exit "${'${CURL_EXIT:-0}'}"
`, {mode: 0o755});
        const env = {
            ...process.env, PATH: `${bin}:${process.env.PATH}`, TMPDIR: tmp, TEST_DIR: dir,
            LAUNCHER_ORIGIN: path.join(dir, 'launcher-origin')
        };
        const command = fail2banInstallCommand(origin);
        const run = (extra) => spawnSync('bash', ['-c', command], {
            input: 'unused-stdin\n',
            encoding: 'utf8',
            env: {...env, ...extra}
        });
        const success = run({CURL_STATUS: '200'});
        assert.equal(success.status, 0, success.stderr);
        assert.equal(fs.readFileSync(path.join(dir, 'launcher-origin'), 'utf8'), origin);
        const args = fs.readFileSync(path.join(dir, 'curl-args'), 'utf8');
        assert.ok(args.includes(`${origin}/api/v1/fail2ban/setup.sh`));
        assert.ok(!args.includes('unused-stdin'));
        assert.ok(!args.includes('--location'));
        assert.ok(!args.includes('Authorization'));
        assert.equal(fs.readFileSync(path.join(dir, 'mode'), 'utf8').trim(), '600');
        assert.deepEqual(fs.readdirSync(tmp), []);
        fs.unlinkSync(path.join(dir, 'launcher-origin'));
        const redirected = run({CURL_STATUS: '302'});
        assert.notEqual(redirected.status, 0);
        assert.match(redirected.stderr, /Launcher download failed; setup not run/);
        assert.equal(fs.existsSync(path.join(dir, 'launcher-origin')), false);
        assert.equal(run({CURL_STATUS: '000', CURL_EXIT: '22'}).status, 1);
        assert.deepEqual(fs.readdirSync(tmp), []);
    } finally {
        fs.rmSync(dir, {recursive: true, force: true});
    }
});

test('real curl fetches the launcher only over verified TLS', async () => {
    fs.mkdirSync('target', {recursive: true});
    const dir = fs.mkdtempSync(path.resolve('target/fail2ban-tls-'));
    const bin = path.join(dir, 'bin');
    fs.mkdirSync(bin);
    let server;
    try {
        const key = path.join(dir, 'key.pem');
        const cert = path.join(dir, 'cert.pem');
        execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '1',
                '-subj', '/CN=localhost', '-addext', 'subjectAltName=DNS:localhost', '-keyout', key, '-out', cert],
            {stdio: 'ignore'});
        const received = [];
        server = https.createServer({key: fs.readFileSync(key), cert: fs.readFileSync(cert)}, (request, response) => {
            received.push({url: request.url, authorization: request.headers.authorization});
            response.writeHead(200, {'Content-Type': 'text/x-shellscript'});
            response.end('#!/bin/bash\nprintf "%s" "$1" > "$LAUNCHER_ORIGIN"\n');
        });
        await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
        const url = `https://localhost:${server.address().port}`;
        const env = {
            ...process.env, PATH: `${bin}:${process.env.PATH}`, TMPDIR: dir,
            LAUNCHER_ORIGIN: path.join(dir, 'launcher-origin'),
            CURL_CA_BUNDLE: cert, NO_PROXY: 'localhost', no_proxy: 'localhost'
        };
        const run = (extra) => new Promise((resolve) => {
            const child = spawn('bash', ['-c', fail2banInstallCommand(url)], {
                env: {...env, ...extra},
                stdio: ['pipe', 'pipe', 'pipe']
            });
            let errors = '';
            child.stderr.on('data', (data) => {
                errors += data;
            });
            child.on('close', (status) => resolve({status, errors}));
        });
        const success = await run({});
        assert.equal(success.status, 0, success.errors);
        assert.equal(fs.readFileSync(path.join(dir, 'launcher-origin'), 'utf8'), url);
        assert.deepEqual(received, [{url: '/api/v1/fail2ban/setup.sh', authorization: undefined}]);
        const untrusted = await run({CURL_CA_BUNDLE: '/dev/null'});
        assert.notEqual(untrusted.status, 0);
        assert.equal(received.length, 1);
    } finally {
        if (server) await new Promise((resolve) => server.close(resolve));
        fs.rmSync(dir, {recursive: true, force: true});
    }
});