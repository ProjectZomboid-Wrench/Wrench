# FAQ

## What is Wrench?

A Project Zomboid mod loader for .NET mods. A Java agent starts the .NET runtime inside the game's JVM, and .NET mods run alongside Lua and jar mods. A .NET mod sees the same game API a Lua mod does: the classes PZ exposes to Lua, plus vanilla's Lua classes, events and UI.

## Why does it exist?

- **A typed language and its tooling.** Lua mods are written against an API that is mostly discovered by reading the game's code. Wrench generates typed C# wrappers for every class PZ exposes to Lua and for vanilla's Lua classes, with parameter names and docs from [PZ-Umbrella](https://github.com/PZ-Umbrella)'s data. You get autocomplete, compile-time errors, refactoring and a debugger-friendly language, and you can still drop to `dynamic` Lua where the types don't reach.
- **More than scripting, without full trust.** Jar mods can do anything, so a player has to trust each one with their whole computer. A default Wrench mod is vetted before it loads and limited to what a Lua mod can do, so it needs no prompt and no trust decision.
- **Higher-level building blocks.** Context menu commands, Mod Options pages, timed actions and Lua subclasses are declared as C# types and attributes instead of wired up by hand. See [Wrench.Samples](https://github.com/ProjectZomboid-Wrench/Wrench.Samples).
- **Keep the official launcher.** Wrench is a `-javaagent` added to the game's `vmArgs`. Steam integration, the Workshop and the normal mod list keep working. .NET mods are ordinary PZ mods with a `dotnet=` line in `mod.info`.

## What can I do with Wrench?

Anything a Lua mod can, from .NET. In practice:

### Handle game events

`RegisterLuaEvent(LuaEvents.OnGameStart, handler)` subscribes to any Lua event. Handlers run after Lua's callbacks, so they see what vanilla and Lua mods did. For events that fire in floods, `RegisterLuaEventBatch` delivers them as one batch (for example, every `LoadGridsquare` of a chunk at once).

Don't subscribe with `Events.X.Add` from C#: PZ only accepts Lua closures there and silently drops .NET functions.

### Patch existing Lua

Inside `PatchLua(...)`, which is reapplied after every Lua reload, you can replace a Lua function or wrap it and call the original:

```csharp
public override void OnLoad() => PatchLua(() =>
{
    Lua.Replace("Tutorial1.lockDoor", (int x, int y, int z) => { /* ... */ });
    Lua.Wrap("ContextMenuBuilder.createMenu", call =>
    {
        var options = call.CallOriginal()!;
        options.add("one more option");
        return options;
    });
});
```

Patches apply to vanilla and to other mods' Lua alike, because PZ's UI and scripts look these functions up by global name.

### Expose new Lua functions from C#

`Lua.Define("MyMod.Thing", delegate)` creates a Lua function (and any missing tables on the path) backed by a .NET delegate. Lua mods can call it like any other function, and game scripts can name it as a callback, such as a craftRecipe's `OnCreate`:

```csharp
Lua.Define("GourmetDishes.OnCreate.MakePlateOfRice",
    (CraftRecipeData data, IsoGameCharacter character) => Serve(data, character));
```

Parameters can be typed (`IsoPlayer`, `ISBaseTimedAction`, `LuaSequence<string>`, unions with `OneOf<…>`) and are converted from the Lua values. `Lua.Function(delegate)` makes an anonymous function to store in a table or pass to Lua, and `Lua.SetGlobal` sets globals. Exceptions in a delegate come back to Lua as Lua errors naming the mod.

### Create Lua classes in C#

Subclass any vanilla Lua class, such as `ISPanel`, `ISBaseTimedAction` or `ISInventoryTransferAction`. Wrench registers your subclass as a new Lua class that derives from the vanilla one. Override the methods you need, and vanilla's code runs for the rest. `base.Method()` is Lua's super call. The game, and other mods, see an ordinary Lua object.

This is how the samples build HUD panels (`StatusHud`) and timed actions that go through the normal action queue (`GourmetDishes`' `GarnishPlate`).

### Use vanilla Lua objects with types

Vanilla Lua tables passed to C# are wrapped as their generated class (an `ISBaseTimedAction` parameter can arrive as an `ISInventoryTransferAction`), and `new ISInventoryTransferAction(...)` runs vanilla's constructor. Where the data has no types, `GameObject` is `dynamic` and calls Lua directly.

### Call into the game's Java classes

Every Java class PZ exposes to Lua has a typed wrapper (`IsoPlayer`, `InventoryItem`, `ClimateManager`, …) with properties for getters and setters, constructors and statics. Calls go through Kahlua, so overload resolution and behaviour match what a Lua mod would get.

### Add context menu options and Mod Options

- `[InventoryCommand]` methods, `InventoryCommand<TItem>` classes and `InventoryMenuFiller`/`WorldMenuFiller` subclasses add options to the inventory and world context menus. They can also find, remove or override options added by vanilla or other mods. Options can be shown, hidden or greyed out with a tooltip.
- A `ModOptions` subclass declares a Mod Options page with tick boxes, sliders, key binds, combo boxes, colour pickers and so on. You read the live values from fields.

### Ship regular mod content

A Wrench mod is a normal PZ mod. Scripts, translations, textures and Lua in its `mod/` folder work as usual, with C# filling in the callbacks and logic.

### What you can't do yet

- **Hook or override Java methods.** Wrench mods can only call Java the way Lua does; they can't change what a Java method does. Harmony-style prefixes and postfixes on PZ's Java methods are designed in [docs/java-patching.md](docs/java-patching.md) but not implemented. For now, use a Java loader such as Zombie Buddy for that.
- **Expose Java classes PZ doesn't already expose to Lua.** Also designed in [docs/java-patching.md](docs/java-patching.md), not implemented.
- **Multiplayer.** See [below](#does-wrench-work-in-multiplayer).
- **Files, networking, threads, async or reflection**, unless the mod declares full trust.

## Which .NET languages work?

C#, F# and Visual Basic all have samples. VB passes vetting as-is. F# mods ship `FSharp.Core.dll`, which doesn't pass vetting, so they must declare `dotnetPermissions=full`.

## How is a .NET mod kept safe if .NET has no sandbox?

Every mod's metadata and IL are inspected before the assembly is loaded. Mods that use I/O, networking, processes, threads, reflection, interop or unverifiable IL are rejected, and `dynamic` calls are checked again at run time. A mod that needs more declares `dotnetPermissions=full` and the player is asked once per version of its code. The prompt is drawn by the Java agent, outside Lua, so Lua mods can't answer it. See [Mod safety](README.md#mod-safety).

Vetting doesn't protect against a mod that hangs or slows down the game.

## How does Wrench compare to Java mod loaders like Zombie Buddy?

They solve different problems and can be installed together. Zombie Buddy loads Java jar mods that patch the game's Java code. Wrench loads .NET mods that work through the API Lua sees. Wrench deliberately doesn't load jar mods (see [docs/java-jar-mods.md](docs/java-jar-mods.md)).

### Where Wrench is stronger

- **Trust model.** A jar mod is always full trust, because the JVM has no sandbox (the SecurityManager is gone in Java 24+). Most Wrench mods run in the vetted, Lua-level tier, and full trust is a separate opt-in that the player approves.
- **Typed API over the Lua surface.** Generated wrappers for exposed Java classes and vanilla Lua classes, C# subclasses of Lua classes (`ISPanel`, `ISBaseTimedAction`, …), and helpers for menus, Mod Options and events. A jar mod works with PZ's Java classes directly and goes through Kahlua by hand to reach Lua.
- **Plays well with Lua mods.** Wrench mods run after Lua's event callbacks, so they see and can adjust what vanilla and Lua mods added, for example their context-menu options. Lua patches through `PatchLua`/`Replace`/`Wrap` are reapplied on every Lua reload.
- **Language choice.** C#, F# and VB rather than Java (or other JVM languages).

### Where Zombie Buddy is stronger

- **Java patching.** Zombie Buddy can patch any Java method in the game, and preload patches before classes load. Wrench mods can only reach what PZ exposes to Lua. Harmony-style Java patching for Wrench is designed ([docs/java-patching.md](docs/java-patching.md)) but not implemented.
- **Speed.** A jar mod calls game code directly. Every Wrench call into the game crosses JNI and goes through Kahlua's dispatch, so it costs more than the same call from Java or Lua. That's fine for event handlers and UI, but not for per-frame work over thousands of objects. Batched events help for some floods (`LoadGridsquare`). Measurements are in `Wrench.Benchmarks/Baselines/`.
- **Maturity and ecosystem.** Zombie Buddy has an installer, mod signing and existing mods. Wrench is early: player distribution through the Workshop ([docs/distribution.md](docs/distribution.md)) and multiplayer ([docs/multiplayer.md](docs/multiplayer.md)) are designs, and so far it has only been run in game on Linux.
- **Footprint.** Wrench needs a .NET runtime bundled with it (about 70 MB per platform), and Windows needs a small native shim to load any `-javaagent` from the normal launcher.
- **Restrictions in the default tier.** A vetted Wrench mod can't use files, networking, threads, async, regex or reflection. Mods that need them must ask for full trust, which puts them in the same position as a jar mod.

### Can I use both?

Yes. Both agents can run in the same game, each with its own ByteBuddy. Wrench doesn't read Zombie Buddy's `mod.info` keys, so a mod is never loaded by both. If both ever patch the same Java method, their patch chains aren't ordered against each other.

## Does Wrench work in multiplayer?

Not yet. Singleplayer and splitscreen work. Hosted games currently start their server process without the agent, and dedicated servers need trust decisions from configuration instead of a prompt. The plan is in [docs/multiplayer.md](docs/multiplayer.md).

## What happens for players who don't have Wrench installed?

.NET mods require the `Wrench` metamod (`require=\Wrench`). If the loader isn't installed, the metamod shows a dialog at the main menu naming the mods that need it and how to get it. Lua and jar mods are unaffected.

## What happens after a game update?

Generated APIs (Java wrappers, Lua classes, events, sandbox values) are regenerated from the new game, and the agent's hooks are re-checked against the game's bytecode. Until then, a call to something the update renamed or removed fails at run time. See [After a game update](README.md#after-a-game-update).
