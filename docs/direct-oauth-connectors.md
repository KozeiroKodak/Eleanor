# MTP — OAuth direto GitHub e Supabase (29/12/2026)

Agente Codex; base 8b7250eb3e826d0f49e6de6c940f454f0787f41a, core 61 / 0.1.59-alpha. Regressão de requisito observada no aparelho: ConnectorsActivity abre Universal Login Auth0 antes de cada provedor. O proprietário rejeitou intermediário: conectar diretamente nos sites oficiais, sem login Auth0, sem tokens manuais ou conta/projeto fixo.

## Reserva PIM
Android: ConnectorsActivity, GithubLinkActivity/Protocol, novo cliente OAuth direto, recursos e manifest, testes relacionados. Backend: novo endpoint first-party de troca OAuth Supabase (segredo de aplicativo fica exclusivamente no servidor), config e workflow deploy. Documentação/checklist; versão somente antes OTA. Guard do proprietário e memória privada intocados. Não editar PROJECT_STATUS reservado pela #55; #40/#62 sem sobreposição conhecida. Não deletar configurações existentes do tenant, não duplicar provisionamento administrativo delegado ao OpenCode.

## Checklist
- [x] Regressão documentada e base confirmada.
- [x] Código GitHub App: authorization code + PKCE no próprio GitHub, instalação/repositórios próprios e operações confirmadas.
- [x] Código Supabase OAuth de plataforma, PKCE + state; callback HTTPS fixo, troca e revogação sem segredo no APK.
- [x] Código de sessões independentes, refresh, revogação e validação PKCE/state; sem Auth0 nos conectores.
- [ ] CI e validações reais de cancelamento, expiração, replay, escopos e duas contas.
- [ ] Provisionamento de registros oficiais, teste real com dois usuários, CI, build e OTA assinada.

Não considerar CI de código como autenticação real. Nenhuma alteração em produção nesta etapa.

## Evidências locais
- 4 testes do handler com fetch simulado executados em Node; parser PKCE/state Java executado no JRE; XML/TOML válidos.
- Testes estáticos de migração: 2 aprovados; 1 teste de política depende de `javac` ausente neste ambiente. Deno e build Android pendentes do CI.
- Gate PIM na SHA `319dc4f` rejeitou exclusão integral da Activity histórica (redução grande); a remoção física foi separada para revisão explícita. A Activity continua fora do manifesto e sem rota pública. Nenhum gate alterado.

## Configuração oficial (executor administrativo)

1. GitHub: registrar GitHub App público próprio da Eleanor com autorização de usuário, callback `https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/direct-oauth/github/callback`; permissões mínimas Metadata read e Issues read/write, repositórios escolhidos pelo usuário/instalação. Habilitar tokens de usuário expiráveis. Não reutilizar segredo do login Auth0.
2. Supabase: registrar OAuth App de integração da Management API (não Supabase Auth de projeto fixo); callback `https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/direct-oauth/supabase/callback`; escopo Projects read; acesso limitado a projetos selecionados quando disponibilizado no tenant. Verificar processo de publicação/escopo da plataforma.
3. Configurar secrets do projeto Eleonor, exclusivamente no servidor: `DIRECT_GITHUB_CLIENT_ID`, `DIRECT_GITHUB_CLIENT_SECRET`, `DIRECT_SUPABASE_CLIENT_ID`, `DIRECT_SUPABASE_CLIENT_SECRET`, mais `DIRECT_GITHUB_APP_SLUG` (slug público do GitHub App, para selecionar/instalar repositórios no próprio GitHub). Nenhum valor no Git/APK/chat. O novo endpoint não depende dos segredos AUTH0.
4. Após login/consentimento no site oficial, callback fixo redireciona ao deep link dedicado `eleanor://connectors/oauth/{provider}`; Android verifica state e consome a transação antes de trocar o código usando PKCE. Ticket HMAC de dez minutos limita a troca. A função não lê contas, projetos, memória privada nem service role e não retém tokens. Android usa os tokens de usuário exclusivamente nas APIs oficiais fixas, guarda-os em memória do processo, renova antes da expiração; após morte do processo é necessária nova autorização. Desconexão revoga a autorização do app no provedor, com confirmação explícita; isso pode afetar outras sessões da mesma autorização, não o outro provedor. Revogação Supabase é endpoint beta: falha é mostrada e preserva a sessão, não simulada.
5. O endpoint `user-connectors` anterior permanece apenas para compatibilidade com Core 61; nenhum uso pelo novo Android. Activity Auth0 Connected Accounts antiga desvinculada do manifesto e de todos os chamadores públicos; fonte histórica mantida sem acesso por exigência do PIM (exclusão de mais de 100 linhas exige revisão separada), sem alterar Auth0 privado de outros módulos. A autorização direta depende do registro de apps oficiais; sem os IDs/segredos, erro explícito OAUTH_APP_NOT_CONFIGURED — não publicar como funcional.

Documentação oficial: https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/generating-a-user-access-token-for-a-github-app ; https://supabase.com/docs/guides/integrations/build-a-supabase-oauth-integration ; https://supabase.com/docs/reference/api/v1-revoke-token .
