# SPDX-License-Identifier: AGPL-3.0-only
import os
import pty
import select
import subprocess
import tempfile
import time
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LAUNCHER = ROOT / 'setup.sh'
ORIGIN = 'https://intruvia.example.org:8443'
TOKEN = 'synthetic-id:synthetic-secret-value'


class SetupLauncherTest(unittest.TestCase):
    def run_tty(self, token=TOKEN, status='200', curl_exit='0', sudo_exit='0', origin=ORIGIN):
        with tempfile.TemporaryDirectory(prefix='intruvia-setup-test-', dir=ROOT) as temporary:
            run_dir = Path(temporary)
            bin_dir = run_dir / 'bin'
            tmp_dir = run_dir / 'tmp'
            bin_dir.mkdir()
            tmp_dir.mkdir()
            (bin_dir / 'curl').write_text('''#!/bin/bash
printf '%s\\n' "$@" > "$TEST_DIR/curl-args"
IFS= read -r header
printf '%s\\n' "$header" > "$TEST_DIR/header"
while [ "$#" -gt 0 ]; do if [ "$1" = --output ]; then shift; output=$1; fi; shift; done
printf 'private installer bytes\\n' > "$output"
stat -c '%a' "$output" > "$TEST_DIR/mode"
printf '%s' "$HTTP_STATUS"
exit "$CURL_EXIT"
''')
            (bin_dir / 'curl').chmod(0o755)
            (bin_dir / 'sudo').write_text('''#!/bin/bash
printf '%s\\n' "$@" > "$TEST_DIR/sudo-args"
IFS= read -r token
printf '%s\\n' "$token" > "$TEST_DIR/token"
exit "$SUDO_EXIT"
''')
            (bin_dir / 'sudo').chmod(0o755)
            environment = os.environ.copy()
            environment.update({
                'PATH': str(bin_dir) + os.pathsep + environment['PATH'],
                'TMPDIR': str(tmp_dir),
                'TEST_DIR': str(run_dir),
                'HTTP_STATUS': status,
                'CURL_EXIT': curl_exit,
                'SUDO_EXIT': sudo_exit,
            })
            pid, terminal = pty.fork()
            if pid == 0:
                os.execve('/bin/bash', ['/bin/bash', str(LAUNCHER), origin], environment)
            output = bytearray()
            sent = False
            child_status = None
            deadline = time.monotonic() + 10
            while time.monotonic() < deadline:
                if not sent and b'Machine token (hidden): ' in output:
                    os.write(terminal, (b'\x04' if token is None else token.encode() + b'\n'))
                    sent = True
                readable, _, _ = select.select([terminal], [], [], 0.1)
                if readable:
                    try:
                        output.extend(os.read(terminal, 4096))
                    except OSError:
                        _, child_status = os.waitpid(pid, 0)
                        break
                finished, status_value = os.waitpid(pid, os.WNOHANG)
                if finished:
                    child_status = status_value
                    break
            if child_status is None:
                os.write(terminal, b'\x03')
                _, child_status = os.waitpid(pid, 0)
            os.close(terminal)
            self.assertTrue(sent, output.decode(errors='replace'))
            files = {name: (run_dir / name).read_text() for name in
                     ('curl-args', 'header', 'mode', 'sudo-args', 'token') if (run_dir / name).exists()}
            temporary_files = [path.name for path in tmp_dir.iterdir()]
            return os.waitstatus_to_exitcode(child_status), output.decode(errors='replace'), files, temporary_files

    def test_hidden_token_is_only_sent_to_authenticated_download_and_sudo_stdin(self):
        result, output, files, temporary_files = self.run_tty()
        self.assertEqual(0, result, output)
        self.assertIn('[1/2] Downloading', output)
        self.assertIn('[2/2] Starting setup with sudo', output)
        self.assertNotIn(TOKEN, output)
        self.assertEqual('Authorization: Bearer ' + TOKEN + '\n', files['header'])
        self.assertEqual(TOKEN + '\n', files['token'])
        self.assertEqual(0o600, int(files['mode'].strip(), 8))
        arguments = files['curl-args']
        self.assertIn(ORIGIN + '/api/v1/fail2ban/install.py', arguments)
        self.assertNotIn(TOKEN, arguments)
        self.assertNotIn('--location', arguments)
        sudo_arguments = files['sudo-args']
        self.assertIn(ORIGIN, sudo_arguments)
        self.assertNotIn(TOKEN, sudo_arguments)
        self.assertEqual([], temporary_files)

    def test_non_200_download_and_tls_failure_do_not_run_sudo(self):
        for status, curl_exit in (('302', '0'), ('000', '22')):
            with self.subTest(status=status):
                result, output, files, temporary_files = self.run_tty(status=status, curl_exit=curl_exit)
                self.assertEqual(1, result)
                self.assertIn('Intruvia Fail2ban setup:', output)
                self.assertNotIn(TOKEN, output)
                self.assertNotIn('sudo-args', files)
                self.assertEqual([], temporary_files)

    def test_empty_token_and_missing_terminal_stop_before_download(self):
        result, output, files, temporary_files = self.run_tty(token=None)
        self.assertEqual(1, result)
        self.assertIn('cannot read the token', output)
        self.assertNotIn('curl-args', files)
        self.assertEqual([], temporary_files)

        environment = os.environ.copy()
        result = subprocess.run(['/bin/bash', str(LAUNCHER), ORIGIN], stdin=subprocess.DEVNULL,
                                capture_output=True, text=True, env=environment, check=False)
        self.assertEqual(1, result.returncode)
        self.assertIn('interactive terminal', result.stderr)
        self.assertNotIn(TOKEN, result.stdout + result.stderr)

    def test_invalid_origin_and_sudo_failure_are_actionable_and_cleaned_up(self):
        result = subprocess.run(['/bin/bash', str(LAUNCHER), 'http://intruvia.example.org'],
                                stdin=subprocess.DEVNULL, capture_output=True, text=True, check=False)
        self.assertEqual(1, result.returncode)
        self.assertIn('HTTPS origin', result.stderr)
        self.assertNotIn(TOKEN, result.stdout + result.stderr)

        result, output, files, temporary_files = self.run_tty(sudo_exit='17')
        self.assertEqual(17, result, output)
        self.assertNotIn(TOKEN, output)
        self.assertEqual([], temporary_files)


if __name__ == '__main__':
    unittest.main(verbosity=2)
