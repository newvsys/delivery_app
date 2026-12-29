<#
.SYNOPSIS
    Loads the bootstrap / demo accounts (one per role) into the running delivery-api-db container.
.EXAMPLE
    .\scripts\db\seed-bootstrap-data.ps1
    .\scripts\db\seed-bootstrap-data.ps1 -Password 'MyStr0ng@Pass'
.NOTES
    DEV / TEST ONLY. Idempotent - existing accounts are left untouched.
#>
param(
    [string]$Password = 'Seed@Delivery2026',
    [string]$Container = 'delivery-api-db',
    [string]$DbUser = 'postgres',
    [string]$DbName = 'delivery'
)

$ErrorActionPreference = 'Continue'
$sql = Join-Path $PSScriptRoot 'seed_bootstrap_data.sql'

Get-Content -Raw -Path $sql |
    docker exec -i $Container psql -U $DbUser -d $DbName -v ON_ERROR_STOP=1 -v "seed_password=$Password"

if ($LASTEXITCODE -ne 0) {
    throw "Seeding failed (psql exit code $LASTEXITCODE)."
}
Write-Host "Seed data loaded. Log in with any seeded e-mail / phone and the password supplied." -ForegroundColor Green

