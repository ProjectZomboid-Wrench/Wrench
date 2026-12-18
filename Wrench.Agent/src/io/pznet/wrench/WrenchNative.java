package io.pznet.wrench;

/** Implemented in Wrench.Host; bound with RegisterNatives when the host initialises. */
public final class WrenchNative {
    private WrenchNative() {
    }

    public static native void onLuaEvent(int event, Object args, boolean afterLua);

    public static native void onLuaEventBatch(int event, Object[] events);

    public static native Object invokeFunction(long id, Object args);

    public static native void onPermissionDecision(String modId, boolean allow);

    public static native void releaseFunction(long id);
}
