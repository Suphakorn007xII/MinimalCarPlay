$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:JAVA_HOME = (Get-Item '.tools/java/jdk-*' | Select-Object -First 1).FullName
$java = "$env:JAVA_HOME/bin"
$tools = "$PSScriptRoot/.tools/bt/android-15"
$sdk = "$PSScriptRoot/.tools/sdk/android-35/android.jar"
$osm = "$PSScriptRoot/.tools/osm/classes.jar"
$out = "$PSScriptRoot/build"
$src = "$PSScriptRoot/app/src/main"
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
$apk = "$out/MinimalCarPlay-v$versionName.apk"
Run "$java/java.exe" -jar "$tools/lib/apksigner.jar" sign --ks $key --ks-pass pass:android --out $apk "$work/aligned.apk"
Run "$java/java.exe" -jar "$tools/lib/apksigner.jar" verify --verbose $apk
Write-Host $apk
