param(
    [Parameter(Mandatory=$true)][string]$ApkPath,
    [Parameter(Mandatory=$true)][string]$AaptPath,
    [Parameter(Mandatory=$true)][string]$OutputPath
)
$ErrorActionPreference='Stop'
$apk=(Resolve-Path -LiteralPath $ApkPath).Path
$badging=& $AaptPath dump badging $apk
if($LASTEXITCODE -ne 0){throw 'No se pudo leer la APK'}
$packageLine=$badging | Where-Object { $_ -like 'package:*' } | Select-Object -First 1
$identity=[regex]::Match($packageLine,"name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'")
if(-not $identity.Success -or $identity.Groups[1].Value -ne 'com.example.zeroedition'){throw 'La APK no pertenece a Zero Edition'}
$manifest=[ordered]@{
    packageName=$identity.Groups[1].Value
    versionCode=[long]$identity.Groups[2].Value
    versionName=$identity.Groups[3].Value
    assetName='ZeroEdition.apk'
    sha256=(Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
}
[IO.File]::WriteAllText([IO.Path]::GetFullPath($OutputPath),($manifest | ConvertTo-Json)+"`n",[Text.UTF8Encoding]::new($false))
Write-Output "Manifiesto creado para Zero Edition $($manifest.versionName) (versionCode $($manifest.versionCode))"
