# Start the DolphinScheduler standalone server on the persistent H2 file database.
#
# Two things are required for data to survive a restart:
#   1. Start with `standalone-server/conf` first on the classpath and NOT the module's
#      `target/classes` (that one ships application.yaml with jdbc:h2:mem, and Spring Boot only
#      loads the first application.yaml it finds).
#   2. Drop the leftover ephemeral registry rows, otherwise the new JVM cannot take ownership of
#      the nodes registered by the previous one and startup fails with
#      "The EPHEMERAL data ... can only be updated by its owner".
#
# Usage (from the repository root):
#   powershell -ExecutionPolicy Bypass -File .\start-standalone-persistent.ps1
#   powershell -ExecutionPolicy Bypass -File .\start-standalone-persistent.ps1 -InitSchema   # first run only

param(
    [int] $HeapMb = 2048,
    [switch] $InitSchema
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$dist = Get-ChildItem (Join-Path $repoRoot 'dolphinscheduler-dist\target') -Directory -Filter 'apache-dolphinscheduler-*-bin' |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $dist) {
    throw 'No distribution found, run "mvnw clean install -Prelease -DskipTests" first.'
}
$root = $dist.FullName
Set-Location $root

$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java.exe' }
$h2Jar = (Get-ChildItem (Join-Path $root 'libs') -Filter 'h2-*.jar' | Select-Object -First 1).FullName
$dbDir = Join-Path $root 'data'
$dbFile = Join-Path $dbDir 'dolphinscheduler.mv.db'

if (-not (Test-Path $dbFile)) {
    Write-Host 'No database file found, the schema will be initialized.'
    $InitSchema = $true
}

function Test-PortOpen {
    param([string] $HostName = '127.0.0.1', [int] $Port = 12345, [int] $TimeoutMs = 1000)
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($HostName, $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMs)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

if (Test-PortOpen) {
    throw 'Port 12345 is already in use, stop the running instance first.'
}

if (-not $InitSchema) {
    $url = "jdbc:h2:file:$(($dbFile -replace '\.mv\.db$', '') -replace '\\', '/');MODE=MySQL;DATABASE_TO_LOWER=true"
    $cleanup = & $java -cp $h2Jar org.h2.tools.Shell -url $url -user sa -password '' `
        -sql 'DELETE FROM t_ds_jdbc_registry_data; DELETE FROM t_ds_jdbc_registry_lock;' 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to clear the registry tables: $cleanup"
    }
    Write-Host 'Ephemeral registry rows cleared.'
}

$shellTaskJar = Join-Path $repoRoot 'dolphinscheduler-task-plugin\dolphinscheduler-task-shell\target\dolphinscheduler-task-shell-dev-SNAPSHOT-shade.jar'
$classPath = @(
    (Join-Path $root 'standalone-server\conf')
    (Join-Path $root 'standalone-server\libs\*')
    (Join-Path $root 'libs\*')
    $shellTaskJar
) -join ';'

$arguments = @(
    '-server'
    '-Xms512m'
    "-Xmx${HeapMb}m"
    '-Dfile.encoding=UTF-8'
    '-cp'
    $classPath
    'org.apache.dolphinscheduler.StandaloneServer'
)
if ($InitSchema) {
    $arguments += '--spring.sql.init.mode=always'
}

$process = Start-Process -FilePath $java -ArgumentList $arguments -WorkingDirectory $root `
    -RedirectStandardOutput (Join-Path $root 'run.out.log') `
    -RedirectStandardError (Join-Path $root 'run.err.log') `
    -PassThru -WindowStyle Hidden

Write-Host "Standalone server starting, pid $($process.Id)."
Write-Host "Log: $(Join-Path $root 'logs\dolphinscheduler-standalone.log')"

for ($i = 0; $i -lt 90; $i++) {
    Start-Sleep -Seconds 2
    if (Test-PortOpen) {
        Write-Host 'Listening on http://127.0.0.1:12345/dolphinscheduler'
        exit 0
    }
    if ($process.HasExited) {
        throw "The server exited with code $($process.ExitCode), check run.err.log and the standalone log."
    }
}

throw 'Timed out waiting for port 12345.'