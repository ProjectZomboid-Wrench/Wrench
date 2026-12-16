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
        String merged = merge(old, launch);
        if (merged.equals(old)) return original;
        var value = "\t".repeat(TARGET.size()) + "\"LaunchOptions\"\t\t\"" + merged + "\"";
        if (option < 0) lines.add(end, value);
        else lines.set(option, value);
        return String.join(newline, lines);
    }

    // Work on the VDF-escaped text so existing game arguments retain their exact spelling.
    private static String merge(String old, String launch) throws IOException {
        if (!launch.equals("-agentpath:wrench/wrench-agent.dll --")
                && !launch.equals("-javaagent:wrench/wrench-bootstrap.jar --"))
            throw new IOException("Unexpected Wrench launch option");
        String agent = launch.substring(0, launch.length() - " --".length());
        var separator = Pattern.compile("(?<!\\S)--(?!\\S)").matcher(old);
        int split = separator.find() ? separator.start() : -1;
        String lower = old.toLowerCase(Locale.ROOT);
        if (lower.contains("%command%") || (split >= 0 && separator.find()))
            throw new IOException("Ambiguous launch options. Merge manually in Steam.");
        if (split < 0) {
            if (lower.matches(".*-(javaagent|agentlib|agentpath):.*") || lower.contains("--"))
                throw new IOException("Missing JVM separator. Merge manually in Steam.");
            return old.isBlank() ? launch : launch + " " + old;
        }

        String prefix = old.substring(0, split).strip();
        String remaining = old.substring(split);
        boolean installed = false;
        for (String flag : prefix.split("\\s+")) {
            if (flag.equals(agent) && !installed) installed = true;
            else if (!flag.matches("(-agentlib:zbNative|-javaagent:ZombieBuddy[.]jar)(=[A-Za-z0-9.,_=-]+)?"))
                throw new IOException("Unknown or duplicate JVM option. Merge manually in Steam.");
        }
        if (remaining.matches(".*-(javaagent|agentlib|agentpath):.*"))
            throw new IOException("Agent after JVM separator. Merge manually in Steam.");
        return installed ? old : old.substring(0, split) + agent + " " + remaining;
    }

    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        var launch = args[1];
        var configJson = Path.of("../ProjectZomboid64.json");
        if (launch.startsWith("-agentpath:") && Files.exists(configJson)
                && Files.readString(configJson).toLowerCase(Locale.ROOT)
                        .matches("(?s).*-(javaagent|agentpath):[^\"\\r\\n]*wrench.*"))
            throw new IOException("Existing Wrench agent in ProjectZomboid64.json. Check for duplicate JVM flags.");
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
