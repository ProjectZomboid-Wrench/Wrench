package io.pznet.wrench.boot;

import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.FutureTask;

/** Short-lived helper launched only by a separate confirmation on the idle main menu. */
public final class Restart {
    private static final String GAME = "steam://rungameid/108600";
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

    static boolean available() {
        return "108600".equals(System.getenv("SteamAppId"))
                && (WINDOWS || Files.isExecutable(Path.of("/usr/bin/xdg-open")));
    }

    static boolean schedule() {
        try {
            var java = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "javaw.exe" : "java");
            var jar = Path.of(Restart.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            var child = new ProcessBuilder(java.toString(), "-cp", jar.toString(), Restart.class.getName(),
                    Long.toString(ProcessHandle.current().pid()));
            // Do not inject the game agent or the game's preloaded libraries into the helper.
            for (var name : new String[]{"JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "LD_PRELOAD"})
                child.environment().remove(name);
            var process = child.redirectError(ProcessBuilder.Redirect.DISCARD).start();
            boolean ready = false;
            try {
                var response = new FutureTask<>(() -> process.inputReader().readLine());
                Thread.startVirtualThread(response);
                ready = "ready".equals(response.get(3, TimeUnit.SECONDS));
                return ready;
            } finally {
                if (!ready) process.destroy();
            }
        } catch (Exception e) {
            System.err.println("[Wrench] Unable to schedule Steam restart: " + e);
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        var parent = ProcessHandle.of(Long.parseLong(args[0])).orElseThrow();
        if (!ProcessHandle.current().parent().orElseThrow().equals(parent)) return;
        System.out.println("ready");
        System.out.flush();
        afterExit(parent, () -> {
            try {
                var command = WINDOWS
                        ? new ProcessBuilder("rundll32.exe", "url.dll,FileProtocolHandler", GAME)
                        : new ProcessBuilder("/usr/bin/xdg-open", GAME);
                command.start();
            } catch (Exception e) {
                System.err.println("[Wrench] Steam relaunch failed: " + e);
            }
        });
    }

    static void afterExit(ProcessHandle process, Runnable launch) throws Exception {
        process.onExit().get(90, TimeUnit.SECONDS);
        Thread.sleep(2500); // let Steam observe the game closing
        launch.run();
    }
}
