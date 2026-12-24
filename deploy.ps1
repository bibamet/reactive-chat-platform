#requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^portfolio-clean-[a-z0-9][a-z0-9_-]*$')]
    [string]$ProjectName,
    [ValidateRange(0,35000)][int]$PortOffset = 0,
    [ValidateRange(30,1800)][int]$TimeoutSeconds = 300,
    [switch]$PlanOnly
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$root = $PSScriptRoot
$stage = 'preflight'
$utf8 = [Text.UTF8Encoding]::new($false)
$vaultNames = @('UNSEAL_KEY1','UNSEAL_KEY2','VAULT_TOKEN')
$envSaved = @{}
$jobs = @('vault-unseal','vault-approle-init','vault-kv-init','keycloak-db-init',
    'keycloak-init','liquibase-service','liquibase','kafka-init','minio-init','unleash-init')
$long = @('vault','pgdatabase','database','redis','zookeeper','storage-s3',
    'unleash-db','unleash','keycloak-login','kafka-chat','app','bff-keycloak-service','envoy')
$optional = @('redis-insight','kafka-ui-chat')

function Invoke-Docker([string[]]$Arguments, [string]$Description) {
    $result = @(& docker @Arguments 2>$null)
    $code = $LASTEXITCODE
    if ($code -ne 0) { throw "Docker failed: $Description (exit $code)" }
    $result
}
function Invoke-Compose([string[]]$Arguments, [string]$Description) {
    Invoke-Docker ($script:composeArgs + $Arguments) $Description
}
function Get-Config {
    $raw = @(Invoke-Compose @('config','--format','json') 'resolve Compose configuration')
    try { ($raw -join "`n") | ConvertFrom-Json -AsHashtable }
    catch { throw 'Compose returned invalid JSON.' }
}
function Read-EnvFile([string]$Path) {
    $map = [ordered]@{}
    foreach ($line in [IO.File]::ReadAllLines($Path)) {
        if ($line -match '^\s*(#.*)?$') { continue }
        if ($line -notmatch '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { throw 'Invalid environment file line.' }
        $key = $Matches[1]; $value = $Matches[2]
        if ($map.Contains($key)) { throw "Duplicate variable: $key" }
        $map[$key] = $value
    }
    return ,$map
}
function Set-ProcessEnvironment($Values) {
    foreach ($key in $Values.Keys) {
        if (-not $envSaved.ContainsKey($key)) {
            $envSaved[$key] = [Environment]::GetEnvironmentVariable($key,'Process')
        }
        $value = [string]$Values[$key]
        if ($value -eq '') { Set-Item -LiteralPath "Env:\$key" -Value '' }
        else { [Environment]::SetEnvironmentVariable($key,$value,'Process') }
    }
}
function New-PrivateDirectory([string]$Path) {
    if (Test-Path -LiteralPath $Path) { throw "State already exists: $Path" }
    New-Item -ItemType Directory -Path $Path | Out-Null
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $acl = [Security.AccessControl.DirectorySecurity]::new()
    $acl.SetOwner($identity)
    $acl.SetAccessRuleProtection($true,$false)
    $rule = [Security.AccessControl.FileSystemAccessRule]::new(
        $identity,'FullControl','ContainerInherit,ObjectInherit','None','Allow')
    $acl.AddAccessRule($rule)
    Set-Acl -LiteralPath $Path -AclObject $acl
}
function Write-NewText([string]$Path,[string]$Content) {
    $stream = [IO.File]::Open($Path,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
    try {
        $bytes = $utf8.GetBytes($Content)
        $stream.Write($bytes,0,$bytes.Length)
        $stream.Flush($true)
    } finally { $stream.Dispose() }
}
function Get-MainState {
    $ids = @(Invoke-Docker @('ps','-a','-q','--no-trunc','--filter','label=com.docker.compose.project=portfolio-prep') 'inspect working project')
    $rows = foreach ($id in $ids) {
        Invoke-Docker @('inspect','--format','{{.Id}}|{{.State.Status}}|{{.State.StartedAt}}|{{.RestartCount}}',$id) 'inspect working container'
    }
    return (($rows | Sort-Object) -join "`n")
}
function Assert-Isolation($Config) {
    if ($Config.name -cne $ProjectName) { throw 'Unexpected Compose project name.' }
    foreach ($kind in @('volumes','networks')) {
        foreach ($name in $Config[$kind].Keys) {
            $resource = $Config[$kind][$name]
            if ($resource.external -eq $true -or $resource.name -cne "${ProjectName}_$name") {
                throw "Unsafe $kind resource: $name"
            }
            if ($kind -eq 'volumes' -and ($resource.driver_opts -or ($resource.driver -and $resource.driver -ne 'local'))) {
                throw "Nonlocal or customized volume: $name"
            }
        }
    }
    foreach ($name in $Config.services.Keys) {
        $svc = $Config.services[$name]
        if ($svc.container_name -or $svc.network_mode -or $svc.privileged -eq $true -or $svc.volumes_from) {
            throw "Unsafe container configuration: $name"
        }
        foreach ($mount in @($svc.volumes)) {
            if ($null -eq $mount) { continue }
            if ($mount.type -eq 'bind') {
                if (-not (Test-Path -LiteralPath $mount.source)) { throw "Missing bind source: $name ($($mount.target))" }
                if ($mount.read_only -ne $true -and -not (
                    $mount.target -eq '/etc/kafka/log4j.properties' -and
                    (Test-Path -LiteralPath $mount.source -PathType Leaf))) {
                    throw "Writable bind mount refused: $name ($($mount.target))"
                }
            }
        }
        foreach ($port in @($svc.ports)) {
            if ($null -eq $port) { continue }
            if ($port.host_ip -ne '127.0.0.1' -or ($port.protocol -and $port.protocol -ne 'tcp')) {
                throw "Non-loopback or non-TCP published port: $name"
            }
            if ([string]$port.published -notmatch '^\d+$') { throw "Nonstatic published port: $name" }
        }
    }
}
function Assert-FreshResources($Config) {
    $existing = @(Invoke-Docker @('ps','-a','-q','--filter',"label=com.docker.compose.project=$ProjectName") 'check target containers')
    if ($existing.Count -ne 0) { throw 'Target project already has containers.' }
    $volumes = @(Invoke-Docker @('volume','ls','--format','{{.Name}}') 'check existing volumes')
    $networks = @(Invoke-Docker @('network','ls','--format','{{.Name}}') 'check existing networks')
    foreach ($v in $Config.volumes.Values) {
        if ($volumes -ccontains $v.name) { throw "Volume already exists: $($v.name)" }
    }
    foreach ($n in $Config.networks.Values) {
        if ($networks -ccontains $n.name) { throw "Network already exists: $($n.name)" }
    }
}
function Assert-Env($Config,$Values) {
    $required = @{
        'pgdatabase' = @{POSTGRES_USER='BFF_POSTGRES_USER';POSTGRES_PASSWORD='BFF_POSTGRES_PASSWORD'}
        'database' = @{POSTGRES_USER='CHAT_POSTGRES_USER';POSTGRES_PASSWORD='CHAT_POSTGRES_PASSWORD'}
        'keycloak-login' = @{KC_BOOTSTRAP_ADMIN_USERNAME='KC_BOOTSTRAP_ADMIN_USERNAME';KC_BOOTSTRAP_ADMIN_PASSWORD='KC_BOOTSTRAP_ADMIN_PASSWORD';KC_DB_PASSWORD='KEYCLOAK_DB_PASSWORD'}
        'keycloak-init' = @{KEYCLOAK_DEMO_USER_PASSWORD='KEYCLOAK_DEMO_USER_PASSWORD';KEYCLOAK_DEMO_ADMIN_PASSWORD='KEYCLOAK_DEMO_ADMIN_PASSWORD'}
        'vault-unseal' = @{UNSEAL_KEY1='UNSEAL_KEY1';UNSEAL_KEY2='UNSEAL_KEY2';VAULT_TOKEN='VAULT_TOKEN'}
        'unleash' = @{INIT_ADMIN_API_TOKENS='UNLEASH_INIT_ADMIN_API_TOKEN';INIT_BACKEND_API_TOKENS='UNLEASH_API_KEY'}
        'unleash-init' = @{UNLEASH_ADMIN_API_KEY='UNLEASH_ADMIN_API_KEY';UNLEASH_API_KEY='UNLEASH_API_KEY'}
        'app' = @{UNLEASH_API_KEY='UNLEASH_API_KEY'}
        'storage-s3' = @{MINIO_ROOT_USER='MINIO_ROOT_USER';MINIO_ROOT_PASSWORD='MINIO_ROOT_PASSWORD'}
    }
    foreach ($service in $required.Keys) {
        foreach ($key in $required[$service].Keys) {
            $expected = [string]$Values[$required[$service][$key]]
            $actual = [string]$Config.services[$service].environment[$key]
            if ($actual -cne $expected) { throw "Resolved environment mismatch: $service / $key" }
        }
    }
    foreach ($service in @('vault-kv-init','keycloak-db-init','unleash-db','minio-init')) {
        foreach ($key in $Config.services[$service].environment.Keys) {
            if ($Values.Contains($key) -and [string]$Config.services[$service].environment[$key] -cne [string]$Values[$key]) {
                throw "Resolved environment mismatch: $service / $key"
            }
        }
    }
}
function New-PortOverride($Config,[string]$Path) {
    $lines = [Collections.Generic.List[string]]::new()
    $lines.Add('services:')
    $expected = @{}
    foreach ($name in $Config.services.Keys) {
        $ports = @($Config.services[$name].ports | Where-Object { $null -ne $_ })
        if ($ports.Count -eq 0) { continue }
        $lines.Add("  ${name}:")
        $lines.Add('    ports: !override')
        $mapped = foreach ($port in $ports) {
            $hostPort = [int]$port.published + $PortOffset
            if ($hostPort -lt 1 -or $hostPort -gt 65535) { throw "Port offset out of range: $name" }
            $lines.Add(('      - "127.0.0.1:{0}:{1}"' -f $hostPort,$port.target))
            "${hostPort}:$($port.target)"
        }
        $expected[$name] = @($mapped)
        # Keep the optional host access coherent for Kafka and presigned URLs.
        if ($name -eq 'kafka-chat') {
            $hostPort = 29092 + $PortOffset
            $lines.Add('    environment:')
            $lines.Add("      KAFKA_ADVERTISED_LISTENERS: PLAINTEXT_HOST://localhost:${hostPort},PLAINTEXT://kafka-chat:9092")
        }
        if ($name -eq 'app') {
            $s3Port = 9000 + $PortOffset
            $lines.Add('    environment:')
            $lines.Add("      S3_PRESIGNER_URL: http://localhost:${s3Port}")
        }
    }
    Write-NewText $Path (($lines -join "`n") + "`n")
    return $expected
}
function Assert-Ports($Config,$Expected) {
    $seen = @{}
    foreach ($name in $Config.services.Keys) {
        $ports = @($Config.services[$name].ports | Where-Object { $null -ne $_ })
        $actual = @($ports | ForEach-Object { "$($_.published):$($_.target)" })
        if ($Expected -and (($actual | Sort-Object) -join '|') -cne (($Expected[$name] | Sort-Object) -join '|')) {
            throw "Port override not applied exactly: $name"
        }
        foreach ($port in $ports) {
            $p = [int]$port.published
            if ($seen.ContainsKey($p)) { throw "Duplicate host port: $p" }
            $seen[$p] = $true
            $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,$p)
            $listener.ExclusiveAddressUse = $true
            try { $listener.Start() }
            catch { throw "Host port unavailable: $p ($name)" }
            finally { $listener.Stop() }
            Write-Host "PORT: $name 127.0.0.1:${p} -> $($port.target)"
        }
    }
}
function Get-ServiceId([string]$Service) {
    $ids = @(Invoke-Compose @('ps','-a','-q',$Service) "find $Service")
    if ($ids.Count -ne 1) { throw "Expected one container: $Service" }
    return $ids[0]
}
function Start-ServiceContainer([string]$Service) {
    $script:stage = "start $Service"
    Write-Host "START: $Service"
    Invoke-Compose @('up','-d','--no-deps','--no-build','--wait','--wait-timeout',"$TimeoutSeconds",$Service) $stage | Out-Null
    Write-Host "READY: $Service"
}
function Run-Initializer([string]$Service) {
    $script:stage = "initialize $Service"
    Write-Host "START: $Service"
    Invoke-Compose @('up','-d','--no-deps','--no-build',$Service) $stage | Out-Null
    $id = Get-ServiceId $Service
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    do {
        $state = (Invoke-Docker @('inspect','--format','{{.State.Status}}|{{.State.ExitCode}}',$id) "inspect $Service") -split '\|'
        if ($state[0] -in @('exited','dead')) {
            if ($state[0] -ne 'exited' -or $state[1] -ne '0') { throw "$Service failed (exit $($state[1]))" }
            Write-Host "INIT_PASSED: $Service (exit 0)"
            return
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "Initializer timeout: $Service"
}
function Assert-FinalState($Config) {
    foreach ($name in $jobs) {
        $id = Get-ServiceId $name
        $state = Invoke-Docker @('inspect','--format','{{.State.Status}}|{{.State.ExitCode}}',$id) "verify $name"
        if ($state -ne 'exited|0') { throw "Initializer $name is not completed successfully." }
    }
    foreach ($name in ($long + $optional)) {
        if (-not $Config.services.Contains($name)) { continue }
        $id = Get-ServiceId $name
        $status = Invoke-Docker @('inspect','--format','{{.State.Status}}|{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}',$id) "verify $name"
        if ($status -notin @('running|healthy','running|none')) { throw "Service not ready: $name ($status)" }
        if ($name -in @('app','bff-keycloak-service','envoy','keycloak-login','unleash') -and $status -ne 'running|healthy') {
            throw "Required healthcheck not healthy: $name"
        }
    }
}

$mainBefore = $null
$mainEnvBefore = $null
$stateDir = Join-Path $root ".deployment/$ProjectName"
$envDir = Join-Path $root ".deployment/$ProjectName-env"
$preview = Join-Path $envDir '.env.preview'
$finalEnv = Join-Path $envDir '.env'
$override = Join-Path $envDir 'ports.override.yaml'
try {
    if (-not $IsWindows) { throw 'This version targets Windows PowerShell 7 with Docker Desktop.' }
    Push-Location $root
    foreach ($file in @('docker-compose.yaml','.env.example','New-DeploymentEnvironment.ps1','Initialize-DeploymentVault.ps1')) {
        if (-not (Test-Path -LiteralPath (Join-Path $root $file) -PathType Leaf)) { throw "Missing file: $file" }
    }
    Invoke-Docker @('compose','version') 'Compose version' | Write-Host
    Invoke-Docker @('info','--format','{{.ServerVersion}}') 'Docker daemon' | Out-Null
    $mainBefore = Get-MainState
    if (Test-Path -LiteralPath (Join-Path $root '.env') -PathType Leaf) {
        $mainEnvBefore = (Get-FileHash -LiteralPath (Join-Path $root '.env')).Hash
    }
    if ((Test-Path -LiteralPath $stateDir) -or (Test-Path -LiteralPath $envDir)) { throw 'Deployment state exists. Use a new project name; do not retry blindly.' }
    New-Item -ItemType Directory -Force -Path (Join-Path $root '.deployment') | Out-Null
    New-PrivateDirectory $envDir
    $stage = 'generate credentials'
    & (Join-Path $root 'New-DeploymentEnvironment.ps1') -OutputPath $preview
    $values = Read-EnvFile $preview
    if ($values.Count -ne 28) { throw 'Expected the verified 28-variable template.' }
    foreach ($key in $values.Keys) {
        if (($key -in $vaultNames) -ne [string]::IsNullOrWhiteSpace([string]$values[$key])) { throw "Unexpected value state: $key" }
    }
    if ($values.KEYCLOAK_DEMO_USER_PASSWORD -ceq $values.KEYCLOAK_DEMO_ADMIN_PASSWORD) { throw 'Demo passwords must differ.' }
    if ($values.UNLEASH_ADMIN_API_KEY -cne $values.UNLEASH_INIT_ADMIN_API_TOKEN) { throw 'Unleash admin token mismatch.' }
    Set-ProcessEnvironment $values
    $script:composeArgs = @('compose','-p',$ProjectName,'--env-file',$preview,'-f',(Join-Path $root 'docker-compose.yaml'))
    $stage = 'validate configuration and isolated resources'
    $config = Get-Config
    Assert-Isolation $config
    foreach ($name in ($long + $jobs)) { if (-not $config.services.Contains($name)) { throw "Required service not found: $name" } }
    foreach ($name in $config.services.Keys) {
        if ($name -notin ($long + $jobs + $optional) -and -not $config.services[$name].profiles) { throw "Unknown active service: $name" }
    }
    Assert-FreshResources $config
    $expected = $null
    if ($PortOffset -ne 0) {
        $expected = New-PortOverride $config $override
        $script:composeArgs += @('-f',$override)
        $config = Get-Config
        Assert-Isolation $config
    }
    Assert-Env $config $values
    Assert-Ports $config $expected
    Write-Host 'PREFLIGHT: PASSED'
    if ($PlanOnly) {
        Write-Host 'PLAN_ONLY: No containers, networks or volumes created.'
        Write-Host 'A private preview was generated. Use a different project name for the actual run.'
        return
    }
    $stage = 'build images'
    Write-Host 'BUILD: vault-kv-init, minio-init, app, bff-keycloak-service'
    Invoke-Compose @('build','vault-kv-init','minio-init','app','bff-keycloak-service') $stage | Out-Null
    Write-Host 'BUILD: PASSED'
    $stage = 'start fresh Vault'
    Invoke-Compose @('up','-d','--no-deps','--no-build','vault') $stage | Out-Null
    $stage = 'initialize fresh Vault'
    & (Join-Path $root 'Initialize-DeploymentVault.ps1') -ProjectName $ProjectName -InitializeNewVault -EnvironmentPath $preview -TimeoutSeconds 120
    $recovery = Join-Path $stateDir 'vault-init.json'
    try { $vault = Get-Content -LiteralPath $recovery -Raw | ConvertFrom-Json }
    catch { throw 'Cannot parse Vault recovery file. Preserve it.' }
    if (@($vault.unseal_keys_b64).Count -ne 2 -or -not $vault.root_token) { throw 'Invalid Vault recovery file.' }
    $values.UNSEAL_KEY1 = $vault.unseal_keys_b64[0]
    $values.UNSEAL_KEY2 = $vault.unseal_keys_b64[1]
    $values.VAULT_TOKEN = $vault.root_token
    $envLines = foreach ($key in $values.Keys) { "$key=$($values[$key])" }
    Write-NewText $finalEnv (($envLines -join "`n") + "`n")
    Remove-Variable vault,envLines
    Set-ProcessEnvironment $values
    $script:composeArgs = @('compose','-p',$ProjectName,'--env-file',$finalEnv,'-f',(Join-Path $root 'docker-compose.yaml'))
    if ($PortOffset -ne 0) { $script:composeArgs += @('-f',$override) }
    $stage = 'validate finalized credentials'
    $config = Get-Config
    Assert-Isolation $config
    Assert-Env $config $values
    Write-Host 'FINAL_ENVIRONMENT: PASSED'
    Run-Initializer 'vault-unseal'
    Run-Initializer 'vault-approle-init'
    Run-Initializer 'vault-kv-init'
    foreach ($name in @('pgdatabase','database','redis','zookeeper','storage-s3','unleash-db')) { Start-ServiceContainer $name }
    Run-Initializer 'keycloak-db-init'
    Start-ServiceContainer 'keycloak-login'
    Run-Initializer 'keycloak-init'
    Run-Initializer 'liquibase-service'
    Run-Initializer 'liquibase'
    Start-ServiceContainer 'kafka-chat'
    Run-Initializer 'kafka-init'
    Run-Initializer 'minio-init'
    Start-ServiceContainer 'unleash'
    Run-Initializer 'unleash-init'
    Start-ServiceContainer 'app'
    Start-ServiceContainer 'bff-keycloak-service'
    Start-ServiceContainer 'envoy'
    foreach ($name in $optional) { if ($config.services.Contains($name)) { Start-ServiceContainer $name } }
    $stage = 'final state verification'
    Assert-FinalState $config
    $vaultId = Get-ServiceId 'vault'
    $vaultStatusRaw = @(Invoke-Docker @('exec','-e','VAULT_ADDR=http://127.0.0.1:8200',$vaultId,'vault','status','-format=json') 'verify unsealed Vault')
    try { $vaultStatus = ($vaultStatusRaw -join "`n") | ConvertFrom-Json } catch { throw 'Invalid Vault status response.' }
    if ($vaultStatus.initialized -ne $true -or $vaultStatus.sealed -ne $false) { throw 'Vault is not initialized and unsealed.' }
    Write-Host 'VAULT_UNSEALED: PASSED'
    Invoke-Compose @('ps','-a') 'final service listing' | Write-Host
    if ($mainBefore -cne (Get-MainState)) { throw 'Working project container state changed.' }
    if ($mainEnvBefore -and (Get-FileHash -LiteralPath (Join-Path $root '.env')).Hash -cne $mainEnvBefore) { throw 'Working environment file changed.' }
    Write-Host 'MAIN_PROJECT_UNCHANGED: PASSED'
    Write-Host "ENVIRONMENT_PATH: $finalEnv"
    Write-Host "VAULT_RECOVERY_PATH: $recovery"
    if ($PortOffset -ne 0) { Write-Host "PORT_OVERRIDE_PATH: $override" }
    Write-Host 'DEPLOYMENT: PASSED'
} catch {
    # Do not print remote response bodies, Compose JSON or credential values.
    Write-Host "DEPLOYMENT_FAILED_STAGE: $stage"
    Write-Host "Preserve deployment state; no automatic cleanup or credential rotation was attempted."
    # External Docker output is captured; actual credential values are never logged.
    throw
} finally {
    foreach ($key in $envSaved.Keys) { [Environment]::SetEnvironmentVariable($key,$envSaved[$key],'Process') }
    if ($null -ne $mainBefore) {
        try { Write-Host "MAIN_CONTAINERS_UNCHANGED: $($mainBefore -ceq (Get-MainState))" } catch { Write-Host 'MAIN_CONTAINER_CHECK: UNAVAILABLE' }
    }
    if ($IsWindows) { Pop-Location -ErrorAction SilentlyContinue }
}
