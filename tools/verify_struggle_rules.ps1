$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$testOutput = Join-Path $projectRoot 'build/validation/struggle-rules'
New-Item -ItemType Directory -Force -Path $testOutput | Out-Null
$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome 'bin/javac.exe'))) {
    $jdk17Dir = Get-ChildItem (Join-Path (Split-Path -Parent $projectRoot) '.tools/jdk17') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
    if ($jdk17Dir) { $javaHome = $jdk17Dir }
}
$compiler = if ($javaHome) { Join-Path $javaHome 'bin/javac.exe' } else { 'javac.exe' }
$runtime = if ($javaHome) { Join-Path $javaHome 'bin/java.exe' } else { 'java.exe' }
& $compiler -encoding UTF-8 -d $testOutput (Join-Path $projectRoot 'src/main/java/com/mfqm/morefunquicksandmod/gameplay/StruggleRules.java') (Join-Path $projectRoot 'src/test/java/com/mfqm/morefunquicksandmod/gameplay/StruggleRulesTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Struggle rules tests did not compile' }
& $runtime -cp $testOutput com.mfqm.morefunquicksandmod.gameplay.StruggleRulesTest
if ($LASTEXITCODE -ne 0) { throw 'Struggle behavior checks failed' }
