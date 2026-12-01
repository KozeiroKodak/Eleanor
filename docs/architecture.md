# Arquitetura inicial (proposta, não implementação)

Moto Edge 20 5G → ambiente de desenvolvimento. Moto E20 → alvo final. Nenhum segundo celular como nó permanente.

Princípios: offline-first, módulos substituíveis, UI responsiva, áudio/visão sob demanda, SQLite local, inferência quantizada e supervisão de recursos. Não confundir armazenamento externo com RAM. Medir ABI, MemAvailable, PSS, armazenamento, latência, temperatura e estabilidade antes de fixar modelo. Não exigir root.

Leonardo e Uno R3 ficam atrás de uma interface de transporte substituível. Simulação deve preceder hardware. Comandos físicos passam por validação, limites e watchdog. Falha de comunicação implica estado seguro. USB OTG, alimentação e uso simultâneo de HD ainda precisam de validação física.

A interface de atualização deve consumir o manifesto alpha do repositório Eleanor-ota; verificar versão, hash e assinatura Android; instalação com consentimento do usuário. Configuração remota e armazenamento em Supabase são opcionais, não dependência cerebral. Nenhum projeto Supabase criado nesta etapa.

Identificador Android provisório: io.github.kozeirokodak.eleanor. Versão inicial planejada: 0.1.0-alpha / versionCode 1. O laboratório experimental usa Java/JNI e Gemma 3 270M IT; arquitetura final, licenças e protocolo ainda serão decididos. Não há APK publicado.
