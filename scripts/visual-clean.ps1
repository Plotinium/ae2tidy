# Stops what the visual check left running (the ones scripts/visual-leftovers.ps1 lists), each with
# the processes it started. While a visual check is going on it stops nothing and says so.
#   powershell -File scripts/visual-clean.ps1
$all = Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -and $_.ProcessId -ne $PID }
$running = @($all | Where-Object { $_.CommandLine -match 'visual-check\.ps1' })
if ($running.Count) {
  Write-Output "a visual check is going on (pid $($running.ProcessId -join ', ')): nothing was stopped. Try again when it ends."
  exit 1
}
$found = @($all | Where-Object { $_.Name -match '^(java|javaw|powershell|pwsh|cmd)\.exe$' -and $_.CommandLine -match 'ae2tidy\.(visual|hidden)' })
foreach ($p in $found) { & taskkill /pid $p.ProcessId /t /f | Out-Null }
Write-Output "stopped $($found.Count) processes of the visual check"
