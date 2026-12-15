# Continuidade da conversação por voz

- Branch: `experimental/opencode-voice-continuity`
- Base: `main` em `81cc3e17a6a6796bded4ff926a043f1c4a2dd466`
- PR draft: <https://github.com/KozeiroKodak/Eleanor/pull/60>
- Registro MTP: `docs/continuity/events/MTP-ELEANOR-20261214-028.json`

Este documento registra o diagnóstico, a política implementada, os testes realmente
executados e o que ainda depende de aparelho físico. Ele não substitui
`docs/PROJECT_STATUS.txt`, que permanece reservado pela PR #55; a atualização daquele
arquivo deve ser feita pelo responsável da reserva após a revisão independente.

## 1. Sintomas e causas confirmadas

A leitura do código na base confirmou três causas independentes:

1. **A escuta automática parava depois de silêncio/NO_MATCH.**
   `MainActivity.state(...)` só reagendava quando o texto começava com
   `"Não ouvi uma frase"`. O serviço Android entrega
   `"Audição: Serviço não reconheceu uma frase..."` e
   `"Audição: Nenhuma fala detectada..."`, que não casavam com o prefixo. Além disso,
   `MainActivity` não sobrescrevia `LocalVoice.Listener.failed(...)`, então o
   `SpeechFailure` estruturado era perdido.
2. **A interrupção durante a resposta tinha janela fixa e descartava o início da fala.**
   `LocalVoice.monitorInterruption(...)` encerrava em 30 s, exigia AEC/filtros/permissão
   e, ao detectar a voz, chamava `interrupt()` sem guardar o PCM anterior ao gatilho.
   O áudio inicial da nova pergunta era perdido, principalmente em respostas longas.
3. **Gravação de tela, eco e interrupção por voz não tinham conflito explícito.**
   `recordingCompatibility` muda o TTS para `ALLOW_CAPTURE_BY_ALL` e desligava o
   monitor de interrupção, mas a UI não declarava o conflito. Também não havia filtro
   de eco na transcrição, permitindo que a própria fala voltasse como entrada.

Não havia comando local de parada: qualquer "pare" dependia do modelo de linguagem.
O agendamento da Activity usava apenas `robotGeneration`, sem ticket próprio para
cancelar retomadas antigas.

## 2. Política de retomada

O núcleo puro é `VoiceContinuity.java`, sem tipos Android, para ser testável na JVM.

| Falha | Retomada automática | Espera |
| --- | --- | --- |
| `NO_MATCH`, `SILENCE`, `TIMEOUT` | sim | 0,8 s; 1,6 s; 3,2 s; 4,0 s; 4,0 s |
| `BUSY`, `AUDIO`, `NETWORK`, `TECHNICAL` | sim | mesma progressão |
| `UNAVAILABLE` | somente se `CapturePolicy.recoverable(detail)` | mesma progressão |
| microfone silenciado/ocupado | 2 tentativas de captura | 1,5 s; 3,0 s |
| eco | 2 tentativas | 0,8 s; 1,6 s |
| `PERMISSION`, `LANGUAGE`, `CANCELLED` | não | pausa explícita |
| `ECHO` | tratamento separado, sem loop | 2 tentativas e pausa |

Limite: 5 tentativas automáticas consecutivas. Contadores são zerados após
reconhecimento bem-sucedido, fala concluída, interrupção por voz, troca de motor ou
ação manual. Depois do limite, a conversação automática é desligada com mensagem
explícita; não há espera infinita nem repetição sem fala.

`SpeechFailure` agora distingue `NO_MATCH`, `SILENCE`, `TIMEOUT`, `BUSY`, `AUDIO`,
`NETWORK`, `TECHNICAL`, `UNAVAILABLE`, `PERMISSION`, `LANGUAGE`, `ECHO` e `CANCELLED`.
`SpeechLabTrial.Outcome` acompanha os novos valores para não quebrar `valueOf`.

## 3. Comandos locais de parada

O comando é reconhecido antes de qualquer chamada ao modelo. A comparação é feita
apenas quando **a frase inteira** é um comando, após remover acentos, pontuação,
espaços repetidos e os bordos `ei`, `eleonor`/`eleanor`, `por favor`.

Comandos aceitos:

- `pare`
- `parar`
- `cala a boca`, `cala boca`, `cale a boca`
- `silêncio`
- `chega`

Não são comandos: `parece`, `para`, `vou parar`, `não pare`, `chega de notícias`,
`silenciosamente`. Isso evita falsos positivos em frases normais.

Ao reconhecer um comando, a implementação:

- interrompe TTS e captura;
- incrementa o ticket de escuta para cancelar retomadas antigas;
- limpa contadores e preamble pendente;
- registra apenas o comando e o texto reconhecido no diagnóstico local;
- pausa a conversação automática e mostra a mensagem na UI.

O comando é local: não envia áudio nem transcrição ao modelo. O usuário reativa a
conversação automática pelo controle da tela quando quiser continuar.

## 4. Interrupção durante TTS (barge-in)

Condições para o monitor:

- `bargeIn` ligado;
- filtros de áudio (AEC/NS) ligados;
- permissão de microfone;
- `recordingCompatibility` desligado;
- AEC realmente ativo no `AudioRecord` de `VOICE_COMMUNICATION`;
- RAM/temperatura dentro dos limites já usados pelo projeto.

O monitor roda no worker único de áudio, usa VAD existente e exige 3 quadros
consecutivos acima do limiar, após 800 ms iniciais. O limite agora é 5 minutos, o que
cobre respostas maiores que 30 s; ele termina imediatamente quando o TTS termina, é
interrompido, o modo de gravação muda ou a permissão desaparece.

Antes do gatilho, um anel fixo guarda 1,2 s (`PRE_ROLL_MS`). Ao iniciar a fala, o
monitor copia esse pré-roll e continua gravando até 8 s (`PREAMBLE_MS`), em memória.
Vosk e Whisper recebem esse PCM como semente, preservando o começo da frase. O motor
Android/Google não permite injetar PCM no `SpeechRecognizer`; nesse motor o início é
descartado e a UI avisa explicitamente.

O TTS usa foco de áudio transitório. Perda de foco, `onError` ou falha de síntese
param a fala e atualizam a UI, em vez de deixar o estado "speaking" preso.

## 5. Eco, autoescuta e gravação de tela

- O TTS normal usa `ALLOW_CAPTURE_BY_SYSTEM`; o modo de compatibilidade com gravação
  usa `ALLOW_CAPTURE_BY_ALL`.
- Antes de abrir o microfone local, o worker espera 350 ms para o rabo do alto-falante
  decair.
- Uma transcrição é descartada como eco somente se tiver pelo menos 4 tokens e 20
  caracteres contíguos iguais ao último texto falado, e somente dentro de 6 s do fim
  da fala ou quando veio do preamble de barge-in. Isso evita bloquear uma pergunta
  legítima em um turno posterior.
- Eco repetido: 2 retomadas e pausa; não há loop de autoescuta.
- Sem AEC, o barge-in não é prometido: o app mostra "AEC não ativo" e mantém o botão
  **Interromper fala** disponível.
- Com gravação de tela ligada, o monitor de barge-in é pausado e o conflito aparece
  na tela de voz:
  "Conflito: gravação de tela + interrupção por voz...". O botão manual continua
  funcionando. O app não detecta gravação de tela de terceiros; a opção é uma escolha
  explícita do usuário, não uma leitura do sistema.

## 6. Motores e alternância

| Motor | Preamble de barge-in | Eco | Offline |
| --- | --- | --- | --- |
| Vosk local | reutiliza PCM | filtro de eco | sim, modelo PT importado |
| Whisper local | reutiliza PCM | filtro de eco | sim, modelo importado |
| Android/Google on-device | não injeta PCM; aviso explícito | filtro por transcrição | conforme idioma instalado |
| Android/Google com rede | não injeta PCM; aviso explícito | filtro por transcrição | não |

A troca de motor é bloqueada enquanto há captura/decodificação ativa. O preamble é
descartado ao falar de novo e ao fechar a sessão.

## 7. Concorrência, cancelamento e encerramento

- `LocalVoice` usa um único worker para `AudioRecord`; não há duas capturas locais
  simultâneas.
- Cada operação tem `epoch`; callbacks de TTS, ASR, VAD e `SystemSpeech` comparam
  `epoch`/geração e são ignorados depois de `stop()`.
- `SystemSpeech` tem geração própria para `cancel()`/`destroy()`.
- A Activity tem `listenTicket`; `scheduleListen` captura o ticket e não executa uma
  retomada obsoleta. `pauseAutoListen` invalida o ticket.
- `onStop()` desliga a Eleonor e `disableRobot()` chama `LocalVoice.close()`, que
  incrementa `epoch`, cancela `SystemSpeech`, para `AudioRecord`, para TTS, abandona
  o foco de áudio e limpa o preamble. Nenhuma captura permanece após sair da tela.
- Se a permissão for perdida, `micGranted()` bloqueia nova captura e a falha
  estruturada pausa a escuta automática.

## 8. Privacidade

- Nenhum áudio, preamble ou transcrição novo é gravado em disco pelo mecanismo de
  continuidade.
- O preamble e o pré-roll vivem apenas em RAM, têm tamanho fixo e são limpos após uso
  ou fechamento; o anel de pré-roll é zerado.
- Diagnósticos registram motor, taxa, AEC/NS, VAD, tempos, contadores e motivo — não
  armazenam o áudio.
- O comando local não chama o modelo nem a rede.
- A transcrição reconhecida continua apenas no fluxo normal da UI, como antes.

## 9. Testes realmente executados

### 9.1 Host/JVM

Em 2026-12-13, no host Windows, com Java 21 e JUnit 4.13.2:

```text
VoiceContinuityTest ............ 11 testes
SpeechLabTrialTest ............. 3 testes
CapturePolicyTest .............. 3 testes
SpeechCalibrationTest .......... 2 testes
Total .......................... 19 testes, 0 falhas
```

Também foram executados `SystemSpeechTest` (3 testes) e o subconjunto puro com
`javac`/JUnit: 3 testes, 0 falhas. O `SystemSpeechTest` valida o mapeamento
`ERROR_NO_MATCH → NO_MATCH`, `ERROR_SPEECH_TIMEOUT → SILENCE`, rede, ocupado,
permissão, idioma e técnico.

### 9.2 Compilação e testes Android

O caminho do projeto contém `Projeto Padrão` (não ASCII), que o Android Gradle Plugin
recusa no Windows. Para validar sem alterar o repositório, uma cópia temporária em
caminho ASCII recebeu somente `buildToolsVersion '35.0.0'` (o SDK local tem 35.0.0,
não 34.0.0) e os scripts nativos foram excluídos. O código-fonte era o mesmo da branch.

```text
:app:compileDebugJavaWithJavac  BUILD SUCCESSFUL
:app:testDebugUnitTest          BUILD SUCCESSFUL
                                49 suítes, 245 testes, 0 falhas, 0 erros, 1 ignorado
:app:lintRelease                BUILD SUCCESSFUL
                                sem erros; apenas avisos estilísticos já existentes
```

A execução local não substitui o CI. O workflow `android-pr` continua sendo o gate
oficial de compilação, testes e lint em `ubuntu-latest` com Java 17.

### 9.3 O que não foi executado

- Nenhum teste físico foi executado: não havia Motorola Edge 20/Android 14 conectado.
- Não houve medição de CPU, RAM ou bateria no aparelho.
- Não houve execução de áudio real, AEC real, gravação de tela real ou alternância
  física de motores.
- O CI da PR #60 ainda não foi executado no momento deste registro.

## 10. Roteiro de reteste físico

Pré-requisitos: APK gerado a partir da branch, permissão de microfone, TTS offline
instalado, Vosk PT e/ou Whisper importados. Registrar apenas estados/tempos; não
anexar áudio.

1. **Silêncio prolongado (10 s):** ativar conversação automática e não falar. Esperar
   a mensagem de silêncio, a retomada e, após 5 tentativas, a pausa explícita.
2. **NO_MATCH consecutivo:** falar baixo ou ruído sem palavras por 2–3 ciclos. A
   escuta deve voltar com espera crescente e parar no limite, sem loop.
3. **Microfone ocupado:** abrir outro gravador e tentar ouvir. Esperar mensagem de
   microfone indisponível, 2 tentativas e pausa; o áudio do outro app não pode ser
   transcrito.
4. **Resposta > 30 s:** pedir uma resposta longa, esperar passar de 30 s e dizer
   "pare". O TTS deve parar imediatamente; o comando deve ser local e a conversação
   automática deve pausar. Repetir com "cala a boca", "silêncio" e "chega".
5. **Nova pergunta durante o TTS:** com barge-in e filtros ligados, falar uma pergunta
   nova durante a resposta. O TTS deve parar; em Vosk/Whisper o começo da pergunta
   deve aparecer na transcrição. Em Android/Google deve aparecer o aviso de que o
   início não é reutilizado.
6. **Falsos positivos:** dizer "parece que vai chover", "vou parar depois", "não pare"
   e "chega de notícias". Nada deve ser tratado como comando.
7. **Eco:** volume alto, resposta longa e conversação automática ligada. Não deve
   haver auto-transcrição nem loop. Se houver eco, deve aparecer "Eco da própria voz"
   e, após 2 tentativas, pausa.
8. **AEC indisponível:** desligar filtros ou usar aparelho/rota em que o AEC não
   ative. O barge-in deve mostrar indisponibilidade e o botão manual deve continuar.
9. **Gravação de tela ligada/desligada:** ligar a compatibilidade, verificar o texto
   de conflito, confirmar que o barge-in fica pausado e que **Interromper fala**
   funciona. Desligar e confirmar a volta do monitor.
10. **Conversação automática on/off:** desligada, cada escuta deve ser manual;
    ligada, deve retomar após sucesso, interrupção e falhas transitórias.
11. **Alternância de motores:** alternar Vosk → Whisper → Android/Google e repetir
    uma pergunta curta. Não pode haver captura concorrente nem callback de motor
    antigo.
12. **Encerramento durante ASR/TTS:** desligar a Eleonor e sair da tela enquanto
    ouve/fala. O indicador de microfone deve desaparecer; nenhum callback deve
    reativar a captura.
13. **Ciclos repetidos:** repetir 10 ciclos de ouvir → transcrever → responder →
    retomar. Verificar contadores, estado dos olhos, botão de fala e ausência de
    travamento.
14. **Regressão core48:** conferir tela inicial, olhos, chat, seleção de motor,
    laboratório de fala e configurações de voz.

## 11. Impacto estimado (não medido)

- **RAM transitória:** pré-roll de 1,2 s ≈ 38 KB; captura de preamble de 8 s ≈ 256 KB;
  cópia para o reconhecedor ≈ 256 KB. Pico adicional estimado: 0,3–0,6 MB apenas
  durante barge-in; o preamble é liberado após uso.
- **CPU:** o VAD do monitor só roda durante TTS e com barge-in ligado; o custo é
  proporcional à duração da fala. O limite de 5 min evita monitor infinito. A espera
  progressiva reduz wakeups em relação a retentativas imediatas.
- **Bateria:** impacto concentrado em respostas longas com barge-in ligado. O modo de
  gravação de tela desliga o monitor; sem barge-in, o custo novo é praticamente o
  mesmo do fluxo anterior.
- **Medição:** pendente no aparelho físico com Android Studio/Profiler e Battery
  Historian; os números acima são estimativas, não medições.

## 12. OTA e APK

As alterações são código Java/Android (`MainActivity`, `LocalVoice`, `SystemSpeech`,
`VoiceContinuity`, `SpeechFailure`). O OTA modular do projeto entrega conteúdo, não
substitui bytecode do APK. Portanto:

- **OTA modular:** não é suficiente para esta correção;
- **APK:** necessário para distribuir a mudança;
- **versão:** nenhum `versionCode`/`versionName` foi alterado nesta branch;
- **deploy/OTA:** fora do escopo desta missão e não executado.

## 13. Limitações conhecidas

- Sem aparelho físico, não há prova de AEC, eco, foco, gravação de tela ou latência
  reais; o CI prova compilação/testes/lint, não áudio.
- O motor Android/Google não aceita o PCM de pré-roll; o início da frase pode ser
  perdido nesse motor. A UI avisa.
- Sem AEC ativo, o barge-in fica indisponível; não há fallback automático para
  headset nem promessa de interrupção.
- A compatibilidade com gravação de tela é uma opção do usuário, não detecção de
  gravação de terceiros.
- O filtro de eco é heurístico (4 tokens/20 caracteres, janela de 6 s). Uma repetição
  literal da última frase pelo usuário dentro da janela pode ser descartada.
- Falha de síntese/foco de áudio para a fala e atualiza a UI, mas não agenda uma nova
  escuta automaticamente; o usuário pode tocar em **Ouvir minha voz**. A retomada
  automática cobre falhas de reconhecimento e captura.
- Comandos de parada são reconhecidos em português; a conversação continua suportando
  os idiomas já existentes.
- O comando de parada pausa a conversação automática; isso é intencional e explícito
  na UI para evitar captura indesejada após "silêncio"/"cala a boca".

## 14. Arquivos e pontos alterados

- `android/app/src/main/java/.../VoiceContinuity.java` (novo): retomada, atraso,
  comandos, conflito, eco, janela PCM, limite do monitor.
- `SpeechFailure.java`: enum estruturado ampliado.
- `SystemSpeech.java`: `errorKind`/`errorLabel` granulares; `SPEECH_TIMEOUT` deixa de
  ser `NO_MATCH`.
- `SpeechLabTrial.java`: `Outcome` acompanha o enum.
- `MainActivity.java`: `renderVoiceState`, `voiceFailure`, `pauseAutoListen`,
  `localStop`, `updateVoiceConflict`, ticket de escuta, reset de contadores, comandos
  antes do modelo, permissão e encerramento.
- `LocalVoice.java`: foco/atributos de áudio, `waitEchoTail`, preamble, semente
  Vosk/Whisper, eco, aviso do motor Android, monitor com AEC/pré-roll/5 min, limpeza
  e cancelamento.
- `VoiceContinuityTest.java` (novo), `SystemSpeechTest.java` e
  `SpeechLabTrialTest.java` ampliados.

## 15. Rollback e revisão

Rollback: reverter os commits desta branch. `main`, banco, secrets, workflows,
permissões e OTA não foram alterados. A PR #60 permanece **draft** até:

1. CI `foundation` e `android-pr` concluir;
2. reteste físico no Motorola Edge 20/Android 14;
3. revisão independente do ChatGPT/Codex;
4. decisão explícita de integração por quem mantém o projeto.
