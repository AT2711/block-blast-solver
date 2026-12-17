$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$jdk = Split-Path (Get-Command keytool.exe).Source
$out = Join-Path $PSScriptRoot 'build/tests'
New-Item -ItemType Directory -Force $out | Out-Null
$tests = Get-ChildItem tests/*Test.java
& "$jdk/javac.exe" -encoding UTF-8 --release 8 -d $out Solver.java Vision.java StableBoard.java $tests.FullName
if ($LASTEXITCODE) { throw 'Compilation failed' }
foreach ($test in $tests) {
    & "$jdk/java.exe" -ea -Xmx256m -cp $out "vn.blockiq.assist.$($test.BaseName)"
    if ($LASTEXITCODE) { throw $test.Name }
}
