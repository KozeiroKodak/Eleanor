# Eleonor · Conversa

PIM | Codex | base 1554ee68e3241c481266df1d1e8eee19c8cd2647 | feat/eleonor-chat-menta

Escopo reservado: tela Android de conversa, histórico, compositor, seletor, atividades e apresentação de resultados. Testes, tema e metadados OTA quando aplicáveis. Preservar gateway, sessão e trabalho experimental #58. PROJECT_STATUS reservado pela #55. Sem publicação nesta etapa.

## Checkpoint da PR #59 · core48 / 0.1.46-alpha

Codex, base 1554ee68, implementação 578bbfa0, seguida pelo limite de oito colunas por tabela (linhas maiores continuam legíveis como texto). Arquivos alterados além deste registro:

- android/app/src/main/java/io/github/kozeirokodak/eleanor/MainActivity.java
- android/app/src/main/java/io/github/kozeirokodak/eleanor/SessionContext.java
- android/app/src/main/java/io/github/kozeirokodak/eleanor/ChatHome.java
- android/app/src/main/java/io/github/kozeirokodak/eleanor/ChatGlyph.java
- android/app/src/main/java/io/github/kozeirokodak/eleanor/ChatText.java
- android/app/build.gradle
- config/project.json
- tests/test_foundation.py
- tests/test_chat_menta.py

A atualização nativa requer APK via OTA. Paleta, espaçamento e raio usam o tema modular existente. Histórico em memória de até 20 perguntas nesta tela. O anel mostra a fração de turnos locais ocupados, sem estimar tokens remotos. O microfone abre o modo de voz. Markdown parcial, atividades e diagnóstico usam dados da execução. Laboratório acessível no menu. Sem mudança no gateway ou integração de #58.

Validação em 578bbfa0: Update 49186516747 (foundation e android-pr), Brain 49186516599 aprovados. Após limite de colunas: 98/98 testes locais, diff --check limpo. Ensaio isolado Robolectric 4.14.1 API 34 com host e preferências substituídos, chat com tabela e pergunta longa, compositor dentro de 320x600, 360x800, 412x900 e 640x320. Pendente reteste físico de teclado, voz, fontes grandes, interrupção, histórico e OTA. Não comprova fidelidade pixel a pixel. Acompanhar CI final na PR e publicação em Eleanor-ota. Reverter por revert conforme PIM. Conciliar PROJECT_STATUS quando #55 liberar a reserva.
