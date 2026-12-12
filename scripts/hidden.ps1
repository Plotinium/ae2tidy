# Runs a program on a desktop of its own that is never shown, so that its windows neither appear on
# screen nor take the focus. Prints the process ID, waits for the program and exits with its code. Its
# output goes to the file given, since a hidden desktop has no console.
#   powershell -File hidden.ps1 <output file> <program> <arguments...>
param([string]$Out, [string]$Program, [Parameter(ValueFromRemainingArguments = $true)][string[]]$Rest)

Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class Hidden {
  [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
  public struct STARTUPINFO {
    public int cb; public string lpReserved; public string lpDesktop; public string lpTitle;
    public int dwX, dwY, dwXSize, dwYSize, dwXCountChars, dwYCountChars, dwFillAttribute, dwFlags;
    public short wShowWindow, cbReserved2; public IntPtr lpReserved2, hStdInput, hStdOutput, hStdError;
  }
  [StructLayout(LayoutKind.Sequential)]
  public struct PROCESS_INFORMATION { public IntPtr hProcess, hThread; public int dwProcessId, dwThreadId; }
  [DllImport("user32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
  public static extern IntPtr CreateDesktop(string name, IntPtr device, IntPtr mode, int flags, uint access, IntPtr attributes);
  [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
  public static extern bool CreateProcess(string app, string command, IntPtr pa, IntPtr ta, bool inherit, int flags,
    IntPtr env, string dir, ref STARTUPINFO si, out PROCESS_INFORMATION pi);
  [DllImport("kernel32.dll")] public static extern IntPtr GetStdHandle(int which);
  [DllImport("kernel32.dll")] public static extern bool SetHandleInformation(IntPtr handle, uint mask, uint flags);
  [DllImport("kernel32.dll")] public static extern uint WaitForSingleObject(IntPtr handle, uint ms);
  [DllImport("kernel32.dll")] public static extern bool GetExitCodeProcess(IntPtr handle, out uint code);
}
'@

$desktop = 'ae2tidy-tests'
# GENERIC_ALL. The desktop stays while a process uses it and goes with the last one.
if ([Hidden]::CreateDesktop($desktop, [IntPtr]::Zero, [IntPtr]::Zero, 0, 0x10000000, [IntPtr]::Zero) -eq [IntPtr]::Zero) {
  Write-Error "CreateDesktop failed: $([Runtime.InteropServices.Marshal]::GetLastWin32Error())"; exit 2
}
# Quoted as Windows splits a command line: the program gets its arguments as given, whatever they hold.
$quote = { param($a) '"' + ($a -replace '(\\*)"', '$1$1\"' -replace '(\\+)$', '$1$1') + '"' }
$command = (@($Program) + $Rest | ForEach-Object { & $quote $_ }) -join ' '
# The program writes to the file through the one handle it inherits: this script's own console and
# pipes are made not inheritable, so they close when it ends, whatever the program leaves.
foreach ($which in -10, -11, -12) { [void][Hidden]::SetHandleInformation([Hidden]::GetStdHandle($which), 1, 0) }
$file = [IO.File]::Open($Out, 'Create', 'Write', 'ReadWrite')
$handle = $file.SafeFileHandle.DangerousGetHandle()
[void][Hidden]::SetHandleInformation($handle, 1, 1)
$si = New-Object Hidden+STARTUPINFO
$si.cb = [Runtime.InteropServices.Marshal]::SizeOf($si)
$si.lpDesktop = "WinSta0\$desktop"
$si.dwFlags = 0x100
$si.hStdOutput = $handle
$si.hStdError = $handle
$pi = New-Object Hidden+PROCESS_INFORMATION
# PowerShell passes $null to a string parameter as an empty string: NullString keeps it null.
if (-not [Hidden]::CreateProcess([NullString]::Value, $command, [IntPtr]::Zero, [IntPtr]::Zero, $true, 0x08000000, [IntPtr]::Zero, (Get-Location).ProviderPath, [ref]$si, [ref]$pi)) {
  Write-Error "CreateProcess failed: $([Runtime.InteropServices.Marshal]::GetLastWin32Error())"; exit 2
}
$file.Close()
Write-Output "pid $($pi.dwProcessId)"
[void][Hidden]::WaitForSingleObject($pi.hProcess, [uint32]::MaxValue)
[uint32]$code = 0
[void][Hidden]::GetExitCodeProcess($pi.hProcess, [ref]$code)
exit $code
