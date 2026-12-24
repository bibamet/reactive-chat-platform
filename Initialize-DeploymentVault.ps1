[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)]
    [ValidatePattern('^[a-z0-9][a-z0-9_-]*$')]
    [string]$ProjectName,
    [switch]$InitializeNewVault,
    [string]$EnvironmentPath,
    [ValidateRange(5,300)][int]$TimeoutSeconds = 30
)
$ErrorActionPreference = 'Stop'
$utf8 = New-Object System.Text.UTF8Encoding($false)
$root = $PSScriptRoot
function Get-VaultStatus {
    param([string]$ContainerId)
    $raw = & docker exec -e VAULT_ADDR=http://127.0.0.1:8200 $ContainerId vault status -format=json 2>$null
    $code = $LASTEXITCODE
    if ($code -notin @(0,2)) { return $null }
    try { $status = ($raw -join "`n") | ConvertFrom-Json } catch { return $null }
    if ($status.initialized -isnot [bool] -or $status.sealed -isnot [bool]) { return $null }
    return $status
}
$ids = @(& docker ps --no-trunc --filter "label=com.docker.compose.project=$ProjectName" --filter 'label=com.docker.compose.service=vault' --format '{{.ID}}')
if ($LASTEXITCODE -ne 0 -or $ids.Count -ne 1) { throw 'Expected exactly one running Vault container in the specified project.' }
$id = $ids[0]
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
do {
    $status = Get-VaultStatus $id
    if ($null -ne $status) { break }
    Start-Sleep -Seconds 2
} while ((Get-Date) -lt $deadline)
if ($null -eq $status) { throw 'Vault status unavailable.' }
Write-Host "PROJECT: $ProjectName"
Write-Host "INITIALIZED: $($status.initialized)"
Write-Host "SEALED: $($status.sealed)"
Write-Host "STORAGE: $($status.storage_type)"
if (-not $InitializeNewVault) {
    Write-Host 'READ_ONLY: true'
    return
}
if ($status.initialized) { throw 'Vault is already initialized. No changes made.' }
if ($ProjectName -notmatch '^portfolio-clean-[a-z0-9_-]+$') { throw 'Initialization is restricted to explicitly named portfolio-clean-* projects.' }
if ([string]::IsNullOrWhiteSpace($EnvironmentPath)) { throw 'Specify the isolated environment file.' }
$envFile = (Resolve-Path -LiteralPath $EnvironmentPath).Path
if ($envFile -eq (Join-Path $root '.env')) { throw 'The working .env is not permitted.' }
foreach ($key in @('UNSEAL_KEY1','UNSEAL_KEY2','VAULT_TOKEN')) {
    $lines = @(Get-Content -LiteralPath $envFile | Where-Object { $_ -match ('^\s*' + $key + '\s*=') })
    if ($lines.Count -ne 1 -or $lines[0] -notmatch ('^\s*' + $key + '\s*=\s*$')) { throw "Expected one empty $key entry." }
    if ([Environment]::GetEnvironmentVariable($key,'Process')) { throw "Conflicting process environment variable: $key" }
}
$inspectRaw = & docker inspect $id
if ($LASTEXITCODE -ne 0) { throw 'Container inspection failed.' }
$inspect = @((($inspectRaw -join "`n") | ConvertFrom-Json))[0]
$mount = @($inspect.Mounts | Where-Object { $_.Destination -eq '/vault/file' })
if ($mount.Count -ne 1 -or $mount[0].Type -ne 'volume' -or $mount[0].Name -ne "${ProjectName}_vault_data") { throw 'Unexpected Vault storage mount.' }
$owner = & docker volume inspect --format '{{index .Labels "com.docker.compose.project"}}' $mount[0].Name
if ($LASTEXITCODE -ne 0 -or $owner -ne $ProjectName) { throw 'Vault volume ownership mismatch.' }
$stateDir = Join-Path (Join-Path $root '.deployment') $ProjectName
if (Test-Path -LiteralPath $stateDir) { throw 'Deployment state already exists; inspect it before retrying.' }
New-Item -ItemType Directory -Path $stateDir | Out-Null
# Restrict inherited access before writing any credentials.
$identity = [System.Security.Principal.WindowsIdentity]::GetCurrent().User
$acl = New-Object System.Security.AccessControl.DirectorySecurity
$acl.SetOwner($identity)
$acl.SetAccessRuleProtection($true,$false)
$rule = New-Object System.Security.AccessControl.FileSystemAccessRule($identity,'FullControl','ContainerInherit,ObjectInherit','None','Allow')
$acl.AddAccessRule($rule)
Set-Acl -LiteralPath $stateDir -AclObject $acl
$recovery = Join-Path $stateDir 'vault-init.json'
$errorFile = Join-Path $stateDir 'vault-init.stderr.log'

if (
    (Test-Path -LiteralPath $recovery) -or
    (Test-Path -LiteralPath $errorFile)
) {
    throw 'Initialization output already exists.'
}

$status = Get-VaultStatus $id

if ($null -eq $status -or $status.initialized) {
    throw 'Vault state changed; initialization refused.'
}

$arguments = @(
    'exec'
    '-e'
    'VAULT_ADDR=http://127.0.0.1:8200'
    $id
    'vault'
    'operator'
    'init'
    '-key-shares=2'
    '-key-threshold=2'
    '-format=json'
)

$process = Start-Process `
    -FilePath (Get-Command docker.exe).Source `
    -ArgumentList $arguments `
    -RedirectStandardOutput $recovery `
    -RedirectStandardError $errorFile `
    -NoNewWindow `
    -Wait `
    -PassThru

if ($process.ExitCode -ne 0) {
    throw 'Initialization failed. Preserve state files; do not retry automatically.'
}

$result = Get-Content -LiteralPath $recovery -Raw | ConvertFrom-Json

if (
    @($result.unseal_keys_b64).Count -ne 2 -or
    [string]::IsNullOrWhiteSpace($result.unseal_keys_b64[0]) -or
    [string]::IsNullOrWhiteSpace($result.unseal_keys_b64[1]) -or
    [string]::IsNullOrWhiteSpace($result.root_token) -or
    $result.unseal_threshold -ne 2
) {
    throw 'Invalid initialization response. Preserve recovery file.'
}

Remove-Variable result

Write-Host 'VAULT_INITIALIZED: true'
Write-Host "RECOVERY_FILE: $recovery"
Write-Host 'Environment file unchanged. Unseal and bootstrap not executed.'
