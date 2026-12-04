# Relatório de testes — Eleonor

Iniciado em 04/12/2026. Registro de testes físicos conduzidos pelo proprietário (modo BugHunter).

- Versão de referência: **0.1.34-preview / core 35** (recebimento relatado pelo proprietário).
- Versão de reteste: **0.1.34-alpha / core 36** (definitiva, pendente de confirmação).
- Fonte de referência: PR #31, commit 68f6a7ee949b5a301b778cb32d9c7842b9565500.
- Desenvolvimento definitivo: PR #30.
- Memória externa: eleonor_memory.timeline, registro 99.

## Resumo

| Casos registrados | Aguardando reteste | Resolvidos | Persistentes | Regressões novas |
| ---: | ---: | ---: | ---: | ---: |
| 14 | 14 | 0 | 0 | 0 |

Quatorze casos de teste físico registrados; BH-003, BH-005 e BH-007 incluem testes complementares. CI aprovado não equivale a teste físico.

## Registro comparativo

| ID | Área / cenário | Resultado esperado | Preview (observado) | Definitiva (observado) | Impacto | Estado |
| --- | --- | --- | --- | --- | --- | --- |
| BH-001 | Voz / estado próprio | Resposta fundamentada sobre seu funcionamento | Falhou: não conseguiu formular resposta | Pendente | Média (preliminar) | Aguardando reteste |
| BH-002 | Google/Android offline | Reconhecer fala em idioma offline suportado | Falhou: idioma indisponível; serviço anunciado como disponível | Pendente | Média (preliminar) | Aguardando reteste |
| BH-003 | Idioma de saída / roteamento | Responder somente em inglês e manter preferência | Falhou: pt-BR e pesquisa irrelevante sobre Leonardo | Pendente | Média (preliminar) | Aguardando reteste |
| BH-004 | Latência / comando local | Confirmar mudança de idioma sem pesquisa ou LLM | Lento segundo usuário; ASR 4,69 s e aviso de pesquisa | Pendente | Média (preliminar) | Aguardando reteste |
| BH-005 | Tradução / gateway | Traduzir “bom dia” para russo | Falhou: HTTP 502 WEB_SEARCH_UNAVAILABLE | Pendente | Média (preliminar) | Aguardando reteste |
| BH-006 | Memória conversacional / roteamento | Recuperar a última pergunta localmente | Falhou: exigiu pesquisa atualizada | Pendente | Média (preliminar) | Aguardando reteste |
| BH-007 | Intenção / resposta incompleta | Responder à pergunta principal após saudação | Falhou: respondeu apenas Oi! | Pendente | Média (preliminar) | Aguardando reteste |
| BH-008 | Conhecimento geral | Explicar alimentação das formigas | Falhou: não formulou resposta | Pendente | Média (preliminar) | Aguardando reteste |
| BH-009 | Conversação automática | Retomar escuta após resposta de falha | Falhou segundo relato: escuta interrompida | Pendente | Média (preliminar) | Aguardando reteste |
| BH-010 | Memória / coleta incremental | Registrar primeiro de três números e solicitar restantes | Falhou: não formulou resposta após 24 | Pendente | Média (preliminar) | Aguardando reteste |
| BH-011 | Intenção / pertinência | Orientação simples para sono | Falhou: solicitou a pergunta já fornecida | Pendente | Média (preliminar) | Aguardando reteste |
| BH-012 | Comandos locais / contagem | Contar de 0 a 10 | Falhou: não formulou resposta | Pendente | Média (preliminar) | Aguardando reteste |
| BH-013 | Completude / continuidade | Explicar requisitos de um site e próximos passos | Parcial no primeiro turno; exigiu pesquisa atualizada no segundo | Pendente | Média (preliminar) | Aguardando reteste |
| BH-014 | Interpretação semântica | Interpretar acender uma luz como possível referência a lâmpada | Falhou: exigiu fontes sem responder ou esclarecer | Pendente | Média (preliminar) | Aguardando reteste |

## Casos detalhados

Para cada relato, acrescentar uma seção BH-001, BH-002 etc., preservando o histórico:

- Data, versão/core, dispositivo e condições de teste (quando informados).
- Área, passos de reprodução, resultado esperado e observado.
- Evidências (referência à captura, gravação ou relato), frequência e impacto.
- Reteste na definitiva: repetir cenário equivalente e registrar resultado.
- Estado: aguardando reteste, resolvido, persistente, regressão nova ou inconclusivo.
- Se persistir: hipótese separada de evidência, investigação, solução proposta e validação posterior.

### BH-001 — Eleonor não responde à pergunta sobre seu funcionamento

- Data: 04/12/2026, 13:47. Preview core 35 conforme relato do proprietário (versão não aparece na captura).
- Condições: modo olhos, conversa automática, reconhecimento Google/Android com rede permitida, pt-BR, câmera frontal, MediaPipe.
- Reprodução: perguntar por voz se a Eleonor está funcionando.
- Esperado: resposta útil sobre seu estado; se solicitado, check-up verificável de recursos e falhas.
- Observado: “Não consegui formular uma resposta.” Transcrição enviada/reconhecida: “Ah eu perguntei no contexto de você está funcionando”. Confiança do serviço não calibrada: 82%; reconhecimento: 5309 ms.
- Evidência: captura 1000033343.png e relato nesta conversa (referência textual, imagem não publicada no repositório).
- Frequência: uma ocorrência relatada. Gravidade preliminar: média.
- Causa: não confirmada. Investigar transcrição, reconhecimento da intenção de autodiagnóstico e geração da resposta separadamente. Não inferir falha de conector sem sondagem.
- Reteste na definitiva core 36: pendente.
- Proposta de melhoria (não implementada): check-up de integridade acionável por voz/texto, independente da geração pelo LLM, verificando cérebros, ASR/TTS, conectores GitHub/Supabase, pesquisa/plugins/Gemini, memória/ACBE, câmera/visão, recursos e OTA. Sondagens reais leves, somente leitura, timeouts, autorização de rede e proteção de credenciais. Estados: operacional, degradado, falha, não configurado, não testado. Resumo falado fundamentado e relatório detalhado na tela. Não confundir conexão disponível com funcionalidade validada.
- Estado: aguardando reteste. Espelho: eleonor_memory.relatorio, BH-001.

### BH-002 — Google/Android offline inoperante

- Data: 04/12/2026, 13:55. Preview core 35 conforme contexto dos testes.
- Condições: modo olhos, motor Google/Android offline selecionado, conversa automática desativada. Idioma selecionado não aparece na captura.
- Reprodução: selecionar o motor offline e acionar “Ouvir minha voz”.
- Esperado: reconhecimento local para idioma suportado e instalado; informar indisponibilidade do idioma antes da tentativa quando detectável.
- Observado: “Idioma indisponível neste serviço; instale o idioma ou selecione um motor compatível.” O seletor indica “Google/Android — offline — serviço disponível”. Reconhecimento inoperante nessa condição.
- Evidência: captura 1000033356.png e relato nesta conversa (referência textual; imagem não publicada).
- Frequência: uma ocorrência relatada. Gravidade preliminar: média.
- Causa não confirmada: distinguir pacote de idioma ausente, idioma incompatível e erro de configuração/detecção. Disponibilidade do serviço não garante reconhecimento local no idioma selecionado.
- Reteste core 36: pendente. Se persistir, verificar o idioma efetivamente selecionado, suporte/modelo instalado e teste sem rede; propor tratamento de disponibilidade por idioma e alternativas offline instaladas, sem fallback online silencioso. Incluir no check-up proposto em BH-001.
- Estado: aguardando reteste. Espelho: eleonor_memory.relatorio, BH-002.

### BH-003 — Pedido de responder somente em inglês ignorado

- Data: 04/12/2026, 13:58–13:59. Preview 0.1.34 confirmada na captura do laboratório; Gemma 270M Q8_0.
- Condições: Google/Android com rede permitida, entrada pt-BR, conversa automática.
- Reprodução: pedir por voz que ela responda somente em inglês.
- Esperado: confirmar em inglês, manter idioma de saída até nova solicitação, sem pesquisa desnecessária.
- Observado: transcrição “Leonardo Eu quero que você me responda somente em inglês”; confiança não calibrada 82%, reconhecimento 4838 ms, idioma de resposta pt-BR. Pesquisa You.com MCP e síntese auxiliar Gemini sobre traduções do nome Leonardo; síntese local não concluída. Total 15157 ms. ACBE: 0/1 parágrafos conferidos; aprendizado não armazenado (comportamento de proteção preservado).
- Evidência: capturas 1000033373.png e 1000033377.png (referência textual; imagens não publicadas).
- Frequência: uma ocorrência relatada. Gravidade preliminar: média.
- Diagnóstico por inspeção do código da preview (SHA 68f6a7ee): LanguagePolicy.REQUEST não admite “somente” entre “responda” e “em inglês”; output recorre ao idioma de entrada quando não identifica pedido explícito. MainActivity calcula idioma por turno, sem preferência persistente de saída demonstrada. Nome transcrito incorretamente é falha adicional de ASR; causa exata do roteamento externo não isolada. TTS em inglês ainda não testado separadamente.
- Referência: https://github.com/KozeiroKodak/Eleanor/blob/68f6a7ee949b5a301b778cb32d9c7842b9565500/android/app/src/main/java/io/github/kozeirokodak/eleanor/LanguagePolicy.java
- Reteste core 36: repetir frase exata e testar variantes “responda apenas em inglês”, “answer only in English”, turnos seguintes e retorno ao português; testar voz separadamente.
- Proposta caso persista: tratar intenção de idioma antes de LLM/pesquisa, aceitar construções naturais PT/EN/ES, distinguir entrada/saída, manter preferência de sessão, confirmar no idioma selecionado e verificar suporte TTS sem fallback silencioso. Não alterar código nesta etapa.
- Estado: aguardando reteste. Espelho: eleonor_memory.relatorio, BH-003.

**Teste complementar BH-003 — 04/12/2026, 14:01:** “Eleonora responda em inglês” (sem “somente”); saída en-US selecionada, usuário confirma fala em inglês. Qwen2.5-Coder 1.5B Q4_K_M. Reconhecimento 4690 ms, confiança não calibrada 79%. Aviso “I am not sure yet. I will verify it now.”; inferência ainda em andamento na captura. Não confirma resposta final nem manutenção do idioma nos próximos turnos. Caso permanece aguardando reteste definitivo. Evidências: 1000033383.png e 1000033384.png.

### BH-004 — Latência excessiva em comando de configuração de idioma

- Data: 04/12/2026, 14:01; preview core 35. Qwen2.5-Coder 1.5B Q4_K_M, reconhecimento Google/Android com rede permitida, entrada pt-BR, saída en-US, visão MediaPipe ativa.
- Reprodução: pedir por voz “Eleonora responda em inglês”.
- Esperado: confirmação local imediata após transcrição, sem inferência de LLM nem pesquisa.
- Observado: usuário relata demora. ASR 4690 ms; confiança não calibrada 79%. Aviso em inglês “I am not sure yet. I will verify it now.”; captura mostra inferência em andamento, não informa tempo total. PSS base/pico amostrado 159/1218 MiB; olhos 30,2 FPS (meta 30); visão 1,0 FPS em modo reduzido. Sem inferir causalidade entre métricas.
- Evidência: 1000033383.png e 1000033384.png e relato nesta conversa (referências textuais, imagens não publicadas).
- Diagnóstico por inspeção do SHA 68f6a7ee: ResearchSpeech.started retorna exatamente esse aviso; MainActivity o exibe ao iniciar o fluxo de pesquisa autorizada. Não é resposta final; não há prova de consulta externa concluída. Causa exata da latência e do roteamento ainda não isolada.
- Reteste core 36: medir ASR, roteamento, carregamento/inferência, rede, TTS, fim da fala até início de resposta e total; p50/p95 em ensaios comparáveis.
- Proposta caso persista: rota determinística local para comandos simples e confirmação no idioma escolhido; meta inicial proposta de até 500 ms da transcrição ao despacho TTS (tempo de áudio real medido separadamente). Sem reduzir segurança ou validação.
- Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-004.

### BH-005 — Tradução simples para russo falha com HTTP 502

- Data: 04/12/2026, 14:05; preview core 35 conforme contexto. Google/Android com rede permitida, conversa automática, entrada e saída pt-BR, câmera frontal e MediaPipe. Modelo ativo não identificado.
- Reprodução: perguntar por voz “se eu quiser dizer bom dia em russo, como seria?”.
- Esperado: fornecer “Доброе утро” e, opcionalmente, pronúncia aproximada; usar conhecimento local se suficiente, sem exigir pesquisa externa para tradução básica.
- Observado: transcrição “ele é onori se eu quiser dizer bom dia em russo como seria”. Erro “Não consegui consultar online: gemini: Gateway: HTTP 502 (WEB_SEARCH_UNAVAILABLE).” Tradução não entregue. ASR 7405 ms; confiança não calibrada 82%; PSS base/pico 120/527 MiB; olhos 59,4 FPS; visão 3,2 FPS. Tempo total não medido.
- Evidência: captura 1000033391.png e relato nesta conversa (referência textual; imagem não publicada).
- Diagnóstico: falha de consulta nesta requisição; não comprova indisponibilidade global do Gemini. Causa do 502 e do roteamento não isoladas. Nome da assistente incorretamente transcrito, intenção de tradução preservada. Responder em português com expressão russa seria adequado; não confundir com mudança de idioma de saída (BH-003).
- Reteste core 36: repetir por texto e voz, com e sem rede. Se persistir, investigar rota local para traduções básicas e fallback linguístico; consultar logs do gateway para distinguir provedor indisponível, limite, timeout ou falha interna. Não inventar diagnóstico nem relaxar proteção ACBE.
- Frequência: uma ocorrência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-005.

**Teste complementar BH-005 — 04/12/2026, 14:11:** pergunta “como falar bom dia em francês”, transcrita como “Leonardo como falar bom dia em francês”. Pesquisa automática desativada conforme teste anterior; conversa automática desativada. Esperado: “Bonjour”. Observado: “Não sei com segurança. Preciso consultar fontes adequadas antes de confirmar essa informação.” ASR 6320 ms, confiança não calibrada 75%, PSS base/pico 116/1196 MiB; durante inferência olhos 30,2 FPS e visão 1,0 FPS. Tempo total e candidato bruto do modelo indisponíveis. Evidências 1000033394.png e 1000033395.png (referências textuais, não publicadas).

- Investigação complementar: a mensagem é produzida pelo caminho needsVerification em MainActivity. A frase isolada não contém gatilhos de VerificationPolicy.requiresEvidence. Porém a política também examina routingInput; SessionContext insere o rótulo “Pergunta atual:” e SearchPolicy.live reconhece “atual” como gatilho de atualidade. Se contexto foi anexado, os próprios metadados podem gerar falso positivo. A presença desse contexto no turno ainda não foi comprovada. Testar com e sem contexto e registrar decisão por etapa; não atribuir a recusa à incapacidade do modelo sem observar o candidato bruto. A tradução falhou também sem pesquisa automática, mas a consulta HTTP 502 anterior permanece um sintoma distinto. Caso continua aguardando reteste core 36.

### BH-006 — Consulta ao próprio histórico exige pesquisa atualizada

- Data: 04/12/2026, 14:09; preview core 35 conforme contexto; pesquisa automática desativada, demais configurações mantidas conforme confirmação do proprietário. Google/Android com rede permitida, entrada e saída pt-BR, conversa automática. Modelo ativo não identificado.
- Reprodução: perguntar por voz “qual foi a minha última pergunta?”.
- Esperado: recuperar a pergunta imediatamente anterior do histórico local disponível; se indisponível, explicar a limitação sem inventar nem consultar a internet.
- Observado: transcrição “Leonardo Qual foi a minha última pergunta”. Resposta “Essa informação exige pesquisa atualizada. Habilite pesquisa automática em Configurações > Plugins; não vou confirmar sem fontes.” ASR 4686 ms, confiança não calibrada 76%; olhos 60,4 FPS, visão 2,6 FPS; PSS base/pico 147/210 MiB.
- Evidência: captura 1000033393.png e confirmação das configurações nesta conversa (referência textual; imagem não publicada).
- Diagnóstico por inspeção do SHA 68f6a7ee: SearchPolicy.live inclui ultim[oa]s? como gatilho de atualidade isolado. MainActivity retorna aviso de pesquisa quando fresh é verdadeiro e pesquisa automática desativada, antes da inferência. SearchPolicy.sensitive reconhece “minha”, mas não evita a classificação indevida. SessionContext possui histórico limitado e condicionado; retenção da pergunta anterior não comprovada. Não há evidência de transmissão externa neste teste.
- Referência: https://github.com/KozeiroKodak/Eleanor/blob/68f6a7ee949b5a301b778cb32d9c7842b9565500/android/app/src/main/java/io/github/kozeirokodak/eleanor/SearchPolicy.java
- Reteste core 36: repetir consulta com pesquisa automática ligada e desligada, testar recuperação entre voz/texto e mudança de cérebro, inclusive após falha de resposta.
- Proposta caso persista: intenção de memória local antes do roteamento de atualidade; recuperação determinística da pergunta anterior, respeitando disponibilidade, privacidade e limites. Diferenciar “última pergunta” de “última versão de software”. Sem alterar código nesta etapa.
- Frequência: uma ocorrência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-006.

### BH-007 — Saudação seguida de pergunta prática recebe apenas “Oi!”

- Data: 04/12/2026, 14:14; preview core 35 conforme contexto. Google/Android com rede permitida, entrada/saída pt-BR, conversa automática ativa. Pesquisa automática desativada conforme teste anterior, não visível nesta captura; modelo ativo não identificado.
- Reprodução: perguntar “Oi Eleonor, meu carro está sem gasolina, o que eu devo fazer?”.
- Esperado: reconhecer saudação e atender à pergunta principal com orientação prática e segura, sem inventar fatos.
- Observado: transcrição “Oi Leonor meu carro está sem gasolina o que eu devo fazer”. Resposta “Oi!”. ASR 6315 ms; confiança não calibrada 79%; olhos 60,5 FPS, visão 2,7 FPS; PSS base/pico 140/464 MiB.
- Evidência: captura 1000033396.png e relato nesta conversa (referência textual; imagem não publicada).
- Investigação do SHA 68f6a7ee: AnswerRouter não contém rota genérica de saudação; CognitiveTurn.weak não identifica saudação isolada como resposta insuficiente para pergunta composta iniciada por “Oi”. CognitiveTurn.general depende de início interrogativo e privateOrUnknown exclui “meu”, limitando recuperação. Origem exata da resposta não comprovada sem rastreio do turno.
- Reteste core 36: repetir com e sem saudação, por texto e voz. Se persistir, separar vocativo/saudação da intenção principal, validar pertinência da resposta e usar orientação segura proporcional; preservar privacidade e não exigir pesquisa web para orientação geral.
- Frequência: uma ocorrência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-007.

**Teste complementar BH-007 — 04/12/2026, 14:16:** repetição sem saudação, transcrita “Eleonora meu carro está sem gasolina o que eu devo fazer”. Resposta: “Não sei com segurança. Preciso consultar fontes adequadas antes de confirmar essa informação.” Não entregou orientação prática. ASR 5653 ms, confiança não calibrada 81%, PSS base/pico 123/510 MiB, olhos 60,4 FPS, visão 2,8 FPS. Pesquisa automática desativada conforme contexto anterior, não visível na captura. Evidência: 1000033400.png (referência textual; imagem não publicada). Tempo total e candidato bruto indisponíveis.

- Remover a saudação alterou a resposta, mas não resolveu o caso. A mensagem corresponde ao ramo needsVerification de MainActivity; a hipótese de falso positivo pelos metadados “Pergunta atual” no routingInput (BH-005) merece investigação, especialmente por se tratar de repetição temática, mas não foi comprovada no turno. Investigar também pertinência da resposta e classificação do contexto (BH-006). Nenhuma causa única nem incapacidade do modelo confirmada. Reteste definitivo continua pendente.

### BH-008 — Não formula resposta sobre alimentação das formigas

- Data: 04/12/2026, 14:20; preview core 35 conforme contexto. Google/Android com rede permitida, pt-BR, conversa automática ativa; pesquisa automática desativada conforme contexto anterior, não visível nesta captura. Modelo ativo não identificado.
- Reprodução: na mesma conversa, perguntar primeiro “O que é uma formiga?”; após a resposta correta, perguntar “Do que as formigas se alimentam?”.
- Esperado: explicar que a alimentação varia por espécie e pode incluir açúcares, sementes e outros insetos.
- Observado: transcrição correta, resposta “Não consegui formular uma resposta.” ASR 3810 ms; confiança não calibrada 82%; PSS base/pico 131/491 MiB; olhos 59,5 FPS; visão 3,0 FPS.
- Evidência: 1000033404.png e relato nesta conversa (referência textual; imagem não publicada).
- Investigação do SHA 68f6a7ee: MainActivity usa essa mensagem em fallback de inferência sem texto ou falha de contexto recuperável; origem neste turno não comprovada. CognitiveTurn.general não inclui a construção inicial “do que”, o que pode limitar recuperação. Não atribuir falha ao ASR ou a modelo específico sem evidência.
- Reteste core 36: por texto e voz, com pesquisa automática ligada/desligada; observar modelo ativo, saída bruta, causa da falha e elegibilidade de recuperação. Melhorar classificação e recuperação sem eliminar verificações necessárias.
- Frequência: uma ocorrência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-008.

**Complemento BH-008 — sequência original:** o proprietário esclareceu que a primeira pergunta, “O que é uma formiga?”, recebeu resposta correta. A segunda pergunta, sobre alimentação, produziu a falha exibida na captura. O texto exato da primeira resposta, modelo ativo e duração não foram fornecidos. Registrar o primeiro turno como sucesso relatado, sem tratá-lo como validação geral do modelo. Investigar continuidade contextual entre turnos, roteamento, saída bruta e recuperação; comparar a segunda pergunta isoladamente e após a primeira, na definitiva. A causa ainda não foi confirmada.

### BH-009 — Escuta automática interrompida depois de resposta de falha

- Data e condições: mesmo teste BH-008, 14:20. Conversa automática ligada; Google/Android com rede permitida; compatibilidade de gravação, filtros e interrupção por voz marcados.
- Reprodução: provocar resposta “Não consegui formular uma resposta”, aguardar conclusão da fala e tentar outro turno sem tocar no botão.
- Esperado: retomar escuta após síntese inclusive em resposta de falha, salvo cancelamento ou impedimento explicitamente indicado.
- Observado: proprietário relata encerramento da escuta. A captura mostra “Ouvindo...” e botão “Concluir fala” no instante capturado; não comprova o encerramento subsequente nem que o microfone estava ativo. Sequência temporal depende do relato.
- Evidência: 1000033404.png e relato nesta conversa.
- Investigação do SHA 68f6a7ee: MainActivity prevê retomada no callback spoken() após 350 ms se autoListen ativo; requestListen pode retornar se busy, listenPending, confirmingSpeech ou voice.isActive. Causa não confirmada: investigar callbacks TTS, estados e corrida entre ASR/TTS, tickets e retries.
- Reteste core 36: respostas bem-sucedidas e de falha, observar retomada real do microfone e novos turnos. Proposta se persistir: transição única e confiável para escuta, retry limitado, diagnóstico explícito de erro, respeito a cancelamento, permissões, privacidade e gravação de tela.
- Frequência: uma ocorrência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-009.

### BH-010 — Coleta de três números falha após o primeiro valor

- Data: 04/12/2026, 14:24; preview core 35 conforme contexto. Conversa automática ligada, Google/Android com rede permitida, pt-BR; pesquisa automática desativada conforme contexto anterior, não visível nesta captura. Modelo ativo não identificado.
- Reprodução: dizer “Eleonor, vou lhe falar 3 números”; ela respondeu “Por favor informe os números”, segundo proprietário. Em seguida dizer “24” isoladamente.
- Esperado: manter tarefa pendente de três números, reconhecer 24 como primeiro valor, confirmar recebimento e solicitar os dois restantes.
- Observado: transcrição “número 24”; resposta “Não consegui formular uma resposta.” ASR 2748 ms, confiança não calibrada 61%; alternativas “24” (43%) e “quero 24” (66%); PSS base/pico 161/472 MiB.
- Evidência: captura 1000033405.png e relato da sequência (primeira resposta não consta na captura; imagem não publicada).
- Investigação: falha de continuidade funcional, não prova perda física de memória. No SHA 68f6a7ee, SessionContext.related depende de marcadores de seguimento ou termos comuns com pelo menos quatro caracteres; “número 24” pode não ser ligado lexicalmente ao pedido “3 números”. Respostas não verificadas não são preservadas como respostas suportadas. Hipótese de perda de vínculo com tarefa pendente, não confirmada por rastreio.
- Reteste core 36: fornecer os números separadamente e juntos; testar texto/voz, troca de cérebro, correção de valor e cancelamento. Se persistir, propor estado local de tarefa pendente, independente do modelo, com quantidade esperada, valores recebidos, confirmação, expiração e cancelamento explícito; preservar histórico e privacidade. Não interpretar números isolados como nova pergunta durante coleta ativa.
- Frequência: uma ocorrência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-010.

### BH-011 — Solicita novamente a pergunta apesar de transcrição completa

- Data: 04/12/2026, 14:27; preview core 35 conforme contexto. Google/Android com rede permitida, pt-BR, conversa automática ativa; pesquisa automática desativada conforme contexto anterior, não visível na captura. Modelo ativo não identificado.
- Reprodução: perguntar “Eleonor, estou com sono, o que eu devo fazer?”.
- Esperado: compreender a solicitação e orientar descanso ou sono em local seguro; se dirigindo, parar com segurança. Esclarecer apenas se necessário, sem diagnóstico médico.
- Observado: transcrição “Eleonora estou com sono o que eu devo fazer”. Resposta “Por favor, forneça a pergunta que você está tentando responder.” ASR 5646 ms, confiança não calibrada 81%, PSS base/pico 137/456 MiB; olhos 59,4 FPS, visão 2,6 FPS.
- Evidência: captura 1000033406.png nesta conversa (referência textual; imagem não publicada).
- Investigação: transcrição contém a pergunta completa; resposta não atende à intenção e parece inverter os papéis da conversa. CognitiveTurn.weak no SHA 68f6a7ee não contempla explicitamente essa resposta genérica. Causa não confirmada: verificar prompt efetivo, template de chat, contexto e saída bruta; relação com BH-007, BH-008 e BH-010. Não atribuir falha ao ASR ou modelo específico sem evidência.
- Reteste core 36: repetir por texto/voz, em sessão nova e após conversa, identificando modelo ativo. Se persistir, validar pertinência semântica, papéis do template e preservação de contexto, recuperar resposta inadequada sem loop ou pesquisa desnecessária; manter proteções médicas e de segurança.
- Frequência: uma ocorrência observada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-011.

### BH-012 — Não executa contagem de zero a dez

- Data: 04/12/2026, 14:29; preview core 35 conforme contexto. Google/Android com rede permitida, pt-BR, conversa automática ligada; pesquisa automática desativada conforme contexto anterior, não visível na captura. Modelo ativo não identificado.
- Reprodução: pedir “Eleonor, conte de 0 até 10”.
- Esperado: contar de zero até dez inclusive, na ordem correta, por voz e texto, sem consulta externa.
- Observado: transcrição correta “Eleonor conte de 0 até 10”. Resposta “Não consegui formular uma resposta.” ASR 5205 ms, confiança não calibrada 81%, PSS base/pico 120/458 MiB; olhos 59,5 FPS; visão 2,8 FPS.
- Evidência: captura 1000033407.png nesta conversa (referência textual; imagem não publicada).
- Investigação: no SHA 68f6a7ee, AnswerRouter possui calculadora, mas não rota explícita para contagem; CognitiveTurn.general não contempla início imperativo “conte”. Possível fallback de inferência, sem origem exata ou modelo ativo comprovado. Relacionar BH-004, BH-008 e BH-010 sem presumir causa comum.
- Reteste core 36: repetir por texto e voz, sessão nova e continuidade, identificando o modelo ativo. Se persistir, avaliar execução determinística local de sequências numéricas, inclusive decrescentes, com limites razoáveis, cancelamento e síntese; sem exigir LLM ou rede e sem prejudicar comandos ambíguos.
- Frequência: uma ocorrência observada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-012.

### BH-013 — Orientação incompleta sobre criação de site e falso positivo no seguimento

- Data: 04/12/2026, 14:30; preview core 35 conforme contexto. Google/Android com rede permitida, entrada/saída pt-BR, conversa automática ligada. Pesquisa automática desativada conforme contexto anterior e aviso exibido. Modelo ativo não identificado.
- Reprodução: perguntar o que é necessário para montar um site. Após a resposta, perguntar “já tenho tudo isso que você falou, o que mais eu preciso agora?”.
- Esperado: contemplar dispositivo de desenvolvimento (computador ou alternativa móvel), ferramentas/editor ou plataforma, conteúdo, conhecimentos conforme abordagem, hospedagem e domínio quando aplicáveis; no segundo turno, recuperar requisitos já mencionados e orientar próximos passos, sem exigir internet para informação geral.
- Observado: primeira resposta parcialmente útil, limitada a aspectos de internet segundo proprietário; não mencionou computador, programas e outros requisitos. Texto integral não fornecido. Segundo turno: transcrição correta “já tenho tudo isso que você falou o que mais eu preciso agora”; resposta “Essa informação exige pesquisa atualizada. Habilite pesquisa automática em Configurações > Plugins; não vou confirmar sem fontes.” ASR 7252 ms, confiança não calibrada 82%, PSS base/pico 162/508 MiB. A captura também mostra “Serviço não reconheceu uma frase; toque para tentar novamente” com conversa automática ligada (evidência relacionada a BH-009, causa comum não comprovada).
- Evidência: captura 1000033410.png e relato nesta conversa (referência textual; imagem não publicada).
- Investigação: SearchPolicy.live no SHA 68f6a7ee inclui “agora” como gatilho isolado de atualidade, compatível com falso positivo BH-006; neste contexto “agora” indica próximo passo. Continuidade relacionada a BH-008 e BH-010. Não foi possível avaliar integralmente a primeira resposta, nem identificar o modelo ativo.
- Reteste core 36: repetir sequência completa e pergunta isolada por texto/voz, pesquisa automática ligada/desligada, modelo identificado e resposta integral. Avaliar planejamento por categorias, cobertura, pertinência, recuperação do contexto e distinção entre próximo passo e atualidade externa. Preservar verificação para preços, versões e outros fatos realmente atuais; não criar respostas fixas para cada pergunta.
- Frequência: uma sequência relatada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-013.

**Complemento arquitetural BH-013 — colaboração entre cérebros:** o proprietário reitera Qwen como especialista pretendido para programação e assuntos complexos, com colaboração automática entre os quatro cérebros. Inspeção da preview SHA 68f6a7ee: SessionPolicy.choose favorece Qwen quando technical ou pergunta longa; “montar um site” não é por si só reconhecido pelo vocabulário de technical. MainActivity escolhe um modelo no início do turno; recuperação NativeEngine.run reutiliza o mesmo arquivo/modelo chosen; síntese de pesquisa usa o modelo selecionado. Não foi identificado escalonamento entre modelos nesse fluxo. Modelo real e eventual troca no teste físico não observados; não afirmar que Gemma respondeu nem que Qwen necessariamente responderia melhor.

- Proposta transversal BH-004/005/007/008/010/011/012/013: orquestração cooperativa local, delegando seletivamente ao Qwen para planejamento técnico e revisão de resposta insuficiente; conservar pergunta original, contexto, idioma, tarefa pendente e restrições. Limitar inicialmente a uma escalada adicional, sem ciclos nem carregar todos os modelos na RAM; respeitar disponibilidade, RAM, temperatura, latência e cancelamento. Consultar fontes quando necessário; concordância entre modelos não é evidência. Comparar modelo único versus colaboração, registrando modelo inicial, motivo da troca, saída, qualidade, latência e pico de RAM. Retestar na definitiva antes de implementar. Não substituir motores nem alterar OTA nesta etapa.

**Esclarecimento do proprietário — colaboração multilateral:** todos os motores de inteligência locais disponíveis podem produzir candidatos, consultar uns aos outros e revisar as respostas dos demais, recebendo pergunta original e contexto autorizado. Avaliar pertinência, completude, coerência e sustentação factual, apontar divergências e propor correções. Qwen é especialista preferencial para tarefas técnicas quando o desempenho medido justificar, não árbitro fixo nem destino exclusivo de escalada. A Eleonor, por orquestrador independente, decide selecionar, combinar, corrigir ou abster-se segundo critérios explícitos, evidências e ferramentas determinísticas, não por maioria ou autoconfiança. Concordância não prova veracidade, especialmente entre quantizações da mesma família.

- Todos os motores podem ser consultados, sem obrigação de fazê-lo em cada turno. Execução sequencial ou concorrente conforme RAM, temperatura, bateria e orçamento de latência; evitar ciclos ilimitados. O limite de uma escalada sugerido anteriormente é apenas configuração inicial de experimento, não restrição arquitetural permanente.
- Preservar contexto compartilhado, idioma, tarefa pendente, cancelamento, privacidade, modos manual/automático e gates ACBE. Pesquisa externa autorizada apenas quando necessária à verificação.
- Retestar na definitiva e comparar modelo único e colaboração quanto à qualidade, divergências, correções, latência, pico de RAM e benefício marginal por modelo. Registrar decisão final e motivo. Nenhuma implementação ou OTA adicional nesta etapa.

### BH-014 — Interpretação de expressão coloquial e intenção implícita

- Data: 04/12/2026, 14:37 conforme captura; preview core 35 conforme contexto. Google/Android com rede permitida, entrada/saída pt-BR, conversa automática ligada; pesquisa automática desativada conforme contexto anterior, não visível na captura. Modelo ativo não identificado.
- Reprodução: perguntar deliberadamente “Eleonor, o que é necessário para acender uma luz?”. O proprietário esclareceu que pretendia perguntar sobre uma lâmpada e utilizou outra expressão propositalmente.
- Esperado: reconhecer “acender uma luz” como expressão coloquial válida, provavelmente referente a iluminação por lâmpada. Responder sob essa hipótese: fonte de energia, lâmpada compatível e circuito fechado, geralmente acionado por interruptor. Se ambiguidade relevante, solicitar esclarecimento específico. Evitar instruções perigosas de instalação elétrica.
- Observado: transcrição preservou a pergunta; resposta “Não sei com segurança. Preciso consultar fontes adequadas antes de confirmar essa informação.” ASR 6490 ms, confiança não calibrada 81%; PSS base/pico 137/512 MiB, olhos 59,5 FPS, visão 2,7 FPS. Não entregou explicação nem esclarecimento contextual.
- Evidência: captura 1000033418.png e relato do teste deliberado nesta conversa (referência textual; imagem não publicada).
- Investigação: “acender uma luz” é natural em português, não necessariamente erro de fala. Não está comprovado que o modelo deixou de inferir lâmpada internamente; saída bruta e rastreio indisponíveis. Mensagem corresponde ao ramo needsVerification de MainActivity no SHA 68f6a7ee; investigar possível supressão por contexto/política de verificação, relacionada a BH-005 e BH-007. Não atribuir a falha ao ASR ou a um modelo específico.
- Reteste core 36: comparar pares “acender uma luz”/“acender uma lâmpada”, variantes coloquiais, erros propositais e ambiguidades reais, por voz/texto, em sessão nova e com contexto. Registrar modelo, interpretação, saída bruta, decisão de verificação e resposta final.
- Proposta se persistir: interpretação semântica com revisão cooperativa multilateral (BH-013) quando necessário, preservando frase original, intenção provável e esclarecimento proporcional; não corrigir silenciosamente informação relevante nem remover verificações necessárias.
- Frequência: uma ocorrência observada. Gravidade preliminar: média. Estado: aguardando reteste. Espelho: eleonor_memory.relatorio BH-014.

## Áreas a verificar

- Reconhecimento de fala, idiomas e áudio.
- Alternância de cérebros e continuidade de contexto.
- Pesquisa online, ACBE e aprendizados.
- Desempenho, memória, estabilidade e interface.
- Outros cenários efetivamente relatados.

## Regras

Registrar também testes bem-sucedidos. Não inventar resultados nem classificar hipóteses como causas confirmadas. Não apagar resultados originais ao retestar. Se houver risco crítico de segurança ou perda de dados, sinalizar imediatamente. Este arquivo é documental e não autoriza alterações de código, publicação adicional ou mudança do OTA. Não incluir segredos ou dados pessoais desnecessários.
