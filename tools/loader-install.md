# Wrench loader

This archive contains the Java agent, Byte Buddy, the .NET host and its dependencies, and the Wrench support mod. It requires a compatible .NET 11 runtime and Project Zomboid's Java 25 runtime.

## Manual installation on Linux

1. Copy the lowercase `wrench/` directory into the Project Zomboid installation, beside `ProjectZomboid64.json`.
2. Make .NET 11 available to the game. If Steam cannot find the system runtime, put the runtime's `host/` and `shared/` directories under `wrench/runtime/`.
3. Add `"-javaagent:wrench/wrench-agent.jar"` to the `vmArgs` array in `ProjectZomboid64.json`.
4. Copy `mods/Wrench/` to `~/Zomboid/mods/Wrench/`. Enable Wrench and your .NET mods in the game's Mods menu.

The runtime, game files and a Windows launcher shim are not included.
