# SPDX-License-Identifier: GPL-2.0-or-later
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][ValidatePattern('^[0-9a-fA-F]{64}$')][string]$ExpectedSha256,
    [Parameter(Mandatory)][string]$KeyDirectory,
    [Parameter(Mandatory)][string]$OutputApk,
    [Parameter(Mandatory)][int]$PreviousCode,
    [string]$JavaHome = "$env:ProgramFiles\Android\Android Studio\jbr",
    [string]$BuildTools = "$env:USERPROFILE\AppData\Local\Android\Sdk\build-tools\36.0.0",
    [string]$Python = 'python',
    [switch]$VerifyOnly
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$cert = '8ba4ae91f4eb70a2e32470a677540cb88a2cf672ee3050ad8ab604b8deeba669'
$java = Join-Path $JavaHome 'bin\java.exe'
$tool = Join-Path $BuildTools 'lib\apksigner.jar'
function Get-FlycastVersion([string]$Path) {
    $info = & "$BuildTools\aapt2.exe" dump badging $Path
    if ($LASTEXITCODE -ne 0 -or $info[0] -cnotmatch "^package: name='io\.github\.krystovirus\.flycastduo' versionCode='([0-9]+)' ") {
        throw 'Unexpected application ID or version'
    }
    $code = [int]$Matches[1]
    if ($code -le [Math]::Max(270000000,$PreviousCode) -or $code -ge 370000000) {throw 'Bad update version code'}
    if ($info -notcontains "native-code: 'arm64-v8a'") {throw 'Unexpected ABI'}
    return $code
}
function Assert-FlycastSigned([string]$Path){
    $info = & $java --enable-native-access=ALL-UNNAMED -jar $tool verify --verbose --print-certs $Path
    if ($LASTEXITCODE -ne 0 -or $info -notcontains 'Number of signers: 1' -or
        $info -notcontains "Signer #1 certificate SHA-256 digest: $cert" -or
        -not ($info -match '^Verified using v2 scheme .*: true$') -or
        -not ($info -match '^Verified using v3 scheme .*: true$')) {throw 'Bad signature'}
    & "$BuildTools\zipalign.exe" -c -P 16 4 $Path
    if($LASTEXITCODE -ne 0){throw 'Bad APK alignment'}
    Write-Output "APK v2, v3 and release certificate OK"
}
$inputPath=(Resolve-Path -LiteralPath $Apk).Path
if ((Get-FileHash -LiteralPath $inputPath).Hash -ne $ExpectedSha256){throw 'Wrong checksum'}
$code=Get-FlycastVersion $inputPath
& $Python "$PSScriptRoot\verify.py" $inputPath
if($LASTEXITCODE -ne 0){throw 'Verification failed'}
if($VerifyOnly){Assert-FlycastSigned $inputPath;return}
$dest=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputApk)
if (-not $dest.EndsWith('.apk') -or (Test-Path -LiteralPath $dest)) { throw 'Choose a new APK output path' }
$dir=(Resolve-Path -LiteralPath $KeyDirectory).Path
$temp=$dest+'.'+[guid]::NewGuid().ToString('N')+'.apk'
try {
    [IO.File]::Copy($inputPath,$temp,$false)
    if ((Get-FileHash -LiteralPath $temp).Hash -ne $ExpectedSha256) {throw 'Input changed'}
    Add-Type -AssemblyName System.Security
    $protected=[IO.File]::ReadAllBytes("$dir\duo.dpapi")
    if(Test-Path Env:\FLY_KEY){throw 'Use a clean signing environment'}
    try {
        $env:FLY_KEY=[Convert]::ToBase64String([Security.Cryptography.ProtectedData]::Unprotect(
            $protected,$null,[Security.Cryptography.DataProtectionScope]::CurrentUser))
        & $java --enable-native-access=ALL-UNNAMED -jar $tool sign --ks "$dir\duo.p12" --ks-key-alias duo --ks-pass env:FLY_KEY --key-pass env:FLY_KEY --v4-signing-enabled false $temp
        if ($LASTEXITCODE -ne 0) {throw 'Signing failed'}
    } finally {Remove-Item Env:\FLY_KEY -ErrorAction SilentlyContinue}
    Assert-FlycastSigned $temp
    if((Get-FlycastVersion $temp) -ne $code){throw 'Version changed'}
    [IO.File]::Move($temp,$dest)
    Get-FileHash -LiteralPath $dest -Algorithm SHA256
} finally {
    if(Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp }
}
