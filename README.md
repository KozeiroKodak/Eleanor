# Eleanor

Robô de companhia com inteligência local. Projeto independente, offline-first, em fase de integração experimental do primeiro modelo.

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

Distribuição: [Eleanor-ota](https://github.com/KozeiroKodak/Eleanor-ota). Canal alpha, sem APK publicado por enquanto.

## Desenvolvimento
Execute `python -m unittest discover -s tests -v` na raiz. O workflow **Update** valida a infraestrutura, compila o laboratório e executa inferência real em Linux em pushes e pull requests e pode ser disparado manualmente.

Gemma 3 270M Instruct Q4_K_M é o padrão inicial, Q8_0 é alternativa. O laboratório Android usa inferência local via llama.cpp. Firmware e demais subsistemas ainda estão pendentes. Veja [guia do teste](docs/gemma.md). Nenhuma dependência de Supabase ou API externa é necessária para funcionamento local.

## Privacidade
Não publique gravações, imagens, memórias pessoais, credenciais, keystores, dumps de dispositivos ou pesos de modelos sem verificar suas licenças. Repositório público não equivale a autorização para reutilização de código; licença a definir.

Cliente OTA manual: consulta o canal alpha, valida identidade, versão, tamanho, SHA-256 e certificado do APK e solicita instalação ao Android. Teste físico de atualização ainda pendente.
