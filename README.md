# Wrench

Wrench lets you write [Project Zomboid](https://projectzomboid.com/) mods in C# (or F#, or Visual Basic) instead of
Lua. A .NET mod ships as an ordinary PZ mod, local or on the Workshop. It runs inside the game alongside the Java engine
and the Lua scripts, with typed access to both.

```csharp
using Wrench;

public sealed class Hello : ModInstance
{
    public override void OnLoad() =>
        RegisterLuaEvent(LuaEvents.OnGameStart, () => Log.Info("Hello from C#"));
}
```

This repository is the **loader**: the Java agent that starts .NET inside the game, and the host that loads, vets and
runs mods. For writing mods, see [Wrench.Samples](https://github.com/ProjectZomboid-Wrench/Wrench.Samples).

## The repositories

| Repository | What it is |
|---|---|
| **Wrench** (this one) | The loader: Java agent, .NET host, the Wrench support mod, tests and benchmarks. |
| [JNIBinding](https://github.com/ProjectZomboid-Wrench/JNIBinding) | Low-level JNI bindings for .NET. Wrench uses it to talk to the game's JVM. |
| [Wrench.API](https://github.com/ProjectZomboid-Wrench/Wrench.API) | `Wrench.Api` package: `ModInstance`, events, Lua access, and the build step that packages a mod. |
| [Wrench.Game.Java](https://github.com/ProjectZomboid-Wrench/Wrench.Game.Java) | `Wrench.Game.Java` package: typed wrappers for the Java classes PZ exposes to Lua (`Zomboid.Java.*`). |
| [Wrench.Game.Lua](https://github.com/ProjectZomboid-Wrench/Wrench.Game.Lua) | `Wrench.Game.Lua` package: typed wrappers for vanilla's Lua classes, context menus, timed actions and Mod Options (`Zomboid.Lua.*`). |
| [Wrench.Samples](https://github.com/ProjectZomboid-Wrench/Wrench.Samples) | Example mods in C#, F# and VB. |

Mods reference the three packages at compile time only; Wrench.Host provides them at runtime.

## How it works

```
Project Zomboid (JVM)
 ├─ Wrench.Agent  (wrench-agent.jar, loaded with -javaagent)
 │    hooks Lua events and game states with ByteBuddy, then starts .NET through hostfxr
 │
 └─ Wrench.Host   (.NET, in the same process)
      attaches to the running JVM over JNI, registers native callbacks,
      loads mods, routes Lua events to them, and answers their calls into Java and Lua
```

- **Wrench.Agent** (`Wrench.Agent/`): a Java agent written in Java. On `premain` it finds a .NET runtime and loads
  Wrench.Host. It also installs the hooks that forward Lua events, including batched events such as `LoadGridsquare`,
  and adds the in-game permission prompt.
- **Wrench.Host** (`Wrench.Host/`): the .NET side. `Entry.Attach` attaches to the JVM, registers the native methods
  the agent calls, and then loads mods:
  - **PZ mods** whose `mod.info` contains `dotnet=dotnet/MyMod.dll` are started or paused each time PZ fires
    `OnGameBoot`, so they follow the game's own mod list. The path is resolved against the mod's version folder (such
    as `42/`) and then `common/`.
  - **Wrench-local mods** in `wrench/mods/<Name>/<Name>.dll` load once at startup, whatever PZ's mod list says.
- **Wrench.MetaMod** (`Wrench.MetaMod/`): the `Wrench` support mod. .NET mods declare `require=\Wrench`. If a player
  has the mod but not the loader, the support mod tells them how to install the loader. It does nothing else.

## Mod security

By default a .NET mod can do about as much as a Lua mod. Every mod assembly is inspected before it loads (`Security/`,
using Mono.Cecil and ILVerification). It may use Wrench's API and the everyday parts of the base class library:
collections, LINQ, text, maths and dates. Anything else is rejected, including file I/O, networking, processes,
threads, reflection and interop. The allow-list is in `Wrench.Host/Security/ModPolicy.cs`.

A mod that needs more can declare it in `mod.info`:

```
dotnetPermissions=full
```

The player is then asked in-game whether to allow the mod. The answer is kept in `Wrench/trust.json` in PZ's user
folder, where mods can't change it. It only covers the exact files the player approved: any change to the mod's
assemblies asks again. `full` is currently the only permission. Narrower ones, such as the mod's own storage or
specific hosts, are planned.

## Installing the loader

There's no installer yet. To set it up by hand:

1. Build the loader (see below) and put the agent and host in one folder:
   ```
   wrench/
     wrench-agent.jar
     byte-buddy-1.18.17.jar
     host/          Wrench.Host's build output
     mods/          optional: Wrench-local mods
     runtime/       optional: a bundled .NET runtime
   ```
2. Make sure a .NET 11 runtime is available. The agent looks in `wrench/runtime/`, then `DOTNET_ROOT`, then `dotnet`
   on `PATH`, then the platform's default install location.
3. Add `-javaagent:/path/to/wrench/wrench-agent.jar` to `vmArgs` in PZ's `ProjectZomboid64.json`. The agent also
   accepts `host=<dir>` and `dotnet=<dir>` arguments
   (`-javaagent:wrench-agent.jar=host=...,dotnet=...`).
4. Enable the `Wrench` support mod along with any .NET mods.

Set `WRENCH_LOG_LEVEL` to `Debug`, `Info`, `Warn` or `Error` to filter Wrench's log output, including the mods' logs.

## Building

You need:

- the .NET SDK pinned in `global.json` (11.0 preview)
- a JDK, 22 or later, with `javac` and `jar` on `PATH` or `JAVA_HOME` set, to build the agent

Clone with submodules, since JNIBinding is a submodule:

```sh
git clone --recurse-submodules https://github.com/ProjectZomboid-Wrench/Wrench
```

Wrench.Host restores `Wrench.Api`, `Wrench.Game.Java` and `Wrench.Game.Lua` from a local package folder,
`../packages/` (next to this checkout), unless `WrenchPackages` says otherwise. Pack them there first, in this order:

```sh
dotnet pack ../Wrench.API          # Wrench.Api
dotnet pack ../Wrench.Game.Java    # Wrench.Game.Java (needs Wrench.Api)
dotnet pack ../Wrench.Game.Lua     # Wrench.Game.Lua (needs both)
dotnet build
```

Package versions default to the ones in `Directory.Build.props`. When this repository is a submodule (as in
Wrench.Samples), the parent's `Directory.Build.props` decides the versions and the package folder.

## Tests and benchmarks

```sh
dotnet test
```

- **Wrench.Host.Tests**: unit tests for mod vetting, the dynamic-call gate and the trust store. These compile small mods
  on the fly.
- **Wrench.Tests**: end-to-end tests. They start a real JVM with the agent, lay out `dist/` the way the loader ships,
  and load the fixture mods `Wrench.Tests.SampleMod`, `BadMod`, `FullTrustMod` and `PzMod`. They need `java` on `PATH`
  or `JAVA_HOME`.
- **Wrench.Benchmarks**: BenchmarkDotNet suites for the cost of calls between .NET and Java/Lua. They need PZ installed:
  set `PZ_DIR` to the game's `projectzomboid/` folder. Recorded results are in `Wrench.Benchmarks/Baselines/`.

  ```sh
  dotnet run -c Release --project Wrench.Benchmarks -- --filter '*'
  ```

## After a game update

The agent compiles against stand-ins for the PZ classes it hooks (`Wrench.Agent/stubs/`). Check them against the new
game jar:

```sh
dotnet run tools/CheckAgentStubs.cs -- /path/to/projectzomboid.jar
```

A mismatch means the agent would fail to link at runtime. Also regenerate the generated code in Wrench.API,
Wrench.Game.Java and Wrench.Game.Lua; their READMEs explain how.
