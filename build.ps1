param([switch]$PrivateTest)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:JAVA_HOME = (Get-Item '.tools/java/jdk-*' | Select-Object -First 1).FullName
$java = "$env:JAVA_HOME/bin"
$tools = "$PSScriptRoot/.tools/bt/android-15"
$sdk = "$PSScriptRoot/.tools/sdk/android-35/android.jar"
$osm = "$PSScriptRoot/.tools/osm/classes.jar"
$out = "$PSScriptRoot/build"
$src = "$PSScriptRoot/app/src/main"
if (Test-Path "$src/assets/gemini-test.key") { throw 'Remove the test credential from shared assets before building.' }
if ($PrivateTest) {
    $setting = [regex]::Match([IO.File]::ReadAllText("$PSScriptRoot/.env"),
        '(?m)^[ \t]*GEMINI_API_KEY[ \t]*=[ \t]*(["'']?)([A-Za-z0-9._-]{20,256})\1[ \t]*(?:#.*)?\r?$')
    if (!$setting.Success) { throw 'Expected GEMINI_API_KEY in .env' }
}
function Run($file) {
    & $file @args
    if ($LASTEXITCODE) { throw "$file exited with $LASTEXITCODE" }
}
# Use a fresh staging directory so renamed classes never leak into the APK.
$work = "$out/stage-$([Guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force "$work/gen","$work/classes" | Out-Null
$manifest = (Get-Content "$src/AndroidManifest.xml" -Raw).Replace('<manifest ', '<manifest package="th.tq.car" ')
Set-Content "$work/AndroidManifest.xml" $manifest -Encoding UTF8
Run "$tools/aapt2.exe" compile --dir "$src/res" -o "$work/app.zip"
Run "$tools/aapt2.exe" compile --dir "$PSScriptRoot/.tools/osm/res" -o "$work/map.zip"
$gradle = Get-Content "$PSScriptRoot/app/build.gradle" -Raw
$versionCode = [regex]::Match($gradle, 'versionCode\s+(\d+)').Groups[1].Value
$versionName = [regex]::Match($gradle, "versionName\s+'([^']+)'").Groups[1].Value
Run "$tools/aapt2.exe" link -o "$work/base.apk" -I $sdk -A "$src/assets" --manifest "$work/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 33 --version-code $versionCode --version-name $versionName --java "$work/gen" --extra-packages org.osmdroid.library "$work/map.zip" "$work/app.zip"
$sources = (Get-ChildItem "$src/java","$work/gen" -Recurse -Filter *.java).FullName
Run "$java/javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$sdk;$tools/core-lambda-stubs.jar" -classpath $osm -d "$work/classes" @sources
Run "$java/jar.exe" cf "$work/code.jar" -C "$work/classes" .
Run "$java/java.exe" -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $sdk --output $work "$work/code.jar" $osm
Run "$java/jar.exe" uf "$work/base.apk" -C $work classes.dex
Run "$tools/zipalign.exe" 4 "$work/base.apk" "$work/aligned.apk"
$key = "$PSScriptRoot/.tools/debug.keystore"
if (!(Test-Path $key)) {
    Run "$java/keytool.exe" -genkeypair -keystore $key -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US'
}
function SignApk($unsigned, $apk) {
    Run "$java/java.exe" -jar "$tools/lib/apksigner.jar" sign --ks $key --ks-pass pass:android --out $apk $unsigned
    Run "$java/java.exe" -jar "$tools/lib/apksigner.jar" verify --verbose $apk
    Write-Host $apk
}
SignApk "$work/aligned.apk" "$out/MinimalCarPlay-v$versionName.apk"
if ($PrivateTest) {
    # Add only the selected setting to a separate copy, never the shared Android assets.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    New-Item -ItemType Directory -Force "$out/private" | Out-Null
    $copy = "$work/test.apk"
    $aligned = "$work/test-aligned.apk"
    try {
        Copy-Item "$work/base.apk" $copy
        $archive = [IO.Compression.ZipFile]::Open($copy, 'Update')
        try {
            $stream = $archive.CreateEntry('assets/gemini-test.key').Open()
            try {
                $bytes = [Text.Encoding]::UTF8.GetBytes($setting.Groups[2].Value)
                $stream.Write($bytes, 0, $bytes.Length)
            } finally { $stream.Dispose() }
        } finally { $archive.Dispose() }
        Run "$tools/zipalign.exe" 4 $copy $aligned
        Write-Warning 'PRIVATE test APK contains a recoverable API key. Do not publish.'
        SignApk $aligned "$out/private/MinimalCarPlay-v$versionName-PRIVATE.apk"
    } finally {
        foreach ($temp in @($copy,$aligned)) {
            if (Test-Path $temp) { Remove-Item -LiteralPath $temp }
        }
    }
}
