package io.pznet.wrench.boot;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Immutable side-by-side releases. Only the active and pending pointers change during normal use. */
record Store(Path root, PublicKey key) {
    Path directory(String version) { return root.resolve("versions").resolve(Release.version(version)); }
    String read(String name) throws IOException {
        return Release.version(Files.readString(root.resolve(name)).strip());
    }

    void point(String name, String version) throws IOException {
        var tmp = Files.createTempFile(root, "pointer-", ".tmp");
        try {
            Files.writeString(tmp, Release.version(version) + "\n");
            Files.move(tmp, root.resolve(name), ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    void stage(Release release, byte[] zip) throws Exception {
        var destination = directory(release.version());
        if (Files.exists(destination, NOFOLLOW_LINKS)) {
            try {
                verify(release.version());
                return;
            } catch (Exception damaged) {
                // Leave the old directory in place until its replacement has passed verification.
                System.err.println("[Wrench] Invalid cached release: " + damaged);
            }
        }
        Files.createDirectories(destination.getParent());
        var temp = Files.createTempDirectory(destination.getParent(), ".staging-");
        try {
            Files.write(temp.resolve("wrench.release"), release.envelope());
            Files.write(temp.resolve("payload.zip"), zip);
            unpack(temp, release, zip, true);
            if (Files.exists(destination, NOFOLLOW_LINKS)) {
                var backup = destination.resolveSibling(".damaged-" + UUID.randomUUID());
                Files.move(destination, backup, ATOMIC_MOVE);
                try {
                    Files.move(temp, destination, ATOMIC_MOVE);
                } catch (IOException failure) {
                    Files.move(backup, destination, ATOMIC_MOVE);
                    throw failure;
                }
                System.out.println("[Wrench] Previous files saved in " + backup);
            } else {
                Files.move(temp, destination, ATOMIC_MOVE);
            }
        } finally {
            if (Files.exists(temp)) {
                try (var files = Files.walk(temp)) {
                    for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
                }
            }
        }
    }

    void verify(String version) throws Exception {
        var dir = directory(version);
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw new IOException("Missing release " + version);
        var release = Release.verify(bounded(dir.resolve("wrench.release"), 1024), key);
        if (!release.version().equals(version)) throw new IOException("Version mismatch");
        unpack(dir, release, bounded(dir.resolve("payload.zip"), release.size()), false);
    }

    private static byte[] bounded(Path path, int limit) throws IOException {
        if (!Files.isRegularFile(path, NOFOLLOW_LINKS) || Files.size(path) > limit)
            throw new IOException("Invalid release file " + path);
        try (var input = Files.newInputStream(path)) {
            return input.readNBytes(limit + 1);
        }
    }

    // The signed ZIP is the file inventory. Only the agent and its private dependencies are executable here.
    private static void unpack(Path dir, Release release, byte[] zip, boolean write) throws Exception {
        var sha = MessageDigest.getInstance("SHA-256");
        if (zip.length != release.size() || !HexFormat.of().formatHex(sha.digest(zip)).equals(release.digest()))
            throw new IOException("Release archive failed verification");
        var names = new HashSet<String>();
        int remaining = 128 * 1024 * 1024;
        if (write) Files.createDirectory(dir.resolve("host"));
        try (var input = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry; (entry = input.getNextEntry()) != null;) {
                var path = entry.getName();
                if (!path.startsWith("wrench/")) continue;
                var name = path.substring(7);
                if (!name.matches("wrench-agent[.]jar|byte-buddy-[0-9.]+[.]jar|host/[A-Za-z0-9_.-]+[.](dll|json)")
                        || !names.add(name)) throw new IOException("Unexpected payload path " + path);
                var data = input.readNBytes(remaining + 1);
                remaining -= data.length;
                if (remaining < 0) throw new IOException("Expanded payload too large");
                var file = dir.resolve(name);
                if (write) Files.write(file, data, StandardOpenOption.CREATE_NEW);
                else if (!Arrays.equals(data, bounded(file, data.length)))
                    throw new IOException("Modified release file " + name);
            }
        }
        if (!names.containsAll(List.of("wrench-agent.jar", "host/Wrench.Host.dll",
                "host/Wrench.Host.deps.json", "host/Wrench.Host.runtimeconfig.json"))
                || names.stream().filter(n -> n.startsWith("byte-buddy-")).count() != 1)
            throw new IOException("Incomplete loader ZIP");
        names.addAll(List.of("host", "wrench.release", "payload.zip"));
        try (var tree = Files.walk(dir)) {
            for (var path : tree.skip(1).toList())
                if (Files.isSymbolicLink(path) || !names.remove(dir.relativize(path).toString().replace(File.separatorChar, '/')))
                    throw new IOException("Unexpected cached file " + path);
        }
        if (!names.isEmpty()) throw new IOException("Incomplete release cache");
    }

    void confirm(String version) throws IOException {
        String active = read("active");
        if (version.equals(active)) return;
        point("previous", active);
        point("active", version);
    }

    // Consuming pending before handing control to the new agent leaves active intact on a crash.
    String select(boolean server) throws Exception {
        var active = read("active");
        if (!server && Files.exists(root.resolve("pending"))) {
            try {
                var next = read("pending");
                Files.delete(root.resolve("pending"));
                if (Release.verify(bounded(directory(next).resolve("wrench.release"), 1024), key).updates(active)) {
                    verify(next);
                    return next;
                }
            } catch (Exception ex) {
                System.err.println("[Wrench] Skipped pending update: " + ex);
            }
        }
        try {
            verify(active);
            return active;
        } catch (Exception ex) {
            if (server || !Files.exists(root.resolve("previous"))) throw ex;
            var previous = read("previous");
            verify(previous);
            System.err.println("[Wrench] Falling back to " + previous + ": " + ex);
            point("active", previous);
            return previous;
        }
    }
}
