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

## Revisão de implementação — modo dual não destrutivo (24/12/2026)

A revisão pré-merge (autorização do proprietário: "implementar sem quebrar as
funcionalidades do aplicativo") identificou risco de **quebra total do modo
online** se o PR fosse publicado com o tenant Auth0 ainda não provisionado:

1. **Gateway Auth0-only**: `gemini-chat` passou a exigir `AUTH0_DOMAIN`/
   `AUTH0_AUDIENCE`/`ELEANOR_OWNER_AUTH0_SUB` e `verify_jwt=false` → após o
   deploy, `503 OWNER_SETUP_REQUIRED` para **todos** os clientes, inclusive apps
   legados já instalados (JWT Supabase legado).
   **Correção**: `index.ts` valida as duas famílias de token. Roteamento pela
   claim `iss` (decodificação não verificada — apenas hint; cada caminho exige
   verificação completa): token do domínio Auth0 → `verifyAuth0Owner`
   (RS256/JWKS); demais → verificação legada `/auth/v1/user` (owner + e-mail
   confirmado, idêntica à produção atual). `503` somente quando nenhuma das duas
   configurações existe. Segurança equivalente: com `verify_jwt=false` a
   plataforma não pré-verifica, mas a função valida tudo internamente nos dois
   caminhos. `GATEWAY_REVISION` 0.1.33-alpha.
2. **App sem fallback**: login e-mail/senha removido sem substituto → app novo
   sem tenant não lograria em nada.
   **Correção**: `SupabaseSession` em modo dual — Auth0 quando configurado
   (`Auth0Config.isConfigured`); login legado (`grant_type=password`),
   armazenamento `PluginSecrets` e renovação/retry `AuthSessionPolicy`
   restaurados como fallback. `present()` = sessão Auth0 OU legada (semântica
   pré-migração preservada). Rótulos/botões adaptativos em Plugins e Connectors;
   `connector-proxy` (Token Vault) exige sessão Auth0 ativa (`auth0Session`),
   com erro explícito `AUTH0_REQUIRED` no caminho legado.
3. **Logout mexia em consentimento**: o PR desligava `enabled.gemini` ao sair.
   **Correção**: logout remove apenas sessões (Auth0 + legada); toggles de
   consentimento do usuário são preservados (semântica legada).
4. **connector-proxy fora do pipeline**: `deploy-supabase.yml` só publicava
   `gemini-chat`. **Correção**: o workflow verifica (`deno check` + `deno test`)
   e publica `connector-proxy` — fail-closed (`503 OWNER_SETUP_REQUIRED` sem
   secrets Auth0), inofensivo até o provisionamento.
5. **Teste de migração desatualizado**: `test_auth0_migration.py` proibia
   `grant_type=password` e o campo de senha do diálogo legado — justamente o
   fallback necessário. **Correção**: `test_dual_auth_no_embedded_admin_secrets`
   exige caminho Auth0 + fallback legado + gateway dual + ausência de segredos
   administrativos no cliente.

### Caminho de ativação do Auth0 (quando o tenant for provisionado)

1. Provisionar tenant + app Native + API/audience + Token Vault + Action
   `onExecutePostLogin` (checklist acima).
2. Substituir os placeholders em `strings.xml` (`com_auth0_domain`,
   `com_auth0_client_id`) — o próximo build de core ativa o caminho Auth0 no
   app; o gateway (já dual) aceita as duas famílias sem novo deploy.
3. Configurar os secrets das Edge Functions no Supabase (`AUTH0_DOMAIN`,
   `AUTH0_AUDIENCE`, `ELEANOR_OWNER_AUTH0_SUB`, `AUTH0_TOKEN_VAULT_CLIENT_ID`,
   `AUTH0_TOKEN_VAULT_CLIENT_SECRET`, `AUTH0_GITHUB_CONNECTION`).
4. Validar fisicamente: login/logout/renovação Auth0, gateway com token Auth0 e
   com token legado, connector-proxy (leitura GitHub privada, escrita com
   confirmação).
5. Futuro (PR própria): descontinuar o caminho legado após migração completa.
