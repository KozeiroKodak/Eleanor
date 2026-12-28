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
