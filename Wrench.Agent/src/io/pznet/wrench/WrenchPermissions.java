package io.pznet.wrench;

import java.util.ArrayList;
import java.util.List;

/**
 * Mods waiting for the player to grant their permissions. Wrench.Host fills this; only {@link WrenchPromptState},
 * a game state Lua can't see into, answers it. Lua has no way to call {@link #decide}.
 */
public final class WrenchPermissions {
    public record Request(String id, String name, String[] descriptions) {
    }

    private static final List<Request> PENDING = new ArrayList<>();
    // Separate from mod permissions. Neither a mod id nor a Lua reload can approve or clear an update.
    private static String expectedVersion;
    private static Runnable firstMenu;
    private static Request update;
    private static Runnable download;
    private static java.util.function.BooleanSupplier restart;

    static String choices() {
        if (download != null) return "Y: Download update    N: Later";
        if (restart != null) return "Y: Restart via Steam    N: Later";
        return "Press Escape to continue";
    }

    public static synchronized void updateFinished(String version, java.util.function.BooleanSupplier relaunch) {
        restart = relaunch;
        update = new Request(null, "Wrench " + version + " is ready", new String[]{
                relaunch == null ? "Restart the game to use this update." :
                        "Close Project Zomboid now and ask Steam to launch it again?",
                "If you keep playing, the update will apply on your next launch."
        });
    }

    public static synchronized void updateFailed() {
        update = new Request(null, "Update failed", new String[]{"Your installation is unchanged. See the log for details."});
    }

    public static synchronized void onFirstMenu(String version, Runnable check) {
        expectedVersion = version;
        firstMenu = check;
    }

    public static synchronized void offerUpdate(String installed, String latest, int bytes, Runnable accept) {
        update = new Request(null, "Wrench " + installed + " to " + latest, new String[] {
                "Download " + ((bytes + 1023) / 1024) + " KiB from GitHub Releases?",
                "The verified update will take effect the next time you start Project Zomboid."
        });
        download = accept;
    }

    private static boolean yieldRequested;
    static boolean promptActive;

    private WrenchPermissions() {
    }

    /** Called by Wrench.Host on every Lua (re)load, before re-adding whatever is still undecided. */
    public static synchronized void clear() {
        PENDING.clear();
    }

    public static synchronized void request(String id, String name, String[] descriptions) {
        PENDING.add(new Request(id, name, descriptions));
    }

    public static synchronized List<Request> pending() {
        return List.copyOf(PENDING);
    }

    static synchronized Request next() {
        return PENDING.isEmpty() ? update : PENDING.get(0);
    }

    static void answer(Request request, boolean allow) {
        if (request.id() != null) {
            decide(request.id(), allow);
            return;
        }
        synchronized (WrenchPermissions.class) {
            if (request != update) return;
            var action = download;
            var relaunch = restart;
            update = null;
            download = null;
            restart = null;
            if (!allow) return;
            if (action != null) Thread.startVirtualThread(action);
            else if (relaunch != null) {
                if (relaunch.getAsBoolean()) zombie.core.Core.getInstance().quitToDesktop();
                else update = new Request(null, "Restart manually", new String[]{"Steam restart was unavailable. Your update is ready."});
            }
        }
    }

    /** Records the player's answer in Wrench.Host, which loads the mod straight away if allowed. */
    static void decide(String id, boolean allow) {
        synchronized (WrenchPermissions.class) {
            PENDING.removeIf(r -> r.id().equals(id));
        }
        WrenchNative.onPermissionDecision(id, allow);
    }

    // The main menu yields to the prompt only from a plain "stay here" update, so starting a game is never hijacked;
    // redirectState then has to see the request from that same update.
    public static synchronized boolean shouldYield() {
        if (firstMenu != null && expectedVersion.equals(WrenchInfo.hostVersion())) {
            Thread.startVirtualThread(firstMenu);
            firstMenu = null;
        }
        yieldRequested = !promptActive && (update != null || !PENDING.isEmpty());
        return yieldRequested;
    }

    public static synchronized Object takeYieldRedirect(Object state) {
        if (!yieldRequested || !state.getClass().getName().equals("zombie.gameStates.MainScreenState"))
            return null;
        yieldRequested = false;
        return new WrenchPromptState();
    }
}
