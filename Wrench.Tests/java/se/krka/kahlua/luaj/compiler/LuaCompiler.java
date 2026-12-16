package se.krka.kahlua.luaj.compiler;

import se.krka.kahlua.vm.KahluaTable;
import se.krka.kahlua.vm.LuaClosure;

public final class LuaCompiler {
    public static LuaClosure loadstring(String source, String name, KahluaTable env) {
        return new LuaClosure(env);
    }
}
