#!/usr/bin/env pwsh
<#
.SYNOPSIS
  Stage explicit paths, commit, and push the current branch.

.DESCRIPTION
  Runs from repo root (resolved via .specify/). Stages only listed paths,
  commits with a single-line message, then git push. Fails if nothing staged.

.EXAMPLE
  .\commit-push.cmd -Message "docs(spec): update feature spec" specs/001-unified-service-scheduler/spec.md

.EXAMPLE
  powershell -NoProfile -ExecutionPolicy Bypass -File .\.specify\scripts\powershell\commit-push.ps1 `
    -Message "feat(booking): add overlap check" src/main/java/...
#>
[CmdletBinding(DefaultParameterSetName = 'Commit')]
param(
    [Parameter(ParameterSetName = 'Help')]
    [switch]$Help,
    [Parameter(ParameterSetName = 'Commit', Mandatory = $true)]
    [string]$Message,
    [Parameter(ParameterSetName = 'Commit', Mandatory = $true, ValueFromRemainingArguments = $true)]
    [string[]]$Paths
)

$ErrorActionPreference = 'Stop'

if ($PSCmdlet.ParameterSetName -eq 'Help') {
    Write-Host @"
commit-push - stage listed paths, commit, push

From repo root:
  .\commit-push.cmd -Message "type(scope): summary" path\to\file ...

PowerShell:
  powershell -NoProfile -ExecutionPolicy Bypass -File .\.specify\scripts\powershell\commit-push.ps1 `
    -Message "type(scope): summary" path1 path2

Help only:
  .\commit-push.cmd -Help

See .cursor/rules/commit-conventions.mdc for message format and staging rules.
"@
    exit 0
}

. "$PSScriptRoot/common.ps1"
$root = Find-SpecifyRoot (Get-Location).Path
if (-not $root) {
    Write-Error 'Could not find repository root (.specify/).'
    exit 1
}

Set-Location $root

git add -- @Paths
git diff --staged --quiet
if ($LASTEXITCODE -eq 0) {
    Write-Error 'Nothing staged to commit.'
    exit 1
}

git commit -m $Message
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

git push