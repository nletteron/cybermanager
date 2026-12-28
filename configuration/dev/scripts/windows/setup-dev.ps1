param([switch]$CheckOnly)

. (Join-Path $PSScriptRoot 'common.ps1')

function Install-DevWingetPackage {
    param([string]$Id)

    $winget = Get-Command winget.exe -ErrorAction SilentlyContinue
    if (!$winget) {
        throw 'WinGet est requis pour installer Git, Temurin et Docker Desktop. Installe ou mets a jour App Installer dans Windows.'
    }
    Invoke-DevCommand $winget.Source @('install', '--id', $Id, '--exact', '--source', 'winget', '--accept-source-agreements')
    Update-DevPath
}

function Install-DevArchive {
    param([string]$Uri, [string]$ExpectedHash, [string]$Algorithm)

    New-Item -ItemType Directory -Force -Path $localTools | Out-Null
    $archive = Join-Path ([System.IO.Path]::GetTempPath()) "cybermanager-$([guid]::NewGuid()).zip"
    try {
        Invoke-WebRequest -UseBasicParsing -Uri $Uri -OutFile $archive
        $actualHash = (Get-FileHash -LiteralPath $archive -Algorithm $Algorithm).Hash
        if ($actualHash -ne $ExpectedHash) {
            throw "L'empreinte de l'archive ne correspond pas a celle de l'editeur. ($Uri)"
        }
        Expand-Archive -LiteralPath $archive -DestinationPath $localTools -Force
    } finally {
        if (Test-Path -LiteralPath $archive) {
            Remove-Item -LiteralPath $archive
        }
    }
}

Update-DevPath
if (!$CheckOnly) {
    if (!(Get-Command git.exe -ErrorAction SilentlyContinue)) {
        Install-DevWingetPackage 'Git.Git'
    }
    if (!(Find-DevJava)) {
        Install-DevWingetPackage 'EclipseAdoptium.Temurin.21.JDK'
    }
}

$java = Find-DevJava
if (!$java) {
    throw 'JDK 21 introuvable. Termine son installation et rouvre le terminal si necessaire.'
}
$env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $java)

if (!$CheckOnly) {
    if (!(Find-DevMaven)) {
        $mavenUri = "https://archive.apache.org/dist/maven/maven-3/$mavenVersion/binaries/apache-maven-$mavenVersion-bin.zip"
        $sha512 = (Invoke-WebRequest -UseBasicParsing -Uri "$mavenUri.sha512").Content.Trim()
        Install-DevArchive $mavenUri $sha512 'SHA512'
    }
    if (!(Find-DevNpm)) {
        $nodeBase = "https://nodejs.org/dist/v$nodeVersionToInstall"
        $nodeZip = "$nodeDirectoryName.zip"
        $sums = (Invoke-WebRequest -UseBasicParsing -Uri "$nodeBase/SHASUMS256.txt").Content
        $match = [regex]::Match($sums, "(?m)^([a-fA-F0-9]{64})[ \t]+$([regex]::Escape($nodeZip))\r?$")
        if (!$match.Success) {
            throw "Empreinte officielle introuvable pour $nodeZip."
        }
        Install-DevArchive "$nodeBase/$nodeZip" $match.Groups[1].Value 'SHA256'
    }
    if (!(Find-DevDocker)) {
        Install-DevWingetPackage 'Docker.DockerDesktop'
    }
}

$maven = Find-DevMaven
$npm = Find-DevNpm
$docker = Find-DevDocker
$git = Get-Command git.exe -ErrorAction SilentlyContinue
if (!$maven -or !$npm -or !$docker -or !$git) {
    throw 'Git, Maven 3.9+, Node.js 22.12+/24.x avec npm et Docker Desktop sont requis.'
}

Write-Host "JDK 21 : $env:JAVA_HOME"
Write-Host "Maven  : $maven"
Write-Host "Node   : $(Split-Path -Parent $npm)"
Write-Host "Git    : $($git.Source)"
Invoke-DevCommand $docker @('compose', 'version')
$compose = @(Get-DevComposeArguments)
Invoke-DevCommand $docker ($compose + @('config', '--quiet'))

if ($CheckOnly) {
    if ((Get-DevDockerEngine $docker) -ne 'linux') {
        throw 'Docker Desktop doit etre pret en mode conteneurs Linux.'
    }
    Write-Host 'Prerequis Windows valides.'
} else {
    Start-DevPostgres $docker $compose
    Build-DevBackends $java $maven
    Install-FrontendDependencies $npm
    Write-Host 'Environnement pret. Lance start-backends.cmd, puis start-frontend.cmd.'
}
