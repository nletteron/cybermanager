$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../../../..')).Path
$devDirectory = Join-Path $repoRoot 'configuration/dev'
$frontendDirectory = Join-Path $repoRoot 'frontend'
$mavenVersion = '3.9.13'
$nodeVersionToInstall = '24.14.0'
$localTools = Join-Path $env:LOCALAPPDATA 'CyberManager/tools'
$localMaven = Join-Path $localTools "apache-maven-$mavenVersion/bin/mvn.cmd"
$nodeArchitecture = if ($env:PROCESSOR_ARCHITEW6432 -eq 'ARM64' -or $env:PROCESSOR_ARCHITECTURE -eq 'ARM64') { 'arm64' } else { 'x64' }
$nodeDirectoryName = "node-v$nodeVersionToInstall-win-$nodeArchitecture"
$localNode = Join-Path $localTools "$nodeDirectoryName/node.exe"

function Update-DevPath {
    $paths = @($env:Path, [Environment]::GetEnvironmentVariable('Path', 'Machine'),
        [Environment]::GetEnvironmentVariable('Path', 'User'))
    $env:Path = (($paths -join ';') -split ';' | Where-Object { $_ } | Select-Object -Unique) -join ';'
}

function Find-DevJava {
    $candidates = @(Get-Command javac.exe -All -CommandType Application -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty Source)
    if ($env:JAVA_HOME) {
        $candidates = @(Join-Path $env:JAVA_HOME 'bin/javac.exe') + $candidates
    }
    foreach ($candidate in $candidates | Select-Object -Unique) {
        if ((Test-Path -LiteralPath $candidate) -and ((& $candidate -version) -match '^javac 21(?:\.|$)')) {
            return (Join-Path (Split-Path -Parent $candidate) 'java.exe')
        }
    }
}

function Find-DevMaven {
    $candidates = @(Get-Command mvn.cmd -All -CommandType Application -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty Source)
    if (Test-Path -LiteralPath $localMaven) {
        $candidates += $localMaven
    }
    foreach ($candidate in $candidates | Select-Object -Unique) {
        if ((& $candidate -v | Out-String) -match 'Apache Maven 3\.(?:9|[1-9][0-9]+)\.') {
            return $candidate
        }
    }
}

function Find-DevNpm {
    $candidates = @(Get-Command node.exe -All -CommandType Application -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty Source)
    if (Test-Path -LiteralPath $localNode) {
        $candidates += $localNode
    }
    foreach ($candidate in $candidates) {
        $nodeVersion = (& $candidate --version).TrimStart('v')
        $npm = Join-Path (Split-Path -Parent $candidate) 'npm.cmd'
        if ($nodeVersion -match '^(22\.(?:1[2-9]|[2-9][0-9])\.|24\.)' -and (Test-Path -LiteralPath $npm)) {
            return $npm
        }
    }
}

function Find-DevDocker {
    $command = Get-Command docker.exe -CommandType Application -ErrorAction SilentlyContinue
    if ($command) {
        return $command.Source
    }
    return @(
        (Join-Path $env:ProgramFiles 'Docker/Docker/resources/bin/docker.exe'),
        (Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/resources/bin/docker.exe')
    ) | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
}

function Invoke-DevCommand {
    param([string]$Program, [string[]]$Arguments)

    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$(Split-Path -Leaf $Program) a echoue (code $LASTEXITCODE)."
    }
}

function Build-DevBackends {
    param([string]$Java, [string]$Maven)

    $env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $Java)
    Invoke-DevCommand $Maven @(
        '-B', '-ntp', '-f', (Join-Path $repoRoot 'backend/cybermanager-parent/pom.xml'),
        '-pl', ':cm-auth-api,:cm-api', '-am', '-Dmaven.test.skip=true', 'install'
    )
}

function Invoke-FrontendNpm {
    param([string]$Npm, [string[]]$Arguments)

    $env:Path = "$(Split-Path -Parent $Npm);$env:Path"
    Push-Location $frontendDirectory
    try {
        $packageManager = (Get-Content -Raw -LiteralPath 'package.json' | ConvertFrom-Json).packageManager
        $installedVersion = (& $Npm --version).Trim()
        if ($packageManager -ne "npm@$installedVersion") {
            $Arguments = @('exec', '--yes', '--package', $packageManager, '--', 'npm') + $Arguments
        }
        Invoke-DevCommand $Npm $Arguments
    } finally {
        Pop-Location
    }
}

function Install-FrontendDependencies {
    param([string]$Npm)

    $lock = Get-Item -LiteralPath (Join-Path $frontendDirectory 'package-lock.json')
    $installedLock = Get-Item -LiteralPath (Join-Path $frontendDirectory 'node_modules/.package-lock.json') -ErrorAction SilentlyContinue
    $angular = Join-Path $frontendDirectory 'node_modules/.bin/ng.cmd'
    if (!$installedLock -or $installedLock.LastWriteTimeUtc -lt $lock.LastWriteTimeUtc -or !(Test-Path -LiteralPath $angular)) {
        Invoke-FrontendNpm $Npm @('ci')
    }
}

function Get-DevDockerEngine {
    param([string]$Docker)

    $ErrorActionPreference = 'Continue'
    $engine = & $Docker info --format '{{.OSType}}' 2>$null
    if ($LASTEXITCODE -eq 0) {
        return $engine
    }
}

function Start-DevDocker {
    param([string]$Docker)

    $engine = Get-DevDockerEngine $Docker
    if (!$engine) {
        $desktop = @(
            (Join-Path $env:ProgramFiles 'Docker/Docker/Docker Desktop.exe'),
            (Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/Docker Desktop.exe')
        ) | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
        if (!$desktop) {
            throw 'Ouvre Docker Desktop, puis relance le script.'
        }
        Write-Host 'Demarrage de Docker Desktop...'
        Start-Process -FilePath $desktop -WindowStyle Hidden
        $deadline = (Get-Date).AddSeconds(90)
        do {
            Start-Sleep -Seconds 2
            $engine = Get-DevDockerEngine $Docker
        } while (!$engine -and (Get-Date) -lt $deadline)
    }
    if ($engine -ne 'linux') {
        throw 'Docker Desktop doit etre pret en mode conteneurs Linux. Termine sa configuration (WSL 2 si necessaire), puis relance le script.'
    }
}

function Get-DevComposeArguments {
    $arguments = @('compose', '--file', (Join-Path $devDirectory 'docker-compose.yml'))
    $envFile = Join-Path $devDirectory '.env'
    if (Test-Path -LiteralPath $envFile) {
        $arguments += @('--env-file', $envFile)
    }
    return $arguments
}

function Start-DevPostgres {
    param([string]$Docker, [string[]]$Compose)

    Start-DevDocker $Docker
    Push-Location $repoRoot
    try {
        $container = Invoke-DevCommand $Docker ($Compose + @('ps', '--all', '--quiet', 'cybermanager-db'))
        $waitArguments = @('--wait', '--wait-timeout', '120', 'cybermanager-db')
        if ($container) {
            Invoke-DevCommand $Docker ($Compose + @('start') + $waitArguments)
        } else {
            Invoke-DevCommand $Docker ($Compose + @('up', '--detach', '--no-recreate', '--pull', 'never') + $waitArguments)
        }
    } finally {
        Pop-Location
    }
}

function Assert-DevPortAvailable {
    param([int]$Port)

    $probe = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, $Port)
    $probe.ExclusiveAddressUse = $true
    try {
        $probe.Start()
    } catch [System.Net.Sockets.SocketException] {
        throw "Le port $Port est deja utilise ou indisponible sur cette machine."
    } finally {
        $probe.Stop()
    }
}
