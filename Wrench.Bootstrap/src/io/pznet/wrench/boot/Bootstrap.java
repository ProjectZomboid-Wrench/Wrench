package io.pznet.wrench.boot;

import io.pznet.wrench.WrenchAgent;
import io.pznet.wrench.WrenchPermissions;
import java.lang.instrument.Instrumentation;
import java.nio.file.*;
import java.util.jar.JarFile;

/** The installer pins this JAR and its public key. Loader updates never replace either. */
public final class Bootstrap {
    private Bootstrap() {}

    private static Store store() throws Exception {
        var jar = Bootstrap.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        return new Store(Path.of(jar).getParent(), Release.key());
    }

    public static void premain(String args, Instrumentation instrumentation) {
        try {
            var store = store();
            boolean server = "server".equals(args);
            var version = store.select(server);
            var dir = store.directory(version);
            // Append both explicitly. appendToSystemClassLoaderSearch need not honour manifest Class-Path.
            try (var jars = Files.newDirectoryStream(dir, "*.jar")) {
                for (var file : jars)
                    instrumentation.appendToSystemClassLoaderSearch(new JarFile(file.toFile()));
            }
            if (!server) WrenchPermissions.onFirstMenu(version, () -> check(store, version));
            WrenchAgent.premain(null, instrumentation);
        } catch (Throwable failure) {
            // A failed premain would abort the JVM before the missing-loader screen could run.
            System.err.println("[Wrench] Could not start loader: " + failure);
            failure.printStackTrace();
        }
    }

    private static void check(Store store, String version) {
        try {
            store.confirm(version);
            if (version.startsWith("0.0.")) return; // disposable preview keys
            var release = Release.latest();
            if (!release.updates(version)) return;
            WrenchPermissions.offerUpdate(version, release.version(), release.size(), () -> {
                try {
                    store.stage(release, release.download());
                    store.point("pending", release.version());
                    WrenchPermissions.updateFinished(release.version(), Restart.available() ? Restart::schedule : null);
                    System.out.println("[Wrench] Update ready for next launch: " + release.version());
                } catch (Exception e) {
                    WrenchPermissions.updateFailed();
                    System.err.println("[Wrench] Update failed, keeping " + version + ": " + e);
                }
            });
        } catch (Exception e) {
            System.err.println("[Wrench] Cannot check for updates: " + e);
        }
    }

    /** Explicit first install or offline maintenance. No dependence on the game or CLR. */
    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].equals("install"))
            throw new IllegalArgumentException("Usage: java -jar wrench-bootstrap.jar install <release-directory>");
        var store = store();
        var local = Path.of(args[1]);
        var release = Release.verify(Files.readAllBytes(local.resolve("wrench.release")), store.key());
        if (Files.exists(store.root().resolve("active"))) {
            var active = store.read("active");
            if (!release.newerThan(active)) {
                try {
                    store.verify(active);
                    System.out.println("[Wrench] Already installed " + active);
                    return;
                } catch (Exception damaged) {
                    if (!active.equals(release.version())) throw damaged;
                    System.out.println("[Wrench] Repairing " + active);
                }
            }
        }
        store.stage(release, Files.readAllBytes(local.resolve(release.filename())));
        Files.deleteIfExists(store.root().resolve("pending"));
        Files.deleteIfExists(store.root().resolve("previous"));
        store.point("active", release.version());
        System.out.println("[Wrench] Installed " + release.version());
    }
}
