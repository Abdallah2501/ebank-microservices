$ErrorActionPreference = 'Stop'

function Require-Command([string]$Name, [string]$InstallHint) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "$Name est introuvable. $InstallHint"
    }
}

function Wait-ForPort([int]$Port, [string]$Service) {
    $deadline = (Get-Date).AddMinutes(5)
    while ((Get-Date) -lt $deadline) {
        $client = [System.Net.Sockets.TcpClient]::new()
        try {
            $connection = $client.BeginConnect('localhost', $Port, $null, $null)
            if ($connection.AsyncWaitHandle.WaitOne(1000) -and $client.Connected) {
                $client.EndConnect($connection)
                return
            }
        } catch {
            # Continue polling while Spring starts.
        } finally {
            $client.Dispose()
        }
        Start-Sleep -Seconds 2
    }
    throw "$Service n'a pas ouvert le port $Port en 5 minutes. Consulte sa fenêtre PowerShell."
}

function Start-ServiceWindow([string]$Name, [string]$WorkingDirectory, [string]$Command) {
    $fullPath = Join-Path $PSScriptRoot $WorkingDirectory
    $powershellCommand = "Set-Location -LiteralPath '$fullPath'; $Command"
    Start-Process -FilePath 'powershell.exe' -ArgumentList @('-NoExit', '-Command', $powershellCommand)
    Write-Host "Démarrage de $Name..."
}

if (-not (Get-Command 'java' -ErrorAction SilentlyContinue)) {
    $jdkRoot = Join-Path $env:USERPROFILE '.jdks'
    $jdk = Get-ChildItem -LiteralPath $jdkRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\java.exe') } |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($jdk) {
        $env:JAVA_HOME = $jdk.FullName
        $env:PATH = (Join-Path $jdk.FullName 'bin') + ';' + $env:PATH
        Write-Host "JDK détecté : $($jdk.FullName)"
    }
}
Require-Command 'java' 'Installe un JDK 17+ ou configure JAVA_HOME.'

if (Get-Command 'mvn' -ErrorAction SilentlyContinue) {
    $mavenCommand = 'mvn spring-boot:run'
} else {
    $mavenWrapperCache = Join-Path $env:USERPROFILE '.m2\wrapper\dists'
    $mavenCandidates = Get-ChildItem -LiteralPath $mavenWrapperCache -Recurse -Filter 'mvn.cmd' -File -ErrorAction SilentlyContinue |
        ForEach-Object {
            if ($_.FullName -match 'apache-maven-(?<version>\d+\.\d+(?:\.\d+)?)') {
                [pscustomobject]@{ Path = $_.FullName; Version = [version]$Matches.version }
            }
        } |
        Where-Object { $_.Version -ge [version]'3.9.0' } |
        Sort-Object Version -Descending
    $maven = $mavenCandidates | Select-Object -First 1
    if (-not $maven) {
        throw 'Maven 3.9+ est introuvable. Installe Maven ou configure-le dans IntelliJ pour le télécharger dans .m2.'
    }
    $mavenCommand = "& '$($maven.Path)' spring-boot:run"
    Write-Host "Maven détecté : $($maven.Path)"
}
Require-Command 'node' 'Installe Node.js 22 ou supérieur.'
Require-Command 'npm' 'Installe Node.js 22 ou supérieur.'

$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path -LiteralPath (Join-Path $javaHome 'release'))) {
    $javaExecutable = (Get-Command 'java').Source
    $javaHome = Split-Path (Split-Path $javaExecutable -Parent) -Parent
}
$javaRelease = Join-Path $javaHome 'release'
if (-not (Test-Path -LiteralPath $javaRelease)) {
    throw "Fichier release introuvable pour le JDK ($javaHome). Configure JAVA_HOME vers le dossier du JDK."
}
$javaReleaseContent = Get-Content -LiteralPath $javaRelease -Raw
if ($javaReleaseContent -notmatch 'JAVA_VERSION="(?<version>[^"]+)"') {
    throw "Impossible de détecter la version du JDK dans $javaRelease."
}
$javaVersionText = $Matches.version
if ($javaVersionText -notmatch '^(?<major>\d+)') {
    throw "Impossible de détecter la version du JDK dans $javaRelease."
}
$javaMajor = [int]$Matches.major
if ($javaMajor -lt 17) {
    throw "Java 17 minimum est requis (version détectée : $javaVersionText)."
}

# Load local secrets without printing them. IntelliJ Run Configuration variables
# are not visible to this script because it runs outside IntelliJ.
$envFile = Join-Path $PSScriptRoot '.env'
if (Test-Path -LiteralPath $envFile) {
    foreach ($line in Get-Content -LiteralPath $envFile) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$' -and $Matches[2]) {
            [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
        }
    }
}

if (-not $env:OPENAI_API_KEY) {
    $secureKey = Read-Host 'Saisis la clé OpenAI pour démarrer EbankBot' -AsSecureString
    if ($secureKey.Length -eq 0) {
        throw 'La clé OpenAI est requise pour démarrer EbankBot.'
    }
    $keyPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureKey)
    try {
        $env:OPENAI_API_KEY = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($keyPointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($keyPointer)
    }
}

Start-ServiceWindow 'Discovery Service' 'discovery-service' $mavenCommand
Wait-ForPort 8761 'Discovery Service'
Write-Host 'Discovery Service est disponible.'

Start-ServiceWindow 'Config Service' 'config-service' $mavenCommand
Wait-ForPort 9999 'Config Service'
Write-Host 'Config Service est disponible.'

Start-ServiceWindow 'Customer-Service' 'customer-service' $mavenCommand
Start-ServiceWindow 'EBank-Service' 'ebank-service' $mavenCommand
Wait-ForPort 8081 'customer-service'
Wait-ForPort 8082 'ebank-service'
Write-Host 'Customer-Service et EBank-Service sont disponibles.'

Start-ServiceWindow 'Gateway-Service' 'gateway-service' $mavenCommand
Wait-ForPort 8888 'Gateway-Service'
Write-Host 'Gateway-Service est disponible.'

Start-ServiceWindow 'EbankBot' 'ebank-bot' $mavenCommand
Wait-ForPort 8083 'EbankBot'
Write-Host 'EbankBot est disponible.'

$frontendPath = Join-Path $PSScriptRoot 'ebank-frontend'
if (-not (Test-Path -LiteralPath (Join-Path $frontendPath 'node_modules'))) {
    Write-Host 'Installation des dépendances Angular...'
    Push-Location $frontendPath
    try { npm ci } finally { Pop-Location }
    if ($LASTEXITCODE -ne 0) { throw 'npm ci a échoué dans ebank-frontend.' }
}
Start-ServiceWindow 'Frontend' 'ebank-frontend' 'npm run start -- --host 0.0.0.0'
Wait-ForPort 4200 'Frontend Angular'
Write-Host 'Frontend Angular démarré sur http://localhost:4200.'
