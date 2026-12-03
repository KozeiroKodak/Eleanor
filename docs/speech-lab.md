# Core 31 — Laboratório de fala local

Defeito SL-01: não existia uma coleta reproduzível de referência humana para comparar Vosk, Whisper e Android Speech. Sem referência, confiança do motor e impressões isoladas não medem precisão e não permitem calibrar com segurança.

O Laboratório de fala executa um motor por vez com frases PT/EN/ES editáveis, calcula distância de edição normalizada por palavra e caractere (WER/CER), registra tempo total e conserva os diagnósticos existentes. Guarda no máximo 100 testes como texto e métricas em preferências privadas do aplicativo. Não salva PCM, gravação, identidade vocal, credenciais nem envia o histórico ao Supabase/GitHub. O modo Android com rede continua exigindo autorização explícita apenas para a sessão da tela.

Os resultados agregados são separados por motor e idioma. Eles não alteram pesos, não promovem automaticamente um motor e não provam qualidade geral; ruído, distância, aparelho, modelo e frase precisam permanecer controlados. A próxima calibração adaptativa só pode usar parâmetros declarativos depois de amostra suficiente e revisão humana. Critério inicial: mesma frase e ambiente, pelo menos 10 repetições por motor; promoção requer a matriz física do quality gate (30 turnos por cenário e redução relativa de WER >=10% sem regressão de latência/confiabilidade).

A nova entrada em Configurações é parte do core, portanto exige um único APK 0.1.30-alpha. O controle `speech_lab` entra no esquema UI v5 e poderá ser ordenado/ocultado por OTA assinada; módulos anteriores recebem o controle por migração compatível. Revisão r20 exige core 31. Rollback é uma nova versão superior; métricas locais permanecem até exclusão explícita pelo usuário.
