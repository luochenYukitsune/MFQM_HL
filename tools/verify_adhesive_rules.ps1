$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$testOutput = Join-Path $projectRoot 'build/validation/adhesive-rules'
New-Item -ItemType Directory -Force -Path $testOutput | Out-Null
$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome 'bin/javac.exe'))) {
    $jdk17Dir = Get-ChildItem (Join-Path (Split-Path -Parent $projectRoot) '.tools/jdk17') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
    if ($jdk17Dir) { $javaHome = $jdk17Dir }
}
$compiler = if ($javaHome) { Join-Path $javaHome 'bin/javac.exe' } else { 'javac.exe' }
$runtime = if ($javaHome) { Join-Path $javaHome 'bin/java.exe' } else { 'java.exe' }
& $compiler -encoding UTF-8 -d $testOutput (Join-Path $projectRoot 'src/main/java/com/mfqm/morefunquicksandmod/gameplay/AdhesiveRules.java') (Join-Path $projectRoot 'src/test/java/com/mfqm/morefunquicksandmod/gameplay/AdhesiveRulesTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Adhesive rule tests did not compile' }
& $runtime -cp $testOutput com.mfqm.morefunquicksandmod.gameplay.AdhesiveRulesTest
if ($LASTEXITCODE -ne 0) { throw 'Adhesive behavior checks failed' }
