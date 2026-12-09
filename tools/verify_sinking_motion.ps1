$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$testOutput = Join-Path $projectRoot 'run/1.20.1/validation/motion-tests'
New-Item -ItemType Directory -Force -Path $testOutput | Out-Null
$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome 'bin/javac.exe'))) {
    $jdk17Dir = Get-ChildItem (Join-Path (Split-Path -Parent $projectRoot) '.tools/jdk17') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
    if ($jdk17Dir) { $javaHome = $jdk17Dir }
}
$compiler = if ($javaHome) { Join-Path $javaHome 'bin/javac.exe' } else { 'javac.exe' }
$runtime = if ($javaHome) { Join-Path $javaHome 'bin/java.exe' } else { 'java.exe' }
& $compiler -encoding UTF-8 -d $testOutput (Join-Path $projectRoot 'src/main/java/com/mfqm/morefunquicksandmod/CompatMath.java') (Join-Path $projectRoot 'src/main/java/com/mfqm/morefunquicksandmod/gameplay/SinkingMotion.java') (Join-Path $projectRoot 'src/main/java/com/mfqm/morefunquicksandmod/gameplay/LegacyResistance.java') (Join-Path $projectRoot 'src/test/java/com/mfqm/morefunquicksandmod/gameplay/SinkingMotionTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Motion tests did not compile' }
& $runtime -cp $testOutput com.mfqm.morefunquicksandmod.gameplay.SinkingMotionTest
if ($LASTEXITCODE -ne 0) { throw 'Motion behavior checks failed' }
