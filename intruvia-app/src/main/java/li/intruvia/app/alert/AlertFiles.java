// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

final class AlertFiles {
	static final Set<PosixFilePermission> DIRECTORY_PERMISSIONS = PosixFilePermissions.fromString("rwx------");
	static final Set<PosixFilePermission> FILE_PERMISSIONS = PosixFilePermissions.fromString("rw-------");

	private AlertFiles() {
	}

	static void requireDirectory(Path path) throws IOException {
		Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS);
		if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
				|| Files.isSymbolicLink(path)
				|| permissions.contains(PosixFilePermission.GROUP_WRITE)
				|| permissions.contains(PosixFilePermission.OTHERS_WRITE)
				|| notOwnedByProcess(path))
			throw new IOException("Alerting runtime directory is not protected");
	}

	static void requirePrivateFile(Path path) throws IOException {
		if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path) || !Files
				.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS)
				.equals(FILE_PERMISSIONS) || notOwnedByProcess(path))
			throw new IOException("Alerting runtime file is not protected");
	}

	private static boolean notOwnedByProcess(Path path) throws IOException {
		return !Files
				.getAttribute(path, "unix:uid", LinkOption.NOFOLLOW_LINKS)
				.equals(Files.getAttribute(Path.of("/proc/self"), "unix:uid"));
	}
}