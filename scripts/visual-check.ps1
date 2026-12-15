# Runs `gradlew visualCheck`. By default on a desktop of its own that is never shown, so the
# development client does not appear on your screen or take the focus. The Gradle daemon is not used
# in that mode: a running daemon would start the client on your own desktop.
#   powershell -File scripts/visual-check.ps1
# AE2TIDY_VISUAL_VISIBLE=1 (in the environment or in a file `.env.local` in the project folder)
# runs it on your screen instead; 0 or nothing keeps it hidden; any other value stops with a message.
# If a run is stopped halfway, see scripts/visual-leftovers.ps1 and scripts/visual-clean.ps1.
$gallery = if ($args -contains '-Gallery') { '-Pgallery' } else { '-Pgallery.off' }
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$shown = $env:AE2TIDY_VISUAL_VISIBLE
$envFile = Join-Path $root '.env.local'
if ([string]::IsNullOrEmpty($shown) -and (Test-Path $envFile)) {
  foreach ($line in Get-Content $envFile) {
    if ($line -match '^\s*AE2TIDY_VISUAL_VISIBLE\s*=\s*(.*?)\s*$') { $shown = $Matches[1].Trim('"', "'") }
  }
}
$shown = "$shown".Trim()
if ($shown -notin '', '0', '1') {
  Write-Error "AE2TIDY_VISUAL_VISIBLE is ${shown}: set 1 to watch the window, 0 to hide it."; exit 2
}
$gradlew = Join-Path $root 'gradlew.bat'
if ($shown -eq '1') {
  Write-Output 'windows: on your screen (AE2TIDY_VISUAL_VISIBLE=1)'
  & $gradlew visualCheck $gallery --console=plain
  exit $LASTEXITCODE
}

Write-Output 'windows: on a hidden desktop'
$out = Join-Path ([IO.Path]::GetTempPath()) 'ae2tidy-visual-check.log'
# -Dae2tidy.hidden marks the Gradle process of this run, so that visual-leftovers.ps1 finds it.
& powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'hidden.ps1') $out $gradlew visualCheck $gallery --no-daemon --console=plain '-Dorg.gradle.jvmargs=-Xmx3G -Dae2tidy.hidden=1'
$code = $LASTEXITCODE
if (Test-Path $out) { Get-Content $out -Tail 40 }
Write-Output 'screenshots:'
Get-ChildItem (Join-Path $root 'build/visual/screenshots') -Filter *.png -ErrorAction SilentlyContinue | ForEach-Object { Write-Output "  $($_.FullName)" }
exit $code
