$ErrorActionPreference = 'Continue'
$root = $PSScriptRoot
$tc = Join-Path $root 'toolchain'
$jdk = Join-Path $tc 'jdk17'
$sdk = Join-Path $tc 'android-sdk'
$buildTools = Join-Path $sdk 'build-tools\34.0.0'
$androidJar = Join-Path $sdk 'platforms\android-34\android.jar'
$env:JAVA_HOME = $jdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $env:PATH

$versionInfo = & (Join-Path $root '..\tools\next-version.ps1') -StateFile (Join-Path $root 'version.json')
$versionName = $versionInfo.Version
$versionCode = $versionInfo.Code
Write-Host "Version $versionName ($versionCode)"

$build = Join-Path $root 'build'
if (Test-Path $build) { Remove-Item $build -Recurse -Force -ErrorAction Stop }
New-Item -ItemType Directory -Force -Path (Join-Path $build 'gen'),(Join-Path $build 'classes'),(Join-Path $build 'dex') | Out-Null

$resZip = Join-Path $build 'res.zip'
& (Join-Path $buildTools 'aapt2.exe') compile --dir (Join-Path $root 'res') -o $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

$base = Join-Path $build 'base.apk'
& (Join-Path $buildTools 'aapt2.exe') link -o $base -I $androidJar --manifest (Join-Path $root 'AndroidManifest.xml') -A (Join-Path $root 'assets') -R $resZip --auto-add-overlay --java (Join-Path $build 'gen') --min-sdk-version 23 --target-sdk-version 34 --version-code $versionCode --version-name $versionName --replace-version
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

$libs = @(Get-ChildItem (Join-Path $root 'libs') -Filter *.jar -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
$classpath = $androidJar
foreach ($lib in $libs) { $classpath = $classpath + ';' + $lib }
$sources = New-Object System.Collections.Generic.List[string]
Get-ChildItem (Join-Path $root 'src') -Recurse -Filter '*.java' | ForEach-Object { $sources.Add($_.FullName) }
Get-ChildItem (Join-Path $build 'gen') -Recurse -Filter 'R.java' | ForEach-Object { $sources.Add($_.FullName) }
& (Join-Path $jdk 'bin\javac.exe') -source 8 -target 8 -encoding UTF-8 -classpath $classpath -d (Join-Path $build 'classes') $sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

& (Join-Path $jdk 'bin\jar.exe') cf (Join-Path $build 'classes.jar') -C (Join-Path $build 'classes') .
if ($LASTEXITCODE -ne 0) { throw 'classes.jar packaging failed' }
& (Join-Path $buildTools 'd8.bat') --lib $androidJar --min-api 23 --output (Join-Path $build 'dex') (Join-Path $build 'classes.jar') $libs
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

& (Join-Path $jdk 'bin\jar.exe') --update --file $base -C (Join-Path $build 'dex') classes.dex
if ($LASTEXITCODE -ne 0) { throw 'packaging classes.dex failed' }

$aligned = Join-Path $build 'aligned.apk'
& (Join-Path $buildTools 'zipalign.exe') -f -p 4 $base $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

$ks = Join-Path $root 'powerpos.keystore'
if (-not (Test-Path $ks)) {
    & (Join-Path $jdk 'bin\keytool.exe') -genkeypair -v -keystore $ks -storepass android -keypass android -alias powerpos -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=PowerPOS Mobile, OU=PowerPOS, O=PowerPOS, L=Bangkok, C=TH'
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}

$apk = Join-Path $root ("PowerPOS-mobile-" + $versionName + ".apk")
if (Test-Path $apk) { Remove-Item $apk -Force }
& (Join-Path $buildTools 'apksigner.bat') sign --ks $ks --ks-pass pass:android --key-pass pass:android --out $apk $aligned
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }
& (Join-Path $buildTools 'apksigner.bat') verify --verbose $apk
if ($LASTEXITCODE -ne 0) { throw 'APK verification failed' }
Get-Item $apk | Select-Object Name, Length, LastWriteTime

