# Copiar texto da conversa (seleção nativa) — core 55

Guia rápido das formas de copiar texto no aplicativo Eleonor, com paridade
de intenção com a seleção de texto do OpenCode.

## Como selecionar e copiar (Android)

Diferente do desktop (mouse), no Android a seleção começa com **toque longo**:

1. **Toque longo** sobre o texto → as alças de seleção aparecem;
2. **Toque duplo** seleciona a palavra; arraste as alças para estender a
   seleção a parte do texto ou uma frase completa;
3. Na barra flutuante use **Copiar** (e **Selecionar tudo** para o texto
   inteiro daquele bloco);
4. Colar onde quiser (o texto copiado fica na área de transferência do
   sistema).

## Botão "Copiar resposta"

Cada resposta do assistente tem um **ícone de copiar** na linha de ações
(abaixo do texto, ao lado de avisos como "Sem verificação independente"):
copia a resposta completa em um toque, sem seleção manual.

## Superfícies com texto selecionável

| Superfície | Onde | Desde |
|---|---|---|
| Corpo da resposta | Chat (render) | core 48 |
| Botão copiar resposta | Chat | core 48 |
| Resultado do laboratório | Visão laboratório (`result`) | histórico |
| Resultado/histórico do Speech Lab | Configurações de voz | histórico |
| **Pergunta do usuário (bolha)** | Chat | **core 55** |
| **Linhas dos fluxos /conect e /models** | Chat | **core 55** |
| **Aviso de resposta** | Chat | **core 55** |
| **Resposta do modo robô (voz)** | Robô | **core 55** |

## Observações

- A seleção é por bloco de texto (cada bolha/linha é um texto independente);
  para seleção entre blocos, use os botões de copiar ou selecione cada bloco.
- Tabelas renderizadas dentro da resposta permanecem no layout de tabela
  (células não selecionáveis individualmente); o texto corrido é selecionável.
- Nada muda em privacidade: copiar é uma ação local do sistema; nenhum texto
  é enviado a modelos/gateway por esse caminho.
- Credenciais dos fluxos /conect permanecem mascaradas (•••• + 4 últimos) —
  não há segredo visível para copiar.