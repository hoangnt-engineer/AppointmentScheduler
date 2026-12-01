#!/usr/bin/env pwsh
# Delegates to Spec Kit quality-loop script (repo root convenience).
& "$PSScriptRoot\.specify\scripts\powershell\quality-loop.ps1" @args
exit $LASTEXITCODE