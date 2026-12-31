[CmdletBinding()]
param([ValidateSet('start', 'stop', 'status')][string]$Action = 'start')

$ErrorActionPreference = 'Stop'

function Invoke-Docker([string[]]$Arguments) {
    & docker @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "docker $($Arguments[0]) a echoue (code $LASTEXITCODE)."
    }
}

function Get-DockerEngine {
    $ErrorActionPreference = 'Continue'
    $engine = & docker info --format '{{.OSType}}' 2>$null
    if ($LASTEXITCODE -eq 0) {
        return $engine
    }
}

function New-Secret {
    $bytes = New-Object byte[] 32
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $random.GetBytes($bytes)
        return [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
    } finally {
        $random.Dispose()
    }
}

if (!(Get-Command docker -CommandType Application -ErrorAction SilentlyContinue)) {
    throw 'Installe Docker Desktop et ouvre-le une fois pour terminer sa configuration.'
}
$engine = Get-DockerEngine
if (!$engine -and $Action -eq 'start' -and $env:OS -eq 'Windows_NT') {
    $desktop = @(
        (Join-Path $env:ProgramFiles 'Docker/Docker/Docker Desktop.exe'),
        (Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/Docker Desktop.exe')
    ) | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if ($desktop) {
        Write-Host 'Demarrage de Docker Desktop...'
        Start-Process -FilePath $desktop -WindowStyle Hidden
        $deadline = (Get-Date).AddSeconds(90)
        do {
            Start-Sleep -Seconds 2
            $engine = Get-DockerEngine
        } while (!$engine -and (Get-Date) -lt $deadline)
    }
}
if ($engine -ne 'linux') {
    throw 'Docker doit etre pret en mode conteneurs Linux.'
}

$manifestPath = Join-Path $PSScriptRoot 'images/manifest.json'
if (!(Test-Path -LiteralPath $manifestPath -PathType Leaf)) {
    throw 'Paquet incomplet. Genere la livraison avec build-release.ps1 depuis le depot.'
}
$manifest = Get-Content -Raw -LiteralPath $manifestPath | ConvertFrom-Json
$services = @('FRONT', 'AUTH', 'API', 'DB')
foreach ($service in $services) {
    $image = $manifest.$service
    if (!$image.reference -or $image.id -cnotmatch '^sha256:[0-9a-f]{64}$') {
        throw "Image $service invalide dans $manifestPath."
    }
    Set-Item -Path "Env:CM_${service}_IMAGE" -Value $image.reference
}

$compose = @('compose', '--project-directory', $PSScriptRoot,
    '--file', (Join-Path $PSScriptRoot 'docker-compose.yml'))
$envFile = Join-Path $PSScriptRoot 'configurations/.env'
if (!(Test-Path -LiteralPath $envFile -PathType Leaf)) {
    if ($Action -ne 'start') {
        throw 'Lance demarrer.cmd une premiere fois pour initialiser la configuration.'
    }
    $envTemplate = Join-Path $PSScriptRoot 'configurations/.env.example'
    $config = (Invoke-Docker ($compose + @('--env-file', $envTemplate, 'config', '--format', 'json')) |
        Out-String) | ConvertFrom-Json
    $volumeName = $config.volumes.'cybermanager-postgres-data'.name
    $namedVolumes = Invoke-Docker @('volume', 'ls', '--quiet', '--filter', "name=$volumeName")
    $projectVolumes = Invoke-Docker @('volume', 'ls', '--quiet',
        '--filter', "label=com.docker.compose.project=$($config.name)",
        '--filter', 'label=com.docker.compose.volume=cybermanager-postgres-data')
    if (($namedVolumes -contains $volumeName) -or $projectVolumes) {
        throw 'Un volume PostgreSQL existe deja. Remets le fichier configurations/.env de cette installation pour reprendre ses donnees.'
    }

    $settings = Get-Content -Raw -LiteralPath $envTemplate
    $settings = $settings.Replace('__CM_DB_PASSWORD__', (New-Secret)).Replace('__CM_JWT_SECRET__', (New-Secret))
    [System.IO.File]::WriteAllText($envFile, $settings)
}

$compose += @('--env-file', $envFile)
switch ($Action) {
    'stop' {
        Invoke-Docker ($compose + @('stop'))
    }
    'status' {
        Invoke-Docker ($compose + @('ps', '--all'))
    }
    'start' {
        foreach ($directory in @('logs/auth', 'logs/cybermanager', 'logs/frontend', 'dumps')) {
            [System.IO.Directory]::CreateDirectory((Join-Path $PSScriptRoot $directory)) | Out-Null
        }
        Invoke-Docker ($compose + @('config', '--quiet'))
        $needsImport = $false
        foreach ($service in $services) {
            $image = $manifest.$service
            $localId = Invoke-Docker @('image', 'ls', '--no-trunc', '--quiet', $image.reference)
            if ($localId -cne $image.id) {
                $needsImport = $true
            }
        }
        if ($needsImport) {
            $archive = Join-Path $PSScriptRoot 'images/cybermanager.tar'
            Invoke-Docker @('image', 'load', '--input', $archive)
            foreach ($service in $services) {
                $image = $manifest.$service
                $localId = Invoke-Docker @('image', 'ls', '--no-trunc', '--quiet', $image.reference)
                if ($localId -cne $image.id) {
                    throw "L'archive Docker ne correspond pas au manifeste ($($image.reference))."
                }
            }
        }
        Invoke-Docker ($compose + @('up', '--detach', '--no-build', '--pull', 'never',
            '--force-recreate', '--wait', '--wait-timeout', '240'))
        $address = Invoke-Docker ($compose + @('port', 'cybermanager-front', '80'))
        $url = "http://$($address -replace '^(0\.0\.0\.0|\[::\]):', 'localhost:')"
        Write-Host "CyberManager est disponible sur $url"
        try {
            Start-Process -FilePath $url -ErrorAction Stop
        } catch {
            Write-Warning "Ouverture automatique impossible. Ouvre $url dans ton navigateur."
        }
    }
}
