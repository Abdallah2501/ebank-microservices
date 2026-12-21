$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

function Invoke-ComposeCommand {
    param([string[]]$Arguments)
    & docker compose @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Échec de docker compose : $($Arguments[0])" }
}

$realm = Get-Content 'keycloak/ebank-realm.json' -Raw | ConvertFrom-Json
$admin = 'ebank-sync-' + [guid]::NewGuid().ToString('N')
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
$password = [Convert]::ToBase64String($bytes)
$env:EBANK_BOOTSTRAP_PASSWORD = $password
$headers = $null
$adminId = $null
$stopped = $false
try {
    Invoke-ComposeCommand @('stop', 'keycloak')
    $stopped = $true
    Invoke-ComposeCommand @('run', '--rm', '--no-deps', '-e', 'EBANK_BOOTSTRAP_PASSWORD', 'keycloak', 'bootstrap-admin', 'user', '--username', $admin, '--password:env', 'EBANK_BOOTSTRAP_PASSWORD', '--no-prompt')
    Invoke-ComposeCommand @('up', '-d', 'keycloak')
    $stopped = $false
    $base = 'http://localhost:8180'
    $token = $null
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        try {
            $token = Invoke-RestMethod -Method Post -Uri "$base/realms/master/protocol/openid-connect/token" -Body @{
                grant_type = 'password'; client_id = 'admin-cli'; username = $admin; password = $password
            }
            break
        } catch { Start-Sleep -Seconds 2 }
    }
    if (-not $token) { throw 'Connexion administrateur Keycloak impossible.' }
    $headers = @{ Authorization = "Bearer $($token.access_token)" }
    $masterUsers = @((Invoke-RestMethod -Headers $headers -Uri "$base/admin/realms/master/users?username=$admin&exact=true") | ForEach-Object { $_ })
    if ($masterUsers.Count -ne 1) { throw 'Compte temporaire introuvable.' }
    $adminId = $masterUsers[0].id
    $root = "$base/admin/realms/ebank"
    $profile = Invoke-RestMethod -Headers $headers -Uri "$root/users/profile"
    $customerAttribute = @($profile.attributes | Where-Object { $_.name -eq 'customer_id' })
    if ($customerAttribute.Count -eq 0) {
        $attribute = [pscustomobject]@{
            name = 'customer_id'; displayName = 'Identifiant bancaire';
            permissions = @{ view = @('admin'); edit = @('admin') }; multivalued = $false
        }
        $profile.attributes = @($profile.attributes) + $attribute
        Invoke-RestMethod -Method Put -Headers $headers -ContentType 'application/json' -Uri "$root/users/profile" -Body ($profile | ConvertTo-Json -Depth 30) | Out-Null
    }
    $clients = @((Invoke-RestMethod -Headers $headers -Uri "$root/clients?clientId=ebank-angular") | ForEach-Object { $_ })
    if ($clients.Count -ne 1) { throw 'Client ebank-angular introuvable.' }
    $mapperUrl = "$root/clients/$($clients[0].id)/protocol-mappers/models"
    $mappers = @((Invoke-RestMethod -Headers $headers -Uri $mapperUrl) | ForEach-Object { $_ })
    $mapper = $realm.clients[0].protocolMappers[0]
    $existingMapper = $mappers | Where-Object { $_.name -eq $mapper.name } | Select-Object -First 1
    if ($existingMapper) {
        $mapper | Add-Member -NotePropertyName id -NotePropertyValue $existingMapper.id
        Invoke-RestMethod -Method Put -Headers $headers -ContentType 'application/json' -Uri "$mapperUrl/$($existingMapper.id)" -Body ($mapper | ConvertTo-Json -Depth 10) | Out-Null
    } else {
        Invoke-RestMethod -Method Post -Headers $headers -ContentType 'application/json' -Uri $mapperUrl -Body ($mapper | ConvertTo-Json -Depth 10) | Out-Null
    }
    $role = Invoke-RestMethod -Headers $headers -Uri "$root/roles/client"
    foreach ($user in $realm.users | Where-Object { $_.attributes.customer_id }) {
        $found = @((Invoke-RestMethod -Headers $headers -Uri "$root/users?username=$($user.username)&exact=true") | ForEach-Object { $_ })
        if ($found.Count -gt 0) {
            if ($found[0].email -ne $user.email) { throw "Le nom $($user.username) appartient à un autre compte." }
            $id = $found[0].id
            $record = Invoke-RestMethod -Headers $headers -Uri "$root/users/$id"
            if ($record.attributes.customer_id -and $record.attributes.customer_id[0] -ne $user.attributes.customer_id[0]) {
                throw "Identifiant client incompatible pour $($user.username)."
            }
            if (-not $record.attributes) { $record | Add-Member -NotePropertyName attributes -NotePropertyValue ([pscustomobject]@{}) -Force }
            $record.attributes | Add-Member -NotePropertyName customer_id -NotePropertyValue $user.attributes.customer_id -Force
            Invoke-RestMethod -Method Put -Headers $headers -ContentType 'application/json' -Uri "$root/users/$id" -Body ($record | ConvertTo-Json -Depth 15) | Out-Null
        } else {
            $body = $user | ConvertTo-Json -Depth 10
            Invoke-RestMethod -Method Post -Headers $headers -ContentType 'application/json' -Uri "$root/users" -Body $body | Out-Null
            $created = @((Invoke-RestMethod -Headers $headers -Uri "$root/users?username=$($user.username)&exact=true") | ForEach-Object { $_ })
            if ($created.Count -ne 1) { throw "Création impossible pour $($user.username)." }
            $id = $created[0].id
        }
        Invoke-RestMethod -Method Post -Headers $headers -ContentType 'application/json' -Uri "$root/users/$id/role-mappings/realm" -Body (ConvertTo-Json -InputObject @($role) -Depth 10) | Out-Null
        $verified = Invoke-RestMethod -Headers $headers -Uri "$root/users/$id"
        if ($verified.attributes.customer_id[0] -ne $user.attributes.customer_id[0]) { throw "Association bancaire non enregistrée pour $($user.username)." }
        Write-Host "Compte lié au client bancaire $($user.attributes.customer_id[0]) : $($user.username)"
    }
} finally {
    if ($headers -and $adminId) {
        try { Invoke-RestMethod -Method Delete -Headers $headers -Uri "http://localhost:8180/admin/realms/master/users/$adminId" | Out-Null }
        catch { Write-Warning "Supprime le compte administrateur temporaire $admin dans Keycloak." }
    } elseif ($stopped -eq $false -and $headers) {
        Write-Warning "Vérifie et supprime le compte administrateur temporaire $admin dans Keycloak."
    }
    if ($stopped) {
        try { Invoke-ComposeCommand @('up', '-d', 'keycloak') } catch { Write-Warning 'Redémarre Keycloak avec docker compose up -d keycloak.' }
    }
    Remove-Item Env:EBANK_BOOTSTRAP_PASSWORD -ErrorAction SilentlyContinue
}
