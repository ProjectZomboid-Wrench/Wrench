package se.krka.kahlua.vm;

// Records which Lua environment the agent compiled a chunk for.
public record LuaClosure(KahluaTable env) {
}
