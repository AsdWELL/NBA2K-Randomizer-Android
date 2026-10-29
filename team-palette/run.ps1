param(
    [ValidateSet('generate', 'download')]
    [string]$Command = 'generate'
)

$ErrorActionPreference = 'Stop'
$temporaryRoot = Join-Path $PSScriptRoot '.tmp'
$scratchRoot = Join-Path $temporaryRoot 'scratch'
New-Item -ItemType Directory -Path $scratchRoot -Force | Out-Null
$savedEnvironment = @{}
$localEnvironment = @{
    TEMP = $scratchRoot
    TMP = $scratchRoot
    PYTHONDONTWRITEBYTECODE = '1'
    PYTHONNOUSERSITE = '1'
}

try {
    foreach ($name in $localEnvironment.Keys) {
        $savedEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $localEnvironment[$name], 'Process')
    }
    & (Join-Path $PSScriptRoot 'setup.ps1')
    $scriptName = if ($Command -eq 'download') { 'download_logos.py' } else { 'generate.py' }
    & (Join-Path $temporaryRoot 'python\python.exe') -B (Join-Path $PSScriptRoot $scriptName)
    if ($LASTEXITCODE -ne 0) { throw "$scriptName failed with exit code $LASTEXITCODE" }
} finally {
    foreach ($name in $savedEnvironment.Keys) {
        [Environment]::SetEnvironmentVariable($name, $savedEnvironment[$name], 'Process')
    }
}
