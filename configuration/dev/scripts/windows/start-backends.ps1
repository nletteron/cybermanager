param(
    [ValidateRange(1, 65535)][int]$AuthPort = 8081,
    [ValidateRange(1, 65535)][int]$ApiPort = 8082
)

. (Join-Path $PSScriptRoot 'common.ps1')

function Test-MissingFlywayHistory {
    param([ValidateSet('flyway_auth_schema_history', 'flyway_cybermanager_schema_history')][string]$Table)

    $query = "SELECT to_regclass('cybermanager.$Table') IS NULL;"
    $result = $query | & $docker @compose exec -T cybermanager-db sh -c 'PGPASSWORD=$POSTGRES_PASSWORD exec psql -X -w -U $POSTGRES_USER -d $POSTGRES_DB -At'
    if ($LASTEXITCODE -ne 0 -or $result -notin @('t', 'f')) {
        throw "Impossible de verifier l'historique Flyway de PostgreSQL. Verifie la connexion et les identifiants Docker."
    }
    return ($result -eq 't')
}

function Start-DevBackend {
    param([string]$Backend, [string]$Jar, [int]$Port, [string]$History)

    $config = Join-Path $repoRoot "configuration/backends/$Backend"
    $env:SPRING_CONFIG_LOCATION = ([uri]($config + [System.IO.Path]::DirectorySeparatorChar)).AbsoluteUri
    $env:CM_FLYWAY_LOCATIONS = 'filesystem:' + (Join-Path $config 'db/migration').Replace('\', '/')
    $arguments = @('-jar', ('"' + $Jar + '"'), "--server.port=$Port", '--server.address=127.0.0.1')
    if ($useCompose) {
        $baseline = (Test-MissingFlywayHistory $History).ToString().ToLowerInvariant()
        $arguments += @("--spring.flyway.baseline-on-migrate=$baseline", '--spring.flyway.baseline-version=0')
    }

    $stdout = Join-Path $logDirectory "$Backend-$PID.log"
    $stderr = Join-Path $logDirectory "$Backend-$PID.error.log"
    $processOptions = @{
        FilePath = $java
        ArgumentList = $arguments
        WorkingDirectory = $repoRoot
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = $stdout
        RedirectStandardError = $stderr
    }
    $process = Start-Process @processOptions
    $server = [pscustomobject]@{ Name = $Backend; Process = $process; Log = $stdout; ErrorLog = $stderr }
    $started.Add($server)
    Write-Host "Demarrage de $Backend. Journal $stdout"
    return $server
}

function Wait-DevBackend {
    param($Server, [string]$Url, [int]$ExpectedStatus)

    $ProgressPreference = 'SilentlyContinue'
    $deadline = (Get-Date).AddSeconds(90)
    while (!$Server.Process.HasExited -and (Get-Date) -lt $deadline) {
        $status = 0
        try {
            $status = [int](Invoke-WebRequest -UseBasicParsing -Uri $Url -TimeoutSec 2).StatusCode
        } catch {
            if ($_.Exception.Response) {
                $status = [int]$_.Exception.Response.StatusCode
            }
        }
        if ($status -eq $ExpectedStatus) {
            return
        }
        Start-Sleep -Seconds 1
    }
    throw "Le serveur $($Server.Name) n'a pas demarre. Consulte $($Server.Log) et $($Server.ErrorLog)."
}

if ($AuthPort -eq $ApiPort) {
    throw 'Choisis deux ports distincts pour les backends.'
}
Assert-DevPortAvailable $AuthPort
Assert-DevPortAvailable $ApiPort

Update-DevPath
$java = Find-DevJava
if (!$java) {
    throw 'JDK 21 introuvable. Lance setup-dev.cmd.'
}
$env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $java)
$maven = Find-DevMaven
if (!$maven) {
    throw 'Maven 3.9+ introuvable. Lance setup-dev.cmd.'
}
if (!$env:CM_DB_MODE) {
    $env:CM_DB_MODE = 'flyway'
}

$useCompose = !$env:CM_DB_URL
if ($useCompose) {
    if ($env:CM_DB_MODE -ne 'flyway') {
        throw 'Le volume PostgreSQL du projet utilise Flyway. Pour le mode Hibernate, indique une base jetable avec CM_DB_URL.'
    }
    $docker = Find-DevDocker
    if (!$docker) {
        throw 'Docker introuvable. Lance setup-dev.cmd.'
    }
    if (!$env:CM_DOCKER_PATH) {
        $env:CM_DOCKER_PATH = $docker
    }
    $compose = @(Get-DevComposeArguments)
    Start-DevPostgres $docker $compose
    $composeConfig = (Invoke-DevCommand $docker ($compose + @('config', '--format', 'json'))) -join [Environment]::NewLine
    $database = ($composeConfig | ConvertFrom-Json).services.'cybermanager-db'
    $databasePort = ($database.ports | Where-Object { $_.target -eq 5432 }).published
    $env:CM_DB_URL = "jdbc:postgresql://127.0.0.1:${databasePort}/$($database.environment.POSTGRES_DB)"
    $env:CM_DB_USERNAME = $database.environment.POSTGRES_USER
    $env:CM_DB_PASSWORD = $database.environment.POSTGRES_PASSWORD
}
if (!$env:CM_ERROR_CATALOG_FILE) {
    $env:CM_ERROR_CATALOG_FILE = ([uri](Join-Path $repoRoot 'configuration/backends/cybermanager/error.json')).AbsoluteUri
}

Build-DevBackends $java $maven
$parentModule = Join-Path $repoRoot 'backend/cybermanager-parent'
$version = ([xml](Get-Content -Raw -LiteralPath (Join-Path $parentModule 'pom.xml'))).project.version
$authJar = (Resolve-Path (Join-Path $repoRoot "backend/auth/cm-auth-api/target/cm-auth-api-$version.jar")).Path
$apiJar = (Resolve-Path (Join-Path $repoRoot "backend/cybermanager/cm-api/target/cm-api-$version.jar")).Path
$logDirectory = Join-Path $parentModule 'target/dev-logs'
New-Item -ItemType Directory -Force -Path $logDirectory | Out-Null
$started = [System.Collections.Generic.List[object]]::new()
$runtimeDirectory = Join-Path ([System.IO.Path]::GetTempPath()) "cybermanager-backends-$PID-$([guid]::NewGuid().ToString('N'))"
$runtimeAuthJar = Join-Path $runtimeDirectory (Split-Path -Leaf $authJar)
$runtimeApiJar = Join-Path $runtimeDirectory (Split-Path -Leaf $apiJar)

try {
    New-Item -ItemType Directory -Path $runtimeDirectory | Out-Null
    Copy-Item -LiteralPath $authJar -Destination $runtimeAuthJar
    Copy-Item -LiteralPath $apiJar -Destination $runtimeApiJar

    $auth = Start-DevBackend 'auth' $runtimeAuthJar $AuthPort 'flyway_auth_schema_history'
    Wait-DevBackend $auth "http://127.0.0.1:$AuthPort/api/auth/login" 405
    $api = Start-DevBackend 'cybermanager' $runtimeApiJar $ApiPort 'flyway_cybermanager_schema_history'
    Wait-DevBackend $api "http://127.0.0.1:$ApiPort/api/categories" 200
    Write-Host "Auth pret sur http://localhost:$AuthPort/api"
    Write-Host "CyberManager pret sur http://localhost:$ApiPort/api"
    Write-Host 'Ctrl+C arrete les deux backends.'

    while (!$auth.Process.HasExited -and !$api.Process.HasExited) {
        Start-Sleep -Seconds 2
    }
    $stopped = $started | Where-Object { $_.Process.HasExited } | Select-Object -First 1
    throw "Le serveur $($stopped.Name) s'est arrete. Consulte $($stopped.Log) et $($stopped.ErrorLog)."
} finally {
    foreach ($server in $started) {
        if (!$server.Process.HasExited) {
            Stop-Process -InputObject $server.Process -ErrorAction SilentlyContinue
            [void]$server.Process.WaitForExit(5000)
        }
    }
    Remove-Item -LiteralPath $runtimeAuthJar, $runtimeApiJar -ErrorAction SilentlyContinue
    if ((Test-Path -LiteralPath $runtimeDirectory) -and !(Get-ChildItem -LiteralPath $runtimeDirectory -Force | Select-Object -First 1)) {
        Remove-Item -LiteralPath $runtimeDirectory -ErrorAction SilentlyContinue
    }
}
