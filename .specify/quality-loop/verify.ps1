#!/usr/bin/env pwsh
# Run a verify command with timeout, print tail of log, exit non-zero on failure.
param(
    [Parameter(Mandatory)]
    [string]$GradleArgs,
    [int]$TimeoutMinutes = 12
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$backend = Join-Path $repo 'backend'
if (-not (Test-Path (Join-Path $backend 'gradlew.bat'))) {
    throw "Backend not found (expected backend/gradlew.bat under $repo)"
}
Push-Location $backend
try {
    $log = Join-Path $env:TEMP "quality-loop-verify-$(Get-Date -Format 'yyyyMMdd-HHmmss').log"
    $job = Start-Job -ScriptBlock {
        param($dir, $argsLine)
        $ErrorActionPreference = 'Continue'
        Set-Location $dir
        & .\gradlew.bat --no-daemon @($argsLine -split ' ')
        $code = if ($null -ne $LASTEXITCODE) { [int]$LASTEXITCODE } else { 1 }
        return $code
    } -ArgumentList $repo, $GradleArgs

    $deadline = (Get-Date).AddMinutes($TimeoutMinutes)
  while ((Get-Date) -lt $deadline) {
        if ($job.State -in 'Completed', 'Failed', 'Stopped') { break }
        Start-Sleep -Seconds 5
    }
    if ($job.State -eq 'Running') {
        Stop-Job $job -Force
        Receive-Job $job | Out-File $log
        Write-Error "Verify timed out after $TimeoutMinutes minutes. Log: $log. Run gradlew --stop and check Docker for Testcontainers."
        exit 124
    }
    $savedEa = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $out = Receive-Job $job 2>&1
    $ErrorActionPreference = $savedEa
    $received = @($out)
    $exitCode = 0
    if ($received.Count -gt 0 -and $received[-1] -is [int]) {
        $exitCode = $received[-1]
        if ($received.Count -gt 1) {
            $received = $received[0..($received.Count - 2)]
        }
        else {
            $received = @()
        }
    }
    elseif ($job.State -eq 'Failed') {
        $exitCode = 1
    }
    $received | Tee-Object -FilePath $log
    Remove-Job $job -Force
    $logText = ($received | Out-String)
    if ($exitCode -eq 0 -and $logText -match 'BUILD FAILED') { $exitCode = 1 }
    if ($exitCode -ne 0) {
        Write-Error "Verify failed (exit $exitCode). Log: $log. See backend/build/reports/tests/test/"
        exit $exitCode
    }
    Write-Output "Verify OK. Log: $log"
    exit 0
}
finally {
    Pop-Location
}