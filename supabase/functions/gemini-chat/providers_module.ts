// Providers Module Schema — OTA modular content for provider configurations
// This module is delivered via signed OTA, no secrets included

export type ProvidersModule = {
  schema: 1
  version: number
  providers: ProviderConfig[]
  discovery: DiscoveryConfig
  routing: RoutingConfig
}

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

export type DiscoveryConfig = {
  enabled: boolean
  intervalHours: number
  timeoutSeconds: number
  cacheTtlHours: number
}

export type RoutingConfig = {
  defaultProvider?: string
  fallbackOrder: string[]
  autoSelect: boolean
  preferFree: boolean
  maxRetries: number
  timeoutSeconds: number
}

export const DEFAULT_PROVIDERS_MODULE: ProvidersModule = {
  schema: 1,
  version: 1,
  providers: [
    {
      id: "openrouter",
      name: "OpenRouter",
      type: "openai-compatible",
      endpoint: "https://openrouter.ai/api/v1/chat/completions",
      authType: "bearer",
      authHeader: "Authorization",
      modelsEndpoint: "https://openrouter.ai/api/v1/models",
      defaultModel: "openrouter/free",
      enabled: true,
      priority: 100,
      metadata: { responsePath: "choices.0.message.content" },
    },
    {
      id: "groq",
      name: "Groq",
      type: "openai-compatible",
      endpoint: "https://api.groq.com/openai/v1/chat/completions",
      authType: "bearer",
      authHeader: "Authorization",
      modelsEndpoint: "https://api.groq.com/openai/v1/models",
      defaultModel: "openai/gpt-oss-20b",
      enabled: true,
      priority: 90,
      metadata: { responsePath: "choices.0.message.content" },
    },
    {
      id: "gemini",
      name: "Google Gemini",
      type: "gemini",
      endpoint: "https://generativelanguage.googleapis.com/v1beta/models",
      authType: "api-key",
      authHeader: "x-goog-api-key",
      defaultModel: "gemini-1.5-flash",
      enabled: true,
      priority: 80,
    },
  ],
  discovery: {
    enabled: true,
    intervalHours: 24,
    timeoutSeconds: 15,
    cacheTtlHours: 168,
  },
  routing: {
    defaultProvider: "openrouter",
    fallbackOrder: ["openrouter", "groq", "gemini"],
    autoSelect: true,
    preferFree: true,
    maxRetries: 3,
    timeoutSeconds: 30,
  },
}

export function validateProvidersModule(data: any): data is ProvidersModule {
  if (!data || typeof data !== "object") return false
  if (data.schema !== 1) return false
  if (!Array.isArray(data.providers)) return false
  if (!data.discovery || typeof data.discovery !== "object") return false
  if (!data.routing || typeof data.routing !== "object") return false

  for (const provider of data.providers) {
    if (!provider.id || !provider.name || !provider.endpoint) return false
    if (!["openai-compatible", "anthropic-compatible", "gemini", "custom"].includes(provider.type)) return false
    if (!["bearer", "api-key", "oauth", "none"].includes(provider.authType)) return false
    if (!provider.endpoint.startsWith("https://")) return false
    if (provider.priority < 1 || provider.priority > 1000) return false
  }

  return true
}

export function getDefaultProvidersModule(): ProvidersModule {
  return DEFAULT_PROVIDERS_MODULE
}
