# Respostas verificáveis — 0.1.3-alpha
O roteador determinístico precede o modelo nas entradas digitadas e faladas.
- Calculadora decimal local, quatro operações e parênteses, operações exatas quando possível, divisão não terminante sinalizada como aproximação; entrada restrita, sem avaliação de código.
- Hora e data provenientes do relógio do aparelho (sem confirmar sincronização externa).
- Identidade local e limites explícitos de visão e dados ao vivo.
- Perguntas meteorológicas atuais e outros exemplos de dados voláteis são interceptados por padrões PT-BR. Não há serviço meteorológico nem localização externa nesta versão. Os padrões não cobrem todas as paráfrases e não garantem exatidão geral.
- Outras perguntas seguem para Gemma, com identificação de resposta não verificada e prompt simplificado. Não há verificador universal de fatos.
- OTA em primeiro plano, checagem de manifesto sem cache e aviso a cada versão (não baixa sem autorização). Mantém verificação de pacote, certificado, tamanho e SHA-256.
Testar casos reais: clima hoje, 27-557, hora, data e perguntas gerais, em modo avião e por voz; validar OTA no aparelho.