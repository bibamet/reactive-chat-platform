#requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^portfolio-clean-[a-z0-9][a-z0-9_-]*$')]
    [string]$ProjectName,
    [ValidateRange(30,1800)][int]$TimeoutSeconds = 300
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$root = $PSScriptRoot
$stage = 'preflight'
$jobs = @('vault-unseal','vault-approle-init','vault-kv-init','keycloak-db-init',
    'keycloak-init','liquibase-service','liquibase','kafka-init','minio-init','unleash-init')
$long = @('vault','pgdatabase','database','redis','zookeeper','storage-s3',
    'unleash-db','keycloak-login','kafka-chat','unleash','app','bff-keycloak-service','envoy')
$optional = @('redis-insight','kafka-ui-chat')
$ids = @{}
$envSaved = @{}
$mainBefore = $null

function Invoke-Docker([string[]]$Arguments, [string]$Description) {
    $result = @(& docker @Arguments 2>$null)
    if ($LASTEXITCODE -ne 0) { throw "Docker failed: $Description (exit $LASTEXITCODE)" }
    $result
}
function Get-ProjectIds([string]$Name) {
    Invoke-Docker @('ps','-a','-q','--no-trunc','--filter',"label=com.docker.compose.project=$Name") "list containers: $Name"
}
function Get-MainState {
    $rows = foreach ($id in @(Get-ProjectIds 'portfolio-prep')) {
        Invoke-Docker @('inspect','--format','{{.Id}}|{{.State.Status}}|{{.State.StartedAt}}|{{.RestartCount}}',$id) 'inspect working project'
    }
    ($rows | Sort-Object) -join "`n"
}
function Get-State([string]$Service) {
    $row = Invoke-Docker @('inspect','--format','{{.State.Status}}|{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}|{{.State.ExitCode}}|{{.State.StartedAt}}',$ids[$Service]) "inspect $Service"
    $parts = $row -split '\|'
    if ($parts.Count -ne 4) { throw "Invalid state: $Service" }
    [pscustomobject]@{ Status=$parts[0]; Health=$parts[1]; ExitCode=$parts[2]; StartedAt=$parts[3] }
}
function Assert-Ready([string]$Service) {
    $state = Get-State $Service
    if ($Service -in $jobs) {
        if ($state.Status -ne 'exited' -or $state.ExitCode -ne '0') { throw "Initializer failed: $Service" }
    } else {
        if ($state.Status -ne 'running' -or $state.Health -notin @('healthy','none')) {
            throw "Not ready: $Service ($($state.Status)/$($state.Health))"
        }
        if ($Service -in @('app','bff-keycloak-service','envoy','keycloak-login','unleash') -and $state.Health -ne 'healthy') {
            throw "Required healthcheck missing: $Service"
        }
    }
}
function Start-Existing([string]$Service) {
    $script:stage = "start $Service"
    $before = Get-State $Service
    if ($before.Status -ne 'exited') { throw "Expected stopped container: $Service" }
    Write-Host "START: $Service"
    Invoke-Docker @('start',$ids[$Service]) "start $Service" | Out-Null
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    do {
        $state = Get-State $Service
        if ($state.StartedAt -cne $before.StartedAt) {
            if ($Service -in $jobs) {
                if ($state.Status -in @('exited','dead')) {
                    if ($state.Status -ne 'exited' -or $state.ExitCode -ne '0') {
                        throw "Initializer failed: $Service (exit $($state.ExitCode))"
                    }
                    Write-Host "INIT_PASSED: $Service (exit 0)"
                    return
                }
            } else {
                if ($state.Status -eq 'running' -and $state.Health -in @('healthy','none')) {
                    Assert-Ready $Service
                    Write-Host "READY: $Service"
                    return
                }
                if ($state.Status -in @('exited','dead')) {
                    throw "Service stopped: $Service (exit $($state.ExitCode))"
                }
            }
        }
        Start-Sleep -Seconds 2
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Timeout: $Service"
}
function Get-ResourceSnapshot {
    $rows = foreach ($kind in @('volume','network')) {
        $resources = if ($kind -eq 'volume') { $config.volumes } else { $config.networks }
        foreach ($key in $resources.Keys) {
            $name = $resources[$key].name
            $format = if ($kind -eq 'volume') {
                '{{index .Labels "com.docker.compose.project"}}|{{.Name}}|{{.CreatedAt}}'
            } else {
                '{{index .Labels "com.docker.compose.project"}}|{{.Id}}'
            }
            $row = Invoke-Docker @($kind,'inspect','--format',$format,$name) "inspect $kind $key"
            if (($row -split '\|')[0] -cne $ProjectName) { throw "Resource belongs to another project: $kind $key" }
            "$kind|$key|$row"
        }
    }
    ($rows | Sort-Object) -join "`n"
}
function Get-MountSnapshot {
    $rows = foreach ($service in $ids.Keys) {
        $raw = Invoke-Docker @('inspect','--format','{{json .Mounts}}',$ids[$service]) "inspect mounts: $service"
        $mounts = @($raw | ConvertFrom-Json)
        $orderedMounts = @($mounts | Sort-Object Destination)
        "$service|$(ConvertTo-Json -InputObject $orderedMounts -Depth 10 -Compress)"
        foreach ($mount in $mounts) {
            if ($mount.Type -eq 'volume') {
                # Require project ownership for every declared named volume.
                # Anonymous image volumes have no Compose owner; their identity is still checked.
                $owner = Invoke-Docker @('volume','inspect','--format','{{if .Labels}}{{index .Labels "com.docker.compose.project"}}{{end}}',$mount.Name) "inspect mount owner: $service"
                if ($owner -and $owner -ne '<no value>' -and $owner -cne $ProjectName) { throw "Foreign volume attached: $service" }
                if ($mount.Name -notin @($config.volumes.Values | ForEach-Object { $_.name }) -and $mount.Name -notmatch '^[0-9a-f]{64}$') {
                    throw "Unexpected named volume: $service"
                }
            } elseif ($mount.Type -eq 'bind' -and $mount.RW -and $mount.Destination -ne '/etc/kafka/log4j.properties') {
                throw "Unexpected writable bind mount: $service"
            }
        }
    }
    ($rows | Sort-Object) -join "`n"
}
function Get-VaultVersions {
    $raw = @(Invoke-Docker @('exec','-e','VAULT_ADDR=http://127.0.0.1:8200',$ids['vault'],'vault','status','-format=json') 'verify Vault')
    $status = ($raw -join "`n") | ConvertFrom-Json
    if ($status.initialized -ne $true -or $status.sealed -ne $false) { throw 'Vault not initialized and unsealed.' }
    $binding = @(Invoke-Docker @('port',$ids['vault'],'8200/tcp') 'find Vault port')
    if ($binding.Count -ne 1 -or $binding[0] -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Vault must be published to one loopback port.' }
    $base = "http://127.0.0.1:$($Matches[1])"
    $rows = foreach ($path in @('bff/db','ws-chat/db','ws-chat/s3')) {
        try {
            $metadata = Invoke-RestMethod -Uri "$base/v1/kv/metadata/$path" -Headers @{'X-Vault-Token'=$values.VAULT_TOKEN} -NoProxy -MaximumRedirection 0 -TimeoutSec 15
        } catch { throw "Vault KV metadata unavailable: $path" }
        if ([int]$metadata.data.current_version -lt 1) { throw "Vault KV version missing: $path" }
        "$path|$($metadata.data.current_version)|$($metadata.data.created_time)"
    }
    $rows -join "`n"
}

try {
    if (-not $IsWindows) { throw 'Run from PowerShell 7 on the Windows deployment host.' }
    $envPath = Join-Path $root ".deployment/$ProjectName-env/.env"
    $override = Join-Path $root ".deployment/$ProjectName-env/ports.override.yaml"
    $recovery = Join-Path $root ".deployment/$ProjectName/vault-init.json"
    $compose = Join-Path $root 'docker-compose.yaml'
    foreach ($path in @($envPath,$recovery,$compose)) {
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing required file: $path" }
    }
    $envHash = (Get-FileHash -LiteralPath $envPath).Hash
    $recoveryHash = (Get-FileHash -LiteralPath $recovery).Hash
    $mainEnv = Join-Path $root '.env'
    $mainEnvHash = if (Test-Path -LiteralPath $mainEnv -PathType Leaf) { (Get-FileHash -LiteralPath $mainEnv).Hash } else { $null }
    $values = @{}
    foreach ($line in [IO.File]::ReadAllLines($envPath)) {
        if ($line -match '^\s*(#.*)?$') { continue }
        if ($line -notmatch '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { throw 'Invalid environment line.' }
        $key = $Matches[1]; $value = $Matches[2]
        if ($values.ContainsKey($key) -or [string]::IsNullOrWhiteSpace($value)) { throw "Duplicate or empty variable: $key" }
        $values[$key] = $value
    }
    foreach ($key in @('VAULT_TOKEN','UNSEAL_KEY1','UNSEAL_KEY2')) {
        if (-not $values.ContainsKey($key)) { throw "Missing variable: $key" }
    }
    $stage = 'snapshot working project'
    $mainBefore = Get-MainState
    foreach ($key in $values.Keys) {
        $envSaved[$key] = [Environment]::GetEnvironmentVariable($key,'Process')
        [Environment]::SetEnvironmentVariable($key,[string]$values[$key],'Process')
    }
    $stage = 'resolve target Compose configuration'
    $composeArgs = @('compose','-p',$ProjectName,'--env-file',$envPath,'-f',$compose)
    if (Test-Path -LiteralPath $override -PathType Leaf) { $composeArgs += @('-f',$override) }
    $raw = @(Invoke-Docker ($composeArgs + @('config','--format','json')) 'resolve deployment configuration')
    $config = ($raw -join "`n") | ConvertFrom-Json -AsHashtable
    if ($config.name -cne $ProjectName) { throw 'Unexpected project name.' }
    foreach ($kind in @('volumes','networks')) {
        foreach ($key in $config[$kind].Keys) {
            $resource = $config[$kind][$key]
            if ($resource.external -eq $true -or $resource.name -cne "${ProjectName}_$key") {
                throw "Unsafe resource: $kind $key"
            }
        }
    }
    $long += @($optional | Where-Object { $config.services.Contains($_) })
    $names = $long + $jobs
    foreach ($service in $names) {
        $stage = "preflight container $service"
        if (-not $config.services.Contains($service)) { throw "Missing Compose service: $service" }
        $found = @(Invoke-Docker @('ps','-a','-q','--no-trunc','--filter',"label=com.docker.compose.project=$ProjectName",'--filter',"label=com.docker.compose.service=$service") "find $service")
        if ($found.Count -ne 1) { throw "Expected exactly one container: $service" }
        $ids[$service] = $found[0]
        Assert-Ready $service
    }
    $targetIdsBefore = (@(Get-ProjectIds $ProjectName) | Sort-Object) -join "`n"
    if ($targetIdsBefore -cne (($ids.Values | Sort-Object) -join "`n")) { throw 'Unexpected project containers.' }
    foreach ($service in $names) {
        if ($config.services[$service].build) { Write-Host "BUILD_CONFIGURED: $service" }
    }
    Write-Host "MINIO_INIT_BUILD_CONFIGURED: $([bool]$config.services['minio-init'].build)"
    $stage = 'preflight resource identity'
    $resourcesBefore = Get-ResourceSnapshot
    $stage = 'preflight mount identity'
    $mountsBefore = Get-MountSnapshot
    $stage = 'preflight Vault KV metadata'
    $kvBefore = Get-VaultVersions
    Write-Host 'PREFLIGHT: PASSED'
    $stopOrder = @($long)
    [array]::Reverse($stopOrder)
    foreach ($service in $stopOrder) {
        $stage = "stop $service"
        Write-Host "STOP: $service"
        Invoke-Docker @('stop','--time','60',$ids[$service]) "stop $service" | Out-Null
        if ((Get-State $service).Status -ne 'exited') { throw "Container did not stop: $service" }
    }
    Start-Existing 'vault'
    foreach ($service in @('vault-unseal','vault-approle-init','vault-kv-init')) { Start-Existing $service }
    foreach ($service in @('pgdatabase','database','redis','zookeeper','storage-s3','unleash-db',
        'keycloak-db-init','keycloak-login','keycloak-init','liquibase-service','liquibase',
        'kafka-chat','kafka-init','minio-init','unleash','unleash-init','app','bff-keycloak-service','envoy')) {
        Start-Existing $service
    }
    foreach ($service in $optional) { if ($service -in $long) { Start-Existing $service } }
    $stage = 'final service checks'
    foreach ($service in $names) { Assert-Ready $service }
    $stage = 'final container and volume identity checks'
    if ($targetIdsBefore -cne ((@(Get-ProjectIds $ProjectName) | Sort-Object) -join "`n")) { throw 'Container IDs changed.' }
    if ($resourcesBefore -cne (Get-ResourceSnapshot) -or $mountsBefore -cne (Get-MountSnapshot)) { throw 'Resource or mount identity changed.' }
    Write-Host 'CONTAINERS_AND_VOLUMES_UNCHANGED: PASSED'
    $stage = 'final credential file checks'
    if ($envHash -cne (Get-FileHash -LiteralPath $envPath).Hash -or $recoveryHash -cne (Get-FileHash -LiteralPath $recovery).Hash) {
        throw 'Deployment credentials or recovery file changed.'
    }
    Write-Host 'CREDENTIAL_FILES_UNCHANGED: PASSED'
    $stage = 'final Vault KV metadata check'
    if ($kvBefore -cne (Get-VaultVersions)) { throw 'Vault KV metadata changed.' }
    Write-Host 'VAULT_KV_VERSIONS_UNCHANGED: PASSED'
    $stage = 'final working project check'
    if ($mainBefore -cne (Get-MainState)) { throw 'Working project containers changed.' }
    if ($mainEnvHash -and $mainEnvHash -cne (Get-FileHash -LiteralPath $mainEnv).Hash) { throw 'Working environment file changed.' }
    Write-Host 'MAIN_PROJECT_UNCHANGED: PASSED'
    Invoke-Docker ($composeArgs + @('ps','-a')) 'list final state' | Write-Host
    Write-Host 'RESTART: PASSED'
} catch {
    Write-Host "RESTART_FAILED_STAGE: $stage"
    Write-Host 'Preserve all containers, volumes and credentials. No cleanup was attempted.'
    # Suppress full exception text, which could include a secret in an unexpected response.
    throw "Restart failed at: $stage. Preserve deployment state."
} finally {
    foreach ($key in $envSaved.Keys) { [Environment]::SetEnvironmentVariable($key,$envSaved[$key],'Process') }
    if ($null -ne $mainBefore) {
        try { Write-Host "MAIN_CONTAINERS_UNCHANGED: $($mainBefore -ceq (Get-MainState))" }
        catch { Write-Host 'MAIN_CONTAINER_CHECK: UNAVAILABLE' }
    }
}
