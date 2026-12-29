# MTP — OAuth direto GitHub e Supabase (29/12/2026)

Agente Codex; base 8b7250eb3e826d0f49e6de6c940f454f0787f41a, core 61 / 0.1.59-alpha. Regressão de requisito observada no aparelho: ConnectorsActivity abre Universal Login Auth0 antes de cada provedor. O proprietário rejeitou intermediário: conectar diretamente nos sites oficiais, sem login Auth0, sem tokens manuais ou conta/projeto fixo.

## Reserva PIM
Android: ConnectorsActivity, GithubLinkActivity/Protocol, novo cliente OAuth direto, recursos e manifest, testes relacionados. Backend: novo endpoint first-party de troca OAuth Supabase (segredo de aplicativo fica exclusivamente no servidor), config e workflow deploy. Documentação/checklist; versão somente antes OTA. Guard do proprietário e memória privada intocados. Não editar PROJECT_STATUS reservado pela #55; #40/#62 sem sobreposição conhecida. Não deletar configurações existentes do tenant, não duplicar provisionamento administrativo delegado ao OpenCode.

## Checklist
- [x] Regressão documentada e base confirmada.
- [ ] GitHub App: Device Flow oficial, instalação/repositórios próprios e operações confirmadas.
- [ ] Supabase OAuth de plataforma, PKCE + state; callback HTTPS fixo, troca e revogação sem segredo no APK.
- [ ] Sessões isoladas, desconexão e testes de cancelamento/expiração/replay, sem dependência Auth0 no fluxo público.
- [ ] Provisionamento de registros oficiais, teste real com dois usuários, CI, build e OTA assinada.

Não considerar CI de código como autenticação real. Nenhuma alteração em produção nesta etapa.
