# The installer must not delete a user's data. Run by the release workflow on a throw-away
# computer before anything is published; the release is not made when a check fails.
#
# Up to 3.9.1 the program was installed into its data folder, %LOCALAPPDATA%\TrackHounds, and the
# installer jpackage builds removes the folder of the version it replaces with everything in it:
# every upgrade deleted the database, the backups and the past hunts. Since 3.9.2 the program has
# a folder of its own, and the installer makes older versions leave what is not theirs
# (trackhounds/src/main/jpackage/wix/keep-user-files.xml). This script tries exactly that:
#
#   1. installs an old version (3.8.0 from the releases, or the installer given),
#   2. puts files into its folder as a hunt would,
#   3. runs the new installer over it,
#   4. looks whether the files are still there, the program is in its own folder and the old
#      version is gone,
#   5. uninstalls, and looks whether the files are still there.
#
# It installs and uninstalls the program for the current user: on a computer that has TrackHounds
# installed, run it only with -Name and -OldInstaller of a trial copy.
#
#   pwsh .github/scripts/installer-check.ps1 -NewInstaller trackhounds/target/dist/TrackHounds-3.9.2.exe -NewVersion 3.9.2
param(
  [Parameter(Mandatory = $true)][string]$NewInstaller,
  [Parameter(Mandatory = $true)][string]$NewVersion,
  [string]$Name = 'TrackHounds',
  [string]$OldInstaller = '',
  [string]$OldVersion = '3.8.0',
  [string]$OldInstallerAddress = 'https://github.com/hctynch/trackhounds/releases/download/v3.8.0/TrackHounds-3.8.0.exe',
  # How the installers are run: /passive as the updater runs them (a progress bar), /qn with no window at all.
  [string]$Quiet = '/passive'
)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
# Windows knows a version by its numbers alone: 3.9.2-rc.1 is installed as 3.9.2.
$NewNumbers = ($NewVersion -split '-')[0]
$oldFolder = Join-Path $env:LOCALAPPDATA $Name
$programFolder = Join-Path $env:LOCALAPPDATA ($Name + 'Program')
$failures = New-Object System.Collections.Generic.List[string]

function Check([string]$label, [bool]$ok, [string]$detail = '') {
  if ($ok) { Write-Host "  ok    $label" }
  else { Write-Host "  FAIL  $label  $detail"; $failures.Add($label) }
}

function Get-Installed {
  foreach ($key in 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall', 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall') {
    Get-ChildItem $key -ErrorAction SilentlyContinue | ForEach-Object {
      $p = Get-ItemProperty $_.PSPath -ErrorAction SilentlyContinue
      if ($p.DisplayName -eq $Name) { [pscustomobject]@{ Code = $_.PSChildName; Version = $p.DisplayVersion; Location = $p.InstallLocation } }
    }
  }
}

function Invoke-Installer([string]$file, [string[]]$arguments) {
  $process = Start-Process -FilePath $file -ArgumentList $arguments -Wait -PassThru
  return $process.ExitCode
}

function Remove-All {
  foreach ($product in @(Get-Installed)) {
    $code = Invoke-Installer "$env:SystemRoot\System32\msiexec.exe" @('/x', $product.Code, $Quiet, '/norestart')
    Write-Host "    uninstalled $Name $($product.Version): code $code"
  }
}

function Same([string]$a, [string]$b) { return ($a.TrimEnd('\') -ieq $b.TrimEnd('\')) }

if (@(Get-Installed).Count -gt 0) {
  throw "$Name is installed on this computer already. This check installs and removes it: run it on a throw-away computer, or with a trial copy."
}

$data = [ordered]@{
  'trackhounds.db'              = 'the hunt'
  'report-style.json'           = '{}'
  'backups\a-backup.db'         = 'a backup'
  'hunts\last-years-hunt.db'    = 'a past hunt'
  'updates\install-update.log'  = 'the log of an update'
}
function Test-Data { return @($data.Keys | Where-Object { -not (Test-Path (Join-Path $oldFolder $_)) }) }

try {
  if (-not $OldInstaller) {
    $OldInstaller = Join-Path $env:TEMP "$Name-$OldVersion-old.exe"
    Write-Host "Fetching the installer of $OldVersion"
    Invoke-WebRequest -UseBasicParsing -Uri $OldInstallerAddress -OutFile $OldInstaller
  }

  Write-Host "`n$Name $OldVersion, with files in its folder, replaced by $NewVersion"
  $code = Invoke-Installer $OldInstaller @($Quiet)
  $installed = @(Get-Installed)
  Check "the installer of $OldVersion runs and puts the program into $oldFolder" (($code -eq 0) -and ($installed.Count -eq 1) -and (Same $installed[0].Location $oldFolder)) "code $code, $($installed | ConvertTo-Json -Compress)"
  # (Not "$name": PowerShell takes that for $Name, the program's name.)
  foreach ($relative in $data.Keys) {
    $file = Join-Path $oldFolder $relative
    New-Item -ItemType Directory -Force (Split-Path $file) | Out-Null
    Set-Content -Path $file -Value $data[$relative] -Encoding utf8
  }

  $code = Invoke-Installer (Resolve-Path $NewInstaller).Path @($Quiet)
  Check "the installer of $NewVersion ends with 0" ($code -eq 0) "code $code"
  $missing = @(Test-Data)
  Check 'THE FILES IN THE OLD FOLDER ARE STILL THERE' ($missing.Count -eq 0) "gone: $($missing -join ', ')"
  $installed = @(Get-Installed)
  Check "Windows has one version installed, $NewNumbers" (($installed.Count -eq 1) -and ($installed[0].Version -eq $NewNumbers)) ($installed | ConvertTo-Json -Compress)
  Check "the program is in a folder of its own, $programFolder" (($installed.Count -ge 1) -and (Same $installed[0].Location $programFolder) -and (Test-Path (Join-Path $programFolder "$Name.exe"))) ($installed | ConvertTo-Json -Compress)
  Check 'the old launcher is gone from the old folder' (-not (Test-Path (Join-Path $oldFolder "$Name.exe")))

  Write-Host "`n$Name $NewVersion uninstalled"
  Remove-All
  Check 'nothing is installed any more' (@(Get-Installed).Count -eq 0)
  Check "the program's own folder is gone" (-not (Test-Path (Join-Path $programFolder "$Name.exe")))
  $missing = @(Test-Data)
  Check 'THE FILES IN THE OLD FOLDER ARE STILL THERE AFTER THE UNINSTALL' ($missing.Count -eq 0) "gone: $($missing -join ', ')"

  Write-Host "`n$Name $NewVersion on a computer that never had it"
  Remove-Item $oldFolder -Recurse -Force -ErrorAction SilentlyContinue
  $code = Invoke-Installer (Resolve-Path $NewInstaller).Path @($Quiet)
  $installed = @(Get-Installed)
  Check 'a first installation ends with 0 and goes into the folder of its own' (($code -eq 0) -and ($installed.Count -eq 1) -and (Same $installed[0].Location $programFolder)) "code $code, $($installed | ConvertTo-Json -Compress)"
  Check 'and puts nothing into the data folder' (-not (Test-Path $oldFolder))
}
finally {
  Remove-All
  Remove-Item $oldFolder -Recurse -Force -ErrorAction SilentlyContinue
  Remove-Item $programFolder -Recurse -Force -ErrorAction SilentlyContinue
}

if ($failures.Count -gt 0) {
  Write-Host "`n$($failures.Count) failed: this installer must not be released."
  exit 1
}
Write-Host "`nThe installer keeps the user's files."
exit 0
