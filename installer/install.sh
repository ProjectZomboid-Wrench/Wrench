#!/usr/bin/env bash
set -euo pipefail
role=${WRENCH_ROLE:-client}
here=$(cd "$(dirname "$0")" && pwd)
steam=${STEAM_ROOT:-"$HOME/.local/share/Steam"}
game=${1:-"$steam/steamapps/common/ProjectZomboid"}
[[ ! -d "$game/projectzomboid" ]] || game="$game/projectzomboid"
[[ -d "$game" ]] || { echo "Game directory not found: $game. Pass the Project Zomboid directory as the first argument." >&2; exit 1; }
game=$(cd "$game" && pwd)
cd "$game"
[[ $(uname -sm) == "Linux x86_64" && -x jre64/bin/java && -f projectzomboid.jar ]] ||
    { echo 'Select the Linux x64 game directory containing jre64 and projectzomboid.jar.' >&2; exit 1; }
if [[ $role == server && ! -f start-server.sh ]]; then
    echo 'Expected start-server.sh in the dedicated server directory.' >&2
    exit 1
fi
[[ -f "$here/wrench-bootstrap.jar" && -f "$here/wrench.release" && -f "$here/LICENSE" && -f "$here/SOURCE.txt" ]] ||
    { echo 'Incomplete installer. Extract the entire WrenchSetup archive and try again.' >&2; exit 1; }
echo "Installing Wrench ($role) under $game/wrench"
mkdir -p wrench
stage=$(mktemp -d wrench/.install-XXXXXX)
trap 'rm -rf "$stage"' EXIT

# Match the agent's runtime search. Only stable x64 .NET 11 runtimes satisfy a production install.
has_runtime() {
    local root host
    for root in "$game/wrench/runtime" "${DOTNET_ROOT:-}" "$(dirname "$(readlink -f "$(command -v dotnet || echo /nonexistent/dotnet)")")" /usr/share/dotnet /usr/lib/dotnet /usr/lib64/dotnet; do
        [[ -n $root ]] || continue
        for host in "$root"/host/fxr/11.0.*/libhostfxr.so; do
            [[ -f $host && $host =~ /11\.0\.([0-9]+)/libhostfxr.so$ ]] || continue
            if [[ -f $root/shared/Microsoft.NETCore.App/11.0.${BASH_REMATCH[1]}/libcoreclr.so ]]; then
                echo "Found .NET 11 at $root"
                return 0
            fi
        done
    done
    return 1
}

if ! has_runtime; then
    [[ ! -e wrench/runtime ]] || { echo 'Move the incompatible private runtime aside first.' >&2; exit 1; }
    echo 'Installing the private Microsoft .NET Runtime 11.0.1 (Linux x64).'
    url=https://builds.dotnet.microsoft.com/dotnet/Runtime/11.0.1/dotnet-runtime-11.0.1-linux-x64.tar.gz
    hash=9fab9a585caf3b67338603403e9ba766fa886da51b1bf6ddb73fab1a4d435defbee99f760405fc93f6c8f824a91c9e0f2d51d8c965db032eb3779e7923c5ae7d
    if [[ -n ${WRENCH_RUNTIME_ARCHIVE:-} ]]; then
        cp "$WRENCH_RUNTIME_ARCHIVE" "$stage/runtime.tar.gz"
    else
        curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 --max-time 300 "$url" -o "$stage/runtime.tar.gz"
    fi
    echo "$hash  $stage/runtime.tar.gz" | sha512sum --check
    mkdir "$stage/runtime"
    tar -xzf "$stage/runtime.tar.gz" --no-same-owner -C "$stage/runtime"
    "$stage/runtime/dotnet" --list-runtimes | grep -F 'Microsoft.NETCore.App 11.0.1 '
    mv -T "$stage/runtime" wrench/runtime
fi

# Keep the installed trust root. An administrator can upgrade the bootstrap separately.
if [[ ! -e wrench/wrench-bootstrap.jar ]]; then
    cp "$here/wrench-bootstrap.jar" "$stage/"
    mv "$stage/wrench-bootstrap.jar" wrench/
fi
jre64/bin/java -jar wrench/wrench-bootstrap.jar install "$here"
cp "$here/LICENSE" "$here/SOURCE.txt" wrench/
if [[ $role == server ]]; then
    cat > "$stage/start-wrench.sh" <<'SERVER'
#!/usr/bin/env bash
set -e
cd "$(dirname "$0")/.."
export JDK_JAVA_OPTIONS="-javaagent:wrench/wrench-bootstrap.jar=server ${JDK_JAVA_OPTIONS:-}"
exec bash ./start-server.sh "$@"
SERVER
    chmod +x "$stage/start-wrench.sh"
    mv "$stage/start-wrench.sh" wrench/
    echo "Run $game/wrench/start-wrench.sh with your usual server arguments."
    exit 0
fi

launch='-javaagent:wrench/wrench-bootstrap.jar --'
if grep -qi 'javaagent:.*wrench' ProjectZomboid64.json 2>/dev/null; then
    echo 'Existing Wrench agent in ProjectZomboid64.json. Replace that entry with -javaagent:wrench/wrench-bootstrap.jar instead of adding a second agent.'
    exit 0
fi
echo 'Enable Wrench – .NET Mod Support and your mods in the Mods menu. Check the main menu for the Wrench version.'
echo "Steam launch options for Project Zomboid: $launch"
if read -r -p 'Exit Steam first. Back up and adjust the Steam profile now? [y/N] ' answer && [[ $answer == [yY] ]]; then
    jre64/bin/java -cp "$here/wrench-bootstrap.jar" io.pznet.wrench.boot.SteamOptions "${STEAM_PROFILE:-$steam}" "$launch" ||
        { echo 'In Steam Properties insert the agent before an existing -- or use the full options above.' >&2; }
fi
