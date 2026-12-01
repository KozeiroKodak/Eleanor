# Eleanor

Robô de companhia com inteligência local. Projeto independente, offline-first, em fase de planejamento e infraestrutura.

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
Execute `python -m unittest discover -s tests -v` na raiz. O workflow **Update** valida a infraestrutura em pushes e pull requests e pode ser disparado manualmente.

Não há modelo, firmware ou APK implementado nesta fase. A escolha de arquitetura e modelo será validada com benchmarks. Nenhuma dependência de Supabase ou API externa é necessária para funcionamento local.

## Privacidade
Não publique gravações, imagens, memórias pessoais, credenciais, keystores, dumps de dispositivos ou pesos de modelos sem verificar suas licenças. Repositório público não equivale a autorização para reutilização de código; licença a definir.
