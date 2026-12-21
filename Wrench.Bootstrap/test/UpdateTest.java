package io.pznet.wrench.boot;

import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public final class UpdateTest {
    interface Checked { void call() throws Exception; }

    private static void rejects(Checked check) throws Exception {
        try { check.call(); }
        catch (Exception expected) { return; }
        throw new AssertionError("Accepted invalid input");
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        var store = new Store(root, Release.key());
        var manifest = Files.readAllBytes(root.resolve("wrench.release"));
        var release = Release.verify(manifest, store.key());
        var zip = Files.readAllBytes(root.resolve(release.filename()));
        require(release.newerThan("42.23.9") && !release.newerThan("42.23.10") && !release.newerThan("42.23.11"));
        require(release.updates("42.23.9") && !release.updates("42.23.10") && !release.updates("42.23.11"));
        require(!release.updates("42.22.99") && !release.updates("41.23.9"));
        rejects(() -> Release.version("42.23.10-preview"));
        rejects(() -> Release.version("../1.0.0"));
        var forged = manifest.clone();
        forged[10] = '2';
        rejects(() -> Release.verify(forged, store.key()));
        rejects(() -> store.stage(release, Arrays.copyOf(zip, zip.length / 2)));
        require(!Files.exists(store.directory("42.23.10")));
        store.stage(release, zip);
        store.point("pending", "42.23.10");
        require(store.select(true).equals("42.23.9")); // servers remain pinned
        require(store.select(false).equals("42.23.10"));
        require(store.select(false).equals("42.23.9")); // crashed before menu
        store.point("pending", "42.23.10");
        store.confirm(store.select(false));
        require(store.select(false).equals("42.23.10"));
        Files.writeString(store.directory("42.23.10").resolve("host/Wrench.Host.dll"), "changed");
        require(store.select(false).equals("42.23.9"));
        store.point("pending", "42.23.10");
        require(store.select(false).equals("42.23.9"));
        rejects(() -> store.stage(release, Arrays.copyOf(zip, 10)));
        require(Files.readString(store.directory("42.23.10").resolve("host/Wrench.Host.dll")).equals("changed"));
        store.stage(release, zip);
        store.verify("42.23.10");
        System.out.println("PASS repair, signature, version ordering, staging, pinned server, rollback and tampering");

        var profile = "\"UserLocalConfigStore\"\n{\n\"Software\"\n{\n\"Valve\"\n{\n\"Steam\"\n{\n\"apps\"\n{\n"
                + "\"108600\"\n{\n\"LaunchOptions\" \"-debug\"\n}\n\"99\"\n{\n\"LaunchOptions\" \"other\"\n}\n}\n}\n}\n}\n}\n";
        var launch = "-javaagent:wrench/wrench-bootstrap.jar --";
        var result = SteamOptions.edit(profile, launch);
        require(result.contains(launch + " -debug") && result.contains("\"other\""));
        require(SteamOptions.edit(result, launch).equals(result));
        rejects(() -> SteamOptions.edit(profile.replace("-debug", "%command%"), launch));
        rejects(() -> SteamOptions.edit(profile.replace("108600", "1"), launch));
        require(SteamOptions.edit(profile.replace("\n","\r\n"), launch).equals(result.replace("\n","\r\n")));
        var windows = "-agentpath:wrench/wrench-agent.dll --";
        for (String buddy : new String[]{"-agentlib:zbNative=policy=deny-new", "-javaagent:ZombieBuddy.jar=verbosity=1"}) {
            String flags = buddy.startsWith("-agentlib") ? windows : launch;
            String existing = profile.replace("-debug", buddy + " -- -debug");
            String both = SteamOptions.edit(existing, flags);
            require(both.contains(buddy + " " + flags + " -debug"));
            require(SteamOptions.edit(both, flags).equals(both));
            rejects(() -> SteamOptions.edit(profile.replace("-debug", buddy), flags));
        }
        for (String unsafe : new String[]{"-agentlib:other --", "-javaagent:old.jar --", "-- --",
                "-agentlib:zbNative -- --", "-debug --", "-- -agentlib:zbNative"})
            rejects(() -> SteamOptions.edit(profile.replace("-debug", unsafe), windows));
        System.out.println("PASS profile scoping, existing options, duplicate installs and CRLF");

        var launched = new AtomicBoolean();
        var process = new ProcessBuilder("sleep", "0.2").start();
        Restart.afterExit(process.toHandle(), () -> {
            require(!process.isAlive());
            launched.set(true);
        });
        require(launched.get());
        System.out.println("PASS process handoff without launching Steam");
    }
}
