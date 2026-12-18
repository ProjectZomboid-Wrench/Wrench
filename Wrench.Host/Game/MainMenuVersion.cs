using Wrench.Host.Logging;
using Zomboid.Java.Ui;
using Zomboid.Lua;

namespace Wrench.Host.Game;

/// <summary>Shows Wrench's version above PZ's own on the main menu.</summary>
internal static class MainMenuVersion
{
    private static readonly Logger Log = Logging.Log.For("Wrench.Host");

    /// <summary>
    /// Runs on every OnGameBoot. The menu is built by a Lua OnMainMenuEnter callback, after any host hook could add to
    /// it, so this wraps the Lua function that builds it instead.
    /// </summary>
    public static void Install(string text)
    {
        const string builder = nameof(LuaGlobals.LoadMainScreenPanelInt);
        var lua = LuaApi.ForHost;
        if (lua.GetGlobal(builder) is not GameObject)
            return;

        lua.Wrap(builder, call =>
        {
            var result = call.CallOriginal();

            try
            {
                AddLabel(text);
            }
            catch (Exception e)
            {
                Log.Warn($"Couldn't add version to the main menu: {e.Message}");
            }

            return result;
        });
    }

    private static void AddLabel(string text)
    {
        var screen = Zomboid.Lua.MainScreen.Instance;
        if (screen is null || screen.GetLabel("wrenchVersionLabel") is not null)
            return;

        var font = UIFont.Small;
        var textManager = Zomboid.Java.Globals.GetTextManager();
        double width = textManager.MeasureStringX(font, text);
        double height = textManager.GetFontHeight(font);
        var version = screen.VersionBtn;
        double y = version is null ? screen.Height - height * 2 - 5 : (double)version.Y - height;
        double x = screen.Width / 2 - width / 2;

        var label = new ISLabel(x, y, height, text, 1, 1, 1, 0.7, font, true);
        label.Initialise();
        label.SetAnchorTop(false);
        label.SetAnchorBottom(true);

        screen.AddChild(label);
        screen.SetLabel("wrenchVersionLabel", label);
    }
}
