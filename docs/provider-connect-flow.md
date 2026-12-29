# /conect e /models — fluxo de provedores em estilo OpenCode (core 54)

Guia do fluxo interativo de conexão de provedores no chat da Eleonor, inspirado
no `/connect` e `/models` do OpenCode. Implementado em `ProviderConnectFlow.java`
(máquina de estados pura) + integração em `MainActivity` + credenciais
multi-conta em `UniversalProviderManager`.

## Comandos

| Comando | Efeito |
|---|---|
| `/conect` ou `/connect` | Abre o fluxo de conexão: lista provedores configurados e templates disponíveis. |
| `/models` | Abre o fluxo de modelos: lista modelos dos provedores conectados (cache/descoberta) e define o padrão. |

Ambos são comandos determinísticos locais: nenhuma chamada neural, nenhum
envio ao gateway, nenhuma rede (exceto as ações explícitas de teste/descoberta).

## Fluxo /conect (estilo OpenCode)

1. **Lista de provedores** — configurados (registro local + módulo OTA assinado)
   e templates disponíveis (OpenRouter, Groq, Gemini, NVIDIA NIM, Mistral,
   SambaNova, Z.AI, Cerebras, OpenAI, Anthropic, Cloudflare). Seleção por
   número ou nome (números por extenso funcionam em modo voz).
2. **Provedor novo (template)** — escolhe o template → pede a chave de API →
   salva credencial (criptografada) → oferece teste de conexão.
3. **Provedor personalizado** — nome → endpoint HTTPS → método de autenticação
   (Bearer / API key em header dedicado / nenhuma) → chave. Tipo
   openai-compatible; outros tipos e campos avançados ficam no painel visual.
4. **Provedor configurado** — menu de ações:
   - **Contas** (multi-conta estilo OpenCode): adicionar conta (rótulo
     opcional/automático), tornar ativa, renomear, remover. A conta mais
     recente torna-se ativa.
   - **Testar conexão** (ação de rede explícita; envia só o prompt de teste).
   - **Descobrir modelos** (consulta o models endpoint do provedor; cache local).
   - Ativar/Desativar, prioridade (1-1000), modelo padrão, remover provedor.
5. **Painel visual** — comando `painel` (ou o botão no gerenciador) abre
   `ProvidersManagerActivity` para operações em lote (CSV, edição avançada).

`cancelar`/`sair`/`x` sai do fluxo em qualquer ponto, sem aplicar alterações
pendentes.

## Fluxo /models

Lista os modelos dos provedores conectados (descobertos em cache, limitado a
10 por provedor/30 no total) e o modelo efetivo de cada um:

- **Provedores de gateway** (ids em `OnlineMode.PROVIDERS`, exceto `auto`):
  a seleção grava a preferência `eleonor.model.<id>`, enviada ao gateway como
  override de modelo nas respostas online (validado no gateway; inválido cai no
  default do registry).
- **Provedores universais**: a seleção grava `defaultModel` na configuração do
  provedor (usada em testes e descoberta). Para provedores cobertos pelo módulo
  OTA assinado, o módulo tem precedência sobre o `defaultModel` local — nesses
  casos a preferência de gateway é o seletor efetivo.
- `dN` descobre modelos do item N (ação de rede explícita).

## Modelo de segurança das credenciais

- **Captura local**: a mensagem digitada na fase de chave é interceptada antes
  do prompt, do histórico visível da conversa, do contexto de sessão, do
  ResearchTrace e de qualquer envio a modelo/gateway. Nunca aparece em log.
- **Exibição mascarada**: apenas `••••` + 4 últimos caracteres em qualquer
  saída do fluxo ou do painel.
- **Armazenamento**: AES-256-GCM com chave no Android Keystore
  (`UniversalProviderManager`); credencial vinculada ao host do endpoint do
  provedor (anti-exfiltração: rejeita redirecionamento de endpoint com
  credencial existente).
- **Voz**: segredos jamais são capturados por voz — transcrições durante a fase
  de chave são recusadas e não registradas.
- **Validações mantidas**: endpoints HTTPS públicos apenas (SSRF), tipos e
  métodos de autenticação em whitelist, rótulos de conta únicos por provedor.

### Diagnóstico de falhas ao salvar credencial (core 56)

Relato do usuário na v0.1.53-alpha: `Falha ao salvar a credencial: erro interno
(NoSuchAlgorithmException)`. Desde o core 56 os erros do fluxo são detalhados
(classe + mensagem + causa) e falhas de segurança (`GeneralSecurityException`:
NoSuchAlgorithm, KeyStore, Certificate etc.) acionam um **autoteste do
Keystore** que reproduz a cadeia real — `KeyStore(AndroidKeyStore)` →
`KeyGenerator(AES/GCM/NoPadding)` → `Cipher(AES/GCM/NoPadding)` — reportando a
primeira operação que falhar (ou `ok`). A mensagem exibida não contém
segredos (apenas algoritmo/provedor).

Política: **fail-closed** — se o Keystore do aparelho não puder proteger a
chave, nenhuma credencial é salva e não existe fallback não criptografado.
O autoteste orienta o próximo passo (aparelho/ROM com Keystore restrito,
versão do Android, etc.).

### Causa raiz confirmada e correção (core 58 / v0.1.56-alpha)

O autoteste do usuário (Motorola Edge 20, Android 14) reportou:
`KeyGenerator(AndroidKeyStore, AES/GCM/NoPadding) → NoSuchAlgorithmException:
no such algorithm: AES/GCM/NoPadding for provider AndroidKeyStore` — ou seja,
**o provider AndroidKeyStore deste aparelho não registra o algoritmo
AES/GCM/NoPadding** (limitação de ROM/aparelho; o padrão canônico do Android
pressupõe que existe). O padrão anterior exigia esse algoritmo e falhava em
todo salvamento de credencial.

Correção — cadeia de provisionamento não destrutiva em dois modos:

- **Modo A (canônico)**: AES/GCM/NoPadding no AndroidKeyStore (comportamento
  idêntico ao anterior; chave nunca sai do hardware). Dispositivos que já
  funcionam não mudam nada (mesmo alias, mesmo formato de ciphertext).
- **Modo B (fallback RSA-wrap)**: quando o modo A lança exceção, gera-se um
  AES-256 aleatório (provider default/Conscrypt — presente em todo Android)
  **embrulhado com uma chave RSA-2048 no AndroidKeyStore** (chave privada nunca
  sai do hardware). O wrap (ciphertext) fica em SharedPreferences; os dados são
  cifrados com AES/GCM do provider default. PKCS1 v1.5 no wrap é aceitável: a
  chave embrulhada é aleatória e só o app a desenrola (sem oráculo exposto).
- **Fail-closed mantido**: se RSA também falhar, o salvamento falha com
  diagnóstico completo (o autoteste agora sonda o modo B e reporta exatamente
  qual elo quebrou). Nunca há armazenamento em claro.

Migração: nenhum dispositivo tem credenciais salvas no estado quebrado (o
salvamento nunca concluiu), logo não há migração de ciphertext; o modo é
escolhido na construção do gerenciador e persistido implicitamente (alias A
existente ⇒ modo A; wrap presente ⇒ modo B).

### Modo C — software vinculado ao aparelho (core 59 / v0.1.57-alpha)

Segunda evidência de campo (mesmo aparelho): o autoteste reportou
`NoSuchAlgorithmException: no such algorithm: RSA for provider AndroidKeyStore`
— o provider AndroidKeyStore deste aparelho **não possui key generators
alguns** (nem AES/GCM, nem RSA), embora `getInstance`/`load`/`containsAlias`
funcionem. Indicativo de ROM/aparelho não canônico (o Moto Edge 20 sai de
fábrica no Android 12/13; o usuário reporta Android 14 — sugestivo de ROM
custom/GSI com HAL de Keystore incompleto, ou app executando em ambiente
virtualizado/clonado).

Correção — terceiro elo na cadeia (`provisionEncryptionKey`):

- **Modo C**: chave AES-256 derivada de `SHA-256("eleanor-universal-providers-credentials-v1:" + ANDROID_ID)`.
  `ANDROID_ID` é único por **chave de assinatura + usuário + aparelho** — a
  derivação é determinística, estável entre updates/reinstalações (mesma
  assinatura) e **nenhum material de chave é gravado**. O Cipher AES/GCM usa o
  provider default (Conscrypt), presente em todo Android.
- **Proteção real**: sandbox do app + vinculação ao aparelho. Arquivo de dados
  ou backup extraído é inútil sem o `ANDROID_ID` do aparelho original.
- **Limitação documentada (honestidade de segurança)**: NÃO resiste a
  comprometimento root completo (attacker com root lê ANDROID_ID e o algoritmo
  público do APK). Factory reset / troca de aparelho ⇒ nova derivação ⇒
  credenciais anteriores são reiniciadas graciosamente (`loadCredentials`
  falha ao decriptar → store vazio + aviso).
- **Transparência no app**: quando o modo C protege a credencial, a mensagem
  de sucesso informa ("Keystore de hardware indisponível neste aparelho —
  proteção por software vinculada ao aparelho…"). O autoteste
  (`keystoreSelfTest(ctx)`) sonda A → B → C e reporta o estado completo.
- **Fail-closed mantido**: sem ANDROID_ID, o salvamento falha com diagnóstico
  (nunca há armazenamento em claro).

Modos A/B permanecem prioritários: dispositivos com Keystore funcional não
sofrem qualquer mudança (mesmo alias, mesmo formato de ciphertext; o modo C
só é alcançado quando A e B falham objetivamente).

### Geração direta com chave pessoal — todos os provedores (core 63 / correção #261)

Erro documentado no Supabase (#261): o `/conect` salvava a chave do provedor,
mas o motor online continuava gerando via gateway Supabase + sessão Auth0 do
proprietário, ignorando a chave pessoal. Correção em `OnlineEngine` —
**escopo global**:

- **Quando**: provedor selecionado diferente de `auto`, motor ligado,
  provedor habilitado no registro com **chave pessoal** gravada via `/conect`
  (`UniversalProviderManager.getCredentials`) e protocolo suportado
  (`openai-compatible` ou `gemini`).
- **Como**: POST direto ao provedor com a chave pessoal — sem
  `SupabaseSession`, sem gateway, sem Auth0. Protocolo, cabeçalhos e endpoint
  vêm do registro: `openai-compatible` (OpenRouter, Groq, NVIDIA NIM, ...) →
  `{model, messages, stream:false}` com `Authorization: Bearer`; `gemini` →
  `{contents:[{role, parts}]}` em `.../models/<modelo>:generateContent` com
  `x-goog-api-key`. Modelo: pref `eleonor.model.<id>` → `defaultModel` do
  provedor → sem modelo, o erro orienta o fluxo `/models`.
- **Limites**: endpoint restrito a `https` no **host do template oficial**
  (anti-exfiltração; o binding credencial↔host já é aplicado ao gravar a
  chave); timeout de leitura 30 s; resposta limitada a 256 KiB com checagem de
  cancelamento por bloco; texto ≤4000 caracteres validado; resultado em
  paridade com o `parse()` do gateway
  (`<provedor> (<modelo>) — online, não verificado`).
- **Zero regressão**: `auto`, sem chave pessoal, provedor ausente/desabilitado,
  protocolo sem suporte ou provedores de engine sem chave pessoal
  (perplexity, oss-*) → o fluxo do gateway ocorre exatamente como antes;
  demais conectores intocados.

### Limitações conhecidas (documentadas, não lançadas às cegas)

- **OAuth**: nenhum template atual usa OAuth (todos API key/bearer). O método
  existe no modelo de dados (`oauthToken`), mas não há fluxo browser/dispositivo
  — seria código morto sem provedor real e teste físico. Evolução futura.
- **Geração direta com chave do usuário**: implementada globalmente (correção
  #261 — seção anterior): com provedor selecionado e chave pessoal registrada
  via `/conect`, a geração ocorre direto do aparelho para o provedor oficial
  (OpenRouter, Groq, NVIDIA NIM, Gemini — protocolos `openai-compatible` e
  `gemini`), sem gateway e sem Auth0. `auto`, provedores só-de-engine
  (perplexity, oss-*), falta de chave pessoal ou protocolo sem suporte →
  fluxo do gateway inalterado. Credenciais universais continuam alimentando
  teste/descoberta/seleção de modelo e a validação de provedor.
- **Rascunhos de instância**: se o app for morto pelo sistema entre a digitação
  e o envio, o rascunho do campo de texto pode persistir no bundle de estado
  da instância (comportamento padrão do Android). Orientação: digitar a chave
  somente quando o fluxo pedir.

## Migração de credenciais (v1 → v2)

`CredentialsStore` v2 guarda lista de contas por provedor. Payload v1
(credencial única) migra automaticamente para uma conta `padrão` ativa, e a
gravação inclui a vista legada (`credentials` = contas ativas) para que versões
antigas do app continuem funcionais em rollback. Sem ação do usuário.

## Testes

- `ProviderConnectFlowTest` — máquina de estados: máscara de segredo, recusa de
  voz, transições, contas, modelos, personalizado, prioridade, remoção com
  confirmação, cancelamento.
- `UniversalProviderManagerTest` — migração v1→v2, round-trip v2, vista legada
  apenas com contas ativas, compatibilidade `ProviderAccount`→`ProviderCredentials`.
- `test_direct_generation.py` — regressões estruturais da geração direta com
  chave pessoal (escopo global): branch antes do gate do gateway, queda sem
  chave pessoal, protocolos suportados, host fixado ao template oficial,
  paridade do resultado, limites de resposta e caminho do gateway preservado.
- Validação física (Android real): pendente — sem dispositivo no ambiente.

## Publicação

Mudança de core nativo (Java): exige release de core via pipeline oficial
(`build-release` no Eleanor-ota) — não passa pelo gate modular de conteúdo.
Versão: core 54 / 0.1.52-alpha.