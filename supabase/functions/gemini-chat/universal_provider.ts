// Universal Provider Manager — Eleanor OTA Modular Provider System
// Inspired by OpenCode's /connect and /models with models.dev integration

import { parseEvidence, type Evidence } from "./auxiliary.ts"
import { type JsonReader } from "./web_providers.ts"

type Env = (name: string) => string | undefined

// Provider connection status
export type ProviderStatus = {
  id: string
  name: string
  configured: boolean
  enabled: boolean
  authenticated: boolean
  lastTested?: number
  error?: string
  models?: string[]
}

// Provider configuration (stored in modular OTA, no secrets)
export type ProviderConfig = {
  id: string
  name: string
  type: "openai-compatible" | "anthropic-compatible" | "gemini" | "custom"
  endpoint: string
  authType: "bearer" | "api-key" | "oauth" | "none"
  authHeader: string
  modelsEndpoint?: string
  defaultModel?: string
  enabled: boolean
  priority: number
  metadata?: Record<string, string>
}

// Provider with credentials (stored securely, not in OTA)
export type ProviderCredentials = {
  providerId: string
  apiKey?: string
  oauthToken?: string
  metadata?: Record<string, string>
}

// Model information from provider
export type ProviderModel = {
  id: string
  name: string
  providerId: string
  capabilities: {
    tools: boolean
    reasoning: boolean
    temperature: boolean
    modalities: { input: string[]; output: string[] }
  }
  limits?: { context?: number; input?: number; output?: number }
  pricing?: { input: number; output: number; cache?: { read: number; write: number } }
  status: "active" | "deprecated" | "alpha" | "beta"
}

// Discovered models response
export type DiscoveredModels = {
  providerId: string
  models: ProviderModel[]
  fetchedAt: number
  error?: string
}

// CSV Import schema
export type CsvProviderEntry = {
  name: string
  endpoint: string
  method?: string
  auth?: string
  auth_header?: string
  model?: string
  format?: string
  response_path?: string
  type?: string
  valor?: string
  metodo?: string
  tipo?: string
}

// Known provider templates (for auto-configuration)
export const PROVIDER_TEMPLATES: Record<string, Partial<ProviderConfig>> = {
  openrouter: {
    name: "OpenRouter",
    type: "openai-compatible",
    endpoint: "https://openrouter.ai/api/v1/chat/completions",
    modelsEndpoint: "https://openrouter.ai/api/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
    defaultModel: "openrouter/free",
  },
  groq: {
    name: "Groq",
    type: "openai-compatible",
    endpoint: "https://api.groq.com/openai/v1/chat/completions",
    modelsEndpoint: "https://api.groq.com/openai/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
    defaultModel: "openai/gpt-oss-20b",
  },
  gemini: {
    name: "Google Gemini",
    type: "gemini",
    endpoint: "https://generativelanguage.googleapis.com/v1beta/models",
    authType: "api-key",
    authHeader: "x-goog-api-key",
  },
  nim: {
    name: "NVIDIA NIM",
    type: "openai-compatible",
    endpoint: "https://integrate.api.nvidia.com/v1/chat/completions",
    modelsEndpoint: "https://integrate.api.nvidia.com/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
  },
  mistral: {
    name: "Mistral",
    type: "openai-compatible",
    endpoint: "https://api.mistral.ai/v1/chat/completions",
    modelsEndpoint: "https://api.mistral.ai/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
  },
  sambanova: {
    name: "SambaNova",
    type: "openai-compatible",
    endpoint: "https://api.sambanova.ai/v1/chat/completions",
    modelsEndpoint: "https://api.sambanova.ai/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
  },
  "z.ai": {
    name: "Z.AI",
    type: "openai-compatible",
    endpoint: "https://api.z.ai/v1/chat/completions",
    modelsEndpoint: "https://api.z.ai/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
  },
  cerebras: {
    name: "Cerebras",
    type: "openai-compatible",
    endpoint: "https://api.cerebras.ai/v1/chat/completions",
    modelsEndpoint: "https://api.cerebras.ai/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
  },
  openai: {
    name: "OpenAI",
    type: "openai-compatible",
    endpoint: "https://api.openai.com/v1/chat/completions",
    modelsEndpoint: "https://api.openai.com/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
  },
  anthropic: {
    name: "Anthropic",
    type: "anthropic-compatible",
    endpoint: "https://api.anthropic.com/v1/messages",
    modelsEndpoint: "https://api.anthropic.com/v1/models",
    authType: "bearer",
    authHeader: "x-api-key",
  },
  cloudflare: {
    name: "Cloudflare Workers AI",
    type: "openai-compatible",
    endpoint: "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/run",
    authType: "bearer",
    authHeader: "Authorization",
  },
  together: {
    name: "Together AI",
    type: "openai-compatible",
    endpoint: "https://api.together.xyz/v1/chat/completions",
    modelsEndpoint: "https://api.together.xyz/v1/models",
    authType: "bearer",
    authHeader: "Authorization",
    defaultModel: "meta-llama/Meta-Llama-3.1-405B-Instruct-Turbo",
  },
}

/**
 * Validates and sanitizes a provider configuration
 * Prevents SSRF by enforcing HTTPS and blocking private IPs
 */
export function validateProviderConfig(config: ProviderConfig): { valid: boolean; error?: string } {
  // Must use HTTPS
  if (!config.endpoint.startsWith("https://")) {
    return { valid: false, error: "Endpoint must use HTTPS" }
  }

  try {
    const url = new URL(config.endpoint)
    // Block private/local IPs (SSRF protection)
    const hostname = url.hostname
    if (
      hostname === "localhost" ||
      hostname === "127.0.0.1" ||
      hostname.startsWith("10.") ||
      hostname.startsWith("192.168.") ||
      hostname.startsWith("172.16.") ||
      hostname.startsWith("172.17.") ||
      hostname.startsWith("172.18.") ||
      hostname.startsWith("172.19.") ||
      hostname.startsWith("172.20.") ||
      hostname.startsWith("172.21.") ||
      hostname.startsWith("172.22.") ||
      hostname.startsWith("172.23.") ||
      hostname.startsWith("172.24.") ||
      hostname.startsWith("172.25.") ||
      hostname.startsWith("172.26.") ||
      hostname.startsWith("172.27.") ||
      hostname.startsWith("172.28.") ||
      hostname.startsWith("172.29.") ||
      hostname.startsWith("172.30.") ||
      hostname.startsWith("172.31.") ||
      hostname.endsWith(".local") ||
      hostname.endsWith(".internal")
    ) {
      return { valid: false, error: "Private/local endpoints are not allowed" }
    }
  } catch {
    return { valid: false, error: "Invalid endpoint URL" }
  }

  // Validate auth type
  if (!["bearer", "api-key", "oauth", "none"].includes(config.authType)) {
    return { valid: false, error: "Invalid auth type" }
  }

  return { valid: true }
}

/**
 * Validates CSV provider entry
 */
export function validateCsvEntry(entry: CsvProviderEntry): { valid: boolean; error?: string } {
  if (!entry.name || entry.name.trim().length === 0) {
    return { valid: false, error: "Name is required" }
  }
  if (!entry.endpoint || entry.endpoint.trim().length === 0) {
    return { valid: false, error: "Endpoint is required" }
  }
  if (!entry.endpoint.startsWith("https://")) {
    return { valid: false, error: "Endpoint must use HTTPS" }
  }
  return { valid: true }
}

/**
 * Converts CSV entry to ProviderConfig
 */
export function csvToProviderConfig(entry: CsvProviderEntry): ProviderConfig {
  return {
    id: entry.name.toLowerCase().replace(/[^a-z0-9]/g, "-"),
    name: entry.name,
    type: (entry.format as ProviderConfig["type"]) || "custom",
    endpoint: entry.endpoint,
    authType: (entry.auth as ProviderConfig["authType"]) || "bearer",
    authHeader: entry.auth_header || "Authorization",
    defaultModel: entry.model,
    enabled: true,
    priority: 100,
    metadata: {
      method: entry.method || "POST",
      responsePath: entry.response_path || "choices.0.message.content",
    },
  }
}

/**
 * Fetches models from a provider's models endpoint
 */
export async function discoverModels(
  config: ProviderConfig,
  credentials: ProviderCredentials,
  env: Env,
  request = fetch,
  timeoutMs = 15000,
): Promise<DiscoveredModels> {
  const modelsUrl = config.modelsEndpoint
  if (!modelsUrl) {
    return { providerId: config.id, models: [], fetchedAt: Date.now(), error: "No models endpoint configured" }
  }

  try {
    const headers: Record<string, string> = { "Content-Type": "application/json" }
    const key = credentials.apiKey || env(config.id.toUpperCase() + "_API_KEY")

    if (config.authType === "bearer" && key) {
      headers[config.authHeader] = `Bearer ${key}`
    } else if (config.authType === "api-key" && key) {
      headers[config.authHeader] = key
    }

    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), timeoutMs)

    const response = await request(modelsUrl, {
      method: "GET",
      headers,
      signal: controller.signal,
      redirect: "error",
    })

    clearTimeout(timeout)

    if (!response.ok) {
      return { providerId: config.id, models: [], fetchedAt: Date.now(), error: `HTTP ${response.status}` }
    }

    const data = await response.json()
    const models = parseModelsResponse(config.id, data)

    return { providerId: config.id, models, fetchedAt: Date.now() }
  } catch (e) {
    return { providerId: config.id, models: [], fetchedAt: Date.now(), error: e instanceof Error ? e.message : "Unknown error" }
  }
}

/**
 * Parses provider-specific models response
 */
function parseModelsResponse(providerId: string, data: any): ProviderModel[] {
  const models: ProviderModel[] = []

  // OpenAI-compatible format
  if (Array.isArray(data.data)) {
    for (const model of data.data) {
      if (model.id && typeof model.id === "string") {
        models.push({
          id: model.id,
          name: model.name || model.id,
          providerId,
          capabilities: { tools: true, reasoning: false, temperature: true, modalities: { input: ["text"], output: ["text"] } },
          status: "active",
        })
      }
    }
    return models
  }

  // Anthropic format
  if (Array.isArray(data.models)) {
    for (const model of data.models) {
      if (model.id && typeof model.id === "string") {
        models.push({
          id: model.id,
          name: model.name || model.id,
          providerId,
          capabilities: { tools: true, reasoning: false, temperature: true, modalities: { input: ["text"], output: ["text"] } },
          status: model.status || "active",
        })
      }
    }
    return models
  }

  // Generic array
  if (Array.isArray(data)) {
    for (const model of data) {
      if (model.id && typeof model.id === "string") {
        models.push({
          id: model.id,
          name: model.name || model.id,
          providerId,
          capabilities: { tools: true, reasoning: false, temperature: true, modalities: { input: ["text"], output: ["text"] } },
          status: "active",
        })
      }
    }
    return models
  }

  return models
}

/**
 * Tests a provider connection with a simple request
 */
export async function testProvider(
  config: ProviderConfig,
  credentials: ProviderCredentials,
  env: Env,
  request = fetch,
  timeoutMs = 10000,
): Promise<{ success: boolean; error?: string; model?: string }> {
  if (!config.endpoint.startsWith("https://")) {
    return { success: false, error: "Invalid endpoint" }
  }

  const testPrompt = "Responda apenas: TESTE_OK"
  const key = credentials.apiKey || env(config.id.toUpperCase() + "_API_KEY")

  if (!key && config.authType !== "none") {
    return { success: false, error: "Missing credentials" }
  }

  try {
    const headers: Record<string, string> = { "Content-Type": "application/json" }
    if (config.authType === "bearer" && key) {
      headers[config.authHeader] = `Bearer ${key}`
    } else if (config.authType === "api-key" && key) {
      headers[config.authHeader] = key
    }

    const body: any = {
      model: config.defaultModel || "test",
      messages: [{ role: "user", content: testPrompt }],
      max_tokens: 10,
      stream: false,
    }

    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), timeoutMs)

    const response = await request(config.endpoint, {
      method: config.metadata?.method || "POST",
      headers,
      body: JSON.stringify(body),
      signal: controller.signal,
      redirect: "error",
    })

    clearTimeout(timeout)

    if (response.ok) {
      const data = await response.json()
      const text = extractResponseText(data, config.metadata?.responsePath)
      if (text?.includes("TESTE_OK")) {
        return { success: true, model: config.defaultModel }
      }
      return { success: true, model: config.defaultModel }
    }

    return { success: false, error: `HTTP ${response.status}` }
  } catch (e) {
    return { success: false, error: e instanceof Error ? e.message : "Connection failed" }
  }
}

/**
 * Extracts response text from provider response
 */
function extractResponseText(data: any, responsePath?: string): string {
  if (responsePath) {
    const parts = responsePath.split(".")
    let current = data
    for (const part of parts) {
      if (current && typeof current === "object") {
        const idx = parseInt(part, 10)
        current = !isNaN(idx) ? current[idx] : current[part]
      } else {
        return ""
      }
    }
    return typeof current === "string" ? current : JSON.stringify(current)
  }

  // Default OpenAI-compatible
  if (data.choices?.[0]?.message?.content) {
    return data.choices[0].message.content
  }
  // Anthropic
  if (data.content?.[0]?.text) {
    return data.content[0].text
  }
  // Generic
  if (typeof data === "string") return data
  return JSON.stringify(data)
}

/**
 * Generates provider configuration from template
 */
export function createProviderFromTemplate(templateId: string, overrides: Partial<ProviderConfig> = {}): ProviderConfig {
  const template = PROVIDER_TEMPLATES[templateId]
  if (!template) {
    throw new Error(`Unknown provider template: ${templateId}`)
  }
  return {
    id: templateId,
    ...template,
    enabled: true,
    priority: 100,
    ...overrides,
  } as ProviderConfig
}

/**
 * Lists available provider templates
 */
export function listProviderTemplates(): Array<{ id: string; name: string; type: string }> {
  return Object.entries(PROVIDER_TEMPLATES).map(([id, t]) => ({
    id,
    name: t.name || id,
    type: t.type || "custom",
  }))
}

/**
 * Validates and normalizes provider priority
 */
export function normalizePriority(priority: number): number {
  return Math.max(1, Math.min(1000, Math.floor(priority)))
}

/**
 * Parses CSV content into provider entries
 */
export function parseCsvProviders(csvContent: string): CsvProviderEntry[] {
  const lines = csvContent.trim().split("\n")
  if (lines.length < 2) return []

  const header = lines[0]
  const cols = parseCsvLine(header).map(c => c.trim().toLowerCase())
  const colMap = new Map<string, number>()
  cols.forEach((col, i) => colMap.set(col, i))

  const entries: CsvProviderEntry[] = []

  for (let i = 1; i < lines.length && entries.length < 500; i++) {
    const line = lines[i].trim()
    if (!line) continue

    const values = parseCsvLine(line)
    if (values.length < cols.length) continue

    const get = (key: string) => {
      const idx = colMap.get(key)
      return idx !== undefined && idx < values.length ? values[idx].trim() : ""
    }

    // Detect schema
    const isProviderSchema = colMap.has("name") && colMap.has("endpoint")
    const isFinderSchema = colMap.has("tipo") && colMap.has("valor")

    if (!isProviderSchema && !isFinderSchema) continue

    const entry: CsvProviderEntry = {
      name: isProviderSchema ? get("name") : get("tipo"),
      endpoint: isProviderSchema ? get("endpoint") : get("valor"),
      method: get("method") || get("metodo"),
      auth: get("auth"),
      auth_header: get("auth_header"),
      model: get("model"),
      format: get("format"),
      response_path: get("response_path"),
    }

    if (isFinderSchema && entry.endpoint) {
      try {
        const url = new URL(entry.endpoint)
        if (url.protocol !== "https:" || !url.hostname) {
          continue
        }
        if (!entry.name || entry.name === "API") {
          entry.name = "API — " + url.hostname
        }
      } catch {
        continue
      }
    }

    // Include all entries with at least some data; validation happens later
    if (entry.name || entry.endpoint) {
      entries.push(entry)
    }
  }

  return entries
}

/**
 * Parses a CSV line handling quoted fields
 */
function parseCsvLine(line: string): string[] {
  const result: string[] = []
  let current = ""
  let inQuotes = false

  for (let i = 0; i < line.length; i++) {
    const char = line[i]
    if (char === '"') {
      if (inQuotes && i + 1 < line.length && line[i + 1] === '"') {
        current += '"'
        i++
      } else {
        inQuotes = !inQuotes
      }
    } else if (char === "," && !inQuotes) {
      result.push(current)
      current = ""
    } else {
      current += char
    }
  }

  if (inQuotes) throw new Error("Unclosed quotes in CSV")
  result.push(current)
  return result
}
