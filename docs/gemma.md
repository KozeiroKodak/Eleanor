# Primeiro ensaio cerebral — Gemma 3 270M IT

Importe primeiro Q4_K_M (253 MB), depois Q8_0 (292 MB) para comparar. Obtenha os arquivos em https://huggingface.co/bartowski/google_gemma-3-270m-it-GGUF . Licença Gemma: https://ai.google.dev/gemma/terms . Os pesos não são redistribuídos pelo projeto.

A interface Android usa seletor de arquivos, verifica SHA-256 e copia de forma atômica para a pasta privada do app. O modelo é carregado e liberado a cada mensagem; CPU, mmap, 4 threads, contexto 2048 e saída de até 96 tokens. A inferência ocorre fora da thread de interface. O botão de cancelamento atua cooperativamente durante a avaliação, não interrompe imediatamente o carregamento inicial.

Nesta fase cada mensagem é independente. Não há aprendizagem, memória conversacional, voz, visão, Arduino ou atualização automática em segundo plano. A consulta OTA manual usa internet; inferência permanece offline. O primeiro APK será distribuído pelo canal Eleanor-ota após assinatura e CI. O APK arm64-v8a é inicialmente para o Edge 20; o E20 precisa de auditoria de ABI e RAM antes do aceite.

Teste no aparelho: importar Q4, ativar modo avião, perguntar a capital do Brasil e pedir uma frase curta, repetir cinco vezes. Registrar latência até primeiro token, tempo total e RAM/PSS antes/depois, além de observar travamentos. PSS antes/depois não representa pico real. Comparar Q8 apenas após Q4 estável. O teste CI em Linux prova execução do mesmo núcleo com pesos reais, não desempenho em Android. A origem original Google safetensors fica para depois.

OTA: botão Verificar atualização OTA, validação do manifesto, versão, pacote, hash, tamanho e certificado instalado; instalação requer consentimento Android. Teste físico de atualização entre duas versões ainda pendente.
