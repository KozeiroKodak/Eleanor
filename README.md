# Eleanor

Robô de companhia com inteligência local. Projeto independente, offline-first, com aplicativo Android, inferência local, voz, visão, pesquisa auxiliar autenticada e atualização modular assinada.

## Hardware alvo
- Desenvolvimento e primeiro teste: Moto Edge 20 5G (Android).
- Aceite final: Moto E20 (Mondongo), com orçamento de memória próprio.
- Arduino Leonardo e Uno R3, inicialmente simulados.
- Nenhuma compra de componentes é pressuposta; HD/hub são opcionais e sujeitos a testes.

## Estrutura
- `android/`: aplicação e interface.
- `brain/`: cognição, inferência, memória e personalidade.
- `perception/`: visão e voz.
- `hardware/`: firmwares e protocolo.
- `storage/`: persistência local.
- `diagnostics/`: diagnóstico de dispositivos.
- `tests/`: testes automatizados.
- `docs/`: decisões e planejamento.

Distribuição: [Eleanor-ota](https://github.com/KozeiroKodak/Eleanor-ota). O canal alpha publica um APK universal assinado para Android 10+ e conteúdo declarativo assinado sem recompilar o APK quando a mudança permitir.

## Desenvolvimento
Execute `python -m unittest discover -s tests -v` na raiz. O workflow **Update** valida código, módulos e gateway. Pull requests que alteram o núcleo Android também compilam Java, executam testes unitários e lint antes do merge. A avaliação cerebral possui gate próprio e a publicação OTA exige ambos os workflows no commit exato.

Gemma 3 270M Instruct Q4_K_M é o padrão inicial, Q8_0 e Qwen são alternativas condicionadas à memória. O Android usa llama.cpp, Vosk/Whisper/serviços Android e visão sob demanda. Supabase/Gemini são opcionais: o laboratório local continua funcionando sem conta ou rede. Firmware Arduino e validação física completa permanecem pendentes.

## Privacidade
Não publique gravações, imagens, memórias pessoais, credenciais, keystores, dumps de dispositivos ou pesos de modelos. Consulte [PRIVACY.md](PRIVACY.md), [SECURITY.md](SECURITY.md), [LICENSE](LICENSE) e [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

O cliente OTA valida identidade, versão, tamanho, SHA-256 e certificado do APK, preserva downloads interrompidos e solicita consentimento ao Android. Os testes automatizados não substituem o teste físico no Moto E20.
