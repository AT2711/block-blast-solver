$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$sdk = Split-Path (Split-Path (Get-Command adb.exe).Source)
$build = Join-Path $sdk 'build-tools\36.0.0'
$android = Join-Path $sdk 'platforms\android-35\android.jar'
$jdk = Split-Path (Get-Command keytool.exe).Source
$env:JAVA_HOME = Split-Path $jdk
$dir = Join-Path $PSScriptRoot 'build\mobile'
New-Item -ItemType Directory -Force "$dir\classes" | Out-Null
function Invoke-AndroidBuild($program, [string[]]$options) {
    & $program @options
    if ($LASTEXITCODE -ne 0) {throw "Build failed: $program"}
}
Invoke-AndroidBuild "$jdk\javac.exe" (@('-encoding','UTF-8','--release','8','-classpath',$android,'-d',"$dir\classes") + (Get-ChildItem *.java).FullName)
Invoke-AndroidBuild "$jdk\jar.exe" @('cf',"$dir\app.jar",'-C',"$dir\classes",'.')
Invoke-AndroidBuild "$build\d8.bat" @('--min-api','29','--lib',$android,'--output',$dir,"$dir\app.jar")
Invoke-AndroidBuild "$build\aapt.exe" @('package','-f','-S','res','-A','assets','-M','AndroidManifest.xml','-I',$android,'-F',"$dir\unsigned.apk")
Set-Location $dir
Invoke-AndroidBuild "$build\aapt.exe" @('add','unsigned.apk','classes.dex')
Invoke-AndroidBuild "$build\zipalign.exe" @('-f','4','unsigned.apk','aligned.apk')
if (!(Test-Path ../../local.p12)) {
    Invoke-AndroidBuild "$jdk\keytool.exe" @('-genkeypair','-keystore','../../local.p12','-storepass','android','-alias','local','-dname','CN=BlockIQ Local','-keyalg','RSA','-keysize','2048','-validity','9000')
}
Invoke-AndroidBuild "$build\apksigner.bat" @('sign','--ks','../../local.p12','--ks-pass','pass:android','--out','../../BlockIQ.apk','aligned.apk')
Invoke-AndroidBuild "$build\apksigner.bat" @('verify','--verbose','../../BlockIQ.apk')
