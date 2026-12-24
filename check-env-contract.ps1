$ErrorActionPreference = 'Stop'
$files = @(
    'docker-compose.yaml',
    'docker-compose-vault.yaml',
    'docker-compose-s3.yaml',
    'docker-compose-unleash.yaml',
    'docker-compose-envoy.yaml',
    'websocket-chat/docker-compose.yaml',
    'OAuth2/OAuth2LogInKeyCloak/compose.yaml'
)
function Get-EnvNames {
    param([string]$Path)
    if (!(Test-Path -LiteralPath $Path -PathType Leaf)) { throw "File not found: $Path" }
    Get-Content -LiteralPath $Path | ForEach-Object {
        if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=') { $Matches[1] }
    } | Sort-Object -Unique
}
$envNames = @(Get-EnvNames '.env')
$exampleNames = @(Get-EnvNames '.env.example')
$pattern = '(?<!\$)\$\{([A-Za-z_][A-Za-z0-9_]*)(?:(:?[-+?])[^}]*)?\}'
$references = @(foreach ($file in $files) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "File not found: $file" }
    foreach ($line in (Get-Content -LiteralPath $file)) {
        if ($line -match '^\s*#') { continue }
        foreach ($match in [regex]::Matches($line, $pattern)) {
            [PSCustomObject]@{ Variable = $match.Groups[1].Value; Operator = $match.Groups[2].Value; File = $file }
        }
    }
})
if ($references.Count -eq 0) { throw 'No Compose variable references found.' }
$groups = @($references | Group-Object Variable | Sort-Object Name)
$report = @(foreach ($group in $groups) {
    $operators = @($group.Group.Operator | Sort-Object -Unique)
    [PSCustomObject]@{
        Variable = $group.Name
        Required = (':?' -in $operators -or '?' -in $operators)
        InEnv = $group.Name -in $envNames
        InExample = $group.Name -in $exampleNames
        Operators = $operators -join ','
    }
})
Write-Host "`n========== 1. ENVIRONMENT CONTRACT =========="
$report | Format-Table -AutoSize
Write-Host "`n========== 2. MISSING FROM ENV EXAMPLE =========="
$report | Where-Object { !$_.InExample } | Format-Table -AutoSize
Write-Host "`n========== 3. MISSING FROM ENV =========="
$report | Where-Object { !$_.InEnv } | Format-Table -AutoSize
Write-Host "`n========== 4. VARIABLES BY SOURCE =========="
$references | Sort-Object Variable, File, Operator -Unique | Format-Table -AutoSize -Wrap
Write-Host "`n========== 5. OTHER ENV EXAMPLE NAMES =========="
$exampleNames | Where-Object { $_ -notin $report.Variable }
Write-Host "`n========== COMPLETED =========="
