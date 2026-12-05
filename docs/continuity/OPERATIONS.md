## MTP operator execution

Run only on an authorized backend, never Android. Install a reviewed, pinned psycopg 3 dependency in the operator environment. Supply MTP_DATABASE_DSN and MTP_GITHUB_TOKEN through a secret manager; configure trusted PostgreSQL CA certificates for verify-full. Use a dedicated least-privilege database identity with SELECT and INSERT only, subject to RLS. Do not expose eleonor_memory through the Data API. No role or grant is provisioned by this change.

After reviewing the event for public disclosure, run `python scripts/persist-mtp.py event.json --privacy-approved`. Exit zero means both readbacks matched. A failure requires reconciliation, not overwrite. Never log credentials or private event content. The GitHub token must be authorized for the target repository and branch; branch protection remains authoritative. Connected-agent writes remain an alternative. Mock tests do not establish live connectivity.
