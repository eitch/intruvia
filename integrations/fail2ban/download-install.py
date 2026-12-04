#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-only
"""Self-contained, interactive bootstrap rendered by the Intruvia server."""
import base64
import binascii
import os
import re
import shutil
import stat
import subprocess
import sys
import tempfile
import textwrap
import types
from pathlib import Path
from urllib.parse import urlsplit

INSTALLER_B64 = '__INTRUVIA_INSTALLER_B64__'
ACTION_B64 = '__INTRUVIA_ACTION_B64__'
HELPER_B64 = '__INTRUVIA_HELPER_B64__'
INGESTION_PATH = '/api/v1/fail2ban/events'


class BootstrapError(Exception):
    pass


def load_sources():
    try:
        return tuple(base64.b64decode(value, validate=True) for value in (INSTALLER_B64, ACTION_B64, HELPER_B64))
    except (ValueError, binascii.Error):
        raise BootstrapError('installer payload is missing or invalid') from None


def load_installer(source, source_dir):
    module = types.ModuleType('_intruvia_embedded_installer')
    module.__file__ = str(source_dir / 'install.py')
    sys.modules[module.__name__] = module
    try:
        exec(compile(source, module.__file__, 'exec'), module.__dict__)
    except (SyntaxError, ValueError, UnicodeError):
        raise BootstrapError('installer payload is missing or invalid') from None
    finally:
        sys.modules.pop(module.__name__, None)
    return module


def endpoint_for_origin(origin, installer):
    try:
        url = urlsplit(origin)
    except ValueError:
        raise BootstrapError('origin must be an HTTPS origin without a path, credentials, query, or fragment') from None
    if url.scheme != 'https' or origin != 'https://' + url.netloc:
        raise BootstrapError('origin must be an HTTPS origin without a path, credentials, query, or fragment')
    return installer.validate_endpoint(origin + INGESTION_PATH)


def read_token(stream):
    try:
        line = stream.readline(4098)
    except (OSError, UnicodeError):
        raise BootstrapError('unable to read the PAT from standard input') from None
    if (len(line.rstrip('\r\n')) + 1 > 4096 or
            not re.fullmatch(r'[A-Za-z0-9._-]+:[A-Za-z0-9._~+/=-]+(?:\r?\n)?', line, re.ASCII)):
        raise BootstrapError('invalid PAT on standard input')
    return line.rstrip('\r\n').encode('ascii') + b'\n'


def list_jail_configs(config_dir):
    jail_dir = Path(config_dir) / 'jail.d'
    try:
        info = jail_dir.lstat()
        if not stat.S_ISDIR(info.st_mode):
            raise BootstrapError('the Fail2ban jail.d path is not a directory; inspect /etc/fail2ban/jail.d')
        return sorted(path.name for path in jail_dir.iterdir()
                      if stat.S_ISREG(path.lstat().st_mode) or stat.S_ISLNK(path.lstat().st_mode))
    except FileNotFoundError:
        return []
    except OSError:
        raise BootstrapError('unable to inspect /etc/fail2ban/jail.d; check directory permissions') from None


def prompt(existing_files, tty_input, tty_output=None):
    if tty_output is None:
        tty_output = tty_input
    try:
        tty_output.write('\nIntruvia Fail2ban setup\n=======================\n\n')
        tty_output.write('WHAT WILL CHANGE\n')
        tty_output.write('  - Enable the SSH jail: sshd\n')
        tty_output.write('  - Keep supported existing actions and append Intruvia last.\n')
        tty_output.write('  - Store the PAT in /etc/fail2ban/intruvia.pat (root-only permissions).\n')
        tty_output.write('  - Validate the configuration before reloading Fail2ban.\n')
        tty_output.write('\nEXISTING CONFIGURATION\n')
        if existing_files:
            tty_output.write('Files in /etc/fail2ban/jail.d (load order may override these settings):\n')
            for name in existing_files:
                tty_output.write('  - %s\n' % repr(name))
        else:
            tty_output.write('  - No existing jail.d files found.\n')
        tty_output.write('\nPOSSIBLE SERVICE IMPACT\n')
        tty_output.write('  - If reload omits Intruvia, the installer restarts only sshd.\n')
        tty_output.write('  - Restarting may temporarily remove and restore existing bans.\n')
        tty_output.write('  - Restored bans do not send Intruvia notifications.\n')
        tty_output.write('\nCONFIRMATION\n')
        while True:
            tty_output.write('Press Enter to continue with these defaults, or type n to cancel [Y/n]: ')
            tty_output.flush()
            answer = tty_input.readline()
            if answer == '':
                raise BootstrapError('terminal input ended before confirmation; no files were changed')
            answer = answer.strip().lower()
            if answer in ('', 'y', 'yes'):
                return 'sshd'
            if answer in ('n', 'no', 'q', 'quit', 'cancel'):
                raise BootstrapError('setup was cancelled; no files were changed')
            tty_output.write('Please press Enter to continue or type n to cancel.\n')
    except (OSError, UnicodeError):
        raise BootstrapError('unable to read the setup confirmation from the terminal; no files were changed') from None


def check_ancestors(path, owner_uid):
    if not path.is_absolute() or '..' in path.parts:
        raise BootstrapError('installation paths must be absolute and protected')
    for directory in (path, *path.parents):
        try:
            info = directory.lstat()
        except FileNotFoundError:
            raise BootstrapError('required installation directory is missing: ' + str(directory)) from None
        except OSError:
            raise BootstrapError(
                'unable to inspect installation paths; check directory permissions and ownership') from None
        sticky_root = info.st_uid == 0 and info.st_mode & stat.S_ISVTX
        if (not stat.S_ISDIR(info.st_mode) or info.st_uid not in (0, owner_uid) or
                info.st_mode & 0o022 and not sticky_root):
            raise BootstrapError('installation paths must be absolute and protected')


def prepare_pat(installer, path, token, owner_uid):
    info = installer._lstat(path, 'PAT file')
    if info is None:
        installer._write_new(path, token, 0o600)
        return None, None, path.lstat(), True
    installer._check_pat(path, owner_uid)
    try:
        original = path.read_bytes()
    except OSError:
        raise BootstrapError('unable to read the existing protected PAT file') from None
    if original == token:
        return original, stat.S_IMODE(info.st_mode), info, False
    try:
        fd, temporary_name = tempfile.mkstemp(prefix='.intruvia-pat-', dir=path.parent)
        try:
            os.fchown(fd, owner_uid, -1)
            os.fchmod(fd, 0o600)
            with os.fdopen(fd, 'wb') as stream:
                fd = -1
                stream.write(token)
                stream.flush()
                os.fsync(stream.fileno())
            os.replace(temporary_name, path)
        except OSError:
            if fd >= 0:
                os.close(fd)
            Path(temporary_name).unlink(missing_ok=True)
            raise
        return original, stat.S_IMODE(info.st_mode), path.lstat(), True
    except OSError:
        raise BootstrapError('unable to safely update the protected PAT file') from None


def restore_pat(installer, path, token, previous, previous_mode, installed_info, owner_uid):
    try:
        current = path.lstat()
        if ((current.st_dev, current.st_ino) != (installed_info.st_dev, installed_info.st_ino) or
                path.read_bytes() != token):
            return False
        if previous is None:
            return installer._remove_owned_files([(path, token)])
        fd, temporary_name = tempfile.mkstemp(prefix='.intruvia-pat-restore-', dir=path.parent)
        try:
            os.fchown(fd, owner_uid, -1)
            os.fchmod(fd, previous_mode)
            with os.fdopen(fd, 'wb') as stream:
                fd = -1
                stream.write(previous)
                stream.flush()
                os.fsync(stream.fileno())
            os.replace(temporary_name, path)
        except OSError:
            if fd >= 0:
                os.close(fd)
            Path(temporary_name).unlink(missing_ok=True)
            return False
        return True
    except OSError:
        return False


def setup(origin, token, jail, sources, config_dir=Path('/etc/fail2ban'), lib_dir=Path('/usr/local/lib/intruvia'),
          client='fail2ban-client', runner=None, owner_uid=0):
    installer_source, action_source, helper_source = sources
    # Compile in memory; only the companion action/helper need files for the guarded installer.
    installer = load_installer(installer_source, config_dir)
    endpoint = endpoint_for_origin(origin, installer)
    installer.validate_jail(jail)
    check_ancestors(config_dir, owner_uid)
    check_ancestors(lib_dir.parent, owner_uid)
    installer._check_directory(config_dir, 'Fail2ban configuration directory', owner_uid)
    pat_file = config_dir / 'intruvia.pat'
    config = config_dir / 'jail.d' / ('intruvia-' + jail + '.local')
    paths = installer.InstallPaths(config_dir=config_dir, action_dir=config_dir / 'action.d', lib_dir=lib_dir,
                                   pat_file=pat_file)
    commands = []
    if runner is None:
        runner = installer._run

    def tracked_runner(command):
        commands.append((command[1:], None))
        result = runner(command)
        commands[-1] = (command[1:], result.returncode)
        return result

    try:
        workspace = tempfile.TemporaryDirectory(prefix='.intruvia-setup-', dir=config_dir)
    except OSError:
        raise BootstrapError(
            'unable to create a private setup workspace under the Fail2ban configuration directory; check write permissions and free space') from None
    with workspace as temporary:
        source_dir = Path(temporary)
        installer._write_new(source_dir / 'intruvia.py', action_source, 0o600)
        installer._write_new(source_dir / 'intruvia_notify.py', helper_source, 0o600)
        paths = installer.InstallPaths(config_dir=paths.config_dir, action_dir=paths.action_dir, lib_dir=paths.lib_dir,
                                       pat_file=pat_file, source_dir=source_dir)
        previous_pat, previous_mode, pat_identity, pat_changed = prepare_pat(installer, pat_file, token, owner_uid)
        try:
            return installer.install(jail, endpoint, paths=paths, client=client,
                                     runner=tracked_runner, owner_uid=owner_uid, service_uid=owner_uid)
        except BaseException as error:
            # Retain a possibly live credential when a reload or rollback cannot be confirmed.
            rollback_confirmed = getattr(error, 'rollback_confirmed', None)
            if rollback_confirmed is None:
                runtime_commands = [(command, status) for command, status in commands
                                    if command == ['reload'] or command == ['restart', jail]]
                rollback_confirmed = not runtime_commands
            restored = not pat_changed
            if pat_changed and rollback_confirmed:
                restored = restore_pat(installer, pat_file, token, previous_pat, previous_mode,
                                       pat_identity, owner_uid)
            if not restored and installer._lstat(pat_file, 'PAT file') is not None:
                print('The PAT file was retained; inspect the installation and Fail2ban state before retrying.',
                      file=sys.stderr)
            raise


def main(argv=None, stdin=None, tty=None):
    args = sys.argv[1:] if argv is None else argv
    stdin = sys.stdin if stdin is None else stdin
    if len(args) != 1:
        print('Usage: sudo python3 <downloaded-installer> https://origin', file=sys.stderr)
        return 1
    if os.geteuid() != 0:
        print('Intruvia Fail2ban setup refused: run as root', file=sys.stderr)
        return 1
    try:
        sources = load_sources()
        token = read_token(stdin)
        client = shutil.which('fail2ban-client')
        if client is None:
            raise BootstrapError('fail2ban-client is not installed or not on PATH; install Fail2ban and retry')
        existing_files = list_jail_configs('/etc/fail2ban')
        if tty is None:
            try:
                with open('/dev/tty', 'r', encoding='utf-8') as terminal_input, \
                        open('/dev/tty', 'w', encoding='utf-8') as terminal_output:
                    jail = prompt(existing_files, terminal_input, terminal_output)
            except OSError:
                raise BootstrapError('cannot open /dev/tty; run this setup from an interactive shell or SSH session '
                                     'with a controlling terminal') from None
        else:
            jail = prompt(existing_files, tty, tty)
        config = setup(args[0], token, jail, sources, client=client)
    except BootstrapError as error:
        print_failure(str(error))
        return 1
    except OSError:
        print_failure(
            'Unable to access an installation file or directory; check path permissions, ownership and free space.')
        return 1
    except ValueError:
        print_failure('Invalid setup value; check the HTTPS origin and jail name.')
        return 1
    except KeyboardInterrupt:
        print_failure('Setup was interrupted. Inspect Fail2ban state before retrying.')
        return 1
    except Exception as error:
        # The embedded installer emits only fixed diagnostics, never the token or subprocess output.
        if error.__class__.__name__ == 'SetupError' and error.__class__.__module__ == '_intruvia_embedded_installer':
            print_failure(str(error))
        else:
            print_failure(
                'Setup failed unexpectedly. Inspect Fail2ban configuration and service state before retrying.')
        return 1
    print('\nSetup complete\n==============')
    print('Intruvia notifications are enabled for jail: %s' % jail)
    print('Configuration: %s' % config)
    print('\nVERIFY\n------')
    print('  sudo fail2ban-client get %s actions' % jail)
    print('  sudo fail2ban-client status %s' % jail)
    print('\nConfirm the existing action and intruvia are listed. If either is missing,')
    print('inspect the Fail2ban service logs before retrying.')
    return 0


def print_failure(message):
    print('\nSetup not completed\n===================', file=sys.stderr)
    print(textwrap.fill(message, width=76, initial_indent='  ', subsequent_indent='  '), file=sys.stderr)
    print('\nInspect Fail2ban state before retrying.', file=sys.stderr)


if __name__ == '__main__':
    sys.exit(main())
