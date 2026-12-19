$ErrorActionPreference='Stop'
$vault=Join-Path $env:LOCALAPPDATA 'ZVLink-signing'
New-Item -ItemType Directory -Path $vault -Force | Out-Null
$env:ZV_STORE=Join-Path $vault 'personal.p12'
$secret=Join-Path $vault 'password.dpapi'
if(!(Test-Path $secret)){
    if(Test-Path $env:ZV_STORE){throw 'Existing key without password file'}
    $bytes=New-Object byte[] 36
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content $secret
}
$credential=New-Object System.Net.NetworkCredential('local',((Get-Content $secret -Raw).Trim() | ConvertTo-SecureString))
$env:ZV_PASS=$credential.Password
try{
    if(!(Test-Path $env:ZV_STORE)){
        & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -alias zvlink -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=ZV Link Personal' -storetype PKCS12 -keystore $env:ZV_STORE -storepass:env ZV_PASS
        if($LASTEXITCODE -ne 0){throw 'Key generation failed'}
    }
    & "$PSScriptRoot\gradlew.bat" -p $PSScriptRoot assembleRelease --console=plain
    if($LASTEXITCODE -ne 0){throw 'Build failed'}
} finally {Remove-Item Env:ZV_PASS}

