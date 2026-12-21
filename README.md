# Wrench

A Project Zomboid mod loader that runs .NET mods inside the game, alongside Lua and jar mods. A .NET mod can do what a Lua mod can: it sees the same game API, through JNI and Kahlua.

## Install for Build 42.23

Find a matching **42.23.x** installer under [Releases](https://github.com/ProjectZomboid-Wrench/Wrench/releases). If none is listed, this build is still in testing. Use **WrenchSetup.exe** for Windows x64 Normal Launch or **WrenchSetup-linux-x64.tar.gz** for native Linux x64. Close the game and exit Steam before letting the installer edit launch options. It can install a private .NET 11 runtime if needed.

Enable [Wrench – .NET Mod Support](https://steamcommunity.com/sharedfiles/filedetails/?id=3860339462) and your dependent mods. Check for the Wrench version on the main menu. The Workshop item only detects a missing loader. See [installation, repair and removal](installer/README.md) and [release readiness](installer/RELEASE.md).

This branch targets Wrench.Api 0.1.1 and both 42.23.0 bindings. Loader patch revisions are independent. The updater stays on the installed loader’s game line. After a game update to a different line, choose a matching installer manually.

## Components

- **Wrench.Agent**: a Java agent (`-javaagent`) that hooks PZ's Lua event dispatch and game states with ByteBuddy, and starts the .NET runtime in-process through `hostfxr` using Java's FFM API.
- **Wrench.Host**: the .NET side. It attaches to the running JVM, finds and vets mods, loads each into its own `AssemblyLoadContext`, and routes Lua events to them.
- **Wrench.MetaMod**: the `Wrench` PZ mod that .NET mods require. It tells players who don't have the loader installed how to get it.

The mod-facing API lives in its own repositories and is consumed here as NuGet packages:

| Package | Repository |
|---|---|
| `Wrench.Api` | [Wrench.API](https://github.com/ProjectZomboid-Wrench/Wrench.API) |
| `Wrench.Game.Java` | [Wrench.Game.Java](https://github.com/ProjectZomboid-Wrench/Wrench.Game/tree/main/Wrench.Game.Java) |
| `Wrench.Game.Lua` | [Wrench.Game.Lua](https://github.com/ProjectZomboid-Wrench/Wrench.Game/tree/main/Wrench.Game.Lua) |

Example mods are in [Wrench.Samples](https://github.com/ProjectZomboid-Wrench/Wrench.Samples).

## Mod safety

.NET has no in-process sandbox, so every mod is vetted before it loads. Its metadata and IL are inspected without loading the assembly. The checks reject access to I/O, networking, processes, reflection, interop and unverifiable IL. `dynamic` calls are gated again at run time. These checks reduce risk. Install mods only from sources you trust.

A mod that needs more declares `dotnetPermissions=full` in its `mod.info`. The player is asked once per version of the mod's code. The prompt runs as a game state in the agent, outside Lua, so other mods can't answer it.

## Building

Requirements:

- .NET 11 SDK (`global.json` allows release candidates)
- JDK 22 or later (`javac`/`jar` on `PATH` or `JAVA_HOME`)
- NuGet.org access for stable dependencies. For local development, opt into a local feed with `-p:WrenchPackages=<folder>`. Avoid reusing published version numbers for local packages.

```sh
git clone --recurse-submodules https://github.com/ProjectZomboid-Wrench/Wrench.git
cd Wrench
dotnet build Wrench.sln
dotnet test Wrench.sln
```

[JNIBinding](https://github.com/ProjectZomboid-Wrench/JNIBinding) is a submodule at `JNIBinding/`.

`Wrench.Tests` runs the real agent jar under `java -javaagent:` against fake PZ and Kahlua classes. `Wrench.Host.Tests` compiles attack mods with Roslyn and checks that vetting rejects each one for the right reason.

## Installing into Project Zomboid (Linux)

These are development install steps. For the installer prototype and signed GitHub updates, see [installer/README.md](installer/README.md).

1. Copy the JARs and `host/` from `Wrench.Tests/bin/<Configuration>/net11.0/dist/` to `projectzomboid/wrench/`. Leave out the test mods.
2. Bundle a .NET runtime at `wrench/runtime/` (`host/` and `shared/` from a .NET install), since Steam may not expose the system one.
3. Add `"-javaagent:wrench/wrench-agent.jar"` to `vmArgs` in `ProjectZomboid64.json`.

Wrench's log goes to the game's stdout, which `projectzomboid.sh` redirects to `~/Zomboid/projectzomboid.sh.log`. Set `WRENCH_LOG_LEVEL` (`Trace`, `Debug`, `Info`, …) to change how much is logged.

## After a game update

- `dotnet run tools/CheckAgentStubs.cs -- <projectzomboid.jar>` checks that the PZ classes the agent compiles against (`Wrench.Agent/stubs/`) still match the game.
- Re-check the event hook with `javap -c zombie.Lua.LuaEventManager`. Every `triggerEvent*` overload must still end in `Event.trigger`.

## License

This Source Code Form is subject to the terms of the Mozilla Public
License, v. 2.0. If a copy of the MPL was not distributed with this
file, You can obtain one at https://mozilla.org/MPL/2.0/.

The [MPL 2.0](LICENSE) covers original code in this repository, including the managed host, Java agent and bootstrap, native Windows shim, support mod, installers, build tools and tests. Wrench.Api, the Java and Lua bindings, JNIBinding and other bundled dependencies retain their own terms. See the [dependency notices](licenses/README.md).

The loader ZIP includes the license and a link to the corresponding source revision in `SOURCE.txt`. Both installers bundle this ZIP.
