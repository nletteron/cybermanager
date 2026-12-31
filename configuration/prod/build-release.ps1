[CmdletBinding()]
param([string]$OutputDirectory = '')

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
if (!$OutputDirectory) {
    $OutputDirectory = Join-Path $repoRoot 'packages/cybermanager'
}
$outputPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
$outputExists = Test-Path -LiteralPath $outputPath
if ($outputExists -and
        !(Test-Path -LiteralPath (Join-Path $outputPath 'images/.gitkeep') -PathType Leaf)) {
    throw "Le chemin existe et ne correspond pas a un paquet CyberManager : $outputPath"
}

function Get-MavenVersion([string]$Module) {
    $pom = Join-Path $repoRoot 'backend/cybermanager-parent/pom.xml'
    $result = & mvn -B -ntp -q -f $pom -pl ":${Module}" help:evaluate '-Dexpression=project.version' '-DforceStdout' '-Dstyle.color=never'
    if ($LASTEXITCODE -ne 0) {
        throw "Impossible de lire la version Maven de $Module."
    }
    return ($result -join "`n").Trim()
}

function Invoke-Docker([string[]]$Arguments) {
    & docker @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "docker $($Arguments[0]) a echoue (code $LASTEXITCODE)."
    }
}

function Publish-Release([string]$Stage, [string]$Destination) {
    $files = Get-ChildItem -LiteralPath $Stage -Force -Recurse -File |
        Sort-Object { $_.Directory.Name -eq 'images' }, Name
    $backupRoot = Join-Path $Stage '.previous'
    $published = [System.Collections.Generic.List[hashtable]]::new()

    try {
        foreach ($file in $files) {
            $relativePath = $file.FullName.Substring($Stage.Length + 1)
            $target = Join-Path $Destination $relativePath
            [IO.Directory]::CreateDirectory((Split-Path -Parent $target)) | Out-Null
            $backup = $null

            if ([IO.File]::Exists($target)) {
                $backup = Join-Path $backupRoot $relativePath
                [IO.Directory]::CreateDirectory((Split-Path -Parent $backup)) | Out-Null
                [IO.File]::Replace($file.FullName, $target, $backup)
            } else {
                [IO.File]::Move($file.FullName, $target)
            }
            $published.Add(@{ Source = $file.FullName; Target = $target; Backup = $backup })
        }
    } catch {
        for ($index = $published.Count - 1; $index -ge 0; $index--) {
            $file = $published[$index]
            if ($file.Backup) {
                [IO.File]::Replace($file.Backup, $file.Target, [NullString]::Value)
            } else {
                [IO.File]::Move($file.Target, $file.Source)
            }
        }
        throw
    }
}

$engine = Invoke-Docker @('info', '--format', '{{.OSType}}')
if ($engine -ne 'linux') {
    throw 'La construction requiert Docker en mode conteneurs Linux.'
}

$frontend = Get-Content -Raw -LiteralPath (Join-Path $repoRoot 'frontend/package.json') | ConvertFrom-Json
$databaseContext = Join-Path $repoRoot 'configuration/database'
$databaseDockerfile = Join-Path $PSScriptRoot 'database/Dockerfile'
$postgresBase = Select-String -LiteralPath $databaseDockerfile -Pattern '^FROM postgres:([\w.-]+)\s*$'
if (!$postgresBase) {
    throw 'Le Dockerfile PostgreSQL doit indiquer un tag de base.'
}

$images = @(
    @{ Service = 'FRONT'; Repository = 'cybermanager-front'; Version = $frontend.version; Dockerfile = 'frontend/Dockerfile'; Context = $repoRoot }
    @{ Service = 'AUTH'; Repository = 'cybermanager-auth'; Version = (Get-MavenVersion 'cm-auth-api'); Dockerfile = 'auth/Dockerfile'; Context = $repoRoot }
    @{ Service = 'API'; Repository = 'cybermanager-api'; Version = (Get-MavenVersion 'cm-api'); Dockerfile = 'cybermanager/Dockerfile'; Context = $repoRoot }
    @{ Service = 'DB'; Repository = 'cybermanager-db'; Version = $postgresBase.Matches[0].Groups[1].Value; Dockerfile = 'database/Dockerfile'; Context = $databaseContext }
)

$manifest = [ordered]@{}
foreach ($image in $images) {
    if ($image.Version -cnotmatch '^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$') {
        throw "Version incompatible avec un tag Docker pour $($image.Repository) : $($image.Version)"
    }
    $reference = "$($image.Repository):$($image.Version)"
    $dockerfile = Join-Path $PSScriptRoot $image.Dockerfile
    Invoke-Docker @('build', '--file', $dockerfile, '--tag', $reference, '--label',
        "org.opencontainers.image.version=$($image.Version)", $image.Context)
    $manifest[$image.Service] = [ordered]@{
        reference = $reference
        id = Invoke-Docker @('image', 'inspect', '--format', '{{.Id}}', $reference)
    }
}

$parent = New-Item -ItemType Directory -Force -Path (Split-Path -Parent $outputPath)
$stage = Join-Path $parent.FullName ('.cybermanager-' + [guid]::NewGuid().ToString('N'))
$keepStage = $false
try {
    foreach ($directory in @('configurations/auth', 'configurations/cybermanager',
            'configurations/database', 'configurations/frontend')) {
        New-Item -ItemType Directory -Path (Join-Path $stage $directory) -Force | Out-Null
    }
    foreach ($directory in @('images', 'logs/auth', 'logs/cybermanager', 'logs/frontend', 'dumps')) {
        $stagedDirectory = Join-Path $stage $directory
        New-Item -ItemType Directory -Path $stagedDirectory -Force | Out-Null
        [System.IO.File]::WriteAllText((Join-Path $stagedDirectory '.gitkeep'), '')
    }
    foreach ($backend in @('auth', 'cybermanager')) {
        $source = Join-Path $repoRoot "configuration/backends/$backend"
        $destination = Join-Path $stage "configurations/$backend"
        Copy-Item -LiteralPath @((Join-Path $source 'application.yml'), (Join-Path $source 'application-common.yml'),
            (Join-Path $source 'application-flyway.yml'), (Join-Path $source 'db')) -Destination $destination -Recurse
    }
    Copy-Item -LiteralPath (Join-Path $repoRoot 'configuration/backends/cybermanager/error.json') -Destination (Join-Path $stage 'configurations/cybermanager')
    Copy-Item -LiteralPath @((Join-Path $databaseContext 'postgresql.conf'), (Join-Path $databaseContext 'pg_hba.conf'),
        (Join-Path $databaseContext 'initdb')) -Destination (Join-Path $stage 'configurations/database') -Recurse
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'frontend/default.conf') -Destination (Join-Path $stage 'configurations/frontend')
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot '.env.example') -Destination (Join-Path $stage 'configurations/.env.example')
    foreach ($file in @('docker-compose.yml', 'demarrer.cmd', 'demarrer.ps1', 'README.md')) {
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot $file) -Destination $stage
    }
    $manifest | ConvertTo-Json | Set-Content -Encoding Ascii -LiteralPath (Join-Path $stage 'images/manifest.json')
    $references = @($manifest.Values | ForEach-Object { $_.reference })
    Invoke-Docker (@('image', 'save', '--output', (Join-Path $stage 'images/cybermanager.tar')) + $references)
    if ($outputExists) {
        $publishLock = [IO.FileStream]::new((Join-Path $outputPath 'images/.release.lock'),
            [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::Write, [IO.FileShare]::None,
            4096, [IO.FileOptions]::DeleteOnClose)
        try {
            Publish-Release $stage $outputPath
        } catch {
            $backupRoot = Join-Path $stage '.previous'
            $keepStage = (Test-Path -LiteralPath $backupRoot -PathType Container) -and
                ($null -ne (Get-ChildItem -LiteralPath $backupRoot -Force -Recurse -File | Select-Object -First 1))
            throw
        } finally {
            $publishLock.Dispose()
        }
    } else {
        [System.IO.Directory]::Move($stage, $outputPath)
    }
    Write-Host "Livraison generee : $outputPath"
} finally {
    if ($keepStage) {
        Write-Warning "Dossier de publication conserve pour recuperation : $stage"
    } elseif ((Test-Path -LiteralPath $stage) -and (Resolve-Path -LiteralPath $stage).Path -eq $stage) {
        Remove-Item -LiteralPath $stage -Recurse -Force
    }
}
