<#
Mock workflow tests only, no reachable API origin or real accounts.
Build default staging and stagingAndroidTest for ConnectedRead.
For ProviderWriteFixture build staging+test with GREENSTEPS_STAGING_ALLOW_WRITES=true
and unconfigured .invalid origin; then rebuild/reinstall default write-disabled staging.
#>
[CmdletBinding()]
param(
  [ValidateSet('ConnectedRead','ProviderWriteFixture')][string]$Mode='ConnectedRead',
  [string]$Adb='D:\Android\Sdk\platform-tools\adb.exe',
  [string]$Serial='emulator-5554'
)
$ErrorActionPreference='Stop'
if($Serial -notmatch '^emulator-[0-9]+$'){throw 'Only local emulator permitted.'}
$ram=(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB
if($ram -lt 2 -or (Get-Process -Name 'League of Legends' -ErrorAction SilentlyContinue)){throw 'Resource gate.'}
function InvokeAdb([string[]]$argsList){
  $out=& $Adb -s $Serial @argsList 2>&1
  if($LASTEXITCODE -ne 0){throw "ADB failed: $($argsList[0])"}
  return $out
}
$root=Split-Path -Parent $PSScriptRoot
Push-Location $root
try{
  $configPath='app\build\generated\source\buildConfig\staging\com\greensteps\mobile\BuildConfig.java'
  $cfg=[IO.File]::ReadAllText((Resolve-Path $configPath))
  $writes=if($Mode -eq 'ProviderWriteFixture'){'true'}else{'false'}
  if($cfg -notmatch 'STAGING\s*=\s*true' -or $cfg -notmatch 'STAGING_CONFIGURED\s*=\s*false' -or $cfg -notmatch ('STAGING_ALLOW_WRITES\s*=\s*'+$writes) -or $cfg -notmatch 'API_ORIGIN\s*=\s*"https://staging-not-configured\.invalid/"'){throw 'Refuse non-isolated or wrong mode build.'}
  if((InvokeAdb @('get-state') | Out-String).Trim() -ne 'device'){throw 'Emulator unavailable.'}
  InvokeAdb @('install','-r','app\build\outputs\apk\staging\app-staging.apk')
  InvokeAdb @('install','-r','app\build\outputs\apk\androidTest\staging\app-staging-androidTest.apk')
  $wifi=(InvokeAdb @('shell','settings','get','global','wifi_on') | Out-String).Trim()
  $data=(InvokeAdb @('shell','settings','get','global','mobile_data') | Out-String).Trim()
  if($wifi -notin @('0','1') -or $data -notin @('0','1')){throw 'Unknown network state.'}
  $log=Join-Path $root ('build\reports\staging-mock-'+$Mode+'-'+(Get-Date -Format 'yyyyMMdd-HHmmss'))
  New-Item -ItemType Directory -Path $log | Out-Null
  $tests=if($Mode -eq 'ProviderWriteFixture'){@('com.greensteps.mobile.ProviderDashboardDeviceTest')}else{@('com.greensteps.mobile.GuestCheckoutDeviceTest','com.greensteps.mobile.data.local.FormerGuestRecoveryDeviceTest')}
  if($Mode -eq 'ConnectedRead' -and $wifi -eq '0' -and $data -eq '0'){throw 'Connected mock requires existing emulator connection; not enabling it automatically.'}
  $passed=0
  try{
    if($Mode -eq 'ProviderWriteFixture'){
      InvokeAdb @('shell','svc','wifi','disable') | Out-Null
      InvokeAdb @('shell','svc','data','disable') | Out-Null
    }
    foreach($name in $tests){
      InvokeAdb @('shell','am','force-stop','com.greensteps.mobile.staging') | Out-Null
      $result=InvokeAdb @('shell','am','instrument','-w','-r','-e','class',$name,'com.greensteps.mobile.staging.test/androidx.test.runner.AndroidJUnitRunner') | Out-String
      $result | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $log ($name+'.log'))
      if($result -match 'OK \(([0-9]+) tests?\)' -and $result -notmatch 'STATUS_CODE: -[234]|FAILURES!!!|assumption failure'){$passed+=[int]$Matches[1];Write-Host "PASS $name"}else{throw "Mock failed/skipped: $name; $log"}
    }
  }finally{
    if($Mode -eq 'ProviderWriteFixture'){
      try{InvokeAdb @('shell','svc','wifi',$(if($wifi -eq '1'){'enable'}else{'disable'})) | Out-Null}
      finally{InvokeAdb @('shell','svc','data',$(if($data -eq '1'){'enable'}else{'disable'})) | Out-Null}
    }
  }
  Write-Host "Actual passed $passed; $log"
}finally{Pop-Location}
