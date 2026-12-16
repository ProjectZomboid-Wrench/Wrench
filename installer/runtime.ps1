# Run in 64-bit Windows PowerShell. A private runtime never changes system-wide settings.
$ErrorActionPreference = 'Stop'
$private = Join-Path $PWD 'wrench\runtime'
foreach ($root in @($private, $env:DOTNET_ROOT, "$env:ProgramFiles\dotnet")) {
    if (!$root -or !(Test-Path -LiteralPath "$root\host\fxr")) { continue }
    foreach ($fxr in Get-ChildItem -LiteralPath "$root\host\fxr" -Directory) {
        if ($fxr.Name -match '^11\.0\.\d+$' -and (Test-Path "$($fxr.FullName)\hostfxr.dll") -and
            (Test-Path "$root\shared\Microsoft.NETCore.App\$($fxr.Name)\coreclr.dll")) {
            Write-Output "Found .NET 11 at $root"
            exit 0
        }
    }
}
if (Test-Path $private) { throw 'Move the incompatible private runtime aside first.' }
$stage = New-Item -ItemType Directory -Path "$PWD\wrench\$([guid]::NewGuid())"
try {
    $zip = Join-Path $stage.FullName 'runtime.zip'
    $url = 'https://builds.dotnet.microsoft.com/dotnet/Runtime/11.0.1/dotnet-runtime-11.0.1-win-x64.zip'
    $hash = '4c7d4abf3ed22e536e88bdabe2e928eb1fce7ab42166eff8dae0e35634a13d6247a41493bb62cf85173c8ee0f380c28ee73545e976ab2e8373c70c82d362859d'
    $ProgressPreference = 'SilentlyContinue'
    Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip -TimeoutSec 300
    if ((Get-FileHash -LiteralPath $zip -Algorithm SHA512).Hash -ne $hash) { throw 'Runtime SHA-512 mismatch' }
    Expand-Archive -LiteralPath $zip -DestinationPath "$stage\runtime"
    & "$stage\runtime\dotnet.exe" --list-runtimes
    if ($LASTEXITCODE) { throw 'Cannot run the downloaded runtime' }
    Move-Item -LiteralPath "$stage\runtime" -Destination $private
} finally {
    Remove-Item -LiteralPath $stage.FullName -Recurse -Force
}
