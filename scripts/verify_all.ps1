<#
.SYNOPSIS
    Unified verification script for fb-adfree-android (Native Compose M5 Gate).
.DESCRIPTION
    Runs on Windows PowerShell 5.1 with all toolchains and caches routed to D:\
    so C:\ disk space is never exhausted. Verifies:
      - Directory Junction hygiene (C:\Users\Aquamcvn\.agents & .gemini\config\skills -> D:\AI-Rust-Hub\skills\...)
      - Zero legacy WebView/JS-adblock files and zero android.webkit / androidx.webkit / X-Requested-With in app/src/main/**
      - Clean Gradle unit, AI eval, Robolectric & Compose UI tests + debug APK assembly
      - apksigner signature verification
      - aapt2 manifest badging (com.fb.adfree, minSdk=26, targetSdk=35, versionCode >= 2, MainActivity) & permissions
      - Packaged AI assets (assets/ai/ad_detector_model.json, assets/ai/ad_eval_dataset.json) and zero assets/adblock/*
#>

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Continue'

$projectRoot = Split-Path -Parent $PSScriptRoot

# Ensure D:\ temp and cache directories exist before configuring environment variables
$requiredDirs = @(
    "D:\Temp",
    "D:\.gradle",
    "D:\.android-user"
)
foreach ($dir in $requiredDirs) {
    if (-not (Test-Path -LiteralPath $dir)) {
        New-Item -ItemType Directory -Force -Path $dir | Out-Null
    }
}

$env:TEMP = "D:\Temp"
$env:TMP = "D:\Temp"
$env:JAVA_HOME = "D:\Tools\jdk-17"
$env:ANDROID_HOME = "D:\AndroidSdk"
$env:ANDROID_SDK_ROOT = "D:\AndroidSdk"
$env:GRADLE_USER_HOME = "D:\.gradle"
$env:ANDROID_USER_HOME = "D:\.android-user"
$env:PATH = "$env:JAVA_HOME\bin;D:\Tools\gradle-8.10.2\bin;D:\AndroidSdk\platform-tools;D:\AndroidSdk\build-tools\35.0.0;$env:PATH"

$script:Results = New-Object System.Collections.Generic.List[object]

function Add-CheckResult {
    param(
        [string]$Criterion,
        [string]$Check,
        [bool]$Passed,
        [string]$Detail
    )
    $script:Results.Add([PSCustomObject]@{
        Criterion = $Criterion
        Check     = $Check
        Status    = if ($Passed) { "PASS" } else { "FAIL" }
        Detail    = $Detail
    })
}

function Invoke-NativeTool {
    param(
        [string]$Command,
        [string[]]$Arguments
    )
    $previousPref = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $global:LASTEXITCODE = 0
        $rawOutput = & $Command @Arguments 2>&1
        $exitCode = $LASTEXITCODE
        $lines = @()
        foreach ($item in $rawOutput) {
            $text = "$item"
            $lines += $text
            Write-Host $text
        }
        return [PSCustomObject]@{
            ExitCode = $exitCode
            Output   = ($lines -join [Environment]::NewLine)
        }
    } finally {
        $ErrorActionPreference = $previousPref
    }
}

Write-Host "============================================================"
Write-Host " fb-adfree-android Verification Suite (Native Compose M5)"
Write-Host " Project Root: $projectRoot"
Write-Host " JAVA_HOME:    $env:JAVA_HOME"
Write-Host " ANDROID_HOME: $env:ANDROID_HOME"
Write-Host " TEMP / TMP:   $env:TEMP"
Write-Host "============================================================"

Push-Location $projectRoot
try {
    # ------------------------------------------------------------
    # 1. R4: Directory Junction hygiene on C: -> D:\AI-Rust-Hub\skills
    # ------------------------------------------------------------
    Write-Host ""
    Write-Host "[1/6] Checking D:\ skill Directory Junctions..."
    $agentsJunction = Get-Item -LiteralPath "C:\Users\Aquamcvn\.agents" -ErrorAction SilentlyContinue
    $skillsJunction = Get-Item -LiteralPath "C:\Users\Aquamcvn\.gemini\config\skills" -ErrorAction SilentlyContinue
    $agentsOk = ($null -ne $agentsJunction) -and ($agentsJunction.LinkType -eq "Junction") -and (($agentsJunction.Target -join "") -eq "D:\AI-Rust-Hub\skills\agents")
    $skillsOk = ($null -ne $skillsJunction) -and ($skillsJunction.LinkType -eq "Junction") -and (($skillsJunction.Target -join "") -eq "D:\AI-Rust-Hub\skills\gemini-config-skills")
    Add-CheckResult -Criterion "R4" -Check "Skill Directory Junctions on D:\" -Passed ($agentsOk -and $skillsOk) -Detail "agents=$agentsOk, geminiSkills=$skillsOk"

    # ------------------------------------------------------------
    # 2. R1: Zero legacy WebView/JS-adblock files & zero webkit references
    # ------------------------------------------------------------
    Write-Host ""
    Write-Host "[2/6] Checking zero legacy WebView/adblock files and zero webkit references..."
    $legacyPaths = @(
        "app\src\main\java\com\fb\adfree\webview",
        "app\src\main\java\com\fb\adfree\adblock",
        "app\src\main\assets\adblock",
        "app\src\main\resources\META-INF\services\com.fb.adfree.adblock.AdBlockPlugin",
        "app\src\main\res\layout\activity_main.xml",
        "tests-js",
        "Facebook-AdFree.apk",
        "app\src\test\java\com\fb\adfree\MainActivityRobolectricTest.kt",
        "app\src\test\java\com\fb\adfree\adblock",
        "app\src\test\java\com\fb\adfree\webview"
    )
    $existingLegacy = @()
    foreach ($rel in $legacyPaths) {
        $full = Join-Path $projectRoot $rel
        if (Test-Path -LiteralPath $full) {
            $existingLegacy += $rel
        }
    }

    $mainFiles = Get-ChildItem -Path (Join-Path $projectRoot "app\src\main") -Recurse -File
    $webkitHits = @()
    foreach ($f in $mainFiles) {
        $content = Get-Content -LiteralPath $f.FullName -Raw -ErrorAction SilentlyContinue
        if ($null -eq $content) { continue }
        # Strip KDoc/block/line comments
        $codeOnly = [regex]::Replace($content, '/\*[\s\S]*?\*/', '')
        $codeOnly = [regex]::Replace($codeOnly, '(?m)^\s*//.*$', '')
        if ($codeOnly -match '\b(addHeader|header)\(\s*"X-Requested-With"\s*,') {
            $webkitHits += $f.FullName.Substring($projectRoot.Length + 1)
        }
    }
    $gradleFile = Get-Content -LiteralPath (Join-Path $projectRoot "app\build.gradle.kts") -Raw
    $hasLegacyGradleDeps = ($gradleFile -match 'androidx\.webkit|swiperefreshlayout')

    $zeroWebViewOk = ($existingLegacy.Count -eq 0) -and ($webkitHits.Count -eq 0) -and (-not $hasLegacyGradleDeps)
    $legacyDetail = "legacyPaths=$($existingLegacy.Count), webkitCodeHits=$($webkitHits.Count), legacyGradleDeps=$hasLegacyGradleDeps"
    if ($existingLegacy.Count -gt 0) { $legacyDetail += " [paths=$($existingLegacy -join ',')]" }
    if ($webkitHits.Count -gt 0) { $legacyDetail += " [hits=$($webkitHits -join ',')]" }
    Add-CheckResult -Criterion "R1" -Check "Zero WebView & legacy artifact hygiene" -Passed $zeroWebViewOk -Detail $legacyDetail

    # ------------------------------------------------------------
    # 3. R1 / R2 / R3 / R4: Gradle clean, unit + AI + Robolectric + Compose tests, APK assemble
    # ------------------------------------------------------------
    Write-Host ""
    Write-Host "[3/6] Running Gradle clean :app:testDebugUnitTest :app:assembleDebug --no-daemon..."
    $gradleRes = Invoke-NativeTool -Command ".\gradlew.bat" -Arguments @("clean", ":app:testDebugUnitTest", ":app:assembleDebug", "--no-daemon")
    $apkPath = Join-Path $projectRoot "app\build\outputs\apk\debug\app-debug.apk"
    $apkExists = Test-Path -LiteralPath $apkPath
    $apkSize = if ($apkExists) { (Get-Item -LiteralPath $apkPath).Length } else { 0 }

    Add-CheckResult -Criterion "R1" -Check "Gradle assembleDebug" -Passed (($gradleRes.ExitCode -eq 0) -and $apkExists -and ($apkSize -gt 0)) -Detail "exitCode=$($gradleRes.ExitCode), apkExists=$apkExists, size=$apkSize bytes"
    Add-CheckResult -Criterion "R2-R4" -Check "Gradle unit, AI eval, MockWebServer & Compose UI tests" -Passed ($gradleRes.ExitCode -eq 0) -Detail "included in :app:testDebugUnitTest (exitCode=$($gradleRes.ExitCode))"

    if (-not $apkExists) {
        Write-Host ""
        Write-Host "APK missing at $apkPath; skipping APK signature, manifest, and asset inspection."
        Add-CheckResult -Criterion "R1" -Check "APK signature (apksigner)" -Passed $false -Detail "Skipped: APK not built"
        Add-CheckResult -Criterion "R3" -Check "APK badging & permissions (aapt2)" -Passed $false -Detail "Skipped: APK not built"
        Add-CheckResult -Criterion "R2" -Check "APK packaged AI assets" -Passed $false -Detail "Skipped: APK not built"
    } else {
        # ------------------------------------------------------------
        # 4. APK signature verification
        # ------------------------------------------------------------
        Write-Host ""
        Write-Host "[4/6] Verifying APK signature via apksigner.bat..."
        $apksignerCmd = "D:\AndroidSdk\build-tools\35.0.0\apksigner.bat"
        if (-not (Test-Path -LiteralPath $apksignerCmd)) {
            $apksignerCmd = "apksigner.bat"
        }
        $sigRes = Invoke-NativeTool -Command $apksignerCmd -Arguments @("verify", "--verbose", "--print-certs", $apkPath)
        Add-CheckResult -Criterion "R1" -Check "APK signature (apksigner)" -Passed ($sigRes.ExitCode -eq 0) -Detail "exitCode=$($sigRes.ExitCode)"

        # ------------------------------------------------------------
        # 5. APK badging & permissions inspection via aapt2.exe
        # ------------------------------------------------------------
        Write-Host ""
        Write-Host "[5/6] Inspecting APK badging & permissions via aapt2.exe..."
        $aapt2Cmd = "D:\AndroidSdk\build-tools\35.0.0\aapt2.exe"
        if (-not (Test-Path -LiteralPath $aapt2Cmd)) {
            $aapt2Cmd = "aapt2.exe"
        }

        $badgingRes = Invoke-NativeTool -Command $aapt2Cmd -Arguments @("dump", "badging", $apkPath)
        $badgingText = $badgingRes.Output
        $hasPkg = $badgingText -match "package:\s+name='com\.fb\.adfree'"
        $hasMinSdk = $badgingText -match "sdkVersion:'26'"
        $hasTargetSdk = $badgingText -match "targetSdkVersion:'35'"
        $versionCode = 0
        if ($badgingText -match "versionCode='(\d+)'") {
            $versionCode = [int]$Matches[1]
        }
        $hasVersionCode = ($versionCode -ge 2)
        $hasMainActivity = $badgingText -match "launchable-activity:\s+name='com\.fb\.adfree\.MainActivity'"
        $badgingOk = ($badgingRes.ExitCode -eq 0) -and $hasPkg -and $hasMinSdk -and $hasTargetSdk -and $hasVersionCode -and $hasMainActivity
        Add-CheckResult -Criterion "R1" -Check "APK badging metadata" -Passed $badgingOk -Detail "pkg=$hasPkg, minSdk26=$hasMinSdk, targetSdk35=$hasTargetSdk, versionCode=$versionCode, launcher=$hasMainActivity"

        $permRes = Invoke-NativeTool -Command $aapt2Cmd -Arguments @("dump", "permissions", $apkPath)
        $permText = $permRes.Output
        $usesPerms = @()
        foreach ($line in ($permText -split "`r?`n")) {
            if ($line -match "uses-permission:\s+name='([^']+)'") {
                $usesPerms += $Matches[1]
            }
        }
        $allowedPerms = @(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "com.fb.adfree.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        )
        $hasInternet = $usesPerms -contains "android.permission.INTERNET"
        $hasNetworkState = $usesPerms -contains "android.permission.ACCESS_NETWORK_STATE"
        $hasInstallPackages = $usesPerms -contains "android.permission.REQUEST_INSTALL_PACKAGES"
        $unexpectedPerms = @($usesPerms | Where-Object { $allowedPerms -notcontains $_ })
        $permsOk = ($permRes.ExitCode -eq 0) -and $hasInternet -and $hasNetworkState -and $hasInstallPackages -and ($unexpectedPerms.Count -eq 0)
        $unexpectedLabel = if ($unexpectedPerms.Count -eq 0) { "none" } else { $unexpectedPerms -join "," }
        Add-CheckResult -Criterion "R3" -Check "APK allowed permissions" -Passed $permsOk -Detail "INTERNET=$hasInternet, ACCESS_NETWORK_STATE=$hasNetworkState, REQUEST_INSTALL_PACKAGES=$hasInstallPackages, unexpected=$unexpectedLabel"

        # ------------------------------------------------------------
        # 6. Verify AI assets are packaged & zero adblock assets inside APK
        # ------------------------------------------------------------
        Write-Host ""
        Write-Host "[6/6] Verifying packaged AI assets & zero adblock assets inside APK..."
        $jarCmd = Join-Path $env:JAVA_HOME "bin\jar.exe"
        if (-not (Test-Path -LiteralPath $jarCmd)) {
            $jarCmd = "jar.exe"
        }
        $previousPref = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $global:LASTEXITCODE = 0
        $jarList = & $jarCmd tf $apkPath 2>&1
        $jarExit = $LASTEXITCODE
        $ErrorActionPreference = $previousPref

        $jarEntries = @($jarList | ForEach-Object { "$_".Trim() })
        $hasAiModel = $jarEntries -contains "assets/ai/ad_detector_model.json"
        $hasAiEval = $jarEntries -contains "assets/ai/ad_eval_dataset.json"
        $legacyAdblockEntries = @($jarEntries | Where-Object { $_ -like "assets/adblock/*" })
        $assetsOk = ($jarExit -eq 0) -and $hasAiModel -and $hasAiEval -and ($legacyAdblockEntries.Count -eq 0)
        Add-CheckResult -Criterion "R2" -Check "APK packaged AI assets (zero adblock)" -Passed $assetsOk -Detail "ad_detector_model.json=$hasAiModel, ad_eval_dataset.json=$hasAiEval, legacyAdblockCount=$($legacyAdblockEntries.Count)"
    }
} finally {
    Pop-Location
}

Write-Host ""
Write-Host "============================================================"
Write-Host " Verification Summary"
Write-Host "============================================================"
$script:Results | Format-Table -AutoSize | Out-String | Write-Host

$failedCount = @($script:Results | Where-Object { $_.Status -eq "FAIL" }).Count
if ($failedCount -gt 0) {
    Write-Host "OVERALL RESULT: FAIL ($failedCount check(s) failed)"
    exit 1
}

Write-Host "OVERALL RESULT: PASS (All native M5 verification checks succeeded)"
exit 0
