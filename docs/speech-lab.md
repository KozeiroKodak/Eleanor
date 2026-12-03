# Core 31/32 — Laboratório de fala local

Defeito SL-01: não existia uma coleta reproduzível de referência humana para comparar Vosk, Whisper e Android Speech. Sem referência, confiança do motor e impressões isoladas não medem precisão e não permitem calibrar com segurança.

O Laboratório de fala executa um motor por vez com frases PT/EN/ES editáveis, calcula distância de edição normalizada por palavra e caractere (WER/CER), registra tempo total e conserva os diagnósticos existentes. Guarda no máximo 100 testes como texto e métricas em preferências privadas do aplicativo. Não salva PCM, gravação, identidade vocal, credenciais nem envia o histórico ao Supabase/GitHub. O modo Android com rede continua exigindo autorização explícita apenas para a sessão da tela.

Os resultados agregados são separados por motor e idioma. Eles não alteram pesos, não promovem automaticamente um motor e não provam qualidade geral; ruído, distância, aparelho, modelo e frase precisam permanecer controlados. A próxima calibração adaptativa só pode usar parâmetros declarativos depois de amostra suficiente e revisão humana. Critério inicial: mesma frase e ambiente, pelo menos 10 repetições por motor; promoção requer a matriz física do quality gate (30 turnos por cenário e redução relativa de WER >=10% sem regressão de latência/confiabilidade).

A entrada em Configurações nasceu no core 31. O core 32 restaura os controles quando a tela é interrompida e informa falha real de persistência em vez de declarar que o histórico foi salvo. O controle `speech_lab` permanece ordenável/ocultável por OTA assinada. Revisão r20 exige core 31. Métricas locais permanecem até exclusão explícita pelo usuário.

## Core 33

Immutable attempt metadata, structured terminal outcomes, controls locked during capture/persistence, explicit timeout and interruption, private SQLite transactional migration of legacy history (up to 5000 records, no silent eviction). Legacy and current populations remain separate. WER/CER conditional on text; delivery denominator includes no-match, technical errors and timeouts, excludes cancellation/interruption/unavailability. p50/p95 for successful attempts. Context includes environment, device, engine/model, locale and configuration. No audio or upload; no automatic calibration. Physical tests remain necessary.

A métrica original sem diacríticos permanece; WER/CER estrito preserva acentos. O relatório não atribui WER lexical a falhas técnicas ou a silêncio não confirmado. Modelo ausente é indisponibilidade registrada; permissão negada antes de iniciar não entra nas tentativas válidas.
