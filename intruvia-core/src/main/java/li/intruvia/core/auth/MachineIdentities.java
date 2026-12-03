// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.core.auth;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Protected username-to-instance mapping; contains no credentials or verification material. */
public final class MachineIdentities {
	private static final Set<PosixFilePermission> FILE_PERMISSIONS = Set.of(PosixFilePermission.OWNER_READ,
			PosixFilePermission.OWNER_WRITE);
	private final Path file;
	private volatile Snapshot snapshot;

	public MachineIdentities(Map<String, String> instances) {
		this(null, validated(instances, Map.of()));
	}

	private MachineIdentities(Path file, Snapshot snapshot) {
		this.file = file;
		this.snapshot = snapshot;
	}

	public Map<String, String> instances() { return this.snapshot.instances(); }

	public Map<String, String> producers() { return this.snapshot.producers(); }

	public static MachineIdentities load(Path path) throws IOException {
		Path file = path.toAbsolutePath().normalize();
		if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS))
			return new MachineIdentities(file, validated(Map.of(), Map.of()));
		return new MachineIdentities(file, read(file));
	}

	public synchronized void setInstance(String username, String instanceId) throws IOException {
		if (!validId(username) || !validId(instanceId))
			throw new IllegalArgumentException("Invalid machine identity mapping");
		Map<String, String> updated = new HashMap<>(this.snapshot.instances());
		if (updated.entrySet().stream().anyMatch(entry -> !entry.getKey().equals(username) && entry.getValue().equals(instanceId)))
			throw new IllegalArgumentException("Instance identity is already assigned");
		updated.put(username, instanceId);
		persist(validated(updated, this.snapshot.producers()));
		this.snapshot = validated(updated, this.snapshot.producers());
	}

	public synchronized void setMachine(String username, String instanceId, String producer) throws IOException {
		if (!validId(username) || !validId(instanceId) || producer != null && !validProducer(producer))
			throw new IllegalArgumentException("Invalid machine mapping");
		Map<String, String> updatedInstances = new HashMap<>(this.snapshot.instances());
		if (updatedInstances.entrySet().stream().anyMatch(entry -> !entry.getKey().equals(username) && entry.getValue().equals(instanceId)))
			throw new IllegalArgumentException("Instance identity is already assigned");
		updatedInstances.put(username, instanceId);
		Map<String, String> updatedProducers = new HashMap<>(this.snapshot.producers());
		if (producer == null)
			updatedProducers.remove(username);
		else
			updatedProducers.put(username, producer);
		Snapshot updated = validated(updatedInstances, updatedProducers);
		persist(updated);
		this.snapshot = updated;
	}

	public synchronized void setProducer(String username, String producer) throws IOException {
		String instanceId = this.snapshot.instances().get(username);
		if (!validId(username) || instanceId == null || !validProducer(producer))
			throw new IllegalArgumentException("Invalid machine producer mapping");
		setMachine(username, instanceId, producer);
	}

	public synchronized boolean remove(String username) throws IOException {
		if (!this.snapshot.instances().containsKey(username))
			return false;
		Map<String, String> updatedInstances = new HashMap<>(this.snapshot.instances());
		updatedInstances.remove(username);
		Map<String, String> updatedProducers = new HashMap<>(this.snapshot.producers());
		updatedProducers.remove(username);
		Snapshot updated = validated(updatedInstances, updatedProducers);
		persist(updated);
		this.snapshot = updated;
		return true;
	}

	private void persist(Snapshot updated) throws IOException {
		if (this.file == null)
			return;
		Path parent = this.file.getParent();
		if (parent == null || !Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS))
			throw new IOException("Machine identity directory is unavailable");
		if (Files.exists(this.file, LinkOption.NOFOLLOW_LINKS)) {
			if (!read(this.file).equals(this.snapshot))
				throw new IOException("Machine identity mapping changed outside the application");
		} else if (!this.snapshot.instances().isEmpty()) {
			throw new IOException("Machine identity mapping was removed outside the application");
		}
		Path staged = Files.createTempFile(parent, ".machine-identities-", ".tmp");
		try {
			Files.setPosixFilePermissions(staged, FILE_PERMISSIONS);
			String content = new TreeMap<>(updated.instances()).entrySet().stream()
					.map(entry -> entry.getKey() + "=" + entry.getValue() +
							(updated.producers().containsKey(entry.getKey()) ? "=" + updated.producers().get(entry.getKey()) : "") + "\n")
					.collect(java.util.stream.Collectors.joining());
			byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
			try (FileChannel channel = FileChannel.open(staged, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
				ByteBuffer buffer = ByteBuffer.wrap(bytes);
				while (buffer.hasRemaining()) {
					if (channel.write(buffer) == 0) Thread.yield();
				}
				channel.force(true);
			} finally {
				Arrays.fill(bytes, (byte) 0);
			}
			Files.move(staged, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (UnsupportedOperationException | SecurityException e) {
			throw new IOException("Cannot persist protected machine identity mapping", e);
		} finally {
			Files.deleteIfExists(staged);
		}
	}

	private static Snapshot read(Path file) throws IOException {
		try {
			var permissions = Files.getPosixFilePermissions(file, LinkOption.NOFOLLOW_LINKS);
			if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || !permissions.equals(FILE_PERMISSIONS))
				throw new IOException("Machine identity mapping must be an owner-only regular file");
			if (Files.size(file) > 65536)
				throw new IOException("Machine identity mapping exceeds limit");
			Map<String, String> instances = new HashMap<>();
			Map<String, String> producers = new HashMap<>();
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				if (line.isBlank() || line.startsWith("#"))
					continue;
				String[] fields = line.split("=", -1);
				if ((fields.length != 2 && fields.length != 3) || !validId(fields[0]) || !validId(fields[1]) ||
						fields.length == 3 && !validProducer(fields[2]) ||
						instances.putIfAbsent(fields[0], fields[1]) != null)
					throw new IOException("Invalid or duplicate machine identity mapping");
				if (fields.length == 3)
					producers.put(fields[0], fields[2]);
			}
			return validated(instances, producers);
		} catch (UnsupportedOperationException | SecurityException | IllegalArgumentException e) {
			throw new IOException("Cannot load protected machine identity mapping", e);
		}
	}

	private static Snapshot validated(Map<String, String> instances, Map<String, String> producers) {
		Map<String, String> instanceCopy = Map.copyOf(instances);
		Map<String, String> producerCopy = Map.copyOf(producers);
		if (instanceCopy.entrySet().stream().anyMatch(entry -> !validId(entry.getKey()) || !validId(entry.getValue())) ||
				new HashSet<>(instanceCopy.values()).size() != instanceCopy.size() ||
				producerCopy.entrySet().stream().anyMatch(entry -> !instanceCopy.containsKey(entry.getKey()) ||
						!validProducer(entry.getValue())))
			throw new IllegalArgumentException("Invalid or ambiguous machine identity mapping");
		return new Snapshot(instanceCopy, producerCopy);
	}

	public static boolean validProducer(String value) {
		return "fail2ban".equals(value) || "crowdsec".equals(value);
	}

	public static boolean validId(String value) {
		return value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");
	}

	private record Snapshot(Map<String, String> instances, Map<String, String> producers) {
	}
}
