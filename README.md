# Wrench

A Project Zomboid mod loader that runs .NET mods inside the game, alongside Lua and jar mods. A .NET mod can do what a Lua mod can: it sees the same game API, through JNI and Kahlua.

This repository holds the loader itself:

- **Wrench.Agent**: a Java agent (`-javaagent`) that hooks PZ's Lua event dispatch and game states with ByteBuddy, and starts the .NET runtime in-process through `hostfxr` using Java's FFM API.
- **Wrench.Host**: the .NET side. It attaches to the running JVM, finds and vets mods, loads each into its own `AssemblyLoadContext`, and routes Lua events to them.
- **Wrench.MetaMod**: the `Wrench` PZ mod that .NET mods require. It tells players who don't have the loader installed how to get it.

The mod-facing API lives in its own repositories and is consumed here as NuGet packages:

| Package | Repository |
|---|---|
| `Wrench.Api` | [Wrench.API](https://github.com/ProjectZomboid-Wrench/Wrench.API) |
| `Wrench.Game.Java` | [Wrench.Game.Java](https://github.com/ProjectZomboid-Wrench/Wrench.Game.Java) |
| `Wrench.Game.Lua` | [Wrench.Game.Lua](https://github.com/ProjectZomboid-Wrench/Wrench.Game.Lua) |

Example mods are in [Wrench.Samples](https://github.com/ProjectZomboid-Wrench/Wrench.Samples).

## Mod safety

.NET has no in-process sandbox, so every mod is vetted before it loads. Its metadata and IL are inspected without loading the assembly. The checks reject access to I/O, networking, processes, reflection, interop and unverifiable IL. `dynamic` calls are gated again at run time. By default a mod can do what a Lua mod can, and nothing more.

A mod that needs more declares `dotnetPermissions=full` in its `mod.info`. The player is asked once per version of the mod's code. The prompt runs as a game state in the agent, outside Lua, so other mods can't answer it.

## Building

Requirements:

- .NET 11 SDK (`global.json` allows release candidates)
- JDK 22 or later (`javac`/`jar` on `PATH` or `JAVA_HOME`)
- the Wrench API packages in `../packages/`. Run `dotnet pack` in Wrench.API, Wrench.Game.Java and Wrench.Game.Lua (in that order), or set `-p:WrenchPackages=<folder>` to use packages from somewhere else.

```sh
git clone --recurse-submodules https://github.com/ProjectZomboid-Wrench/Wrench.git
cd Wrench
dotnet build Wrench.sln
dotnet test Wrench.sln
```

[JNIBinding](https://github.com/ProjectZomboid-Wrench/JNIBinding) is a submodule at `JNIBinding/`.

`Wrench.Tests` runs the real agent jar under `java -javaagent:` against fake PZ and Kahlua classes. `Wrench.Host.Tests` compiles attack mods with Roslyn and checks that vetting rejects each one for the right reason.

## Installing into Project Zomboid (Linux)

These are development install steps. The planned player install, a bootstrap agent that loads and updates Wrench from the Steam Workshop plus an installer, is in [docs/distribution.md](docs/distribution.md).

1. Copy `Wrench.Tests/bin/<Configuration>/net11.0/dist/` to `projectzomboid/wrench/`.
2. Bundle a .NET runtime at `wrench/runtime/` (`host/` and `shared/` from a .NET install), since Steam may not expose the system one.
3. Add `"-javaagent:wrench/wrench-agent.jar"` to `vmArgs` in `ProjectZomboid64.json`.

Wrench's log goes to the game's stdout, which `projectzomboid.sh` redirects to `~/Zomboid/projectzomboid.sh.log`. Set `WRENCH_LOG_LEVEL` (`Trace`, `Debug`, `Info`, …) to change how much is logged.

## After a game update

- `dotnet run tools/CheckAgentStubs.cs -- <projectzomboid.jar>` checks that the PZ classes the agent compiles against (`Wrench.Agent/stubs/`) still match the game.
- Re-check the event hook with `javap -c zombie.Lua.LuaEventManager`. Every `triggerEvent*` overload must still end in `Event.trigger`.
