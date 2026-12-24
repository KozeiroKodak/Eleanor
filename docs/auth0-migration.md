# Auth0 Migration — Eleanor (core 57)

Substituição direta do login direto por e-mail/senha do Supabase (`grant_type=password`) por **Auth0 Universal Login + PKCE** (`com.auth0.android:auth0:3.21.3` — compatível com `compileSdk 34` e `kotlin-bom:1.8.22`; a linha `4.x` exige `compileSdk 36` e Kotlin `2.0`), com **Supabase Third-Party Auth** e **Auth0 Token Vault** (via Edge Function confidencial) para acesso autenticado ao GitHub com leitura e escrita controlada.

## Escopo desta PR (PIM)
- Agente: Antigravity
- Base: `main` (`4bacd5d50918`)
- Sem sobreposição com PRs draft abertas `#40`, `#55`, `#62` (`docs/PROJECT_STATUS.txt` não é tocado).

## Arquitetura de segurança
1. **Android (`io.github.kozeirokodak.eleanor`) — cliente público**
   - `WebAuthProvider.login(account)` com Universal Login + PKCE (sem formulário de senha dentro do app).
   - `Auth0.getInstance(context)` lê `com_auth0_client_id` e `com_auth0_domain` exclusivamente de `android/app/src/main/res/values/strings.xml` (nunca hardcoded em código Java).
   - Tokens guardados criptografados via `SecureCredentialsManager` + `SharedPreferencesStorage`.
   - Nenhuma chave administrativa (`service_role`, `SUPABASE_ACCESS_TOKEN`, GitHub PAT ou `AUTH0_CLIENT_SECRET`) é incluída no APK ou no repositório.
2. **Supabase (`ilbhnyrcgjcljxzaxuvd`) — Third-Party Auth & Gateway**
   - `supabase/config.toml`: habilita `[auth.third_party.auth0]` (exige `tenant` real e Action `onExecutePostLogin` definindo `api.idToken.setCustomClaim('role', 'authenticated')`).
   - `supabase/functions/_shared/auth0_jwt.ts`: verifica JWT RS256 via JWKS do Auth0 (`iss`, `aud`, `exp`, `sub === ELEANOR_OWNER_AUTH0_SUB`).
   - `supabase/functions/gemini-chat/index.ts`: valida o token Auth0 (sem chamar `/auth/v1/user`).
3. **GitHub — Token Vault via backend confidencial (`connector-proxy`)**
   - `Auth0.Android` não suporta Token Vault diretamente.
   - `supabase/functions/connector-proxy/index.ts` valida o JWT Auth0 do proprietário e troca o access token no Auth0 (`/oauth/token`, grant `urn:auth0:params:oauth:grant-type:token-exchange:federated-connection-access-token`) usando segredos somente no servidor (`AUTH0_TOKEN_VAULT_CLIENT_ID`, `AUTH0_TOKEN_VAULT_CLIENT_SECRET`).
   - Tokens do GitHub nunca retornam ao aparelho e nunca são persistidos.
   - Ações de escrita exigem `confirm: true` e confirmação explícita do usuário na UI após exibir prévia da operação.

## Checklist de provisionamento pendente (antes de publicar OTA / produção)
1. Fornecer `AUTH0_DOMAIN` + (`AUTH0_API_TOKEN` ou par M2M `AUTH0_CLIENT_ID`/`AUTH0_CLIENT_SECRET`) para provisionar via `auth0` CLI (`AUTH0_CLI_AUTH_MODE=env`):
   - App **Native** (`io.github.kozeirokodak.eleanor`), callback/logout: `eleanor://<AUTH0_DOMAIN>/android/io.github.kozeirokodak.eleanor/callback`.
   - API (Resource Server): ex. `https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1`.
   - **Custom API Client** vinculado à API para Token Vault (grant `urn:auth0:params:oauth:grant-type:token-exchange:federated-connection-access-token`).
   - Action `onExecutePostLogin` adicionando `api.idToken.setCustomClaim('role', 'authenticated')`.
   - Conexão **GitHub** (OAuth App com escopos mínimos + `connected_accounts.active: true`).
2. Atualizar `android/app/src/main/res/values/strings.xml` com `com_auth0_domain` e `com_auth0_client_id` reais.
3. Configurar no Supabase (`ilbhnyrcgjcljxzaxuvd`):
   - Secrets das Edge Functions: `AUTH0_DOMAIN`, `AUTH0_AUDIENCE`, `ELEANOR_OWNER_AUTH0_SUB`, `AUTH0_TOKEN_VAULT_CLIENT_ID`, `AUTH0_TOKEN_VAULT_CLIENT_SECRET`, `AUTH0_GITHUB_CONNECTION` (padrão `github`).
   - `supabase/config.toml`: preencher `tenant` (e `tenant_region`, se aplicável) em `[auth.third_party.auth0]` e habilitar no Dashboard.
4. Validar fisicamente no Android: login/logout Universal Login, renovação de sessão, `gemini-chat`, leitura privada GitHub, prévia + confirmação de escrita e rejeição sem confirmação.
