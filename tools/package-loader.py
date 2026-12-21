"""Package the Release build staged by Wrench.Tests, excluding its test mods."""

import json
import subprocess
import sys
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

root = Path(__file__).resolve().parents[1]
dist = root / "Wrench.Tests/bin/Release/net11.0/dist"
host = dist / "host"
metamod = root / "Wrench.MetaMod/Wrench"
version, = sys.argv[1:]
output = root / "artifacts" / f"Wrench-{version}.zip"

# Only ship the files the agent and host declare. A stale test output
# directory can contain extra assemblies, local runtime settings and mods.
agent = dist / "wrench-agent.jar"
with ZipFile(agent) as jar:
    manifest = jar.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "")
    libraries = next(line for line in manifest.splitlines() if line.startswith("Class-Path:"))

deps = host / "Wrench.Host.deps.json"
config = json.loads(deps.read_text(encoding="utf-8-sig"))
target = config["targets"][config["runtimeTarget"]["name"]]
if f"Wrench.Host/{version}" not in target:
    sys.exit(f"Staged host does not match version {version}")

files = {
    "LICENSE": root / "LICENSE",
    "README.md": root / "tools/loader-install.md",
    "licenses/JNIBinding.txt": root / "JNIBinding/LICENSE",
    "wrench/wrench-agent.jar": agent,
    "wrench/host/Wrench.Host.deps.json": deps,
    "wrench/host/Wrench.Host.runtimeconfig.json": host / "Wrench.Host.runtimeconfig.json",
    "mods/Wrench/42/mod.info": metamod / "42/mod.info",
    "mods/Wrench/common/media/lua/client/WrenchCheck.lua": metamod / "common/media/lua/client/WrenchCheck.lua",
}
for notice in (root / "licenses").iterdir():
    if notice.suffix in {".md", ".txt"}:
        files[f"licenses/{notice.name}"] = notice
assets = json.loads((root / "Wrench.Host/obj/project.assets.json").read_text(encoding="utf-8-sig"))
ilverify = next(name for name in target if name.startswith("Microsoft.ILVerification/"))
files["licenses/Microsoft.ILVerification-notices.txt"] = next(
    path for folder in assets["packageFolders"]
    if (path := Path(folder) / config["libraries"][ilverify]["path"] / "THIRD-PARTY-NOTICES.TXT").is_file()
)
for jar in libraries.split()[1:]:
    files[f"wrench/{jar}"] = dist / jar
for library in target.values():
    for asset in library.get("runtime", {}):
        name = Path(asset).name
        files[f"wrench/host/{name}"] = host / name

revision = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
source_notice = (
    "Wrench loader, bootstrap, support mod and installer source (MPL-2.0)\n"
    f"https://github.com/ProjectZomboid-Wrench/Wrench/tree/{revision}\n"
    "See LICENSE and licenses/README.md for terms and third-party notices.\n"
)
output.parent.mkdir(exist_ok=True)
with ZipFile(output, "w", ZIP_DEFLATED) as archive:
    archive.writestr("SOURCE.txt", source_notice)
    for name, source in files.items():
        archive.write(source, name)
print(output)
