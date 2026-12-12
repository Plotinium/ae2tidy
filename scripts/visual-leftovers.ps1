# Lists what the visual check left running, also on its hidden desktop: processes whose command line
# carries -Dae2tidy.visual (the development client) or -Dae2tidy.hidden (the Gradle process
# of a hidden run). Only the visual check starts those. It changes nothing.
#   powershell -File scripts/visual-leftovers.ps1
# To stop them: powershell -File scripts/visual-clean.ps1
$all = Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -and $_.ProcessId -ne $PID }
$running = @($all | Where-Object { $_.CommandLine -match 'visual-check\.ps1' })
$found = @($all | Where-Object { $_.Name -match '^(java|javaw|powershell|pwsh|cmd)\.exe$' -and $_.CommandLine -match 'ae2tidy\.(visual|hidden)' })
if ($running.Count) {
  Write-Output "a visual check is going on (pid $($running.ProcessId -join ', ')): nothing is left over while it runs. Try again when it ends."
  exit 0
}
if ($found.Count) {
  Write-Output "$($found.Count) processes of the visual check still running:"
  $found | ForEach-Object { Write-Output ("  {0}  {1}  started {2:yyyy-MM-dd HH:mm}" -f $_.ProcessId, $_.Name, $_.CreationDate) }
  Write-Output 'To stop them: powershell -File scripts/visual-clean.ps1'
} else {
  Write-Output 'no process of the visual check is running'
}
