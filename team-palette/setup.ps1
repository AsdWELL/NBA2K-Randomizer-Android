$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$temporaryRoot = Join-Path $projectRoot '.tmp'
$downloadsRoot = Join-Path $temporaryRoot 'downloads'
$runtimeRoot = Join-Path $temporaryRoot 'python'
$packagesRoot = Join-Path $temporaryRoot 'packages'
$pythonVersion = '3.13.17'

foreach ($directory in @($temporaryRoot, $downloadsRoot, $runtimeRoot, $packagesRoot)) {
    New-Item -ItemType Directory -Path $directory -Force | Out-Null
}

Add-Type -AssemblyName System.IO.Compression.FileSystem

function Expand-LocalArchive([string]$Archive, [string]$Destination) {
    $destinationRoot = [IO.Path]::GetFullPath($Destination).TrimEnd('\') + '\'
    $zip = [IO.Compression.ZipFile]::OpenRead($Archive)
    try {
        foreach ($entry in $zip.Entries) {
            $target = [IO.Path]::GetFullPath((Join-Path $Destination $entry.FullName))
            if (-not $target.StartsWith($destinationRoot, [StringComparison]::OrdinalIgnoreCase)) {
                throw "Archive entry leaves the local installation: $($entry.FullName)"
            }
            if ($entry.FullName.EndsWith('/')) {
                New-Item -ItemType Directory -Path $target -Force | Out-Null
            } else {
                New-Item -ItemType Directory -Path ([IO.Path]::GetDirectoryName($target)) -Force | Out-Null
                [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
            }
        }
    } finally {
        $zip.Dispose()
    }
}

$pythonExecutable = Join-Path $runtimeRoot 'python.exe'
if (-not (Test-Path -LiteralPath $pythonExecutable)) {
    $archiveName = "python-$pythonVersion-embed-amd64.zip"
    $archivePath = Join-Path $downloadsRoot $archiveName
    Write-Host "Downloading portable Python $pythonVersion into $temporaryRoot"
    Invoke-WebRequest -Uri "https://www.python.org/ftp/python/$pythonVersion/$archiveName" -OutFile $archivePath
    Expand-LocalArchive $archivePath $runtimeRoot
}

# The embedded interpreter reads only these local import paths; no global site-packages.
@('python313.zip', '.', '..\packages', '..\..') |
    Set-Content -LiteralPath (Join-Path $runtimeRoot 'python313._pth') -Encoding Ascii

$requirementsPath = Join-Path $projectRoot 'requirements.txt'
$requirementsHash = (Get-FileHash -LiteralPath $requirementsPath -Algorithm SHA256).Hash
$markerPath = Join-Path $packagesRoot '.requirements.sha256'
$installedHash = if (Test-Path -LiteralPath $markerPath) { (Get-Content -LiteralPath $markerPath -Raw).Trim() } else { '' }

if ($installedHash -ne $requirementsHash) {
    foreach ($requirement in Get-Content -LiteralPath $requirementsPath) {
        if ([string]::IsNullOrWhiteSpace($requirement) -or $requirement.StartsWith('#')) { continue }
        if ($requirement -notmatch '^([A-Za-z0-9_-]+)==([0-9.]+)$') {
            throw "Expected a pinned requirement, got: $requirement"
        }
        $packageName = $Matches[1]
        $packageVersion = $Matches[2]
        $release = Invoke-RestMethod -Uri "https://pypi.org/pypi/$packageName/$packageVersion/json"
        $wheel = $release.urls | Where-Object {
            $_.filename -match '(cp313-cp313|cp310-abi3)-win_amd64\.whl$'
        } | Select-Object -First 1
        if (-not $wheel) { throw "No compatible Windows x64 wheel for $requirement" }
        $wheelPath = Join-Path $downloadsRoot $wheel.filename
        if (-not (Test-Path -LiteralPath $wheelPath) -or
            (Get-FileHash -LiteralPath $wheelPath -Algorithm SHA256).Hash -ne $wheel.digests.sha256) {
            Write-Host "Downloading $($wheel.filename)"
            Invoke-WebRequest -Uri $wheel.url -OutFile $wheelPath
        }
        if ((Get-FileHash -LiteralPath $wheelPath -Algorithm SHA256).Hash -ne $wheel.digests.sha256) {
            throw "SHA256 mismatch: $($wheel.filename)"
        }
        Expand-LocalArchive $wheelPath $packagesRoot
    }
    Set-Content -LiteralPath $markerPath -Value $requirementsHash -Encoding Ascii
}

& $pythonExecutable -B -c 'import sys, PIL, resvg_py; print("Python:", sys.executable); print("Pillow:", PIL.__version__); print("Local dependencies OK")'
if ($LASTEXITCODE -ne 0) { throw 'Local Python dependency verification failed.' }
