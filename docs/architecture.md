# Arquitetura atual e limites

Moto Edge 20 5G → ambiente de desenvolvimento. Moto E20 → alvo final. Nenhum segundo celular como nó permanente.

Princípios implementados: offline-first, módulos declarativos assinados, UI responsiva, áudio/visão sob demanda, inferência quantizada e supervisão de RAM/temperatura. O contexto de sessão permanece curto, volátil, comum a texto/voz e independente do cérebro. O ACBE persiste somente conhecimento sustentado por evidências em SQLite privado; não é memória pessoal nem treinamento de pesos. Não confundir armazenamento externo com RAM e não exigir root.

Leonardo e Uno R3 ficam atrás de uma interface de transporte substituível. Simulação deve preceder hardware. Comandos físicos passam por validação, limites e watchdog. Falha de comunicação implica estado seguro. USB OTG, alimentação e uso simultâneo de HD ainda precisam de validação física.

A atualização consome o manifesto alpha de Eleanor-ota, valida versão, tamanho, hash, pacote e certificado Android, retoma o mesmo artefato e instala somente com consentimento. O conteúdo declarativo usa assinatura vinculada ao certificado do APK, revisão monotônica e rollback de uma revisão. Supabase exclusivo existe para o gateway e para continuidade externa, mas não é requisito do cérebro local.

Identificador Android: `io.github.kozeirokodak.eleanor`. O núcleo 34 corresponde a `0.1.33-alpha`. O aplicativo usa Java/JNI, SQLite, llama.cpp, Gemma/Qwen, Vosk/Whisper e componentes Android. O APK continua universal para as quatro ABIs; divisão por ABI não faz parte desta etapa. Licenças de terceiros estão inventariadas, e hardware Arduino continua planejado.
