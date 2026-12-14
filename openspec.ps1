param([Parameter(ValueFromRemainingArguments=$true)][string[]]$CliArgs)
$env:OPENSPEC_TELEMETRY='0'
Push-Location $PSScriptRoot
try {
    npm.cmd exec --yes --package=node@22 --package=@fission-ai/openspec@2.4.1 -- openspec @CliArgs
    $code = $LASTEXITCODE
} finally { Pop-Location }
exit $code
