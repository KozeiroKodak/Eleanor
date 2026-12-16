// Universal Provider Manager tests for Supabase gateway
import { assert, assertEquals, assertExists } from "https://deno.land/std@0.224.0/testing/asserts.ts"
import { validateProviderConfig, validateCsvEntry, csvToProviderConfig, parseCsvProviders, parseCsvProvidersBatches, listProviderTemplates, createProviderFromTemplate, PROVIDER_TEMPLATES, testProvider, discoverModels, getProviderProtocolAdapter, assertSafeEndpoint, type ProviderConfig } from "./universal_provider.ts"
import { getEnabledProviders, findProvider, upsertProvider, removeProvider, setProviderEnabled, parseProviderRegistry, serializeProviderRegistry, importCsvProviders, previewCsvImport, exportProvidersToCsv, generateWithRegisteredProvider, loadProviderRegistry, ProviderRegistry } from "./provider_manager.ts"
import { ProvidersModule, getDefaultProvidersModule, validateProvidersModule } from "./providers_module.ts"
import { remoteGenerate } from "./remote_models.ts"

Deno.test("universal_provider: validateProviderConfig - valid openai-compatible", () => {
  const config = {
    id: "test",
    name: "Test",
    type: "openai-compatible",
    endpoint: "https://api.example.com/v1/chat/completions",
    authType: "bearer",
    authHeader: "Authorization",
    enabled: true,
    priority: 100,
  } as const
  const result = validateProviderConfig(config as unknown as ProviderConfig)
  assertEquals(result.valid, true)
})

Deno.test("universal_provider: validateProviderConfig - rejects HTTP", () => {
  const config = {
    id: "test",
    name: "Test",
    type: "openai-compatible",
    endpoint: "http://api.example.com/v1/chat/completions",
    authType: "bearer",
    authHeader: "Authorization",
    enabled: true,
    priority: 100,
  } as const
  const result = validateProviderConfig(config as unknown as ProviderConfig)
  assertEquals(result.valid, false)
  assertEquals(result.error, "Endpoint must use HTTPS")
})

Deno.test("universal_provider: validateProviderConfig - rejects private IPs", () => {
  const privateEndpoints = [
    "https://localhost/v1/chat",
    "https://127.0.0.1/v1/chat",
    "https://10.0.0.1/v1/chat",
    "https://192.168.1.1/v1/chat",
    "https://172.16.0.1/v1/chat",
    "https://example.local/v1/chat",
    "https://example.internal/v1/chat",
  ]

  for (const endpoint of privateEndpoints) {
    const config = {
      id: "test",
      name: "Test",
      type: "openai-compatible",
      endpoint,
      authType: "bearer",
      authHeader: "Authorization",
      enabled: true,
      priority: 100,
    } as const
    const result = validateProviderConfig(config as unknown as ProviderConfig)
    assertEquals(result.valid, false, `Should reject private endpoint: ${endpoint}`)
    assertEquals(result.error, "Private/local endpoints are not allowed")
  }
})

Deno.test("universal_provider: validateProviderConfig - validates authType", () => {
  const validAuthTypes = ["bearer", "api-key", "oauth", "none"]
  for (const authType of validAuthTypes) {
    const config = {
      id: "test",
      name: "Test",
      type: "openai-compatible",
      endpoint: "https://api.example.com/v1/chat",
      authType,
      authHeader: "Authorization",
      enabled: true,
      priority: 100,
    } as const
    const result = validateProviderConfig(config as unknown as ProviderConfig)
    assertEquals(result.valid, true, `Should accept authType: ${authType}`)
  }

  const config = {
    id: "test",
    name: "Test",
    type: "openai-compatible",
    endpoint: "https://api.example.com/v1/chat",
    authType: "invalid-auth",
    authHeader: "Authorization",
    enabled: true,
    priority: 100,
  } as const
  const result = validateProviderConfig(config as unknown as ProviderConfig)
  assertEquals(result.valid, false)
})

Deno.test("universal_provider: validateProviderConfig - validates type", () => {
  const validTypes = ["openai-compatible", "anthropic-compatible", "gemini", "custom"]
  for (const type of validTypes) {
    const config = {
      id: "test",
      name: "Test",
      type,
      endpoint: "https://api.example.com/v1/chat",
      authType: "bearer",
      authHeader: "Authorization",
      enabled: true,
      priority: 100,
    } as const
    const result = validateProviderConfig(config as unknown as ProviderConfig)
    assertEquals(result.valid, true, `Should accept type: ${type}`)
  }
})

Deno.test("universal_provider: validateCsvEntry - valid entry", () => {
  const entry = {
    name: "Test Provider",
    endpoint: "https://api.example.com/v1/chat",
    method: "POST",
    auth: "bearer",
    auth_header: "Authorization",
    model: "test-model",
    format: "openai-compatible",
    response_path: "choices.0.message.content",
  }
  const result = validateCsvEntry(entry)
  assertEquals(result.valid, true)
})

Deno.test("universal_provider: validateCsvEntry - rejects missing name", () => {
  const entry = {
    name: "",
    endpoint: "https://api.example.com/v1/chat",
  }
  const result = validateCsvEntry(entry)
  assertEquals(result.valid, false)
  assertEquals(result.error, "Name is required")
})

Deno.test("universal_provider: validateCsvEntry - rejects missing endpoint", () => {
  const entry = {
    name: "Test",
    endpoint: "",
  }
  const result = validateCsvEntry(entry)
  assertEquals(result.valid, false)
  assertEquals(result.error, "Endpoint is required")
})

Deno.test("universal_provider: validateCsvEntry - rejects HTTP endpoint", () => {
  const entry = {
    name: "Test",
    endpoint: "http://api.example.com/v1/chat",
  }
  const result = validateCsvEntry(entry)
  assertEquals(result.valid, false)
  assertEquals(result.error, "Endpoint must use HTTPS")
})

Deno.test("universal_provider: csvToProviderConfig - converts correctly", () => {
  const entry = {
    name: "Test Provider",
    endpoint: "https://api.example.com/v1/chat",
    method: "POST",
    auth: "bearer",
    auth_header: "Authorization",
    model: "test-model",
    format: "openai-compatible",
    response_path: "choices.0.message.content",
  }
  const config = csvToProviderConfig(entry)
  assertEquals(config.id, "test-provider")
  assertEquals(config.name, "Test Provider")
  assertEquals(config.type, "openai-compatible")
  assertEquals(config.endpoint, "https://api.example.com/v1/chat")
  assertEquals(config.authType, "bearer")
  assertEquals(config.authHeader, "Authorization")
  assertEquals(config.defaultModel, "test-model")
  assertEquals(config.enabled, true)
  assertEquals(config.priority, 100)
  assertEquals(config.metadata?.method, "POST")
  assertEquals(config.metadata?.responsePath, "choices.0.message.content")
})

Deno.test("universal_provider: parseCsvProviders - parses valid CSV", () => {
  const csv = `name,endpoint,method,auth,auth_header,model,format,response_path
Test Provider,https://api.example.com/v1/chat,POST,bearer,Authorization,test-model,openai-compatible,choices.0.message.content`
  const entries = parseCsvProviders(csv)
  assertEquals(entries.length, 1)
  assertEquals(entries[0].name, "Test Provider")
  assertEquals(entries[0].endpoint, "https://api.example.com/v1/chat")
})

Deno.test("universal_provider: parseCsvProviders - rejects invalid schema", () => {
  const csv = `invalid,columns\nvalue1,value2`
  const entries = parseCsvProviders(csv)
  assertEquals(entries.length, 0)
})

Deno.test("universal_provider: parseCsvProviders - handles finder schema", () => {
  const csv = `tipo,valor,metodo\nTest,https://api.example.com/v1/chat,POST`
  const entries = parseCsvProviders(csv)
  assertEquals(entries.length, 1)
  assertEquals(entries[0].name, "Test")
  assertEquals(entries[0].endpoint, "https://api.example.com/v1/chat")
})

Deno.test("universal_provider: parseCsvProviders - filters non-HTTPS in finder schema", () => {
  const csv = `tipo,valor\nTest,http://api.example.com/v1/chat`
  const entries = parseCsvProviders(csv)
  assertEquals(entries.length, 0)
})

Deno.test("universal_provider: listProviderTemplates - returns expected providers", () => {
  const templates = listProviderTemplates()
  assertEquals(templates.length >= 12, true)

  const ids = templates.map(t => t.id)
  const required = ["openrouter", "groq", "gemini", "nim", "mistral", "sambanova", "z.ai", "cerebras", "openai", "anthropic", "cloudflare"]
  for (const id of required) {
    assertEquals(ids.includes(id), true, `Missing required template: ${id}`)
  }

  for (const t of templates) {
    assertEquals(typeof t.id, "string")
    assertEquals(typeof t.name, "string")
    assertEquals(typeof t.type, "string")
  }
})

Deno.test("universal_provider: createProviderFromTemplate - creates valid config", () => {
  const config = createProviderFromTemplate("openrouter", { priority: 200 })
  assertEquals(config.id, "openrouter")
  assertEquals(config.name, "OpenRouter")
  assertEquals(config.type, "openai-compatible")
  assertEquals(config.endpoint, "https://openrouter.ai/api/v1/chat/completions")
  assertEquals(config.modelsEndpoint, "https://openrouter.ai/api/v1/models")
  assertEquals(config.authType, "bearer")
  assertEquals(config.authHeader, "Authorization")
  assertEquals(config.defaultModel, "openrouter/free")
  assertEquals(config.enabled, true)
  assertEquals(config.priority, 200)
})

Deno.test("universal_provider: createProviderFromTemplate - throws for unknown template", () => {
  let threw = false
  try {
    createProviderFromTemplate("unknown-template")
  } catch (e) {
    threw = true
  }
  assertEquals(threw, true)
})

// Provider Manager tests
Deno.test("provider_manager: parseProviderRegistry - parses valid registry", () => {
  const json = JSON.stringify({
    version: 1,
    providers: [
      { id: "p1", name: "Provider 1", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
    ],
    updatedAt: Date.now(),
  })
  const registry = parseProviderRegistry(json)
  assertEquals(registry.version, 1)
  assertEquals(registry.providers.length, 1)
  assertEquals(registry.providers[0].id, "p1")
})

Deno.test("provider_manager: parseProviderRegistry - filters invalid providers", () => {
  const json = JSON.stringify({
    version: 1,
    providers: [
      { id: "valid", name: "Valid", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
      { id: "invalid", name: "Invalid", type: "openai-compatible", endpoint: "http://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
    ],
    updatedAt: Date.now(),
  })
  const registry = parseProviderRegistry(json)
  assertEquals(registry.providers.length, 1)
  assertEquals(registry.providers[0].id, "valid")
})

Deno.test("provider_manager: serializeProviderRegistry - serializes correctly", () => {
  const registry: ProviderRegistry = {
    version: 2,
    providers: [
      { id: "p1", name: "Provider 1", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
    ],
    updatedAt: 1234567890,
  }
  const json = serializeProviderRegistry(registry)
  const parsed = JSON.parse(json)
  assertEquals(parsed.version, 2)
  assertEquals(parsed.providers.length, 1)
  assertEquals(parsed.updatedAt, 1234567890)
})

Deno.test("provider_manager: getEnabledProviders - returns only enabled", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [
      { id: "p1", name: "Enabled", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
      { id: "p2", name: "Disabled", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: false, priority: 100 },
    ],
    updatedAt: Date.now(),
  }
  const enabled = getEnabledProviders(registry)
  assertEquals(enabled.length, 1)
  assertEquals(enabled[0].id, "p1")
})

Deno.test("provider_manager: getEnabledProviders - sorts by priority", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [
      { id: "p1", name: "Low", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 50 },
      { id: "p2", name: "High", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 200 },
      { id: "p3", name: "Medium", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
    ],
    updatedAt: Date.now(),
  }
  const enabled = getEnabledProviders(registry)
  assertEquals(enabled[0].id, "p2") // High priority first
  assertEquals(enabled[1].id, "p3")
  assertEquals(enabled[2].id, "p1")
})

Deno.test("provider_manager: findProvider - finds by ID", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [
      { id: "p1", name: "Provider 1", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
    ],
    updatedAt: Date.now(),
  }
  const found = findProvider(registry, "p1")
  assertExists(found)
  assertEquals(found?.id, "p1")

  const notFound = findProvider(registry, "nonexistent")
  assertEquals(notFound, undefined)
})

Deno.test("provider_manager: upsertProvider - adds new provider", () => {
  const registry: ProviderRegistry = { version: 1, providers: [], updatedAt: Date.now() }
  const config = { id: "new", name: "New", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 } as const
  const updated = upsertProvider(registry, config as unknown as ProviderConfig)
  assertEquals(updated.providers.length, 1)
  assertEquals(updated.version, 2)
  assertEquals(updated.providers[0].id, "new")
})

Deno.test("provider_manager: upsertProvider - updates existing", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [{ id: "p1", name: "Old Name", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 }],
    updatedAt: Date.now(),
  }
  const config = { id: "p1", name: "New Name", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 200 } as const
  const updated = upsertProvider(registry, config as unknown as ProviderConfig)
  assertEquals(updated.providers.length, 1)
  assertEquals(updated.version, 2)
  assertEquals(updated.providers[0].name, "New Name")
  assertEquals(updated.providers[0].priority, 200)
})

Deno.test("provider_manager: removeProvider - removes by ID", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [
      { id: "p1", name: "Provider 1", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
      { id: "p2", name: "Provider 2", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 },
    ],
    updatedAt: Date.now(),
  }
  const updated = removeProvider(registry, "p1")
  assertEquals(updated.providers.length, 1)
  assertEquals(updated.version, 2)
  assertEquals(updated.providers[0].id, "p2")
})

Deno.test("provider_manager: setProviderEnabled - toggles enabled", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [{ id: "p1", name: "Provider", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 }],
    updatedAt: Date.now(),
  }
  const disabled = setProviderEnabled(registry, "p1", false)
  assertEquals(disabled.providers[0].enabled, false)
  assertEquals(disabled.version, 2)

  const enabled = setProviderEnabled(disabled, "p1", true)
  assertEquals(enabled.providers[0].enabled, true)
  assertEquals(enabled.version, 3)
})

Deno.test("provider_manager: importCsvProviders - imports valid entries", () => {
  const csv = `name,endpoint,method,auth,auth_header,model,format,response_path
Test Provider,https://api.example.com/v1/chat,POST,bearer,Authorization,test-model,openai-compatible,choices.0.message.content`
  const registry: ProviderRegistry = { version: 1, providers: [], updatedAt: Date.now() }
  const result = importCsvProviders(csv, registry)
  assertEquals(result.imported, 1)
  assertEquals(result.errors.length, 0)
  assertEquals(result.registry.providers.length, 1)
  assertEquals(result.registry.providers[0].name, "Test Provider")
})

Deno.test("provider_manager: importCsvProviders - rejects duplicates", () => {
  const csv = `name,endpoint
Provider 1,https://api.example.com/v1/chat
Provider 2,https://api.example.com/v1/chat`
  const registry: ProviderRegistry = { version: 1, providers: [], updatedAt: Date.now() }
  const result = importCsvProviders(csv, registry)
  assertEquals(result.imported, 1)
  assertEquals(result.errors.length, 1)
  assertEquals(result.errors[0], "Provider 2: duplicate endpoint")
})

Deno.test("provider_manager: importCsvProviders - rejects invalid entries", () => {
  const csv = `name,endpoint
,https://api.example.com/v1/chat
Provider 2,http://invalid.com`
  const registry: ProviderRegistry = { version: 1, providers: [], updatedAt: Date.now() }
  const result = importCsvProviders(csv, registry)
  assertEquals(result.imported, 0)
  assertEquals(result.errors.length >= 1, true)
})

Deno.test("provider_manager: previewCsvImport - separates valid and invalid", () => {
  const csv = `name,endpoint
Valid Provider,https://api.example.com/v1/chat
,https://api.example.com/v2/chat
Invalid Provider,http://not-https.com`
  const preview = previewCsvImport(csv)
  assertEquals(preview.valid.length, 1)
  assertEquals(preview.valid[0].name, "Valid Provider")
  assertEquals(preview.invalid.length, 2)
})

Deno.test("provider_manager: exportProvidersToCsv - exports correctly", () => {
  const registry: ProviderRegistry = {
    version: 1,
    providers: [
      { id: "p1", name: "Provider 1", type: "openai-compatible", endpoint: "https://api.example.com", authType: "bearer", authHeader: "Authorization", defaultModel: "model1", enabled: true, priority: 100, metadata: { method: "POST", responsePath: "choices.0.message.content" } },
    ],
    updatedAt: Date.now(),
  }
  const csv = exportProvidersToCsv(registry)
  assertEquals(csv.includes("name,endpoint,method,auth,auth_header,model,format,response_path"), true)
  assertEquals(csv.includes("Provider 1"), true)
  assertEquals(csv.includes("https://api.example.com"), true)
})

// Providers Module tests
Deno.test("providers_module: getDefaultProvidersModule - returns valid module", () => {
  const module = getDefaultProvidersModule()
  assertEquals(module.schema, 1)
  assertEquals(module.version, 1)
  assertEquals(Array.isArray(module.providers), true)
  assertEquals(typeof module.discovery, "object")
  assertEquals(typeof module.routing, "object")
  assertEquals(module.discovery.enabled, true)
  assertEquals(module.discovery.intervalHours, 24)
  assertEquals(module.routing.autoSelect, true)
  assertEquals(module.routing.preferFree, true)
})

Deno.test("providers_module: validateProvidersModule - accepts valid module", () => {
  const module = getDefaultProvidersModule()
  assertEquals(validateProvidersModule(module), true)
})

Deno.test("providers_module: validateProvidersModule - rejects invalid schema", () => {
  const module = { ...getDefaultProvidersModule(), schema: 2 }
  assertEquals(validateProvidersModule(module), false)
})

Deno.test("providers_module: validateProvidersModule - rejects invalid provider", () => {
  const module = {
    ...getDefaultProvidersModule(),
    providers: [{ id: "p1", name: "Test", type: "invalid-type", endpoint: "http://api.example.com", authType: "bearer", authHeader: "Authorization", enabled: true, priority: 100 }],
  }
  assertEquals(validateProvidersModule(module), false)
})

Deno.test("providers_module: validateProvidersModule - rejects missing fields", () => {
  const module = {
    ...getDefaultProvidersModule(),
    providers: [{ id: "p1", name: "Test", endpoint: "https://api.example.com" }], // missing type, authType, authHeader
  }
  assertEquals(validateProvidersModule(module), false)
})

const providerEnv = () => undefined
const publicDns = async () => ["93.184.216.34"]
const testConfig = (type: ProviderConfig["type"] = "openai-compatible"): ProviderConfig => ({
  id: "test",
  name: "Test",
  type,
  endpoint: "https://api.example.com/v1/chat/completions",
  modelsEndpoint: "https://api.example.com/v1/models",
  authType: "bearer",
  authHeader: "Authorization",
  defaultModel: "test-model",
  enabled: true,
  priority: 100,
})

Deno.test("testProvider: HTTP 200 with invalid body is rejected", async () => {
  const result = await testProvider(testConfig(), { providerId: "test", apiKey: "secret" }, providerEnv,
    async () => Response.json({ unexpected: true }), 10000, publicDns)
  assertEquals(result.success, false)
  assertEquals(result.error, "Invalid provider response")
})

Deno.test("testProvider: protocol adapters generate and validate protocol-specific responses", async () => {
  const openAi = await testProvider(testConfig(), { providerId: "test", apiKey: "secret" }, providerEnv,
    async () => Response.json({ choices: [{ message: { content: "TESTE_OK" } }] }), 10000, publicDns)
  assertEquals(openAi.success, true)

  const anthropic = testConfig("anthropic-compatible")
  anthropic.authHeader = "x-api-key"
  let anthropicAuth = ""
  const anthropicResult = await testProvider(anthropic, { providerId: "test", apiKey: "secret" }, providerEnv,
    async (_url, init) => {
      const headers = new Headers(init?.headers)
      anthropicAuth = headers.get("x-api-key") || ""
      assertEquals(headers.get("anthropic-version"), "2023-06-01")
      return Response.json({ content: [{ text: "TESTE_OK" }] })
    }, 10000, publicDns)
  assertEquals(anthropicResult.success, true)
  assertEquals(anthropicAuth, "secret")

  const gemini = testConfig("gemini")
  gemini.endpoint = "https://generativelanguage.googleapis.com/v1beta/models"
  gemini.authHeader = "x-goog-api-key"
  const geminiResult = await testProvider(gemini, { providerId: "test", apiKey: "secret" }, providerEnv,
    async (url) => {
      assertEquals(String(url).endsWith("/models/test-model:generateContent"), true)
      return Response.json({ candidates: [{ content: { parts: [{ text: "TESTE_OK" }] } }] })
    }, 10000, publicDns)
  assertEquals(geminiResult.success, true)

  const custom = testConfig("custom")
  custom.metadata = { responsePath: "result.text" }
  const customResult = await testProvider(custom, { providerId: "test", apiKey: "secret" }, providerEnv,
    async () => Response.json({ result: { text: "TESTE_OK" } }), 10000, publicDns)
  assertEquals(customResult.success, true)
})

Deno.test("provider SSRF: validates model endpoints and DNS results", async () => {
  const config = testConfig()
  config.modelsEndpoint = "https://127.0.0.1/models"
  assertEquals(validateProviderConfig(config).valid, false)

  await assertSafeEndpoint("https://api.example.com/v1/models", async () => ["93.184.216.34"])
  let rejected = false
  try {
    await assertSafeEndpoint("https://api.example.com/v1/models", async () => ["127.0.0.1"])
  } catch {
    rejected = true
  }
  assertEquals(rejected, true)

  let calls = 0
  const discovered = await discoverModels(testConfig(), { providerId: "test", apiKey: "secret" }, providerEnv,
    async () => { calls++; return new Response("", { status: 302 }) }, 15000, publicDns)
  assertEquals(calls, 1)
  assertEquals(discovered.error, "HTTP 302")
})

Deno.test("discoverModels parses Gemini and OpenAI model catalogs", async () => {
  const openAi = await discoverModels(testConfig(), { providerId: "test", apiKey: "secret" }, providerEnv,
    async () => Response.json({ data: [{ id: "test-model", name: "Test Model" }] }), 15000, publicDns)
  assertEquals(openAi.error, undefined)
  assertEquals(openAi.models[0].id, "test-model")

  const gemini = testConfig("gemini")
  const geminiResult = await discoverModels(gemini, { providerId: "test", apiKey: "secret" }, providerEnv,
    async () => Response.json({ models: [{ name: "models/gemini-1.5-flash", displayName: "Gemini Flash" }] }), 15000, publicDns)
  assertEquals(geminiResult.error, undefined)
  assertEquals(geminiResult.models[0].id, "gemini-1.5-flash")
})

Deno.test("CSV import processes all rows in bounded batches", () => {
  const rows = ["name,endpoint"]
  for (let i = 0; i < 550; i++) rows.push(`Provider ${i},https://provider-${i}.example.com`)
  const csv = rows.join("\n")
  const batches = [...parseCsvProvidersBatches(csv)]
  assertEquals(batches.map(b => b.length), [100, 100, 100, 100, 100, 50])
  assertEquals(parseCsvProviders(csv).length, 550)
  const imported = importCsvProviders(csv, { version: 1, providers: [], updatedAt: 0 })
  assertEquals(imported.imported, 550)
  assertEquals(imported.errors.length, 0)
})

Deno.test("remoteGenerate uses OTA provider configuration in the gateway", async () => {
  const config = testConfig()
  config.id = "openrouter"
  config.defaultModel = "openrouter/free"
  const registry = { version: 1, providers: [config], updatedAt: 0 }
  const env = (name: string) => name === "ELEANOR_PROVIDERS_REGISTRY_JSON" ? JSON.stringify(registry) : name === "OPENROUTER_API_KEY" ? "secret" : name === "ELEANOR_ENABLE_OPENROUTER" ? "true" : undefined
  const generate = remoteGenerate(async () => null, async (response: Response) => await response.json(), env,
    async (_url, init) => {
      const headers = new Headers(init?.headers)
      assertEquals(headers.get("authorization"), "Bearer secret")
      assertEquals(JSON.parse(String(init?.body)).model, "openrouter/free")
      return Response.json({ model: "openrouter/free", choices: [{ finish_reason: "stop", message: { content: "Gateway response" } }] })
    }, Date.now, true, () => {}, publicDns)
  const result = await generate("Write a response", 10000)
  assertEquals(result?.model, "openrouter:openrouter/free")
  assertEquals(result?.text, "Gateway response")
})

Deno.test("registry selection integrates manager, engine selection and gateway generation", async () => {
  const config = testConfig()
  const registry = { version: 1, providers: [config], updatedAt: 0 }
  const env = (name: string) => name === "ELEANOR_PROVIDERS_REGISTRY_JSON" ? JSON.stringify(registry) : undefined
  const loaded = loadProviderRegistry(env)
  const generated = await generateWithRegisteredProvider(loaded, "test", { model: "test-model", credentials: { test: { providerId: "test", apiKey: "secret" } } }, env,
    "Responda apenas TESTE_OK",
    async (_url, init) => {
      const headers = new Headers(init?.headers)
      assertEquals(headers.get("authorization"), "Bearer secret")
      return Response.json({ model: "test-model", choices: [{ message: { content: "TESTE_OK" } }] })
    }, publicDns)
  assertEquals(generated?.model, "test-model")
  assertEquals(generated?.text, "TESTE_OK")
})
