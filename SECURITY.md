# Security policy

Report a suspected vulnerability privately to the repository owner. Do not place credentials, exploit details, personal data, APK signing material or live owner sessions in a public issue.

Supported security fixes target the latest alpha release only. OTA releases must preserve package/certificate identity, full-file SHA-256 verification, exact source gates and signed module monotonicity. Never disable these controls to recover a failed publication.

If a session or provider key is suspected to be compromised: revoke the session or rotate the provider key in Supabase, inspect gateway logs and quota, verify the deployed source SHA, then publish a higher version code if client code changed. Deleting an Auth user alone is not treated as immediate token revocation.

The Supabase gateway is owner-only, rejects private-looking public queries, bounds input/output and applies a best-effort per-isolate request budget. Provider-side quotas remain necessary because hosted function isolates do not share memory.
