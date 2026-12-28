# Vinculação GitHub pelo Auth0

Base `8607f090726645e3c1879008add4e07564afdf04`. O login Auth0 e a vinculação de uma conta externa são operações distintas. A tela Conectores inicia Universal Login, mas ainda precisa iniciar e concluir o fluxo Connected Accounts da My Account API para disponibilizar o token GitHub no Token Vault.

O candidato mantém o proxy autenticado e a confirmação das escritas. O aplicativo nunca recebe o token GitHub. A validação deve cobrir vinculação, cancelamento, retorno inválido e leitura autenticada. A reserva do PR #74 foi encerrada; a versão core 60 foi preparada nesta PR.

## Contrato de implantação

Ativar My Account API no tenant Auth0. Conceder ao cliente nativo somente `create:me:connected_accounts` e autorizar também o retorno `eleanor://<domínio>/android/io.github.kozeirokodak.eleanor/github-connected`. A operação usa uma autorização PKCE com audiência `https://<domínio>/me/` separada da sessão Supabase. O token temporário e o estado da transação ficam em memória. Se o processo Android for encerrado, o usuário volta aos conectores e inicia uma nova vinculação.

Após configurar o proprietário no gateway, testar login, vinculação, cancelamento, rejeição de retorno com estado inválido, leitura de issues e acesso ao Supabase. A publicação depende da compilação Android, da validação em dispositivo e do versionamento pelo pipeline oficial.

## Verificações do candidato

O teste JVM local confirmou PKCE, retorno válido na query e no fragmento, cancelamento e rejeição de estado, origem e parâmetros inválidos. Os recursos Android apontam para o cliente nativo provisionado. Um usuário com sessão legada pode iniciar o login Auth0 pela tela Conectores.

O Supabase tem a integração Auth0 e os dados do cliente confidencial. Antes de promover o APK, validar a identidade do proprietário, concluir o grant e o retorno da My Account API e homologar o gateway dual. A revisão em produção observada de `gemini-chat` foi `0.1.31-alpha`, com verificação JWT da plataforma e sem o verificador Auth0 presente no código de `main`. O job oficial de implantação ligado ao SHA base concluiu, mas pulou as etapas de deploy por ausência da credencial do pipeline. Este parágrafo registra o estado histórico do candidato inicial, superado pelo checkpoint core 60 abaixo.


## Core 60 — corte do cliente legado

O APK usa somente Auth0 para autenticação: login manual Supabase removido, chamadas de conectores exclusivamente pelo proxy, credenciais antigas nunca lidas. O token Auth0 precisa passar no gateway e ser salvo pelo SecureCredentialsManager antes de ativar a sessão. O servidor dual mantém APENAS compatibilidade temporária com APKs anteriores até homologação. Chaves de provedores de inferência não são credenciais de conectores GitHub/Supabase.

Gateway gemini-chat v28 implantado a partir de main `8c2c2dfcbb3cf1f89ec01b2734558bbb6b96b851` (16/16 arquivos idênticos, HTTP 401 sem autenticação), connector-proxy v3 mantém proteção e retorna OWNER_SETUP_REQUIRED; confirmar configuração do proprietário, My Account API e callback antes de publicação. Core 60 / 0.1.58-alpha reservado nesta PR; CI e testes físicos pendentes.
