# Wrench installer and update prototype

Target native Linux x64 and Windows x64, client and dedicated server. Steam Deck, Proton and macOS are out of scope. The client launcher and server scripts are separate entry points. Installing the agent on a server does not supply missing multiplayer features, mod authorisation or network action support.

## Ownership

- Steam distributes the small Wrench support mod. Its only job is to guide players when the host is missing. Leave it alone on routine releases. Install or subscribe to that dependency separately. Keep only one copy per profile.
- A small Java bootstrap lives at `<game>/wrench/wrench-bootstrap.jar`. It uses the game's Java runtime, carries the release verification key and stays installed across updates. On first install, run the installer from a trusted release. Installing a different bootstrap or rotating its trust key requires a separate manual step.
- GitHub Releases holds the complete, versioned loader. The installed host, agent, injected Lua and bindings move together. The updater compares numeric stable versions. It never reads a version, download address or permission decision from mod Lua.
- Installers check for the .NET 11 runtime and fetch a private copy when needed. They do not install an SDK, register a global runtime, change the global PATH or modify Steam-managed game binaries.

## Install

Close the game or server. For automatic launch option editing close Steam as well. Choose a writable game directory and ensure the support mod is available. Existing direct-agent installs should remove duplicate launch options before switching. If a JSON vmArgs entry already loads Wrench on Linux, replace that entry with `-javaagent:wrench/wrench-bootstrap.jar` and leave Steam launch options alone.

### Linux

Unpack WrenchSetup-linux-x64.tar.gz. Run one command from the extracted directory.

```sh
./install.sh "$HOME/.local/share/Steam/steamapps/common/ProjectZomboid"
./install-dedicated.sh "/path/to/directory/containing/start-server.sh"
```

The client accepts the Steam game root or the inner projectzomboid directory. The default is the standard Linux Steam library. For a separate library pass the game directory. Use STEAM_ROOT for the Steam client settings root, or STEAM_PROFILE for a specific user's localconfig.vdf. Bash, curl, coreutils and tar are required. WRENCH_RUNTIME_ARCHIVE accepts an absolute path to the pinned Linux runtime archive for offline installs. Put wrench.release and the corresponding signed release ZIP beside the scripts for an offline loader install.

The optional Steam setting is `-javaagent:wrench/wrench-bootstrap.jar --`. The double dash separates JVM arguments from application arguments. The dedicated installer writes `wrench/start-wrench.sh`. Start it with your usual server arguments. It sets JDK_JAVA_OPTIONS for the server launcher and invokes the original start-server.sh.

### Windows

Run WrenchSetup.exe as the player. Choose the game client or dedicated server and select the directory containing jre64 plus ProjectZomboid64.exe or StartServer64.bat. The installer uses Windows PowerShell and needs write access to that directory. It preserves any existing bootstrap.

For normal Steam client launch, the proposed setting is:

```text
"<game>\wrench\WrenchLaunch.exe" %command% -javaagent:wrench/wrench-bootstrap.jar --
```

The small NSIS wrapper sets PATH for its child process, placing the bundled jre64/bin and jre64/bin/server first. This lets the Windows loader look up the dependencies of instrument.dll in the game's own JRE. It requires no additional DLL in the game root. The dedicated entry point is `wrench\start-wrench.cmd`, which sets a process-local PATH and JDK_JAVA_OPTIONS. Confirm the actual server distribution uses StartServer64.bat and honors JDK_JAVA_OPTIONS before release.

**Windows validation gate.** The installer cross-compiles on Linux. Test it on Windows with Steam's ordinary launch, a non-default library with spaces, an existing launch option, a restricted PowerShell policy, missing .NET and a dedicated server. Verify actual host attachment and DLL paths. If the launcher ignores the inherited PATH, record the missing dependency with Process Monitor before implementing a native shim. A fallback shim would load only the game's own dependencies from explicit paths and forward to the JRE instrumentation agent. Alternate launch has not been tested.

### Steam settings and removal

The installer offers an opt-in change to the selected profile's Software/Valve/Steam/apps/108600/LaunchOptions. It makes a timestamped backup, keeps ordinary game arguments, and declines ambiguous profile selection, existing command wrappers and unknown settings formats. Use Steam Properties for those cases. Windows uses the Steam registry path. No Steam configuration is required on a dedicated server.

To uninstall, remove the added launch prefix in Steam Properties or revert the single JSON argument, stop using the server wrapper, then remove installer files from wrench after the game exits. Keep user mods and private settings. Restoring an old full profile backup can overwrite unrelated Steam changes.

## Startup and recovery

1. Verify the cached release against the pinned Ed25519 key. Each version retains its signed envelope and ZIP. Compare the extracted payload with that archive before loading it. The bootstrap appends the agent and Byte Buddy to the JVM search path. The host looks for local mods in wrench/mods outside the release directory.
2. After the attached host reports the expected version and reaches the first idle main menu, check [GitHub's latest stable release asset](https://docs.github.com/en/repositories/releasing-projects-on-github/linking-to-releases) once in the background. Offline startup and Lua reloads require no network access. Direct-agent development launches skip updating.
3. Validate the small signed wrench.release envelope. The v1 format covers the stable X.Y.Z version, ZIP byte count and SHA-256, each on its own ASCII line after wrench-v1. The final line is a base64 Ed25519 signature. v1 targets the .NET 11 runtime and the current bootstrap protocol. A future incompatible runtime or protocol needs a new installer and format.
4. The loader's own main-menu state offers Download or Later. Only consent starts the archive transfer from the fixed Wrench release path for that version. A unique staging directory and atomic moves keep a partial download inactive. Installation extracts only the agent, Byte Buddy and managed host payload. The running CLR keeps its original files.
5. A verified update prompts separately for restart when SteamAppId is 108600 and the launch helper is available. The helper waits for the JVM to exit, then requests steam://rungameid/108600. PZ's quitToDesktop initiates clean shutdown. Steam may still prompt for a launch mode. If it does not relaunch, launch manually. Other clients receive restart instructions. Gameplay never gets interrupted.
6. The next client launch consumes pending once. Only the expected host reaching the idle menu promotes that version to active. A failed first launch leaves active untouched. A bad active cache can fall back to previous. Old version directories currently require manual cleanup after the game exits.
7. Servers use the active release without startup checks or prompts. Stop the server and rerun the dedicated installer to update deliberately. A server administrator should keep a backup and test multiplayer separately.

## Build and distribution

Build Wrench.Tests in Release first, then package the corresponding ZIP with tools/package-loader.py. Build installers on Linux with a JDK supporting release 22, OpenSSL 3, Python 3 and NSIS (makensis).

```sh
tools/test-bootstrap.sh artifacts/Wrench-X.Y.Z.zip
tools/build-bootstrap.sh /path/to/public-release-key.pem
tools/build-installers.sh
```

For the bootstrap tests on a development machine with only a preview SDK, point WRENCH_TEST_RUNTIME at a stable .NET 11 root. The test generates a temporary key and uses synthetic versions for ordering, staging and rollback. Its final handoff runs the packaged loader with Wrench's Java fixture. Never distribute installers built with test keys.

The release workflow requires an Ed25519 public PEM in the repository variable WRENCH_RELEASE_PUBLIC_KEY and a matching private PEM in the protected publish environment secret WRENCH_RELEASE_SIGNING_KEY. Keep a stable key across releases. Only the release job signs the archive. It checks that the installer bootstrap accepts the release before publishing. A preview build with no public key uses a throwaway key for compilation only. The release assets are Wrench-X.Y.Z.zip, wrench.release, WrenchSetup-linux-x64.tar.gz and WrenchSetup.exe. Windows Authenticode signing remains separate work.

Refresh pinned runtime URLs and SHA-512 values from [Microsoft's .NET 11 release metadata](https://builds.dotnet.microsoft.com/dotnet/release-metadata/11.0/releases.json). Select dotnet-runtime for linux-x64 (.tar.gz) or win-x64 (.zip). The current pin is 11.0.1. The [Microsoft installation guide](https://learn.microsoft.com/en-us/dotnet/core/tools/dotnet-install-script) describes runtime-only installation. The core updater does not patch private runtimes. Plan a separate maintenance policy for runtime servicing.
