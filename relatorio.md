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
| 2 | 2 | 0 | 0 | 0 |

Dois testes físicos relatados pelo proprietário. CI aprovado não equivale a teste físico.

## Registro comparativo

| ID | Área / cenário | Resultado esperado | Preview (observado) | Definitiva (observado) | Impacto | Estado |
| --- | --- | --- | --- | --- | --- | --- |
| BH-001 | Voz / estado próprio | Resposta fundamentada sobre seu funcionamento | Falhou: não conseguiu formular resposta | Pendente | Média (preliminar) | Aguardando reteste |
| BH-002 | Google/Android offline | Reconhecer fala em idioma offline suportado | Falhou: idioma indisponível; serviço anunciado como disponível | Pendente | Média (preliminar) | Aguardando reteste |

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

## Áreas a verificar

- Reconhecimento de fala, idiomas e áudio.
- Alternância de cérebros e continuidade de contexto.
- Pesquisa online, ACBE e aprendizados.
- Desempenho, memória, estabilidade e interface.
- Outros cenários efetivamente relatados.

## Regras

Registrar também testes bem-sucedidos. Não inventar resultados nem classificar hipóteses como causas confirmadas. Não apagar resultados originais ao retestar. Se houver risco crítico de segurança ou perda de dados, sinalizar imediatamente. Este arquivo é documental e não autoriza alterações de código, publicação adicional ou mudança do OTA. Não incluir segredos ou dados pessoais desnecessários.
