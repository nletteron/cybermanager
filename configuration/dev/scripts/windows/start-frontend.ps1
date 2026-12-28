param([ValidateRange(1, 65535)][int]$Port = 4200)

. (Join-Path $PSScriptRoot 'common.ps1')

Assert-DevPortAvailable $Port
Update-DevPath
$npm = Find-DevNpm
if (!$npm) {
    throw 'Node.js 22.12+/24.x avec npm est requis. Lance setup-dev.cmd.'
}

Install-FrontendDependencies $npm
Write-Host "Frontend sur http://localhost:$Port"
Invoke-FrontendNpm $npm @('start', '--', '--port', "$Port")
