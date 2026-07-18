# Applies AI chatbot reference SQL (V20-V32) to Supabase/PostgreSQL.
# Run this script manually after pulling AI assistant changes.
#
# Usage (from ventourkid-api):
#   .\scripts\apply-ai-chatbot-migrations.ps1
#
# Tip: stop the Spring Boot app in IntelliJ first to avoid "max clients reached".

$ErrorActionPreference = "Stop"

$moduleRoot = Split-Path $PSScriptRoot -Parent
$repoRoot = Resolve-Path (Join-Path $moduleRoot "..\..")
$envFile = Join-Path $repoRoot ".env"
$sqlReferenceDir = Join-Path $moduleRoot "database\sql-reference"

if (-not (Test-Path $envFile)) {
    throw "Missing .env at $envFile"
}

Get-Content $envFile | ForEach-Object {
    if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
        Set-Item -Path "env:$($matches[1].Trim())" -Value $matches[2].Trim()
    }
}

if (-not $env:POSTGRES_URL -or -not $env:POSTGRES_USER -or -not $env:POSTGRES_PASSWORD) {
    throw "POSTGRES_URL, POSTGRES_USER, and POSTGRES_PASSWORD must be set in .env"
}

if ($env:POSTGRES_URL -notmatch '^jdbc:postgresql://([^:/]+)(?::(\d+))?/([^?]+)') {
    throw "Unsupported POSTGRES_URL format: $($env:POSTGRES_URL)"
}

$pgHost = $Matches[1]
$pgPort = if ($Matches[2]) { $Matches[2] } else { "5432" }
$pgDb = $Matches[3]
$pgUrl = "postgresql://$($env:POSTGRES_USER)@${pgHost}:${pgPort}/${pgDb}?sslmode=require"

$sqlFiles = @(
    "V20__ai_chatbot_policies.sql",
    "V21__ai_chatbot_management.sql",
    "V22__ai_chatbot_system_prompt.sql",
    "V23__ai_chat_query_log.sql",
    "V24__ai_conversations.sql",
    "V25__ai_role_based_context_enabled.sql",
    "V26__ai_knowledge_chunk.sql",
    "V28__ai_knowledge_chunk_embedding.sql",
    "V29__ai_data_tools_policy.sql",
    "V30__ai_chat_query_log_tool_code.sql",
    "V31__parent_child_and_student_tour_assignments.sql",
    "V32__drop_student_tour_assignments.sql"
)

function Invoke-Psql {
    param(
        [Parameter(ParameterSetName = "Sql", Mandatory = $true)][string]$Sql,
        [Parameter(ParameterSetName = "File", Mandatory = $true)][string]$File
    )

    $dockerArgs = @(
        "run", "--rm",
        "-e", "PGPASSWORD=$($env:POSTGRES_PASSWORD)",
        "-v", "${sqlReferenceDir}:/sql-reference:ro",
        "postgres:16-alpine",
        "psql", $pgUrl
    )

    if ($PSCmdlet.ParameterSetName -eq "File") {
        $dockerArgs += "-f", "/sql-reference/$File"
    } else {
        $dockerArgs += "-c", $Sql
    }

    & docker @dockerArgs
    if ($LASTEXITCODE -ne 0) {
        throw "psql failed (exit $LASTEXITCODE)"
    }
}

Write-Host "Checking database connection..."
Invoke-Psql -Sql "SELECT 1;" | Out-Null

foreach ($file in $sqlFiles) {
    $path = Join-Path $sqlReferenceDir $file
    if (-not (Test-Path $path)) {
        throw "Missing SQL reference file: $path"
    }
    Write-Host "Applying $file ..."
    Invoke-Psql -File $file | Out-Host
}

Write-Host ""
Write-Host "Verifying ai_knowledge_chunk table..."
Invoke-Psql -Sql @"
SELECT column_name, is_nullable, data_type
FROM information_schema.columns
WHERE table_name = 'ai_knowledge_chunk'
ORDER BY ordinal_position;
"@ | Out-Host

Write-Host ""
Write-Host "Done. Restart ventourkid-api - first reindex seeds chunks from classpath markdown if table is empty."
