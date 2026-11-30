$dir = $PSScriptRoot
$raw = Get-Content (Join-Path $dir '_task-board-data.json') -Raw | ConvertFrom-Json
$ordered = @{
  phases = $raw.phases
  tasks = $raw.tasks
}
$json = ($ordered | ConvertTo-Json -Depth 8 -Compress:$false)
# PowerShell emits "null" for null story - fine for JSON.parse
$htmlPath = Join-Path $dir 'tasks-board.html'
$html = Get-Content $htmlPath -Raw
$pattern = '(?s)(<script id="task-data" type="application/json">).*?(</script>)'
$replacement = "`${1}`n$json`n  `${2}"
$html = [regex]::Replace($html, $pattern, $replacement)
$html = $html -replace 'stale board.*?</strong>', 'T001&ndash;T098</strong>'
$html = $html -replace 'canonical list is T001&ndash;T075 incl\. US6/US7 P4; regenerate JSON from tasks\.md\)\.', 'T001&ndash;T098; regen via T085 / _gen_board.ps1).'
$storyBlock = @'
      <option value="US1">US1</option>
      <option value="US2">US2</option>
      <option value="US3">US3</option>
      <option value="US6">US6</option>
      <option value="US7">US7</option>
      <option value="US4">US4</option>
      <option value="US5">US5</option>
'@
$html = [regex]::Replace($html, '(?s)<option value="US1">US1</option>.*?</select>', ($storyBlock + "`n    </select>"))
$html = $html -replace "appointment-scheduler-001-task-status-v1", "appointment-scheduler-001-task-status-v2"
Set-Content $htmlPath $html -Encoding utf8 -NoNewline
Write-Host 'Patched tasks-board.html'