# Database schema & reference SQL

`ventourkid-api` **does not use Flyway** (no dependency, no runtime migration tool).

## How schema is managed

1. **JPA entities + Hibernate** (`spring.jpa.hibernate.ddl-auto: update`)
   - Creates/updates tables and columns from entity definitions at startup.
2. **Reference SQL** in `db/migration/V*.sql`
   - Documentation and **manual** scripts for data seed, policies, extensions, and changes Hibernate cannot apply safely.
   - Files are **not** auto-applied by the application.

## When to run reference SQL manually

Run scripts in Supabase SQL Editor or via helper scripts (for example `scripts/apply-ai-chatbot-migrations.ps1`) when you need:

- Seed rows (`permissions`, `system_policies`, default chatbot config, …)
- `ALTER TABLE` / indexes / extensions (`pgvector`, …)
- One-off data fixes on an existing database

Apply files in version order (`V1`, `V2`, …). Most statements use `IF NOT EXISTS` / `ON CONFLICT DO NOTHING` so re-running is usually safe.

## Local workflow

1. Stop the Spring Boot app (reduces Supabase connection pool pressure).
2. Run the relevant `V*.sql` or project script against your database.
3. Restart the API and verify the affected feature.
