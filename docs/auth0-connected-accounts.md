# Vinculação GitHub pelo Auth0

Base `8607f090726645e3c1879008add4e07564afdf04`. O login Auth0 e a vinculação de uma conta externa são operações distintas. A tela Conectores inicia Universal Login, mas ainda precisa iniciar e concluir o fluxo Connected Accounts da My Account API para disponibilizar o token GitHub no Token Vault.

O candidato mantém o proxy autenticado e a confirmação das escritas. O aplicativo nunca recebe o token GitHub. A validação deve cobrir vinculação, cancelamento, retorno inválido e leitura autenticada. A atualização de versão do Android depende da reserva do PR #74 em `android/app/build.gradle` e `config/project.json`.

## Contrato de implantação

Ativar My Account API no tenant Auth0. Conceder ao cliente nativo somente `create:me:connected_accounts` e autorizar também o retorno `eleanor://<domínio>/android/io.github.kozeirokodak.eleanor/github-connected`. A operação usa uma autorização PKCE com audiência `https://<domínio>/me/` separada da sessão Supabase. O token temporário e o estado da transação ficam em memória. Se o processo Android for encerrado, o usuário volta aos conectores e inicia uma nova vinculação.

Após configurar o proprietário no gateway, testar login, vinculação, cancelamento, rejeição de retorno com estado inválido, leitura de issues e acesso ao Supabase. A publicação depende da compilação Android, da validação em dispositivo e do versionamento pelo pipeline oficial.
