# Vinculação GitHub pelo Auth0

Base `8607f090726645e3c1879008add4e07564afdf04`. O login Auth0 e a vinculação de uma conta externa são operações distintas. A tela Conectores inicia Universal Login, mas ainda precisa iniciar e concluir o fluxo Connected Accounts da My Account API para disponibilizar o token GitHub no Token Vault.

O candidato mantém o proxy autenticado e a confirmação das escritas. O aplicativo nunca recebe o token GitHub. A validação deve cobrir vinculação, cancelamento, retorno inválido e leitura autenticada. A atualização de versão do Android depende da reserva do PR #74 em `android/app/build.gradle` e `config/project.json`.
