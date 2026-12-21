# Wrench installer and update prototype

Target native Linux x64 and Windows x64, client and dedicated server. Steam Deck, Proton and macOS are out of scope. Steam launches the client directly. Dedicated servers use separate scripts. Installing the agent on a server does not supply missing multiplayer features, mod authorisation or network action support.

## Ownership

- Steam distributes the small Wrench support mod. Its only job is to guide players when the host is missing. Leave it alone on routine releases. Install or subscribe to that dependency separately. Keep only one copy per profile.
- A small Java bootstrap lives at `<game>/wrench/wrench-bootstrap.jar`. It uses the game's Java runtime, carries the release verification key and stays installed across updates. On first install, run the installer from a trusted release. Installing a different bootstrap or rotating its trust key requires a separate manual step.
- GitHub Releases holds the complete, versioned loader. The installed host, agent, injected Lua and bindings move together. The updater offers a newer patch only when the latest stable release matches the installed loader’s major and minor numbers. It does not inspect the game version or search older release lines. It never reads a version, download address or permission decision from mod Lua.
- Installers check for the .NET 11 runtime and fetch a private copy when needed. They do not install an SDK, register a global runtime, change the global PATH or modify Steam-managed game binaries.

## Install

Close the game or server. For automatic launch option editing close Steam as well. Choose a writable game directory and ensure the support mod is available. Existing direct-agent installs should remove duplicate launch options before switching. If a JSON vmArgs entry already loads Wrench on Linux, replace that entry with `-javaagent:wrench/wrench-bootstrap.jar` and leave Steam launch options alone.

### Linux

Unpack WrenchSetup-linux-x64.tar.gz. Run one command from the extracted directory.

```sh
./install.sh "$HOME/.local/share/Steam/steamapps/common/ProjectZomboid"
./install-dedicated.sh "/path/to/directory/containing/start-server.sh"
```

The client accepts the Steam game root or the inner projectzomboid directory. The default is the standard Linux Steam library. For a separate library pass the game directory. Use STEAM_ROOT for the Steam client settings root, or STEAM_PROFILE for a specific user's localconfig.vdf. Bash, curl, coreutils and tar are required. WRENCH_RUNTIME_ARCHIVE accepts an absolute path to the pinned Linux runtime archive for offline installs. Keep the bundled wrench.release and signed loader ZIP beside the scripts.

The optional Steam setting is `-javaagent:wrench/wrench-bootstrap.jar --`. The double dash separates JVM arguments from application arguments. The dedicated installer writes `wrench/start-wrench.sh`. Start it with your usual server arguments. It sets JDK_JAVA_OPTIONS for the server launcher and invokes the original start-server.sh.

### Windows

Run WrenchSetup.exe as the player. Choose the game client or dedicated server and select the directory containing jre64 plus ProjectZomboid64.exe or StartServer64.bat. The installer uses Windows PowerShell and needs write access to that directory. It preserves any existing bootstrap.

For Steam Normal Launch use `-agentpath:wrench/wrench-agent.dll --`. The small x64 JVM agent loads the bundled `jre64/bin/instrument.dll` relative to the game executable with dependency lookup restricted to that DLL directory and System32. It forwards JVM startup to the instrumentation entry point with `wrench/wrench-bootstrap.jar`. No wrapper executable or PATH change is needed for the client.

The dedicated entry point is `wrench\start-wrench.cmd`, which sets a process-local PATH and JDK_JAVA_OPTIONS. Confirm the actual server distribution uses StartServer64.bat and honors JDK_JAVA_OPTIONS before release.

#### Windows launch verification

On 16 December 2026 a Windows 11 x64 VM with the game's Java 25.0.5.1 reproduced two separate startup failures. First, Windows could not resolve `VCRUNTIME140_1.dll` while loading the JVM. Installing the [Microsoft x64 Visual C++ Redistributable](https://aka.ms/vc14/vc_redist.x64.exe) resolved that failure. Then the native launcher found `instrument.dll` but failed to resolve `java.dll` and `jli.dll`. Process Monitor showed that neither dependency search included `jre64\bin`.

| Test | Observed result |
| --- | --- |
| Probe in JSON via `-javaagent`, with `jre64\bin` and `jre64\bin\server` prepended to the command prompt's PATH | Both game logs and the probe result appeared. |
| Steam Normal Launch via `-agentpath:wrench/wrench-agent.dll --`, with the probe in place of the bootstrap JAR | The probe wrote `wrench/WrenchProbe-result.txt`, confirming Java agent startup without a wrapper or PATH edit. |
| NSIS installer with a bundled, test-key-signed loader, followed by a direct launch of `ProjectZomboid64.exe` with the same agent flag and Mesa software rendering | Build 42.23.0 reached the main menu and displayed `Wrench 0.1.0 (.NET 11.0.1)`. This confirms managed host attachment and the Lua menu hook. |

**After testing**, remove the diagnostic `wrench/wrench-bootstrap.jar` before installing Wrench. The installer preserves an existing bootstrap, including a probe using that filename.

**Remaining Windows checks.** Launch the full loader from Steam directly, alone and alongside ZombieBuddy. Verify the bundled release, .NET provisioning on a clean system, a non-default library with spaces, a restricted PowerShell policy and dedicated server startup. Alternate Launch passes Steam arguments to the game and is outside this setup.

### Sharing Steam options with ZombieBuddy

Keep both agents before a single `--` and game flags after it. For an existing [ZombieBuddy Steam install](https://github.com/zed-0xff/ZombieBuddy/blob/master/doc/Installation.md), the expected combined settings are

| Platform | Steam Normal Launch with optional debug flag |
| --- | --- |
| Windows | `-agentlib:zbNative -agentpath:wrench/wrench-agent.dll -- -debug` |
| Linux | `-javaagent:ZombieBuddy.jar -javaagent:wrench/wrench-bootstrap.jar -- -debug` |

If ZombieBuddy is already in the launcher JSON, leave it there and add only Wrench in Steam. The installer preserves recognised ZombieBuddy arguments including simple policy or verbosity settings. For other JVM flags merge manually. Launch option tests cover the argument layout. Both agents still need a joint in-game test for Java class loading and overlapping hooks.

### Steam settings and removal

The installer offers an opt-in change to the selected profile's Software/Valve/Steam/apps/108600/LaunchOptions. It makes a timestamped backup, keeps ordinary game arguments, and declines ambiguous profile selection, existing command wrappers and unknown settings formats. Use Steam Properties for those cases. Windows uses the Steam registry path. No Steam configuration is required on a dedicated server.

### Repair

Close the game and rerun the installer for the active version. If its cached payload is damaged, the installer verifies the bundled replacement before moving the damaged directory to `wrench/versions/.damaged-…`. A valid newer installation stays in place. An older installer cannot repair a newer version. A broken bootstrap, invalid active pointer or key mismatch requires manual recovery. Preserve the old folder and reinstall from a trusted matching installer in a fresh folder.

### Uninstall

Disable dependent mods and Wrench, then close the game. Remove only the Wrench agent in Steam Properties (keep `--` if other JVM arguments remain) or revert the single JSON argument, stop using the server wrapper, then move the game’s `wrench` directory to a backup location. This preserves local mods and private settings. Launch again and check that the Wrench menu label is gone. Restoring an old full profile backup can overwrite unrelated Steam changes.

## Startup and recovery

1. Verify the cached release against the pinned Ed25519 key. Each version retains its signed envelope and ZIP. Compare the extracted payload with that archive before loading it. The bootstrap appends the agent and Byte Buddy to the JVM search path. The host looks for local mods in wrench/mods outside the release directory.
2. After the attached host reports the expected version and reaches the first idle main menu, check [GitHub's latest stable release asset](https://docs.github.com/en/repositories/releasing-projects-on-github/linking-to-releases) once in the background. Offline startup and Lua reloads require no network access. Direct-agent launches and disposable previews skip network checks.
3. Validate the small signed wrench.release envelope. The v1 format covers the stable X.Y.Z version, ZIP byte count and SHA-256, each on its own ASCII line after wrench-v1. The final line is a base64 Ed25519 signature. v1 targets the .NET 11 runtime and the current bootstrap protocol. A future incompatible runtime or protocol needs a new installer and format.
4. The loader's own main-menu state offers Download or Later. Only consent starts the archive transfer from the fixed Wrench release path for that version. A unique staging directory and atomic moves keep a partial download inactive. Installation extracts only the agent, Byte Buddy and managed host payload. The running CLR keeps its original files.
5. A verified update prompts separately for restart when SteamAppId is 108600 and the launch helper is available. The helper waits for the JVM to exit, then requests steam://rungameid/108600. PZ's quitToDesktop initiates clean shutdown. Steam may still prompt for a launch mode. If it does not relaunch, launch manually. Other clients receive restart instructions. Gameplay never gets interrupted.
6. The next client launch consumes pending once. Only the expected host reaching the idle menu promotes that version to active. A failed first launch leaves active untouched. A bad active cache can fall back to previous. Old version directories currently require manual cleanup after the game exits.
7. Servers use the active release without startup checks or prompts. Stop the server and rerun the dedicated installer to update deliberately. A server administrator should keep a backup and test multiplayer separately.

## Build and distribution

Build Wrench.Tests in Release first, then package the corresponding ZIP with tools/package-loader.py. Build installers on Linux with a JDK supporting release 22, OpenSSL 3, Python 3, MinGW-w64 (x86_64-w64-mingw32-gcc) and NSIS (makensis).

```sh
tools/test-bootstrap.sh artifacts/Wrench-X.Y.Z.zip
# For a disposable preview, build and package with WrenchPreviewVersion=0.0.1
tools/build-preview.sh 0.0.1
```

For the bootstrap tests on a development machine with only a preview SDK, point WRENCH_TEST_RUNTIME at a stable .NET 11 root. The test generates a temporary key and uses synthetic versions for ordering, staging and rollback. Its final handoff runs the packaged loader with Wrench's Java fixture. Never distribute installers built with test keys.

### GitHub Actions previews

Pull requests to main and manual runs with Publish disabled produce a `Wrench-0.0.<run number>-preview` artifact. Download and extract it, then run WrenchSetup.exe or unpack WrenchSetup-linux-x64.tar.gz. Both installers include the tested loader signed with a disposable key for that build. They still need internet access if the .NET runtime is missing. CI extracts both installers and checks their bootstraps can install their embedded payloads.

Use previews only on a fresh test installation or VM snapshot. Each build has its own key, so a previous bootstrap cannot verify another preview or a production update. Restore the snapshot before switching builds. Do not redistribute previews.

### Stable releases

Set a stable X.Y.Z version in Wrench.Host and configure an Ed25519 public PEM in the repository variable WRENCH_RELEASE_PUBLIC_KEY and the matching private PEM in the protected publish environment secret WRENCH_RELEASE_SIGNING_KEY. Keep the same key across releases. Run **Build Wrench loader** on main with **Publish** enabled. Only the release job uses the production signing key. It compares the bootstraps in both installers and verifies that they accept the signed loader before creating a draft. Complete the [acceptance checklist](RELEASE.md) before publishing the draft.

The release assets are Wrench-X.Y.Z.zip, wrench.release, WrenchSetup-linux-x64.tar.gz and WrenchSetup.exe. Both installers carry the signed loader. SHA256SUMS and its detached Ed25519 signature cover all four files. With a separately trusted release public key, verify the downloads before running setup.

```sh
openssl pkeyutl -verify -rawin -pubin -inkey release.pub -in SHA256SUMS -sigfile SHA256SUMS.sig
sha256sum --check SHA256SUMS
```

Windows Authenticode signing remains separate work.

Refresh pinned runtime URLs and SHA-512 values from [Microsoft's .NET 11 release metadata](https://builds.dotnet.microsoft.com/dotnet/release-metadata/11.0/releases.json). Select dotnet-runtime for linux-x64 (.tar.gz) or win-x64 (.zip). The current pin is 11.0.1. The [Microsoft installation guide](https://learn.microsoft.com/en-us/dotnet/core/tools/dotnet-install-script) describes runtime-only installation. The core updater does not patch private runtimes. Plan a separate maintenance policy for runtime servicing.
