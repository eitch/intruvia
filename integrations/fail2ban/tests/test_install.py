# SPDX-License-Identifier: AGPL-3.0-only
import importlib.util
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('install_fail2ban', ROOT / 'install.py')
installer = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = installer
spec.loader.exec_module(installer)


class InstallTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory(prefix='intruvia-fail2ban-install-')
        self.root = Path(self.temporary.name)
        self.config_dir = self.root / 'etc' / 'fail2ban'
        self.action_dir = self.config_dir / 'action.d'
        self.jail_dir = self.config_dir / 'jail.d'
        self.lib_parent = self.root / 'usr' / 'local' / 'lib'
        self.lib_dir = self.lib_parent / 'intruvia'
        self.source_dir = self.root / 'source'
        for directory in (self.config_dir, self.action_dir, self.jail_dir, self.lib_parent, self.source_dir):
            directory.mkdir(parents=True, exist_ok=True)
        self.config = self.config_dir / 'jail.conf'
        self.config.write_text('[DEFAULT]\naction = %(action_)s\n\n[sshd]\nenabled = true\n')
        self.config.chmod(0o644)
        self.pat_file = self.config_dir / 'intruvia.pat'
        self.pat_file.write_text('opaque-id:synthetic-secret-value\n')
        self.pat_file.chmod(0o600)
        for name in ('intruvia.py', 'intruvia_notify.py'):
            (self.source_dir / name).write_text('trusted ' + name + '\n')
        self.paths = installer.InstallPaths(config_dir=self.config_dir, action_dir=self.action_dir,
                                            lib_dir=self.lib_dir, pat_file=self.pat_file, source_dir=self.source_dir)
        self.commands = []

    def tearDown(self):
        self.temporary.cleanup()

    def runner(self, command):
        self.commands.append(command[1:])
        stdout = 'The jail sshd has the following actions:\nnftables, sendmail-whois-lines, intruvia' \
            if command[1:] == ['get', 'sshd', 'actions'] else ''
        return subprocess.CompletedProcess(command, 0, stdout=stdout, stderr='')

    def install(self, runner=None):
        return installer.install('sshd', 'https://intruvia.example.org/api/v1/fail2ban/events',
                                 paths=self.paths, client='fail2ban-client',
                                 runner=runner or self.runner, owner_uid=os.geteuid(), service_uid=os.geteuid())

    def test_cli_help_documents_ssh_jail_default(self):
        result = subprocess.run([sys.executable, str(ROOT / 'install.py'), '--help'],
                                capture_output=True, text=True, check=False)

        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('default: sshd', result.stdout)

    def test_success_adds_notification_after_default_and_preserves_existing_files(self):
        original_config = self.config.read_bytes()
        custom_jail = self.jail_dir / 'custom.conf'
        custom_jail.write_text('[custom]\naction = my-firewall\n')
        custom_jail.chmod(0o644)
        original_custom = custom_jail.read_bytes()

        created_config = self.install()

        self.assertEqual(original_config, self.config.read_bytes())
        self.assertEqual(original_custom, custom_jail.read_bytes())
        self.assertEqual(
            '[sshd]\nenabled = true\naction = %(action_)s\n         intruvia.py[endpoint="https://intruvia.example.org/api/v1/fail2ban/events"]\n',
            created_config.read_text().split('\n', 1)[1])
        self.assertEqual(b'trusted intruvia.py\n', (self.action_dir / 'intruvia.py').read_bytes())
        self.assertEqual(b'trusted intruvia_notify.py\n', (self.lib_dir / 'intruvia_notify.py').read_bytes())
        self.assertEqual(0o644, (created_config.stat().st_mode & 0o777))
        self.assertEqual([['-t'], ['-t'], ['reload'], ['get', 'sshd', 'actions']], self.commands)
        self.assertNotIn('synthetic-secret-value', created_config.read_text())

    def test_install_enables_ssh_without_requiring_an_active_jail(self):
        self.config.write_text('[DEFAULT]\naction = %(action_)s\n\n[sshd]\nenabled = false\n')
        self.config.chmod(0o644)

        created_config = self.install()

        self.assertIn('[sshd]\nenabled = true\naction = %(action_)s', created_config.read_text())
        self.assertNotIn(['status', 'sshd'], self.commands)

    def test_reinstall_reuses_identical_managed_files(self):
        created_config = self.install()
        original_config = created_config.read_bytes()
        original_action = (self.action_dir / 'intruvia.py').read_bytes()
        original_helper = (self.lib_dir / 'intruvia_notify.py').read_bytes()

        self.assertEqual(created_config, self.install())

        self.assertEqual(original_config, created_config.read_bytes())
        self.assertEqual(original_action, (self.action_dir / 'intruvia.py').read_bytes())
        self.assertEqual(original_helper, (self.lib_dir / 'intruvia_notify.py').read_bytes())

    def test_success_preserves_effective_custom_default_mwl_action(self):
        custom_default = self.jail_dir / 'zz-custom.conf'
        custom_default.write_text('[DEFAULT]\naction = %(action_mwl)s\n\n[sshd]\nenabled = true\nmode = aggressive\n')
        custom_default.chmod(0o644)
        original_custom_default = custom_default.read_bytes()
        fail2ban_custom = self.config_dir / 'fail2ban.d'
        fail2ban_custom.mkdir()
        fail2ban_defaults = fail2ban_custom / '99-custom.conf'
        fail2ban_defaults.write_text(
            '[DEFAULT]\nlogtarget = SYSTEMD-JOURNAL\ndbpurgeage = 7d\ndbmaxmatches = 20\n')
        fail2ban_defaults.chmod(0o644)
        original_fail2ban_defaults = fail2ban_defaults.read_bytes()

        created_config = self.install()

        self.assertEqual(original_custom_default, custom_default.read_bytes())
        self.assertEqual(original_fail2ban_defaults, fail2ban_defaults.read_bytes())
        self.assertIn('action = %(action_mwl)s\n         intruvia.py[endpoint=', created_config.read_text())

    def test_jail_specific_supported_action_takes_precedence_over_later_default(self):
        self.config.write_text('[DEFAULT]\naction = %(action_)s\n\n[sshd]\nenabled = true\naction = %(action_)s\n')
        self.config.chmod(0o644)
        custom_default = self.jail_dir / 'zz-custom.conf'
        custom_default.write_text('[DEFAULT]\naction = %(action_mwl)s\n')
        custom_default.chmod(0o644)

        created_config = self.install()

        self.assertIn('action = %(action_)s\n         intruvia.py[endpoint=', created_config.read_text())

    def test_jail_local_default_takes_precedence_over_jail_d_conf(self):
        custom_default = self.jail_dir / 'zz-custom.conf'
        custom_default.write_text('[DEFAULT]\naction = %(action_mwl)s\n')
        custom_default.chmod(0o644)
        jail_local = self.config_dir / 'jail.local'
        jail_local.write_text('[DEFAULT]\naction = %(action_)s\n')
        jail_local.chmod(0o644)

        created_config = self.install()

        self.assertIn('action = %(action_)s\n         intruvia.py[endpoint=', created_config.read_text())

    def test_refuses_jail_specific_custom_action_without_changes(self):
        custom = self.config_dir / 'jail.local'
        custom.write_text('[sshd]\naction = custom-firewall\n')
        custom.chmod(0o644)

        with self.assertRaises(installer.SetupError):
            self.install()

        self.assertFalse(self.lib_dir.exists())
        self.assertFalse((self.action_dir / 'intruvia.py').exists())
        self.assertEqual([], self.commands)

    def test_installs_without_overwriting_existing_jail_d_configuration(self):
        custom = self.jail_dir / 'zz-custom.local'
        custom.write_text('[other]\nenabled = true\n')
        custom.chmod(0o644)
        original = custom.read_bytes()

        created_config = self.install()

        self.assertTrue(created_config.exists())
        self.assertEqual(original, custom.read_bytes())

    def test_refuses_unsupported_effective_default_action_without_changes(self):
        self.config.write_text('[DEFAULT]\naction = custom-firewall\n\n[sshd]\nenabled = true\n')
        self.config.chmod(0o644)

        with self.assertRaisesRegex(installer.SetupError, 'not a supported standard action'):
            self.install()

        self.assertFalse(self.lib_dir.exists())
        self.assertEqual([], self.commands)

    def test_refuses_existing_installation_file_without_overwrite(self):
        target = self.jail_dir / 'intruvia-sshd.local'
        target.write_text('administrator-owned configuration\n')
        target.chmod(0o640)
        original = target.read_bytes()

        with self.assertRaises(installer.SetupError):
            self.install()

        self.assertEqual(original, target.read_bytes())
        self.assertFalse(self.lib_dir.exists())
        self.assertEqual([], self.commands)

    def test_refuses_unsafe_endpoint_and_pat(self):
        for endpoint in ('http://intruvia.example.org/api/v1/fail2ban/events',
                         'https://intruvia.example.org/api/v1/fail2ban/events?token=secret',
                         'https://intruvia.example.org/api/v1/fail2ban/events\"\n[action]'):
            with self.subTest(endpoint=endpoint):
                with self.assertRaises(installer.SetupError):
                    installer.validate_endpoint(endpoint)
        self.pat_file.chmod(0o644)
        with self.assertRaises(installer.SetupError):
            self.install()
        self.pat_file.chmod(0o600)
        self.assertFalse(self.lib_dir.exists())
        self.assertEqual([], self.commands)

    def test_refuses_fail2ban_validation_failure_before_writing(self):
        calls = []

        def fail_new_configuration(command):
            calls.append(command[1:])
            status = 1 if command[1:] == ['-t'] and calls.count(['-t']) == 2 else 0
            return subprocess.CompletedProcess(command, status, stdout='', stderr='')

        with self.assertRaises(installer.SetupError):
            self.install(fail_new_configuration)

        self.assertEqual([['-t'], ['-t']], calls)
        self.assertFalse(self.lib_dir.exists())
        self.assertFalse((self.action_dir / 'intruvia.py').exists())
        self.assertFalse((self.jail_dir / 'intruvia-sshd.local').exists())
        self.assertEqual('[DEFAULT]\naction = %(action_)s\n\n[sshd]\nenabled = true\n', self.config.read_text())

    def test_refuses_failed_reload_and_removes_only_new_files(self):
        calls = []

        def fail_first_reload(command):
            calls.append(command[1:])
            if command[1:] == ['reload'] and calls.count(['reload']) == 1:
                return subprocess.CompletedProcess(command, 1, stdout='', stderr='')
            return subprocess.CompletedProcess(command, 0, stdout='', stderr='')

        with self.assertRaises(installer.SetupError):
            self.install(fail_first_reload)

        self.assertFalse(self.lib_dir.exists())
        self.assertFalse((self.action_dir / 'intruvia.py').exists())
        self.assertFalse((self.action_dir / 'intruvia.py').is_symlink())
        self.assertFalse((self.jail_dir / 'intruvia-sshd.local').exists())
        self.assertEqual(self.config.read_text(), '[DEFAULT]\naction = %(action_)s\n\n[sshd]\nenabled = true\n')
        self.assertEqual(2, calls.count(['reload']))
        self.assertEqual('opaque-id:synthetic-secret-value\n', self.pat_file.read_text())

    def test_missing_action_after_reload_restarts_selected_jail_and_verifies(self):
        calls = []

        def action_appears_after_restart(command):
            calls.append(command[1:])
            gets = calls.count(['get', 'sshd', 'actions'])
            stdout = ('The jail sshd has the following actions:\nnftables, sendmail-whois-lines' if gets == 1 else
                      'The jail sshd has the following actions:\nintruvia, nftables, sendmail-whois-lines') \
                if command[1:] == ['get', 'sshd', 'actions'] else ''
            return subprocess.CompletedProcess(command, 0, stdout=stdout, stderr='')

        created_config = self.install(action_appears_after_restart)

        self.assertTrue(created_config.exists())
        self.assertEqual([['-t'], ['-t'], ['reload'], ['get', 'sshd', 'actions'],
                          ['restart', 'sshd'], ['get', 'sshd', 'actions']], calls)

    def test_action_matching_requires_a_complete_action_name(self):
        for output in ('The jail sshd has the following actions:', 'not-intruvia', 'intruvia-helper',
                       'nftables, intruvia-backup', 'nftables, xintruvia'):
            with self.subTest(output=output):
                self.assertFalse(installer._reports_intruvia_action(output))
        for output in ('intruvia', 'intruvia.py', 'nftables, intruvia, sendmail-whois-lines',
                       'nftables, intruvia.py[endpoint="https://example.org"]'):
            with self.subTest(output=output):
                self.assertTrue(installer._reports_intruvia_action(output))

    def test_action_query_failure_does_not_restart_and_rolls_back(self):
        calls = []

        def failed_query(command):
            calls.append(command[1:])
            status = int(command[1:] == ['get', 'sshd', 'actions'])
            return subprocess.CompletedProcess(command, status, stdout='', stderr='')

        with self.assertRaisesRegex(installer.SetupError, 'unable to verify'):
            self.install(failed_query)

        self.assertNotIn(['restart', 'sshd'], calls)
        self.assertEqual(2, calls.count(['reload']))
        self.assertFalse((self.jail_dir / 'intruvia-sshd.local').exists())

    def test_action_matching_does_not_accept_a_substring(self):
        calls = []

        def misleading_action_name(command):
            calls.append(command[1:])
            if command[1:] == ['get', 'sshd', 'actions']:
                stdout = 'not-intruvia' if calls.count(['get', 'sshd', 'actions']) == 1 else 'intruvia'
            else:
                stdout = ''
            return subprocess.CompletedProcess(command, 0, stdout=stdout, stderr='')

        self.install(misleading_action_name)

        self.assertIn(['restart', 'sshd'], calls)
        self.assertEqual(2, calls.count(['get', 'sshd', 'actions']))

    def test_failed_jail_restart_rolls_back_with_targeted_restart(self):
        calls = []

        def fail_first_restart(command):
            calls.append(command[1:])
            stdout = 'iptables-multiport' if command[1:] == ['get', 'sshd', 'actions'] else ''
            failed = command[1:] == ['restart', 'sshd'] and calls.count(['restart', 'sshd']) == 1
            return subprocess.CompletedProcess(command, int(failed), stdout=stdout, stderr='')

        with self.assertRaisesRegex(installer.SetupError, 'could not restart the selected jail'):
            self.install(fail_first_restart)

        self.assertEqual(2, calls.count(['restart', 'sshd']))
        self.assertEqual(1, calls.count(['reload']))
        self.assertFalse((self.jail_dir / 'intruvia-sshd.local').exists())

    def test_missing_action_after_restart_rolls_back_with_targeted_restart(self):
        calls = []

        def never_reports_action(command):
            calls.append(command[1:])
            stdout = 'iptables-multiport' if command[1:] == ['get', 'sshd', 'actions'] else ''
            return subprocess.CompletedProcess(command, 0, stdout=stdout, stderr='')

        with self.assertRaisesRegex(installer.SetupError, 'did not report'):
            self.install(never_reports_action)

        self.assertEqual(2, calls.count(['restart', 'sshd']))
        self.assertEqual(1, calls.count(['reload']))
        self.assertFalse((self.jail_dir / 'intruvia-sshd.local').exists())


if __name__ == '__main__':
    unittest.main(verbosity=2)
