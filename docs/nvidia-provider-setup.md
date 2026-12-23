# NVIDIA NIM — guia de configuração do provedor (owner)

O app oferece o template **"NVIDIA NIM"** (id `nim`, endpoint `https://integrate.api.nvidia.com/v1`) no painel `/conect`:

1. A chave fica **cifrada (Android Keystore)** no dispositivo — nunca em chat, repositório ou manifesto.
2. **Testar conexão** e **descobrir modelos** funcionam no app (HTTPS direto, sem gateway).
3. Para o provedor aparecer no seletor "Motor online", o core 53+ inclui `nim` em `OnlineMode.PROVIDERS`.

## Uso nas respostas online (configuração no Supabase — owner)

Para as perguntas online do app usarem o NVIDIA, o gateway (função `gemini-chat`, projeto Supabase **Eleonor**) precisa de configuração no **environment do Supabase** (dashboard ou CLI `supabase-eleanor`) — feita pelo owner, **sem passar a chave por conversas ou repositórios**:

| Variável | Valor |
|---|---|
| `NIM_API_KEY` | sua chave NVIDIA (integrate.api.nvidia.com) |
| `ELEANOR_ENABLE_NIM` | `true` |
| `ELEANOR_PROVIDERS_REGISTRY_JSON` | registry incl. o provedor abaixo |

Modelo de registry (ajuste `defaultModel` para o modelo desejado):

```json
{"version":1,"providers":[{"id":"nim","name":"NVIDIA NIM","type":"openai-compatible","endpoint":"https://integrate.api.nvidia.com/v1/chat/completions","modelsEndpoint":"https://integrate.api.nvidia.com/v1/models","authType":"bearer","authHeader":"Authorization","enabled":true,"priority":50,"defaultModel":"nvidia/nemotron-3-ultra"}],"updatedAt":0}
```

Comportamento: sem `ELEANOR_ENABLE_NIM=true` **e** chave no gateway, o provedor **nunca é chamado** (fail-closed; ativação explícita por provedor, como os demais). O modelo selecionado no app (via `/conect` + descoberta) é enviado como override por turno e **validado no gateway** (regex `^[A-Za-z0-9][A-Za-z0-9_./:-]{0,100}$`); overrides inválidos caem no `defaultModel` do registry.

## Custos

NVIDIA NIM tem free tier com limites — confirme sua política antes de uso intensivo (mesma regra dos demais provedores: nenhum serviço cobrado sem aprovação explícita).
