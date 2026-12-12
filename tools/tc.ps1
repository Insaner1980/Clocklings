$ProjectCheckCommand = "test-check"
$ProjectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot "..")).Path
$ProjectCheckEntryPoint = "C:\Dev\Android-check\tools\InvokeProjectCheck.ps1"
if (-not (Test-Path -LiteralPath $ProjectCheckEntryPoint -PathType Leaf)) {
    Write-Error "ERROR/2: Android-check entry point is missing: $ProjectCheckEntryPoint"
    exit 2
}
$verifyDeviceTests = $args -contains "-Full" -and $args -notcontains "-PlanOnly" -and $args -notcontains "-ResolveOnly"
$startedAt = [DateTime]::UtcNow
$previousIsolation = $env:ORG_GRADLE_PROJECT_clocklingsIsolatedDeviceTest
try {
    if ($verifyDeviceTests) {
        $env:ORG_GRADLE_PROJECT_clocklingsIsolatedDeviceTest = "true"
    }
    $global:LASTEXITCODE = 2
    & $ProjectCheckEntryPoint -ProjectCheckCommand $ProjectCheckCommand -Root $ProjectRoot -ProjectId "clocklings" @args
    $result = $LASTEXITCODE
}
finally {
    $env:ORG_GRADLE_PROJECT_clocklingsIsolatedDeviceTest = $previousIsolation
}

if ($result -eq 0 -and $verifyDeviceTests) {
    $resultsPath = Join-Path $ProjectRoot "app/build/outputs/androidTest-results/connected/debug"
    $reports = @(Get-ChildItem -LiteralPath $resultsPath -Filter "TEST-*.xml" -File -ErrorAction SilentlyContinue |
        Where-Object LastWriteTimeUtc -ge $startedAt)
    if ($reports.Count -eq 0) {
        Write-Error "ERROR/2: No fresh Android device test report."
        exit 2
    }
    foreach ($report in $reports) {
        $suite = ([xml](Get-Content -LiteralPath $report.FullName -Raw)).DocumentElement
        $tests = [int]$suite.GetAttribute("tests")
        $skipped = [int]$suite.GetAttribute("skipped")
        if ($tests -le $skipped -or [int]$suite.GetAttribute("errors") -gt 0 -or [int]$suite.GetAttribute("failures") -gt 0) {
            Write-Error "ERROR/1: No passing device test run in $($report.Name)."
            exit 1
        }
        Write-Host "Device tests verified from $($report.Name): $($tests - $skipped) passed, $skipped skipped."
    }
}
exit $result
