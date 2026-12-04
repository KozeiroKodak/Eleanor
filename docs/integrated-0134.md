# Desenvolvimento consolidado — 0.1.34-alpha / core 35

Base congelada: 306ff5f9f76c188459bcc5eb2dd3225529cdd6e9 (0.1.33). Esta branch não é canal OTA. Não integrar enquanto a publicação de core 34 estiver ativa. Um único APK assinado após integração e gates. A matriz abaixo rastreia todo o registro 80, distinguindo implementação de planejamento.

| Frente | Trabalho nesta branch | Gate antes de habilitar |
|---|---|---|
| ACBE | Adaptador inicial Supabase + Markdown de repositórios públicos oficiais fixados por SHA; referências literais; paginação e métricas | Provar recuperação positiva real e falhas; ampliar adaptadores e decomposição de alegações; separar citação, interpretação e confirmação; escopo/versão/expiração; não promover por similaridade |
| Contexto | Tags públicas limitadas em follow-up; sem transmitir mensagens anteriores | Casos PT/EN/ES, alternância real de modelo, mudança de assunto, privacidade e cancelamento |
| Fala | Aviso falado sem barge-in durante pesquisa; diagnóstico de captura silenciada pelo Android; recomendação baseada em ensaios comparáveis | Teste físico de TTS, cancelamento, autoescuta; >=30 ensaios por cenário, WER e p95; não alterar perfis/modelos automaticamente até aprovação |
| Poliglotismo | Preservar LanguagePolicy e motores atuais | Idioma de entrada/saída e pedidos explícitos; sem fallback online oculto |
| Roteamento e desempenho | Preservar DeviceProfile, LRU e limites atuais | Tabela de competência com amostras reais por tarefa, medir prefill/decode, RAM/CPU/temperatura e latência concorrente; coordenação sem carregar todos motores |
| Visão e olhos | Preservar implementação atual e layout aprovado; etapa de validação | FPS/latência/estabilidade físicos; evolução visual da opção escolhida somente com referência visual disponível |
| Gateway | Manter autenticação e rotas; orçamento/limites persistentes e atestação ainda a implementar | Testes de orçamento atômico, limites por provedor, consentimento, nenhuma cobrança nova; não declarar deploy até confirmar |
| Conectores | Manter sondagens GET existentes; contratos de ferramentas autorizadas ainda a desenvolver | Autenticação e permissões explícitas, read-only por padrão, prévia para escrita, isolamento de outros projetos |
| Memória pessoal e sync | Continuam separados da memória de evidências; não ativar sync cloud sem RLS, migração, consentimento, conflito/tombstones e teste | Testar exclusão sem ressurreição, restauração, isolamento por owner e funcionamento offline |
| Lembretes | Planejar agendamento persistente local com APIs Android, consentimento para notificações | Reinício, permissão recusada, cancelamento, horários não exatos; sem captura em background |
| Hardware | Simulador host-only de autorização, sequência, ACK/NACK, limites, watchdog e stop | Firmware/USB OTG/alimentação e teste físico ainda pendentes; nenhuma atuação real nesta etapa |
| OTA | Preservar assinatura, hash, versão, retomada e rollback | Metadados expirados, replay/freeze, rotação de chaves compatível, sem reduzir gates; alterações declarativas não geram APK adicional |

Não declarar todo o escopo concluído com base nesta matriz. Cada frente precisa de implementação efetiva, testes e estado documentado. Bloquear merge do core 35 se faltar aceitação obrigatória; registrar restrições físicas e funcionalidades não habilitadas. Sem serviços pagos, sem novos componentes, sem alterar modelos, Kodakia, PMobile ou BugHunter. Fontes: memória externa 1, 19, 20, 60, 73, 78–81; https://developer.android.com/reference/android/media/AudioRecordingConfiguration ; https://developer.android.com/develop/background-work/background-tasks/persistent ; https://theupdateframework.io/docs/security/ .

Checkpoint ACBE: parser conservador exclui comentários HTML, exemplos indentados, blocos aninhados e cercas Markdown incompatíveis; testes adversariais adicionados. Não equivale a verificação semântica individual; recuperação positiva real e CI do novo SHA ainda pendentes.

Checkpoint ACBE: revisão independente de até três parágrafos explícitos da pesquisa original, com orçamento compartilhado de dois documentos oficiais e cache por consulta. Exibe contagem de atribuições literais, mantém somente uma referência atribuída persistível; não confirma síntese nem decomposição semântica. CI e recuperação real pendentes.

Checkpoint ACBE: teste JVM de HTTPS real com leitor de produção, documento público Supabase, atribuição literal positiva, controle negativo e cancelamento. Obrigatório no CI Android PR; indisponibilidade externa bloqueia o gate, não vira sucesso. Não equivale a teste físico ou confirmação semântica. Resultado pendente.

Checkpoint ACBE: live gate failed on empty production-reader result (Update 47267004171); Brain evaluation passed. Added bounded diagnostic categories without exposing URL, response body or credentials. No relaxation of allowlist, timeouts, content type or required live gate. Root cause pending next CI.


## Continuação definitiva — core 36 (04/12/2026)

A exceção única do proprietário publicou a preview/core35 pelo mesmo OTA alpha. PR #30 foi encerrada pela ancestralidade incorporada em #31. A presente trilha parte da main 68f6a7ee e reserva versionCode 36, sem alterar arquitetura OTA. A matriz acima permanece histórica e seus requisitos de aceitação continuam obrigatórios; não declarar aprovação definitiva apenas com a troca de versão. Testes físicos BH-001 a BH-014 são evidências da preview, registrados na branch documental e no Supabase; reteste na definitiva é posterior à publicação conforme orientação do proprietário. Correções desses casos não foram antecipadas neste checkpoint. Validações físicas e funcionalidades ainda não habilitadas devem permanecer explicitamente separadas. PR draft até comprovar requisitos obrigatórios, CI exato e comparação real. Não solicitar publicação antes dos gates.

### OTA Express — ordem operacional 01, lote 1

Fundação isolada, sem ativar novos canais nem publicar APK: snapshot privado, limitado, idempotente e verificado antes da abertura dos bancos ACBE/SpeechLab; preservação de preferências não secretas, estado modular e inventário dos modelos sem duplicar seus pesos; credenciais cifradas permanecem intocadas no armazenamento seguro e não são duplicadas no snapshot; falha de proteção bloqueia migração. O ledger atômico mantém `legacy`, `preview` e `official` separados, certificado fixado, sequência/versão monotônicas e promoção Official a partir dos bytes já testados em Preview. A OTA alpha atual permanece intacta.

Gates deste lote: repetição, replay, downgrade, conflito de hash/certificado, avanço independente de Preview após promoção e bloqueio seguro de abertura. Interrupção de transferência continua coberta pelo gate existente. Tombstones ACBE continuam impedindo ressurreição. Rollback automático de dados, download/ativação Preview/Official, manifesto Express e publicação permanecem deliberadamente desativados até CI exato, testes de restauração e autorização do lote seguinte. Nenhuma validação física foi executada.

### OTA Express — ordem operacional 02

O contrato do aplicativo passa a reconhecer manifestos Express separados e assinados para Preview e Oficial, com validade, identidade do artefato, compatibilidade de core/runtime/módulos/dependências e high-water independente por canal. A escolha desejada de canal é persistente e preserva o snapshot; a ponte pública continua deliberadamente inativa, portanto o canal efetivo permanece Legacy alpha. Oficial não apaga Preview e o mesmo versionCode não pode apontar para bytes diferentes.

O contrato modular schema 2 acrescenta hashes canônicos por módulo, dependências declarativas acíclicas, revisão-base e janela de validade dentro do payload já assinado. Conteúdo recebido é verificado antes do staging, ativado por AtomicFile e revertido sem aceitar replay; conteúdo confiável já armazenado continua disponível offline mesmo após expirar. Schema 1 permanece compatível durante a transição. Não há DEX/SO remoto, sync, troca de modelos ou alteração do versionCode.

Deferimentos obrigatórios: manifestos públicos continuam schema 1; Preview/Oficial não fazem download nem instalação até aprovação da ponte e teste físico; pipeline Express permanece apenas em dry-run sem segredos; nenhuma publicação ou validação física é declarada nesta ordem.
