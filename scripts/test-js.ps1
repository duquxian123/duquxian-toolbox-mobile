$ErrorActionPreference = "Stop"

$projectRoot = Split-Path $PSScriptRoot -Parent
$testFile = Join-Path $projectRoot "tests\travel-expense.test.js"

& node --test $testFile
exit $LASTEXITCODE
