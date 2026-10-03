$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..\backend")
Write-Host "Starting PolicyAdmin backend on http://localhost:8080 ..."
mvn spring-boot:run
