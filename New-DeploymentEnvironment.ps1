[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)]
    [string]$OutputPath
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$template = Join-Path $root '.env.example'
$destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputPath)
if ([IO.Path]::GetFileName($destination) -ne '.env.preview') {
    throw 'This test script only writes a file named .env.preview.'
}
if (Test-Path -LiteralPath $destination) { throw 'Output already exists. No changes made.' }
function New-RandomHex([int]$Bytes) {
    $buffer = New-Object byte[] $Bytes
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($buffer) } finally { $rng.Dispose() }
    return [BitConverter]::ToString($buffer).Replace('-', '').ToLowerInvariant()
}
$lengths = @{
    BFF_POSTGRES_PASSWORD=32; CHAT_POSTGRES_PASSWORD=32
    KC_BOOTSTRAP_ADMIN_PASSWORD=32; KEYCLOAK_DB_PASSWORD=32
    MINIO_APP_ACCESS_KEY=10; MINIO_APP_SECRET_KEY=20; MINIO_ROOT_PASSWORD=20
    UNLEASH_ADMIN_PASSWORD=32; UNLEASH_DB_PASSWORD=32
    KEYCLOAK_DEMO_USER_PASSWORD = 32; KEYCLOAK_DEMO_ADMIN_PASSWORD = 32
}
$adminToken = '*:*.' + (New-RandomHex 32)
$backendToken = 'default:development.' + (New-RandomHex 32)

$tokens = @{
    UNLEASH_ADMIN_API_KEY = $adminToken
    UNLEASH_INIT_ADMIN_API_TOKEN = $adminToken
    UNLEASH_API_KEY = $backendToken
}
$deferred = @('UNSEAL_KEY1','UNSEAL_KEY2','VAULT_TOKEN')
$fixed = @('BFF_POSTGRES_USER','BFF_R2DBC_URL','CHAT_POSTGRES_USER','CHAT_R2DBC_URL','CHAT_JDBC_URL','KC_BOOTSTRAP_ADMIN_USERNAME','KEYCLOAK_DB_NAME','KEYCLOAK_DB_USER','MINIO_ROOT_USER','UNLEASH_ADMIN_USERNAME','UNLEASH_DB_USER')
$seen = @{}
$lines = foreach ($line in [IO.File]::ReadAllLines($template)) {
    if ($line -match '^\s*(#.*)?$') { $line; continue }
    if ($line -notmatch '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { throw 'Invalid template line.' }
    $name = $Matches[1]; $value = $Matches[2]
    if ($seen.ContainsKey($name)) { throw "Duplicate variable: $name" }
    $seen[$name] = $true
    if ($lengths.ContainsKey($name)) {
        if ($value -ne '') { throw "Expected empty credential placeholder: $name" }
        "$name=$(New-RandomHex $lengths[$name])"
    } elseif ($tokens.ContainsKey($name)) {
    if ($value -ne '') {
        throw "Expected empty token placeholder: $name"
    }

    "$name=$($tokens[$name])"   
    } elseif ($name -in $deferred) {
        if ($value -ne '') { throw "Expected empty deferred placeholder: $name" }
        "$name="
    } elseif ($name -in $fixed) {
        if ([string]::IsNullOrWhiteSpace($value)) { throw "Missing configuration: $name" }
        $line
    } else { throw "Unexpected variable: $name" }
}
foreach ($name in (@($lengths.Keys) + @($tokens.Keys) + $deferred + $fixed)) {
    if (!$seen.ContainsKey($name)) { throw "Missing variable: $name" }
}
$parent = Split-Path -Parent $destination
if (!(Test-Path -LiteralPath $parent -PathType Container)) { throw 'Output directory must already exist.' }
$stream = [IO.File]::Open($destination, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
try {
    $writer = New-Object IO.StreamWriter($stream, (New-Object Text.UTF8Encoding($false)))
    try { foreach ($line in $lines) { $writer.WriteLine($line) } } finally { $writer.Dispose() }
} finally { $stream.Dispose() }
Write-Host "PREVIEW_CREATED: $destination"
Write-Host "GENERATED_CREDENTIALS: $($lengths.Count + 2)"
Write-Host "SHARED_CREDENTIAL_VARIABLES: 1"
Write-Host "TOTAL_VARIABLES: $($seen.Count)"
Write-Host "CONFIGURATION_VARIABLES: $($fixed.Count)"
Write-Host "DEFERRED_VARIABLES: $($deferred.Count)"
Write-Host 'No Docker commands executed. Existing .env untouched.'
