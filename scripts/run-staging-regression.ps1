<#
Reproducible Android QA, isolated staging emulator only.
No production API, real payments, production package, clearing app data, or device-wide OS changes.
Use after constructing synthetic staging fixtures; each test checks staging/guest scope.
Example: .\scripts\run-staging-regression.ps1 -SkipBuild
#>
[CmdletBinding()]
param(
  [string]$Adb = 'D:\Android\Sdk\platform-tools\adb.exe',
  [string]$Serial = 'emulator-5554',
  [string]$JavaHome = 'D:\Android\Studio\jbr',
  [string]$GradleHome = 'D:\Android\gradle',
  [switch]$SkipBuild,
  [switch]$MeasureMotion,
  [string[]]$Tests = @(
    'com.greensteps.mobile.FirstVisitEntryTest',
    'com.greensteps.mobile.BackupRulesDeviceTest',
    'com.greensteps.mobile.TripHubOfflineFlowTest',
    'com.greensteps.mobile.NavigationStabilitySmokeTest',
    'com.greensteps.mobile.ScreenLayoutTest',
    'com.greensteps.mobile.TripChecklistAssetsDeviceTest',
    'com.greensteps.mobile.TripExpenseSqliteDeviceTest',
    'com.greensteps.mobile.TripPdfExportDeviceTest',
    'com.greensteps.mobile.ScheduleRouteOptimizerDeviceTest#timeObjectiveLocalPreviewRequiresConfirmationAndUndoRestoresOrder',
    'com.greensteps.mobile.ScheduleRouteOptimizerDeviceTest#hardBookingAndItsApproachesCannotBeChangedByOfflinePreview',
    'com.greensteps.mobile.ScheduleRouteOptimizerDeviceTest#timeHealthPreviewAndUndoAreExplicit',
    'com.greensteps.mobile.ScheduleRouteOptimizerDeviceTest#timeHealthProtectsBookedStop',
    'com.greensteps.mobile.ScheduleRouteOptimizerDeviceTest#dragHandleDistinguishesSwipeCancelAndVerticalAndTargetsDoNotOverlap',
    'com.greensteps.mobile.TripBudgetAlertDeviceTest',
    'com.greensteps.mobile.TripAnalyticsDeviceTest',
    'com.greensteps.mobile.TripCalendarExportDeviceTest',
    'com.greensteps.mobile.TripDocumentStoreDeviceTest',
    'com.greensteps.mobile.TripDocumentsUiDeviceTest',
    'com.greensteps.mobile.TripExternalBookingsUiDeviceTest',
    'com.greensteps.mobile.FavoriteComparisonDeviceTest',
    'com.greensteps.mobile.FavoriteCollectionDeviceTest',
    'com.greensteps.mobile.SavedSearchDeviceTest',
    'com.greensteps.mobile.CompassDeviceTest',
    'com.greensteps.mobile.MapResultsListDeviceTest',
    'com.greensteps.mobile.TripWeatherUiDeviceTest',
    'com.greensteps.mobile.widget.TripWidgetDeviceTest',
    'com.greensteps.mobile.widget.TripWidgetRenderingDeviceTest#realRemoteViewsLayoutShowsAbsoluteTimesAndNoPrivateFields',
    'com.greensteps.mobile.TripWorkspaceDeviceTest',
    'com.greensteps.mobile.ui.TripToolTilesDeviceTest',
    'com.greensteps.mobile.ProviderWorkQueueDeviceTest',
    'com.greensteps.mobile.data.local.LocalItineraryCloneDeviceTest',
    'com.greensteps.mobile.ScheduleLocalCloneUiDeviceTest',
    'com.greensteps.mobile.data.local.LinkedLocalDraftOwnershipDeviceTest#firstGuestLinkClaimsOwnerAndLegacyLinkFailsClosedAcrossAccounts',
    'com.greensteps.mobile.ui.ThemePreviewAccessibilityDeviceTest',
    'com.greensteps.mobile.ui.TripExpenseCsvDeviceTest',
    'com.greensteps.mobile.ui.MainInsetsDeviceTest',
    'com.greensteps.mobile.ui.EffectQualityDeviceTest',
    'com.greensteps.mobile.ui.CardVfxDeviceTest',
    'com.greensteps.mobile.ui.RevealInterruptionDeviceTest'
  )
)
$ErrorActionPreference = 'Stop'
if($Serial -notmatch '^emulator-[0-9]+$'){throw 'Only a local Android emulator is permitted.'}
if(!(Test-Path -LiteralPath $Adb -PathType Leaf)){throw 'ADB missing.'}
function AssertResources {
  if(Get-Process -Name 'League of Legends' -ErrorAction SilentlyContinue){throw 'Game active: QA paused.'}
  $free=(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB
  if($free -lt 2.0){throw "Insufficient RAM: $free GiB available."}
}
function InvokeAdb([string[]]$ArgsList){
  $out=& $Adb -s $Serial @ArgsList 2>&1
  if($LASTEXITCODE -ne 0){throw "ADB command failed: $($ArgsList[0])"}
  return $out
}
$root=Split-Path -Parent $PSScriptRoot
Push-Location $root
$oldJava=$env:JAVA_HOME; $oldGradle=$env:GRADLE_USER_HOME; $oldTest=$env:GREENSTEPS_QA_TEST_STAGING
try {
  AssertResources
  if((InvokeAdb @('get-state') | Out-String).Trim() -ne 'device'){throw 'Emulator unavailable.'}
  if(!$SkipBuild){
    $env:JAVA_HOME=$JavaHome; $env:GRADLE_USER_HOME=$GradleHome; $env:GREENSTEPS_QA_TEST_STAGING=$null
    & .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleStaging --offline --max-workers=1 --console=plain
    if($LASTEXITCODE -ne 0){throw 'Build/unit tests failed.'}
    $env:GREENSTEPS_QA_TEST_STAGING='true'
    & .\gradlew.bat :app:assembleStagingAndroidTest --offline --max-workers=1 --console=plain
    if($LASTEXITCODE -ne 0){throw 'Staging test build failed.'}
  }
  # Refuse a configured/authenticated staging build even for offline QA. Never print keys.
  $configPath='app\build\generated\source\buildConfig\staging\com\greensteps\mobile\BuildConfig.java'
  if(!(Test-Path -LiteralPath $configPath -PathType Leaf)){throw 'Missing staging build metadata.'}
  $cfg=[IO.File]::ReadAllText((Resolve-Path $configPath))
  if($cfg -notmatch 'STAGING\s*=\s*true' -or $cfg -notmatch 'STAGING_CONFIGURED\s*=\s*false' -or $cfg -notmatch 'STAGING_ALLOW_WRITES\s*=\s*false' -or $cfg -notmatch 'API_ORIGIN\s*=\s*"https://staging-not-configured\.invalid/"'){throw 'Refuse to install configured or write-enabled staging.'}
  InvokeAdb @('install','-r','app\build\outputs\apk\staging\app-staging.apk')
  InvokeAdb @('install','-r','app\build\outputs\apk\androidTest\staging\app-staging-androidTest.apk')
  $wiki=(InvokeAdb @('shell','settings','get','global','wifi_on') | Out-String).Trim()
  $data=(InvokeAdb @('shell','settings','get','global','mobile_data') | Out-String).Trim()
  if($wiki -notin @('0','1') -or $data -notin @('0','1')){throw 'Unable to determine network state; not changing it.'}
  $logDir=Join-Path $root ('build\reports\staging-regression-'+(Get-Date -Format 'yyyyMMdd-HHmmss'))
  New-Item -ItemType Directory -Path $logDir -Force | Out-Null
  if($MeasureMotion){$Tests+=@('com.greensteps.mobile.ui.MotionPerformanceDeviceTest','com.greensteps.mobile.ui.ReducedMotionPerformanceDeviceTest')}
  $failed=@();$passed=0
  try {
    InvokeAdb @('shell','svc','wifi','disable') | Out-Null
    InvokeAdb @('shell','svc','data','disable') | Out-Null
    foreach($name in $Tests){
      AssertResources
      if($name -notmatch '^com\.greensteps\.mobile\.[A-Za-z0-9_.$#]+$'){throw 'Unexpected test class.'}
      InvokeAdb @('shell','am','force-stop','com.greensteps.mobile.staging') | Out-Null
      InvokeAdb @('shell','input','keyevent','KEYCODE_HOME') | Out-Null
      Start-Sleep -Seconds 2
      $argsList=@('shell','am','instrument','-w','-r','-e','class',$name)
      if($name -like '*RevealInterruption*'){$argsList+=@('-e','qaReveal','true')}
      if($name -like '*MainInsets*'){$argsList+=@('-e','qaMainInsets','true')}
      if($name -like '*EffectQuality*'){$argsList+=@('-e','qaEffectQuality','true')}
      if($name -like '*ThemePreviewAccessibility*'){$argsList+=@('-e','qaThemePreview','true')}
      if($name -like '*CardVfx*'){$argsList+=@('-e','qaCardVfx','true')}
      if($name -like '*MotionPerformanceDeviceTest' -and $name -notlike '*ReducedMotion*'){$argsList+=@('-e','qaPerf','true','-e','reviewTheme','FOREST')}
      if($name -like '*ReducedMotion*'){$argsList+=@('-e','qaPerfBaseline','true','-e','reviewTheme','FOREST')}
      $argsList+='com.greensteps.mobile.staging.test/androidx.test.runner.AndroidJUnitRunner'
      $result=InvokeAdb $argsList | Out-String
      $result | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $logDir ($name+'.log'))
      if($result -match 'OK \(([0-9]+) tests?\)' -and $result -notmatch 'STATUS_CODE: -[234]|FAILURES!!!|assumption failure'){
        $passed += [int]$Matches[1]; Write-Host "PASS $name"
      }else{$failed+=@($name);Write-Warning "FAILED/SKIPPED $name"}
    }
  } finally {
    try{InvokeAdb @('shell','svc','wifi',$(if($wiki -eq '1'){'enable'}else{'disable'})) | Out-Null}
    finally{InvokeAdb @('shell','svc','data',$(if($data -eq '1'){'enable'}else{'disable'})) | Out-Null}
  }
  Write-Host "Actual passed cases: $passed; failed/skipped classes: $($failed.Count); logs: $logDir"
  if($failed.Count -gt 0){throw ('Device QA did not pass: '+($failed -join ', '))}
} finally {
  $env:JAVA_HOME=$oldJava;$env:GRADLE_USER_HOME=$oldGradle;$env:GREENSTEPS_QA_TEST_STAGING=$oldTest
  Pop-Location
}

