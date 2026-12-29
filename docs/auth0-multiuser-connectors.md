# MTP — conectores Auth0 multiusuário (28/12/2026)

Agente: Codex. Base: bc7287e42f570bb226f15d014cba6745cee00abd (Core 60 / 0.1.58-alpha).
Escopo corrigido pelo proprietário: distribuição pública da Eleanor. Cada pessoa conecta as próprias contas GitHub e Supabase, em fluxos de autorização independentes via Auth0, sem usar o login, repositório ou projeto do proprietário.

## Regressão de requisitos comprovada
- ConnectorsActivity e ConnectorCatalog exibem KozeiroKodak/Eleanor e o projeto Eleonor fixo; existe um login global e a ação de entrada valida online_status proprietário.
- ConnectorActionPolicy e connector-proxy limitam GitHub ao prefixo do proprietário; o proxy Supabase usa a chave privilegiada do projeto interno e eleonor_memory.
- auth0_jwt verifica proprietário. **Não relaxar esse guard** em gemini-chat, no proxy antigo ou na memória privada para permitir acesso de terceiros. A separação é necessária.

## Contrato de destino
- UI: dois botões independentes “Conectar GitHub” / “Conectar Supabase”; sem formulário manual, sem conta fixa, sem recursos hardcoded. Estado do vínculo e desconexão por provedor, seleção de repositório/projeto após autorização. Uma identidade Auth0 por pessoa pode sustentar ambos os vínculos, sem obrigar o usuário a conectar os dois serviços.
- GitHub: Connected Accounts + Token Vault, troca vinculada ao subject autenticado, listagem apenas dos repos autorizados; escrita confirmada e autorizada no upstream.
- Supabase: OAuth App da plataforma (Management API), não Supabase Auth de um projeto fixo. Custom OAuth2 connection no Auth0 em modo Connected Accounts; selecionar somente projetos autorizados. Não oferecer SQL arbitrário nem buscar chaves privilegiadas. Não escrever na memória privada Eleanor por este fluxo.
- Backend: novo proxy de conectores separado dos endpoints de proprietário. Verificar assinatura RS256/JWKS, emissor, audiência, expiração e subject. Troca do token exclusivamente para a conexão solicitada, vinculada ao subject. Nunca enviar token upstream ao APK, nunca usar credencial de outro usuário ou service role para conectores externos. Usar endpoints fixos oficiais e validar identificadores; respeitar escopos/autorizações upstream.
- Sessão do motor/memória do proprietário preservada e separada. Não ativar privilégios administrativos nem quotas privadas para usuários novos por efeito de login.
- Confirmar suporte a OAuth Supabase + custom connection, refresh e escopos reais no tenant. OAuth App precisa ser provisionado no Supabase e seu callback deve ser o do tenant Auth0; segredos somente em configuração segura. Não simular autorização.

## Critérios
Dois usuários distintos com recursos distintos; isolamento cruzado (incluindo tentativa de acesso à memória privada), cancelamento, desconexão independente, expiração/refresh, troca Token Vault, seleção de recurso, leitura e escrita confirmada quando permitida (GitHub). Nenhum escopo ou token pessoal compartilhado. CI e OTA alpha oficial para testes físicos após configuração/validações — não homologar antes do teste real.

Referências oficiais:
- https://supabase.com/docs/guides/integrations/build-a-supabase-oauth-integration
- https://auth0.com/docs/secure/call-apis-on-users-behalf/token-vault
- https://auth0.com/docs/authenticate/identity-providers/social-identity-providers/oauth2

Estado: diagnóstico e reserva. Não publicado; não alterar produção até o proxy separado e o fluxo OAuth serem integrados e validados.

## Checklist de atualização OTA — checkpoint 28/12/2026

- [x] Reserva PIM e escopo multiusuário na PR #77 (base `bc7287e`).
- [x] Proxy separado e autorização por subject/audience; guarda do proprietário preservada (SHA `365a0ca`).
- [x] Regressões iniciais do proxy: 8/8 locais com upstream simulado; CI do SHA: 8 aprovadas, 1 ignorada.
- [x] API Auth0 exclusiva Eleanor User Connectors: RS256; escopo `use:connectors` concedido ao Android.
- [ ] OAuth App Supabase + conexão Auth0 Connected Accounts; login administrativo expirado, entrega segura de credenciais não confirmada.
- [x] UI Android independente por provedor, remoção dos recursos fixos e seleção dos recursos do usuário.
- [x] Código de desconexão independente e paginação GitHub implementado; validação CI pendente.
- [ ] Renovação persistente/validação real com duas contas e desconexão confirmada.
- [ ] Deploy do proxy separado, configuração segura e CI do SHA final.
- [ ] Revisão, merge e publicação oficial OTA assinada; versão vigente reportada: 0.1.58-alpha/Core 60.
- [ ] Teste físico no aparelho e homologação.

Falha de processo: provisionamento parcial e bloqueio de autenticação não foram comunicados prontamente; checklist anterior não atualizado no momento do checkpoint. Não considerar CI parcial como conclusão da missão. Sem merge/OTA nova. PROJECT_STATUS permanece reservado pela PR #55; este documento é o checkpoint da #77.

## Continuação — Android e isolamento

- UI nativa: telas GitHub e Supabase independentes; login Auth0 no audience público; credenciais da API em memória por provedor; vinculação PKCE com nonce de uso único e verificação de subject; seleção de instalação/repositório/projeto após resposta real; issues com confirmação; remoção do vínculo por My Account API filtrada por conexão. Não há repo/projeto pré-selecionado nem sessão do proprietário. Sair da tela descarta tokens; novo acesso requer login, sem refresh persistente nesta etapa.
- Segurança: exigir escopo use:connectors no JWT público, manter guard privado. Paginação GitHub até 10 páginas de 100; acima do limite erro explícito, não autorizar resultado parcial. O delete do vínculo remove tokens do Token Vault, não revoga tokens previamente exportados no provedor; app não exporta tokens.
- Testes de contrato atualizados para verificar o novo fluxo no lugar do proxy proprietário (sem remover testes de autorização privada). 9/9 regressões TypeScript em Node 24/WebCrypto (harness local, não Deno), 2/2 verificações Python selecionadas; compilação Android, CI Deno real e testes físicos pendentes.
- Bloqueio administrativo confirmado pela capacidade dos conectores: não há operação para registrar OAuth App Supabase, criar conexão Auth0 ou configurar grant/segredos Token Vault. Projeto Eleonor ativo; sem deploy incompleto. Necessário configurar escopos My Account read/create/delete, conexão supabase-management e Custom API Client associado à API pública. Não usar navegador conforme instrução do proprietário. Homologação/OTA pendentes.

- Pipeline oficial: incluído `deno check` e publicação/atestado do novo endpoint no workflow Deploy Supabase; ausência de credencial de deploy continua distinguida de publicação. O novo endpoint só será publicado pela pipeline após integração autorizada.

## Continuação — revisão OpenCode e publicação (28/12/2026)

Agente: OpenCode/Qwen4-35B-A3B (eleanor-principal), a pedido do proprietário
("o chatGPT está enfrentando alguns problemas, você consegue continuar o
trabalho dele?"). Revisão integral do diff de #77 (12 arquivos, +768/−260) na
SHA 2886550:

- **Achado e corrigido**: `ConnectorsActivity.request()` não enviava o header
  `apikey` ao gateway Edge Supabase — todos os demais chamadores de funções do
  código enviam (`SupabaseSession` usa `ConnectorCatalog.SUPABASE_KEY`, chave
  publishable pública). Como a função `user-connectors` ainda não estava
  publicada, o gap não apareceria em CI/testes locais e falharia em produção
  (401 do gateway). Corrigido com paridade aos demais chamadores.
- **Versão**: bump core 61 / 0.1.59-alpha ("versão somente antes OTA", conforme
  contrato da PR).
- **Revisão de segurança (sem achados bloqueantes)**: audiências separadas
  fail-closed (connector ≠ owner), binding `azp` ao client nativo, bloqueio de
  tokens de máquina (`gty=client-credentials`, `@clients`), escopo
  `use:connectors` exigido, reenumeração de repositórios com o token do próprio usuário
  (403 REPOSITORY_NOT_AUTHORIZED), paginação fail-closed (10×100 → 422),
  Supabase retorna somente metadados (segredos de banco nunca retornam),
  guard de proprietário preservado em gemini-chat/connector-proxy, ações de
  memória privada fora do allowlist (400 + zero chamadas upstream), tokens
  somente em memória do Activity (limpos em onDestroy), desconexão com
  confirmação e escopos próprios.
- **Pendências externas inalteradas** (não bloqueiam merge/OTA; bloqueiam a
  funcionalidade completa do conector Supabase): provisionamento do OAuth App
  Supabase + conexão Auth0 `supabase-management` + Custom API Client/Token
  Vault; deploy do `user-connectors` (requer `SUPABASE_ACCESS_TOKEN` no
  environment GitHub — hoje vazio); teste físico com duas contas; homologação.
- Publicação: merge + OTA assinada v0.1.59-alpha pelo pipeline oficial, com
  verificação de artefato (SHA-256/tamanho/certificado/publication-state).
