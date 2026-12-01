#!/usr/bin/env pwsh
# Emit next orchestrator step. Use with /speckit-quality-loop run until done in one chat.

[CmdletBinding()]
param(
    [int]$MaxReviewRounds = 3,
    [switch]$RunUntilDone,
    [switch]$AdvanceMechanicalOnly
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/common.ps1"
$ps1 = Join-Path $PSScriptRoot 'quality-loop.ps1'
$statePath = Join-Path (Get-RepoRoot) '.specify/quality-loop/state.json'

if (-not (Test-Path $statePath)) {
    & $ps1 -Init | Out-Null
}

function Invoke-QualityLoopOrchestrateJson {
    & $ps1 -Orchestrate -MaxReviewRounds $MaxReviewRounds -Json | ConvertFrom-Json
}

if ($AdvanceMechanicalOnly) {
    $json = & $ps1 -Orchestrate -UntilDone -MaxReviewRounds $MaxReviewRounds -Json | ConvertFrom-Json
    $json | ConvertTo-Json -Depth 12
    if ($json.status -eq 'done') { exit 0 }
    if ($json.status -eq 'blocked') { exit 2 }
    exit 0
}

if ($RunUntilDone) {
    $last = $null
    for ($i = 0; $i -lt 500; $i++) {
        $last = Invoke-QualityLoopOrchestrateJson
        if ($last.status -eq 'done') {
            $last | ConvertTo-Json -Depth 12
            exit 0
        }
        if ($last.status -eq 'blocked') {
            $last | ConvertTo-Json -Depth 12
            exit 2
        }
        if ($last.status -eq 'agent_required') {
            $last | ConvertTo-Json -Depth 12
            exit 3
        }
    }
    throw 'RunUntilDone exceeded 500 orchestrate steps without terminal status.'
}

$json = Invoke-QualityLoopOrchestrateJson
$json | ConvertTo-Json -Depth 12
if ($json.status -eq 'done') { exit 0 }
if ($json.status -eq 'blocked') { exit 2 }
exit 0