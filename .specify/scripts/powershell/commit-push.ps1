#!/usr/bin/env pwsh
# Stage explicit paths, commit, and push current branch.
param(
    [Parameter(Mandatory = $true)]
    [string]$Message,
    [Parameter(Mandatory = $true, ValueFromRemainingArguments = $true)]
    [string[]]$Paths
)

$ErrorActionPreference = 'Stop'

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