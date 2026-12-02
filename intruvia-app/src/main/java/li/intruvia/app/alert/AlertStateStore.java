// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app.alert;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.Set;

final class AlertStateStore {
	private static final int MAX_BYTES = 256;
	private final Path file;
	private final Path temporary;

	AlertStateStore(Path file) {
		this.file = file.toAbsolutePath().normalize();
		this.temporary = this.file.resolveSibling(this.file.getFileName() + ".new");
	}

	AlertState load() throws IOException {
		AlertFiles.requireDirectory(this.file.getParent());
		if (!Files.exists(this.file, LinkOption.NOFOLLOW_LINKS))
			return null;
		AlertFiles.requirePrivateFile(this.file);
		if (Files.size(this.file) > MAX_BYTES)
			throw invalidState();
		String[] lines = Files.readString(this.file, StandardCharsets.UTF_8).split("\\n", -1);
		if (lines.length != 5 || !lines[0].equals("v1") || !lines[4].isEmpty())
			throw invalidState();
		try {
			long cursor = Long.parseLong(lines[1]);
			Instant startedAt = lines[2].equals("-") ? null : Instant.ofEpochMilli(Long.parseLong(lines[2]));
			long count = Long.parseLong(lines[3]);
			return new AlertState(cursor, startedAt, count);
		} catch (RuntimeException e) {
			throw invalidState();
		}
	}

	void save(AlertState state) throws IOException {
		AlertFiles.requireDirectory(this.file.getParent());
		if (Files.exists(this.file, LinkOption.NOFOLLOW_LINKS))
			AlertFiles.requirePrivateFile(this.file);
		byte[] bytes = (
				"v1\n"
						+ state.cursor()
						+ "\n"
						+ (
						state.summaryStartedAt() == null ? "-" : state.summaryStartedAt().toEpochMilli())
						+ "\n"
						+ state.summaryCount()
						+ "\n").getBytes(StandardCharsets.UTF_8);
		if (bytes.length > MAX_BYTES)
			throw invalidState();
		if (Files.exists(this.temporary, LinkOption.NOFOLLOW_LINKS))
			AlertFiles.requirePrivateFile(this.temporary);
		Set<OpenOption> options = Set.of(StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
				StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
		try (FileChannel channel = FileChannel.open(this.temporary, options,
				PosixFilePermissions.asFileAttribute(AlertFiles.FILE_PERMISSIONS))) {
			ByteBuffer buffer = ByteBuffer.wrap(bytes);
			while (buffer.hasRemaining()) {
				int written = channel.write(buffer);
				if (written == 0)
					Thread.yield();
			}
			channel.force(true);
		}
		AlertFiles.requirePrivateFile(this.temporary);
		Files.move(this.temporary, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		try (FileChannel directory = FileChannel.open(this.file.getParent(), StandardOpenOption.READ)) {
			directory.force(true);
		}
	}

	private static IllegalArgumentException invalidState() {
		return new IllegalArgumentException("Alerting cursor state is invalid");
	}
}