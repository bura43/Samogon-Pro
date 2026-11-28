[CmdletBinding()]
param([switch]$InitializeLocalKey)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$names = @('SAMOGON_SIGNING_STORE', 'SAMOGON_SIGNING_STORE_PASSWORD', 'SAMOGON_SIGNING_KEY_ALIAS', 'SAMOGON_SIGNING_KEY_PASSWORD')
$configured = @($names | Where-Object { [Environment]::GetEnvironmentVariable($_, 'Process') }).Count
if ($configured -ne 0 -and $configured -ne $names.Count) {
    throw 'Set all four SAMOGON_SIGNING_* environment variables.'
}
if ($InitializeLocalKey -and $configured -eq $names.Count) {
    throw 'The release environment is already configured. Run without InitializeLocalKey to use it.'
}

try {
    if ($configured -eq 0) {
        $keyRoot = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'SamogonProSigning'
        $store = Join-Path $keyRoot 'samogon-pro.p12'
        $protectedPassword = Join-Path $keyRoot 'password.dpapi'
        $alias = 'samogon-pro'
        $keyExists = Test-Path -LiteralPath $store
        $passwordExists = Test-Path -LiteralPath $protectedPassword
        if ($keyExists -xor $passwordExists) {
            throw 'Signing files are incomplete. Restore the missing file from your backup.'
        }
        if (!$keyExists -and !$InitializeLocalKey) {
            throw 'Local signing key is missing. Run with -InitializeLocalKey or set the release environment variables.'
        }
        if (!$keyExists) {
            $random = [Security.Cryptography.RandomNumberGenerator]::Create()
            try {
                $bytes = New-Object byte[] 30
                $random.GetBytes($bytes)
                $password = [Convert]::ToBase64String($bytes)
                [Array]::Clear($bytes, 0, $bytes.Length)
            } finally {
                $random.Dispose()
            }
        } else {
            $secure = Get-Content -LiteralPath $protectedPassword -Raw | ConvertTo-SecureString
            $password = [Net.NetworkCredential]::new('', $secure).Password
        }

        $env:SAMOGON_SIGNING_STORE = $store
        $env:SAMOGON_SIGNING_STORE_PASSWORD = $password
        $env:SAMOGON_SIGNING_KEY_ALIAS = $alias
        $env:SAMOGON_SIGNING_KEY_PASSWORD = $password

        if (!$keyExists) {
            [IO.Directory]::CreateDirectory($keyRoot) | Out-Null
            $keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { (Get-Command keytool).Source }
            $secure = ConvertTo-SecureString $password -AsPlainText -Force
            [IO.File]::WriteAllText($protectedPassword, (ConvertFrom-SecureString $secure))
            & $keytool -genkeypair -keystore $store -storetype PKCS12 -alias $alias -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=Samogon PRO' -storepass:env SAMOGON_SIGNING_STORE_PASSWORD
            if ($LASTEXITCODE -ne 0) { throw 'keytool could not create the local signing key.' }
        }
    }

    Push-Location $project
    try {
        & .\gradlew.bat --no-daemon --console=plain :app:assembleRelease
        if ($LASTEXITCODE -ne 0) { throw 'Release build failed.' }
    } finally {
        Pop-Location
    }
} finally {
    if ($configured -eq 0) {
        foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $null, 'Process') }
        $password = $null
        $secure = $null
    }
}
