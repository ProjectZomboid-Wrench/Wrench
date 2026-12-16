using System.Diagnostics;
using Microsoft.VisualStudio.TestTools.UnitTesting;

[assembly: DoNotParallelize]

namespace Wrench.Tests;

[TestClass]
public class AgentRoundTripTest
{
    [TestMethod]
    public void Agent_Boots_Host_And_Java_Calls_Into_Dotnet()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Host] INFO: Attached to");
        StringAssert.Contains(output, "[Wrench.Host] INFO: hello from Java");
        StringAssert.Contains(output, "Hello.main ran");
    }

    [TestMethod]
    public void Mods_Receive_Lua_Events_As_Dotnet_Values()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Host] INFO: Loaded Wrench.Tests.SampleMod (Wrench.Tests.SampleMod.SampleMod)");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: OnGameBoot(hi, 42, null, java.lang.StringBuilder:sb)");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: second arg as double: 42");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: kept GameObject expired as expected");
        StringAssert.Contains(output, "INFO: expired use: This GameObject came from the OnGameBoot handler, which has returned.");
    }

    [TestMethod]
    public void Failing_Mod_Handler_Does_Not_Break_Other_Mods_Or_The_Game()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] ERROR: OnGameBoot handler failed");
        StringAssert.Contains(output, "System.InvalidOperationException: boom");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: OnGameBoot(");
        StringAssert.Contains(output, "Event.trigger ran: OnGameBoot");
    }

    [TestMethod]
    public void Mod_Handlers_Run_After_The_Events_Lua_Callbacks()
    {
        var output = RunHello();

        // The stand-in Event.trigger prints where PZ would run the Lua callbacks.
        var luaCallbacks = output.IndexOf("Event.trigger ran: OnGameBoot", StringComparison.Ordinal);
        var modHandler = output.IndexOf("[Wrench.Tests.SampleMod] INFO: OnGameBoot(", StringComparison.Ordinal);
        Assert.IsGreaterThan(-1, luaCallbacks);
        Assert.IsGreaterThan(luaCallbacks, modHandler);
    }

    [TestMethod]
    public void Unsubscribed_Events_Are_Not_Forwarded()
    {
        var output = RunHello();

        StringAssert.Contains(output, "Event.trigger ran: OnTick");
        Assert.DoesNotContain("OnTick(", output);
    }

    [TestMethod]
    public void Mods_Build_Lua_Tables_And_Functions_That_Lua_Calls()
    {
        var output = RunHello();

        StringAssert.Contains(output, "challenge id=WrenchTest name=Wrench test challenge");
        StringAssert.Contains(output, "spawn x=10788.0 z=0.0");
        StringAssert.Contains(output, "Zombies=1.0 PopulationMultiplier=2.5 XPMultiplierGlobal=1.0 XPMultiplierGlobalToggle=true");
        StringAssert.Contains(output, "Add -> 42.0");
    }

    [TestMethod]
    public void Mods_Call_Java_Objects_Dynamically_From_Lua_Callbacks()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: AddPlayer(0) rooms=1 player=FakePlayer");
        StringAssert.Contains(output, "intoxication=100.0 inventoryCleared=true feet=null");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: caught: global 'missingGlobal' is nil");
    }

    [TestMethod]
    public void Batched_Events_Arrive_Per_Boundary_And_Filter_In_Java()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: LoadGridsquare batch of 3: solid=a,c");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: LoadGridsquare batch of 1: solid=d");
        Assert.IsGreaterThan(output.IndexOf("LoadGridsquare batch of 3", StringComparison.Ordinal),
            output.IndexOf("IsoChunk added to the world", StringComparison.Ordinal));
    }

    [TestMethod]
    public void Call_Results_Keep_Their_Kinds()
    {
        var output = RunHello();

        StringAssert.Contains(output,
            "[Wrench.Tests.SampleMod] INFO: first results: mixed=1.5 nilFirst=nil objects=first many=0.5 text=text int=7");
    }

    [TestMethod]
    public void Exceptions_In_Dotnet_Functions_Become_Lua_Errors()
    {
        var output = RunHello();

        StringAssert.Contains(output, "Fail -> ok=false error=Wrench.Tests.SampleMod: nope");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] ERROR: Lua call into a lambda in LuaInteropMod failed");
    }

    [TestMethod]
    public void Mods_Wrap_And_Replace_Existing_Lua_Functions()
    {
        var output = RunHello();

        StringAssert.Contains(output, "createMenu -> [original option, .NET option for player0]");
        StringAssert.Contains(output, "lockDoor -> locked 131,181,0 in .NET");
    }

    [TestMethod]
    public void Patches_Are_Reapplied_After_Lua_Reloads()
    {
        var output = RunHello();

        StringAssert.Contains(output, "createMenu -> [reloaded original, .NET option for player1]");
        Assert.IsGreaterThan(1, Count(output, "[Wrench.Tests.SampleMod] INFO: patched;"));
    }

    [TestMethod]
    public void Script_Callbacks_Resolve_To_Functions_Defined_In_Dotnet()
    {
        var output = RunHello();

        StringAssert.Contains(output, "OnCreate WrenchTest.OnCreate.MakePlate -> true [plated in .NET after 0 hours]");
    }

    [TestMethod]
    public void Generated_Wrappers_Bind_Typed_Parameters()
    {
        var output = RunHello();

        StringAssert.Contains(output, "typed Typed -> true [rice, plate, typed: count=2 first=rice upper=RICE|PLATE]");
    }

    [TestMethod]
    public void Timed_Actions_Written_In_Dotnet_Run_Through_The_Lua_Class()
    {
        var output = RunHello();

        StringAssert.Contains(output, "action Wrench.Tests.SampleMod.TestAction maxTime=50.0 isValidStart=true waitToStart=false");
        StringAssert.Contains(output, "finished: isValid=true complete=true queued=0 log=[start finished; anim Loot; base update; base update; " +
                                      "perform after 2 updates; base perform; complete after 0 hours, stopOnWalk=False] afterwards isValid=null");
        StringAssert.Contains(output, "interrupted: queued=0 log=[start interrupted; anim Loot; stop; base stop]");
        // Once per Lua state: reused across actions, rebuilt after a reload.
        Assert.AreEqual(2, Count(output, "derived Wrench.Tests.SampleMod.TestAction"));
    }

    [TestMethod]
    public void Context_Menu_Commands_Fillers_And_Overrides_Build_And_Handle_The_Menu()
    {
        var output = RunHello();

        StringAssert.Contains(output, "menu: <ContextMenu_Eat> | ");
        StringAssert.Contains(output, "| <ContextMenu_Serve> |");
        StringAssert.Contains(output, "| <ContextMenu_Reheat> (disabled) tooltip=<Tooltip_NoStove> |");
        StringAssert.Contains(output, "| Stir tooltip=Found by the filler | Taste (Test.Spoon) (disabled) tooltip=<Tooltip_Locked> | Gourmet (3 items) submenu");
        StringAssert.Contains(output, "opened: <ContextMenu_Eat> | <ContextMenu_Serve> | <ContextMenu_Reheat> (disabled) tooltip=<Tooltip_NoStove> | Stir tooltip=Found by the filler | Taste (Test.Spoon) | Gourmet (3 items) submenu");
        StringAssert.Contains(output, "hidden: <ContextMenu_Eat> | <ContextMenu_Serve> | <ContextMenu_Reheat> (disabled) tooltip=<Tooltip_NoStove> | Stir tooltip=Found by the filler | Gourmet (3 items) submenu");
        StringAssert.Contains(output, "menu > Gourmet (3 items): Polish");
        StringAssert.Contains(output, "mod options Wrench.Tests.SampleMod (UI_Test_Title): title null UI_Test_General | tickbox Enabled UI_Test_Enabled | " +
                                      "keybind Key UI_Test_Key | slider Speed Speed | separator null null | combobox Mode Mode | textentry Nickname Nickname");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: options: enabled=True key=35 speed=2.5 mode=2 name=Jane");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: options: enabled=False key=35 speed=2.5 mode=0 name=Jane");
        StringAssert.Contains(output, "| colorpicker Tint Tint | multipletickbox Flags Flags | button Reset Reset");
        StringAssert.Contains(output, "name=Jane tint=OptionColor { R = 0, G = 0.5, B = 1, A = 1 } flags=True,False item=Auto");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: Enabled changing to True");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: Enabled applied True");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: Tint changing to OptionColor { R = 1, G = 0, B = 0, A = 1 }");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: Flags[1] applied True");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: options applied");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: reset clicked");
        StringAssert.Contains(output, "mod options state: Nickname enabled=false South enabled=false items=Off,On,Auto,Later,Clicked speed=1.0");
        StringAssert.Contains(output, "INFO: options: enabled=True key=35 speed=1 mode=0 name=Jane");
        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] INFO: eat overridden, original target plate");
        StringAssert.Contains(output, "after clicks: served eaten plate for FakePlayer, polished, stirred");
    }

    [TestMethod]
    public void Vanilla_Lua_Classes_Are_Wrapped_By_Their_Real_Class_And_Can_Be_Subclassed()
    {
        var output = RunHello();

        StringAssert.Contains(output, "inspect -> ISInventoryTransferAction maxTime=-1 stopOnWalk=True valid=True log=[vanilla transfer isValid]");
        StringAssert.Contains(output, "construct -> ISInventoryTransferAction subclass=False maxTime=-1");
        StringAssert.Contains(output, "subclassed Wrench.Tests.SampleMod.LoggedTransfer: isValid=true log=[C# isValid; vanilla transfer isValid]");
        StringAssert.Contains(output, "triggerEvent -> hello(2: 42, x) | bare(0: )");
        StringAssert.Contains(output, "sequence -> count=3 first=a last=c");
        StringAssert.Contains(output, "union -> text hi | number 2.5 | action maxTime=-1");
    }

    [TestMethod]
    public void Dynamic_Calls_Follow_Lua_Colon_Semantics()
    {
        var output = RunHello();

        StringAssert.Contains(output, "patched; steps.get(0)=WelcomeStep same=True items=a,b,c truthy=False/True/False");
    }

    [TestMethod]
    public void Dotnet_Mods_Load_From_Pz_Mod_Folders_Via_Mod_Info()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Host] INFO: Loading .NET mod WrenchTestMod from ");
        StringAssert.Contains(output, "WrenchTestMod/42/dotnet/Wrench.Tests.PzMod.dll");
        StringAssert.Contains(output, "[Wrench.Host] INFO: Loaded WrenchTestMod (Wrench.Tests.PzMod.PzTestMod)");
        Assert.DoesNotContain("Loading .NET mod PlainLuaMod", output);
    }

    [TestMethod]
    public void Disabled_Pz_Mods_Stop_Receiving_Events_And_Patches_Until_Reenabled()
    {
        var output = RunHello();

        // Boots: initial, a reload, disabled, re-enabled. Patches run on three; pings arrive while enabled only.
        Assert.AreEqual(3, Count(output, "[WrenchTestMod] INFO: patch applied"));
        Assert.AreEqual(2, Count(output, "[WrenchTestMod] INFO: ping"));
        StringAssert.Contains(output, "Disabled .NET mod WrenchTestMod");
        StringAssert.Contains(output, "Re-enabled .NET mod WrenchTestMod");
        Assert.AreEqual(1, Count(output, "Loading .NET mod WrenchTestMod"));
    }

    [TestMethod]
    public void Agent_Installs_Closure_Factory_On_Boot_And_Reload()
    {
        Assert.AreEqual(2, Count(RunHello(), "WrenchClosure installed in current state"));
    }

    [TestMethod]
    public void Host_Announces_Itself_To_Lua_For_The_Metamod()
    {
        var output = RunHello();

        var staged = Path.Combine(AppContext.BaseDirectory, "dist", "host", "Wrench.Host.dll");
        var version = FileVersionInfo.GetVersionInfo(staged).ProductVersion!.Split('+')[0];
        StringAssert.Contains(output, $"WrenchHost.version={version}");
    }

    [TestMethod]
    public void Mods_Breaking_The_Policy_Are_Rejected_Before_Running()
    {
        var output = RunHello();

        StringAssert.Contains(output, "[Wrench.Host] ERROR: Rejected Wrench.Tests.BadMod");
        StringAssert.Contains(output, "Wrench.Tests.BadMod: uses System.IO.File");
        StringAssert.Contains(output, "can declare dotnetPermissions=full in its mod.info");
        Assert.DoesNotContain("bad mod ran", output);
        StringAssert.Contains(output, "[Wrench.Host] INFO: Loaded Wrench.Tests.SampleMod (Wrench.Tests.SampleMod.SampleMod)");
    }

    [TestMethod]
    public void Full_Trust_Mods_Wait_For_The_Player_And_Load_When_Allowed()
    {
        var home = NewHome();
        var first = RunHello(home: home, decision: "allow");

        StringAssert.Contains(first, ".NET mod WrenchFullTrustMod is waiting for the player to approve full");
        StringAssert.Contains(first, "pending: WrenchFullTrustMod [Full access to your computer");
        StringAssert.Contains(first, "lua can decide: false, lua sees pending: false");
        StringAssert.Contains(first, "The player allowed full for .NET mod WrenchFullTrustMod; loading it");
        StringAssert.Contains(first, "[WrenchFullTrustMod] INFO: running with full trust on");
        StringAssert.Contains(first, "[WrenchFullTrustMod] INFO: patch applied");
        Assert.IsTrue(File.Exists(Path.Combine(home, "Wrench", "trust.json")));

        var second = RunHello(home: home);

        StringAssert.Contains(second, "Loading .NET mod WrenchFullTrustMod from");
        StringAssert.Contains(second, "with full (approved earlier)");
        StringAssert.Contains(second, "[WrenchFullTrustMod] INFO: running with full trust on");
        Assert.DoesNotContain("pending: WrenchFullTrustMod", second);
    }

    [TestMethod]
    public void Declined_Full_Trust_Mods_Stay_Unloaded_Without_Asking_Again()
    {
        var home = NewHome();
        var first = RunHello(home: home, decision: "deny");

        StringAssert.Contains(first, "The player declined full for .NET mod WrenchFullTrustMod");
        Assert.DoesNotContain("running with full trust", first);

        var second = RunHello(home: home);

        StringAssert.Contains(second, "Not loading .NET mod WrenchFullTrustMod: the player declined its permissions");
        Assert.DoesNotContain("pending: WrenchFullTrustMod", second);
        Assert.DoesNotContain("running with full trust", second);
    }

    [TestMethod]
    public void Undecided_Full_Trust_Mods_Never_Run()
    {
        var output = RunHello();

        StringAssert.Contains(output, "pending: WrenchFullTrustMod");
        Assert.DoesNotContain("running with full trust", output);
    }

    [TestMethod]
    public void Log_Level_Filters_Host_And_Mod_Output()
    {
        var output = RunHello(new() { ["WRENCH_LOG_LEVEL"] = "Error" });

        StringAssert.Contains(output, "[Wrench.Tests.SampleMod] ERROR: OnGameBoot handler failed");
        Assert.DoesNotContain("INFO:", output);
    }

    // Mirrors the vmArgs in PZ's ProjectZomboid64.json that affect agent loading and signal handling.
    /// <param name="home">The fake PZ user folder holding Wrench/trust.json; fresh per run unless given.</param>
    /// <param name="decision">How the fake player answers the permission prompt: allow, deny or not at all.</param>
    private static string RunHello(Dictionary<string, string>? environment = null, string? home = null, string? decision = null) =>
        RunJava(environment,
            $"-Dwrench.test.home={home ?? NewHome()}",
            decision is null ? "-Dwrench.test.nodecision" : $"-Dwrench.test.decision={decision}",
            "--enable-native-access=ALL-UNNAMED",
            "-XX:+UseZGC",
            $"-javaagent:{Path.Combine(AppContext.BaseDirectory, "dist", "wrench-agent.jar")}",
            $"-Dwrench.test.pzmods={Path.Combine(AppContext.BaseDirectory, "pzmods")}",
            "-cp", Path.Combine(AppContext.BaseDirectory, "classes"),
            "Hello");

    private static string NewHome() =>
        Directory.CreateDirectory(Path.Combine(AppContext.BaseDirectory, "homes", Guid.NewGuid().ToString("N"))).FullName;

    private static int Count(string text, string value) => text.Split(value).Length - 1;

    private static string RunJava(Dictionary<string, string>? environment, params string[] args)
    {
        var javaHome = Environment.GetEnvironmentVariable("JAVA_HOME");
        var java = string.IsNullOrEmpty(javaHome) ? "java" : Path.Combine(javaHome, "bin", "java");

        var psi = new ProcessStartInfo(java, args)
        {
            RedirectStandardOutput = true,
            RedirectStandardError = true,
        };
        foreach (var (name, value) in environment ?? [])
            psi.Environment[name] = value;
        using var process = Process.Start(psi)!;
        var stdout = process.StandardOutput.ReadToEndAsync();
        var stderr = process.StandardError.ReadToEndAsync();
        if (!process.WaitForExit(TimeSpan.FromSeconds(60)))
        {
            process.Kill(entireProcessTree: true);
            Assert.Fail("java did not exit within 60s");
        }

        var output = stdout.Result + stderr.Result;
        Console.WriteLine(output);
        Assert.AreEqual(0, process.ExitCode, output);
        return output;
    }
}
