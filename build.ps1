# Windows PowerShell 5.1 or PowerShell 7, JDK 17+, Android SDK 36. No network required.
param([switch]$Test, [switch]$Release)
$ErrorActionPreference = 'Stop'

function Invoke-BuildTool($Executable) {
    & $Executable @args
    if ($LASTEXITCODE -ne 0) {
        throw "$Executable failed with exit code $LASTEXITCODE"
    }
}

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) { $sdk = "$env:LOCALAPPDATA\Android\Sdk" }
$androidJar = "$sdk\platforms\android-36\android.jar"
$tools = "$sdk\build-tools\36.0.0"
foreach ($file in $androidJar, "$tools\aapt2.exe", "$tools\lib\d8.jar", "$tools\lib\apksigner.jar") {
    if (-not (Test-Path -LiteralPath $file)) { throw "Missing $file. Check ANDROID_HOME." }
}
$java = 'java.exe'
$javac = 'javac.exe'
$keytool = 'keytool.exe'
if ($env:JAVA_HOME) {
    $java = "$env:JAVA_HOME\bin\java.exe"
    $javac = "$env:JAVA_HOME\bin\javac.exe"
    $keytool = "$env:JAVA_HOME\bin\keytool.exe"
}

Push-Location -LiteralPath $PSScriptRoot
try {
    # Isolate all generated sources and classes to avoid packaging stale files.
    $work = 'build\apk-' + [guid]::NewGuid().ToString('N')
    New-Item -ItemType Directory -Path "$work\classes", "$work\gen", "$work\dex" | Out-Null
    # javac 26 can fail while closing JARs on a read-only SDK mount.
    Copy-Item -LiteralPath $androidJar, "$tools\core-lambda-stubs.jar" -Destination $work
    $androidJar = "$work\android.jar"
    $main = 'app\src\main'
    $options = @('-encoding', 'UTF-8', '-Xlint:-options')
    if ($Test) {
        $tests = @(Get-ChildItem -Path 'tests\ru\mobilemouse\*Test.java' -File)
        if ($tests.Count -eq 0) { throw 'No tests found.' }
        New-Item -ItemType Directory -Path "$work\tests" | Out-Null
        $testSources = @($tests.FullName)
        Invoke-BuildTool $javac @options --release 8 -sourcepath "$main\java" -d "$work\tests" @testSources
        foreach ($suite in $tests) {
            Invoke-BuildTool $java -ea -cp "$work\tests" "ru.mobilemouse.$($suite.BaseName)"
        }
    }

    Invoke-BuildTool "$tools\aapt2.exe" compile --dir "$main\res" -o "$work\res.zip"
    Invoke-BuildTool "$tools\aapt2.exe" link -I $androidJar --manifest "$main\AndroidManifest.xml" `
        --java "$work\gen" -o "$work\dex\unsigned.apk" "$work\res.zip"
    $sources = @((Get-ChildItem -Path "$main\java", "$work\gen" -Recurse -Filter '*.java' -File).FullName)
    Invoke-BuildTool $javac @options -source 8 -target 8 -bootclasspath "$androidJar;$work\core-lambda-stubs.jar" `
        -d "$work\classes" @sources
    $classes = @((Get-ChildItem -Path "$work\classes" -Recurse -Filter '*.class' -File).FullName)
    Invoke-BuildTool $java -cp "$tools\lib\d8.jar" com.android.tools.r8.D8 --min-api 28 `
        --lib $androidJar --output "$work\dex" @classes

    # aapt stores input paths verbatim. Add the dex files from their directory.
    Push-Location -LiteralPath "$work\dex"
    try {
        $dex = @((Get-ChildItem -Filter 'classes*.dex' -File).Name)
        Invoke-BuildTool "$tools\aapt.exe" add unsigned.apk @dex
    } finally { Pop-Location }
    Invoke-BuildTool "$tools\zipalign.exe" 4 "$work\dex\unsigned.apk" "$work\aligned.apk"

    $signer = @('--enable-native-access=ALL-UNNAMED', '-jar', "$tools\lib\apksigner.jar")
    if ($Release) {
        $outDir = 'dist\release'
        $key = '.signing\mobile-mouse.p12'
        if (-not (Test-Path -LiteralPath $key)) { throw "Restore the original release keystore at $key." }
        $localPassword = -not $env:MOBILE_MOUSE_STORE_PASSWORD
        try {
            if ($localPassword) {
                $encrypted = Get-Content -LiteralPath '.signing\password.dpapi' -Raw
                $secure = ConvertTo-SecureString $encrypted.Trim()
                $env:MOBILE_MOUSE_STORE_PASSWORD = [System.Net.NetworkCredential]::new('', $secure).Password
            }
            Invoke-BuildTool $java @signer sign --ks $key --ks-key-alias mobile-mouse `
                --ks-pass env:MOBILE_MOUSE_STORE_PASSWORD --key-pass env:MOBILE_MOUSE_STORE_PASSWORD `
                --v4-signing-enabled false --out "$work\signed.apk" "$work\aligned.apk"
        } finally {
            if ($localPassword) { $env:MOBILE_MOUSE_STORE_PASSWORD = $null }
        }
    } else {
        $outDir = 'dist'
        $key = "$env:USERPROFILE\.android\debug.keystore"
        if ((Test-Path -LiteralPath '.signing\debug.keystore') -or -not (Test-Path -LiteralPath $key)) {
            $key = '.signing\debug.keystore'
            if (-not (Test-Path -LiteralPath $key)) {
                New-Item -ItemType Directory -Path '.signing' -Force | Out-Null
                Invoke-BuildTool $keytool -genkeypair -keystore $key -alias androiddebugkey -storepass android `
                    -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US'
            }
        }
        Invoke-BuildTool $java @signer sign --ks $key --ks-key-alias androiddebugkey --ks-pass pass:android `
            --key-pass pass:android --v4-signing-enabled false --out "$work\signed.apk" "$work\aligned.apk"
    }
    Invoke-BuildTool $java @signer verify --verbose --print-certs "$work\signed.apk"
    Invoke-BuildTool "$tools\zipalign.exe" -c 4 "$work\signed.apk"
    New-Item -ItemType Directory -Path $outDir -Force | Out-Null
    Copy-Item -LiteralPath "$work\signed.apk" -Destination "$outDir\MobileMouse.apk" -Force
    Write-Host "Built $PSScriptRoot\$outDir\MobileMouse.apk"
} finally {
    if ($work -and (Test-Path -LiteralPath $work)) {
        $resolved = (Resolve-Path -LiteralPath $work).Path
        if ($resolved -eq (Join-Path $PSScriptRoot $work)) {
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    }
    Pop-Location
}
