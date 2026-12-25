$ErrorActionPreference = 'Stop'

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ComposeFile = Join-Path $RootDir 'rowguard-demo\docker-compose.yml'
$ReportHtml = Join-Path $RootDir 'target\demo-report.html'
$ReportJson = Join-Path $RootDir 'target\demo-report.json'

Write-Host 'Starting PostgreSQL demo database...'
docker compose -f $ComposeFile up -d

Write-Host 'Waiting for PostgreSQL to become ready...'
$ready = $false
for ($i = 0; $i -lt 30; $i++) {
    docker compose -f $ComposeFile exec -T postgres pg_isready -U rowguard_admin -d rowguard_demo *> $null
    if ($LASTEXITCODE -eq 0) {
        $ready = $true
        break
    }
    Start-Sleep -Seconds 2
}

if (-not $ready) {
    throw 'PostgreSQL demo database did not become ready in time.'
}

Write-Host 'Building rowguard-jpa...'
Push-Location $RootDir
try {
    & .\mvnw.cmd -B -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }
} finally {
    Pop-Location
}

New-Item -ItemType Directory -Force -Path (Join-Path $RootDir 'target') | Out-Null
if (-not $env:ROWGUARD_DEMO_PASSWORD) {
    $env:ROWGUARD_DEMO_PASSWORD = 'rowguard_ro'
}

Write-Host 'Running rowguard scan against demo HR entities as read-only user rowguard_ro...'
& (Join-Path $RootDir 'bin\rowguard.bat') scan `
    --classes (Join-Path $RootDir 'rowguard-demo\target\classes') `
    --jdbc-url 'jdbc:postgresql://localhost:5432/rowguard_demo' `
    --user 'rowguard_ro' `
    --password-env 'ROWGUARD_DEMO_PASSWORD' `
    --report $ReportHtml `
    --json $ReportJson

$scanExit = $LASTEXITCODE
if ($scanExit -gt 1) {
    throw "Demo scan failed with unexpected exit code $scanExit."
}

Write-Host "Demo scan completed (exit code $scanExit)."
Write-Host "HTML report: $ReportHtml"
Write-Host "JSON report: $ReportJson"

if (Test-Path $ReportHtml) {
    Start-Process $ReportHtml
}
