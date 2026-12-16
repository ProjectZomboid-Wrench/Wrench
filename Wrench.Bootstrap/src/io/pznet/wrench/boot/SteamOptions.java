package io.pznet.wrench.boot;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import static java.nio.file.StandardCopyOption.*;

/** Edits one known Steam KeyValues path only. Unknown layouts are left for the Steam Properties UI. */
public final class SteamOptions {
    private static final List<String> TARGET = List.of("userlocalconfigstore", "software", "valve", "steam", "apps", "108600");
    private static final Pattern FIELD = Pattern.compile("^\\s*\"([^\"]+)\"(?:\\s+\"(.*)\")?\\s*$");

    static String edit(String original, String launch) throws IOException {
        var stack = new ArrayList<String>();
        String section = null;
        String newline = original.contains("\r\n") ? "\r\n" : "\n";
        var lines = new ArrayList<>(Arrays.asList(original.split("\\r?\\n", -1)));
        int end = -1, option = -1;
        String old = "";
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("//")) continue;
            if (line.equals("{") && section != null) {
                stack.add(section);
                section = null;
            } else if (line.equals("}") && !stack.isEmpty()) {
                if (stack.equals(TARGET)) {
                    if (end >= 0) throw new IOException("Duplicate Steam app entry");
                    end = i;
                }
                stack.removeLast();
            } else {
                var field = FIELD.matcher(line);
                if (!field.matches() || section != null) throw new IOException("Unrecognized Steam config");
                if (field.group(2) == null) section = field.group(1).toLowerCase(Locale.ROOT);
                else if (stack.equals(TARGET) && field.group(1).equalsIgnoreCase("LaunchOptions")) {
                    if (option >= 0) throw new IOException("Multiple launch options");
                    option = i;
                    old = field.group(2);
                }
            }
        }
        if (end < 0 || !stack.isEmpty() || section != null) throw new IOException("Missing or invalid Steam app entry");
        var escaped = launch.replace("\\", "\\\\").replace("\"", "\\\"");
        if (old.equals(escaped) || old.startsWith(escaped + " ")) return original;
        if (old.contains("%command%") || old.contains("-javaagent") || old.contains("--") || old.contains("wrench"))
            throw new IOException("Existing wrapper or JVM options. Merge manually in Steam.");
        var value = "\t".repeat(TARGET.size()) + "\"LaunchOptions\"\t\t\"" + escaped
                + (old.isBlank() ? "" : " " + old) + "\"";
        if (option < 0) lines.add(end, value);
        else lines.set(option, value);
        return String.join(newline, lines);
    }

    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        var launch = args[1].equals("launcher") ? "\"" + Path.of("WrenchLaunch.exe").toAbsolutePath() + "\" %command% -javaagent:wrench/wrench-bootstrap.jar --" : args[1];
        var configJson = Path.of("../ProjectZomboid64.json");
        if (args[1].equals("launcher") && Files.exists(configJson)
                && Files.readString(configJson).toLowerCase(Locale.ROOT).contains("javaagent:wrench"))
            throw new IOException("Existing agent in ProjectZomboid64.json. Remove duplicate JVM flags first.");
        if (ProcessHandle.allProcesses().anyMatch(p -> p.info().command()
                .map(cmd -> Path.of(cmd).getFileName().toString().matches("(?i)steam([.]exe)?")).orElse(false)))
            throw new IOException("Exit Steam before editing launch options");
        Path config;
        if (Files.isRegularFile(root) && root.endsWith("localconfig.vdf")) config = root;
        else try (var users = Files.list(root.resolve("userdata"))) {
            var files = users.map(u -> u.resolve("config/localconfig.vdf")).filter(Files::isRegularFile).toList();
            if (files.size() != 1) throw new IOException("Select one Steam profile or set options manually");
            config = files.getFirst();
        }
        var original = Files.readString(config);
        var changed = edit(original, launch);
        if (changed.equals(original)) return;
        var backup = config.resolveSibling("localconfig.vdf.wrench-" + System.currentTimeMillis() + ".bak");
        var temp = Files.createTempFile(config.getParent(), "wrench", ".tmp");
        try {
            Files.writeString(temp, changed);
            Files.copy(config, backup, COPY_ATTRIBUTES);
            if (!Files.readString(config).equals(original)) throw new IOException("Steam config changed during install");
            Files.move(temp, config, ATOMIC_MOVE, REPLACE_EXISTING);
            System.out.println("Steam settings backed up at " + backup);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
