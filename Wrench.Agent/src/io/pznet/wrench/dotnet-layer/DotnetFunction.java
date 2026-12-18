package io.pznet.wrench;

import se.krka.kahlua.vm.JavaFunction;
import se.krka.kahlua.vm.LuaCallFrame;
import java.lang.ref.Cleaner;
import java.lang.ref.Reference;

/** A Lua-callable function backed by a delegate registered in Wrench.Host under {@code id}. */
public final class DotnetFunction implements JavaFunction {
    private static final Cleaner CLEANER = Cleaner.create();
    private final long id;

    DotnetFunction(long id) {
        this.id = id;
        CLEANER.register(this, () -> WrenchNative.releaseFunction(id));
    }

    @Override
    public int call(LuaCallFrame callFrame, int nArguments) {
        try {
            var args = new Object[nArguments];
            for (var i = 0; i < nArguments; i++)
                args[i] = callFrame.get(i);
            var results = WrenchLua.decode(WrenchNative.invokeFunction(id, WrenchLua.encode(args)));
            for (var result : results)
                callFrame.push(result);
            return results.length;
        } finally {
            Reference.reachabilityFence(this);
        }
    }

    @Override
    public String toString() {
        return "dotnet function #" + id;
    }
}
