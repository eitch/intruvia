// SPDX-License-Identifier: AGPL-3.0-only
package li.intruvia.app;

import java.nio.CharBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Container lifecycle and serialized offline privilege operations.
 */
public final class DeploymentEntrypoint {
	private DeploymentEntrypoint() {
	}

	static void main(String[] args) {
		try {
			int status = run(args, System.getenv());
			if (status != 0)
				System.exit(status);
		} catch (Exception e) {
			StartupFailure failure = e instanceof StartupFailure startup ? startup :
					new StartupFailure("container startup", e);
			StartupFailureLog.record(failure);
			System.err.println(failure.getMessage());
			System.err.println("Startup diagnostics: " + StartupFailureLog.path());
			System.exit(1);
		}
	}

	static int run(String[] args, Map<String, String> environment) throws Exception {
		if (args.length < 4)
			throw ProvisioningFiles.failure();
		Path runtime = Path.of(args[0]).toAbsolutePath().normalize();
		Path templates = Path.of(args[1]).toAbsolutePath().normalize();
		int port = Integer.parseInt(args[2]);
		if (port < 0 || port > 65535)
			throw ProvisioningFiles.failure();
		Path jar = Path
				.of(DeploymentEntrypoint.class.getProtectionDomain().getCodeSource().getLocation().toURI())
				.toAbsolutePath()
				.normalize();
		if (!Files.isRegularFile(jar))
			throw ProvisioningFiles.failure();
		RuntimeLock lock;
		try {
			lock = RuntimeLock.acquire(runtime);
		} catch (RuntimeException e) {
			throw new StartupFailure("runtime lock acquisition", e);
		}
		try (lock) {
			if (args[3].equals("serve") && args.length == 4) {
				char[] password = FirstStartProvisioner.ensureInitialized(lock, runtime, templates,
						environment.get("INTRUVIA_PUBLIC_ORIGIN"), environment, jar);
				if (password != null) {
					displayPassword("Initial administrator password (shown once; save it now):", password);
					return 0;
				}
				IntruviaApplication.main(new String[]{runtime.toString(), Integer.toString(port)});
				return 0;
			}
			if (!args[3].equals("offline"))
				throw ProvisioningFiles.failure();
			FirstStartProvisioner.validateExisting(lock, runtime);
			List<String> command = Arrays.asList(Arrays.copyOfRange(args, 4, args.length));
			if (command.equals(List.of("reset-initial-password")) || command.equals(List.of("reset-viewer-password"))) {
				char[] password = FirstStartProvisioner.resetInitialAccountPassword(lock, runtime, jar);
				displayPassword("Replacement account password (shown once; save it now):", password);
				return 0;
			}
			validateOffline(command);
			return PrivilegeToolRunner.offline(jar, runtime.resolve("config"), command);
		}
	}

	private static void displayPassword(String label, char[] password) {
		try {
			System.out.println(label);
			System.out.append(CharBuffer.wrap(password));
			System.out.println();
			System.out.flush();
		} finally {
			Arrays.fill(password, '\0');
		}
	}

	private static void validateOffline(List<String> command) throws Exception {
		if (command.isEmpty())
			throw ProvisioningFiles.failure();
		int passwordIndex = switch (command.getFirst()) {
			case "hash" -> command.size() == 3 ? 1 : -1;
			case "issue" -> command.size() == 8 ? 2 : -1;
			case "revoke" -> command.size() == 4 ? 2 : -1;
			default -> -1;
		};
		if (passwordIndex < 0)
			throw ProvisioningFiles.failure();
		Path password = Path.of(command.get(passwordIndex)).toAbsolutePath().normalize();
		RuntimeLock.requireDirectory(password.getParent());
		RuntimeLock.requireFile(password);
	}
}