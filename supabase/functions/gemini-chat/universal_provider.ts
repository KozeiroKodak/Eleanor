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

export type DnsResolver = (hostname: string) => Promise<string[]>

function isPrivateOrReservedAddress(address: string): boolean {
  const ip = address.trim().toLowerCase().replace(/^\[|\]$/g, "")
  if (ip === "::" || ip === "::1" || ip.startsWith("fc") || ip.startsWith("fd") || ip.startsWith("fe8") || ip.startsWith("fe9") || ip.startsWith("fea") || ip.startsWith("feb") || ip.startsWith("ff")) return true
  if (ip.startsWith("::ffff:")) return isPrivateOrReservedAddress(ip.slice(7))
  if (!/^\d{1,3}(?:\.\d{1,3}){3}$/.test(ip)) return false
  const parts = ip.split(".").map(Number)
  if (parts.some(n => !Number.isInteger(n) || n < 0 || n > 255)) return true
  const [a, b] = parts
  return a === 0 || a === 10 || a === 127 || (a === 100 && b >= 64 && b <= 127) ||
    (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) || (a === 192 && b === 0) ||
    (a === 198 && (b === 18 || b === 19 || b === 51)) || a >= 224
}

function isPrivateHostname(hostname: string): boolean {
  const host = hostname.toLowerCase().replace(/\.$/, "")
  return host === "localhost" || host === "localhost.localdomain" || host === "metadata.google.internal" ||
    host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal") ||
    host.endsWith(".lan") || host.endsWith(".home") || host.endsWith(".corp")
}

/** Validates a URL used by a provider, including optional model discovery URLs. */
export function validateEndpointUrl(endpoint: string): { valid: boolean; error?: string } {
  if (!endpoint.startsWith("https://")) return { valid: false, error: "Endpoint must use HTTPS" }
  try {
    const url = new URL(endpoint)
    if (url.username || url.password) return { valid: false, error: "Credentials in endpoint URL are not allowed" }
    const host = url.hostname.toLowerCase().replace(/\.$/, "")
    if (!host || isPrivateHostname(host) || isPrivateOrReservedAddress(host)) {
      return { valid: false, error: "Private/local endpoints are not allowed" }
    }
    return { valid: true }
  } catch {
    return { valid: false, error: "Invalid endpoint URL" }
  }
}

async function defaultResolveDns(hostname: string): Promise<string[]> {
  if (typeof Deno.resolveDns !== "function") return []
  try {
    const a = await Deno.resolveDns(hostname, "A")
    const aaaa = await Deno.resolveDns(hostname, "AAAA").catch(() => [])
    const addresses = [...a, ...aaaa]
    if (addresses.length === 0) throw new Error("No public DNS records")
    return addresses
  } catch (e) {
    throw new Error("DNS resolution failed: " + (e instanceof Error ? e.message : "unknown error"))
  }
}

/** Resolves provider hosts and rejects DNS answers that point at non-public networks. */
export async function assertSafeEndpoint(endpoint: string, resolveDns: DnsResolver = defaultResolveDns): Promise<void> {
  const validation = validateEndpointUrl(endpoint)
  if (!validation.valid) throw new Error(validation.error)
  const hostname = new URL(endpoint).hostname.replace(/^\[|\]$/g, "")
  if (isPrivateOrReservedAddress(hostname)) throw new Error("Private/local endpoints are not allowed")
  const addresses = await resolveDns(hostname)
  if (addresses.length === 0) throw new Error("No public DNS records")
  for (const address of addresses) {
    if (isPrivateOrReservedAddress(address)) throw new Error("Endpoint resolves to a private/local address")
  }
}

async function assertSafeProviderEndpoints(config: ProviderConfig, resolveDns?: DnsResolver): Promise<void> {
  await assertSafeEndpoint(config.endpoint, resolveDns)
  if (config.modelsEndpoint) await assertSafeEndpoint(config.modelsEndpoint, resolveDns)
}

export type TlsConnector = (options: Deno.ConnectTlsOptions) => Promise<Deno.TlsConn>

async function readTlsResponse(conn: Deno.TlsConn): Promise<Response> {
  const decoder = new TextDecoder()
  const chunks: Uint8Array[] = []
  let total = 0
  while (true) {
    const buffer = new Uint8Array(16384)
    const count = await conn.read(buffer)
    if (count === null) break
    total += count
    if (total > 1048576) throw new Error("Provider response too large")
    chunks.push(buffer.slice(0, count))
  }
  const bytes = new Uint8Array(total)
  let offset = 0
  for (const chunk of chunks) {
    bytes.set(chunk, offset)
    offset += chunk.length
  }
  const text = decoder.decode(bytes)
  const split = text.indexOf("\r\n\r\n")
  if (split < 0) throw new Error("Invalid HTTP response")
  const head = text.slice(0, split)
  const lines = head.split("\r\n")
  const statusParts = lines[0].split(" ")
  const status = Number(statusParts[1])
  if (!Number.isInteger(status) || status < 100 || status > 599) throw new Error("Invalid HTTP status")
  const headers = new Headers()
  for (const line of lines.slice(1)) {
    const colon = line.indexOf(":")
    if (colon > 0) headers.append(line.slice(0, colon).trim(), line.slice(colon + 1).trim())
  }
  let body = text.slice(split + 4)
  if ((headers.get("transfer-encoding") || "").toLowerCase().includes("chunked")) {
    let decoded = ""
    while (body.length) {
      const end = body.indexOf("\r\n")
      if (end < 0) throw new Error("Invalid chunked response")
      const size = parseInt(body.slice(0, end), 16)
      if (!Number.isFinite(size) || size < 0) throw new Error("Invalid chunk size")
      if (size === 0) break
      decoded += body.slice(end + 2, end + 2 + size)
      body = body.slice(end + 2 + size + 2)
    }
    body = decoded
  }
  return new Response(body, { status, statusText: statusParts.slice(2).join(" "), headers })
}

/** Uses the effective TLS peer address, closing the DNS-to-connection rebinding window. */
export async function secureProviderRequest(
  input: string | URL,
  init: RequestInit = {},
  connect: TlsConnector = Deno.connectTls,
): Promise<Response> {
  const target = new URL(input)
  const port = target.port ? Number(target.port) : 443
  const conn = await connect({ hostname: target.hostname.replace(/^\[|\]$/g, ""), port })
  const timeout = setTimeout(() => { try { conn.close() } catch {} }, 30000)
  try {
    const remote = (conn.remoteAddr as Deno.NetAddr).hostname
    if (isPrivateOrReservedAddress(remote)) throw new Error("Endpoint connected to a private/local address")
    const method = init.method || "GET"
    const headers = new Headers(init.headers)
    if (!headers.has("host")) headers.set("host", target.host)
    headers.set("connection", "close")
    const body = init.body === undefined || init.body === null ? "" : String(init.body)
    headers.set("content-length", String(new TextEncoder().encode(body).length))
    const request = `${method} ${target.pathname}${target.search} HTTP/1.1\r\n${Array.from(headers).map(([k, v]) => `${k}: ${v}`).join("\r\n")}\r\n\r\n${body}`
    await conn.write(new TextEncoder().encode(request))
    return await readTlsResponse(conn)
  } finally {
    clearTimeout(timeout)
    conn.close()
  }
}

/**
 * Validates and sanitizes a provider configuration
 * Prevents SSRF by enforcing HTTPS and blocking private IPs
 */
export function validateProviderConfig(config: ProviderConfig): { valid: boolean; error?: string } {
  const endpoint = validateEndpointUrl(config.endpoint)
  if (!endpoint.valid) return endpoint
  if (config.modelsEndpoint) {
    const models = validateEndpointUrl(config.modelsEndpoint)
    if (!models.valid) return models
  }
  if (!["openai-compatible", "anthropic-compatible", "gemini", "custom"].includes(config.type)) {
    return { valid: false, error: "Invalid provider type" }
  }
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

export type ProviderProtocolAdapter = {
  protocol: ProviderConfig["type"]
  endpoint(config: ProviderConfig): string
  body(config: ProviderConfig, prompt: string, testOnly: boolean): unknown
  extractText(data: unknown, responsePath?: string): string
  authHeaders(config: ProviderConfig, key?: string): Record<string, string>
}

function openAiBody(config: ProviderConfig, prompt: string, testOnly: boolean) {
  return {
    model: config.defaultModel || "test",
    messages: [{ role: "user", content: prompt }],
    max_tokens: testOnly ? 10 : 1024,
    stream: false,
  }
}

function textAtPath(data: unknown, path: string): string {
  let current = data as any
  for (const part of path.split(".")) {
    if (!current || typeof current !== "object") return ""
    const index = /^\d+$/.test(part) ? Number(part) : part
    current = current[index]
  }
  return typeof current === "string" ? current : ""
}

const openAiAdapter: ProviderProtocolAdapter = {
  protocol: "openai-compatible",
  endpoint: config => config.endpoint,
  body: openAiBody,
  extractText: data => {
    const content = (data as any)?.choices?.[0]?.message?.content
    return typeof content === "string" ? content : ""
  },
  authHeaders: (config, key) => key ? { [config.authHeader]: config.authType === "api-key" ? key : `Bearer ${key}` } : {},
}

const anthropicAdapter: ProviderProtocolAdapter = {
  protocol: "anthropic-compatible",
  endpoint: config => config.endpoint,
  body: openAiBody,
  extractText: data => {
    const content = (data as any)?.content
    return Array.isArray(content) && typeof content[0]?.text === "string" ? content[0].text : ""
  },
  authHeaders: (config, key) => key ? { [config.authHeader || "x-api-key"]: key, "anthropic-version": "2023-06-01" } : { "anthropic-version": "2023-06-01" },
}

const geminiAdapter: ProviderProtocolAdapter = {
  protocol: "gemini",
  endpoint: config => {
    if (config.endpoint.endsWith(":generateContent")) return config.endpoint
    const model = config.defaultModel || "gemini-1.5-flash"
    return config.endpoint.replace(/\/models\/?$/, `/models/${model}:generateContent`)
  },
  body: (config, prompt, testOnly) => ({
    contents: [{ role: "user", parts: [{ text: prompt }] }],
    generationConfig: { maxOutputTokens: testOnly ? 10 : 1024 },
  }),
  extractText: data => {
    const parts = (data as any)?.candidates?.[0]?.content?.parts
    return Array.isArray(parts) && typeof parts[0]?.text === "string" ? parts[0].text : ""
  },
  authHeaders: (config, key) => key ? { [config.authHeader || "x-goog-api-key"]: key } : {},
}

const customAdapter: ProviderProtocolAdapter = {
  ...openAiAdapter,
  protocol: "custom",
  extractText: (data, responsePath) => responsePath ? textAtPath(data, responsePath) : openAiAdapter.extractText(data),
}

export function getProviderProtocolAdapter(type: ProviderConfig["type"]): ProviderProtocolAdapter {
  switch (type) {
    case "openai-compatible": return openAiAdapter
    case "anthropic-compatible": return anthropicAdapter
    case "gemini": return geminiAdapter
    case "custom": return customAdapter
    default: throw new Error(`Unsupported provider protocol: ${type}`)
  }
}

function providerKey(config: ProviderConfig, credentials: ProviderCredentials, env: Env): string | undefined {
  return credentials.apiKey || credentials.oauthToken || env(config.id.toUpperCase() + "_API_KEY")
}

function assertCredentialBinding(config: ProviderConfig, credentials: ProviderCredentials): void {
  if (credentials.providerId !== config.id) throw new Error("Credential provider mismatch")
  const boundEndpoint = credentials.metadata?.endpoint
  if (boundEndpoint && new URL(boundEndpoint).hostname !== new URL(config.endpoint).hostname) {
    throw new Error("Credential endpoint mismatch")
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
  resolveDns?: DnsResolver,
): Promise<DiscoveredModels> {
  const modelsUrl = config.modelsEndpoint
  if (!modelsUrl) {
    return { providerId: config.id, models: [], fetchedAt: Date.now(), error: "No models endpoint configured" }
  }

  try {
    const validation = validateProviderConfig(config)
    if (!validation.valid) return { providerId: config.id, models: [], fetchedAt: Date.now(), error: validation.error }
    assertCredentialBinding(config, credentials)
    await assertSafeProviderEndpoints(config, resolveDns)

    const adapter = getProviderProtocolAdapter(config.type)
    const headers: Record<string, string> = { "Content-Type": "application/json", ...adapter.authHeaders(config, providerKey(config, credentials, env)) }

    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), timeoutMs)

    const requestImpl = request === fetch ? secureProviderRequest : request
    const response = await requestImpl(modelsUrl, {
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
    const models = parseModelsResponse(config.id, data, config.type)

    return { providerId: config.id, models, fetchedAt: Date.now() }
  } catch (e) {
    return { providerId: config.id, models: [], fetchedAt: Date.now(), error: e instanceof Error ? e.message : "Unknown error" }
  }
}

/**
 * Parses provider-specific models response
 */
function parseModelsResponse(providerId: string, data: any, protocol: ProviderConfig["type"] = "openai-compatible"): ProviderModel[] {
  const models: ProviderModel[] = []

  if (protocol === "gemini" && Array.isArray(data.models)) {
    for (const model of data.models) {
      const name = typeof model.name === "string" ? model.name.replace(/^models\//, "") : ""
      if (name) {
        models.push({
          id: name,
          name: model.displayName || name,
          providerId,
          capabilities: { tools: true, reasoning: false, temperature: true, modalities: { input: ["text"], output: ["text"] } },
          status: "active",
        })
      }
    }
    return models
  }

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
  resolveDns?: DnsResolver,
): Promise<{ success: boolean; error?: string; model?: string }> {
  const validation = validateProviderConfig(config)
  if (!validation.valid) return { success: false, error: validation.error }
  assertCredentialBinding(config, credentials)

  const key = providerKey(config, credentials, env)
  if (!key && config.authType !== "none") return { success: false, error: "Missing credentials" }

  try {
    await assertSafeProviderEndpoints(config, resolveDns)
    const adapter = getProviderProtocolAdapter(config.type)
    const headers: Record<string, string> = { "Content-Type": "application/json", ...adapter.authHeaders(config, key) }
    const testPrompt = "Responda apenas: TESTE_OK"
    const body = adapter.body(config, testPrompt, true)

    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), timeoutMs)

    const requestImpl = request === fetch ? secureProviderRequest : request
    const response = await requestImpl(adapter.endpoint(config), {
      method: config.metadata?.method || "POST",
      headers,
      body: JSON.stringify(body),
      signal: controller.signal,
      redirect: "error",
    })

    clearTimeout(timeout)

    if (!response.ok) return { success: false, error: `HTTP ${response.status}` }

    const data = await response.json()
    const text = adapter.extractText(data, config.metadata?.responsePath)
    if (!text.includes("TESTE_OK")) return { success: false, error: "Invalid provider response" }
    return { success: true, model: config.defaultModel }
  } catch (e) {
    return { success: false, error: e instanceof Error ? e.message : "Connection failed" }
  }
}

/** Generates text using the selected provider protocol adapter. */
export async function generateWithProvider(
  config: ProviderConfig,
  credentials: ProviderCredentials,
  env: Env,
  prompt: string,
  request = fetch,
  timeoutMs = 30000,
  resolveDns?: DnsResolver,
  modelOverride?: string,
): Promise<{ model: string; text: string } | null> {
  const validation = validateProviderConfig(config)
  if (!validation.valid) return null
  assertCredentialBinding(config, credentials)
  const key = providerKey(config, credentials, env)
  if (!key && config.authType !== "none") return null

  try {
    await assertSafeProviderEndpoints(config, resolveDns)
    const effective = modelOverride ? { ...config, defaultModel: modelOverride } : config
    const adapter = getProviderProtocolAdapter(effective.type)
    const headers: Record<string, string> = { "Content-Type": "application/json", ...adapter.authHeaders(effective, key) }
    const body = adapter.body(effective, prompt, false)
    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), timeoutMs)
    const requestImpl = request === fetch ? secureProviderRequest : request
    const response = await requestImpl(adapter.endpoint(effective), {
      method: effective.metadata?.method || "POST",
      headers,
      body: JSON.stringify(body),
      signal: controller.signal,
      redirect: "error",
    })
    clearTimeout(timeout)
    if (!response.ok) return null
    const data = await response.json()
    const text = adapter.extractText(data, effective.metadata?.responsePath).trim()
    if (!text || text.length > 4000) return null
    const actual = typeof (data as any)?.model === "string" ? (data as any).model : effective.defaultModel || "custom"
    return { model: actual, text }
  } catch {
    return null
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
export function* parseCsvProvidersBatches(csvContent: string, batchSize = 100): Generator<CsvProviderEntry[]> {
  const lines = csvContent.trim().split("\n")
  if (lines.length < 2) return

  const header = lines[0]
  const cols = parseCsvLine(header).map(c => c.trim().toLowerCase())
  const colMap = new Map<string, number>()
  cols.forEach((col, i) => colMap.set(col, i))

  let batch: CsvProviderEntry[] = []
  const size = Math.max(1, Math.floor(batchSize))

  for (let i = 1; i < lines.length; i++) {
    const line = lines[i].trim()
    if (!line) continue

    const values = parseCsvLine(line)
    if (values.length < cols.length) continue

    const get = (key: string) => {
      const idx = colMap.get(key)
      return idx !== undefined && idx < values.length ? values[idx].trim() : ""
    }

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
        if (url.protocol !== "https:" || !url.hostname) continue
        if (!entry.name || entry.name === "API") entry.name = "API — " + url.hostname
      } catch {
        continue
      }
    }

    if (entry.name || entry.endpoint) {
      batch.push(entry)
      if (batch.length >= size) {
        yield batch
        batch = []
      }
    }
  }

  if (batch.length) yield batch
}

/** Parses every CSV row in bounded batches; no silent row limit is applied. */
export function parseCsvProviders(csvContent: string): CsvProviderEntry[] {
  const entries: CsvProviderEntry[] = []
  for (const batch of parseCsvProvidersBatches(csvContent)) entries.push(...batch)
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
