// Provider Manager — Handles provider connections, credentials, and lifecycle
// Inspired by OpenCode's Integration and Credential systems

import { ProviderConfig, ProviderCredentials, ProviderModel, ProviderStatus, DiscoveredModels, CsvProviderEntry, listProviderTemplates, createProviderFromTemplate, validateProviderConfig, validateCsvEntry, csvToProviderConfig, parseCsvProviders, parseCsvProvidersBatches, discoverModels, testProvider, generateWithProvider, PROVIDER_TEMPLATES, type DnsResolver } from "./universal_provider.ts"

// Re-export types from universal_provider
export type { ProviderConfig, ProviderCredentials, ProviderStatus, DiscoveredModels, ProviderModel, CsvProviderEntry }

// Re-export functions from universal_provider
export { validateProviderConfig, discoverModels, createProviderFromTemplate, listProviderTemplates, validateCsvEntry, csvToProviderConfig, parseCsvProviders, parseCsvProvidersBatches, testProvider, generateWithProvider, PROVIDER_TEMPLATES } from "./universal_provider.ts"

type Env = (name: string) => string | undefined

// Provider registry stored in modular OTA
export type ProviderRegistry = {
  version: number
  providers: ProviderConfig[]
  updatedAt: number
}

// Provider credentials stored securely (NOT in OTA)
export type CredentialStore = {
  version: number
  credentials: Record<string, ProviderCredentials>
  updatedAt: number
}

// Models cache
export type ModelsCache = {
  version: number
  discovered: Record<string, DiscoveredModels>
  updatedAt: number
}

/**
 * Validates and merges provider registry from OTA module
 */
export function parseProviderRegistry(json: string): ProviderRegistry {
  const data = JSON.parse(json)
  if (!data.providers || !Array.isArray(data.providers)) {
    throw new Error("Invalid provider registry: missing providers array")
  }

  const validated = data.providers
    .map((p: unknown) => {
      const validation = validateProviderConfig(p as ProviderConfig)
      return validation.valid ? p : null
    })
    .filter((p: unknown): p is ProviderConfig => p !== null)

  return {
    version: data.version || 1,
    providers: validated,
    updatedAt: data.updatedAt || Date.now(),
  }
}

/**
 * Serializes provider registry for OTA storage
 */
export function serializeProviderRegistry(registry: ProviderRegistry): string {
  return JSON.stringify({
    version: registry.version,
    providers: registry.providers,
    updatedAt: registry.updatedAt,
  })
}

/**
 * Gets enabled providers sorted by priority
 */
export function getEnabledProviders(registry: ProviderRegistry): ProviderConfig[] {
  return registry.providers
    .filter(p => p.enabled)
    .sort((a, b) => b.priority - a.priority)
}

/**
 * Finds provider by ID
 */
export function findProvider(registry: ProviderRegistry, id: string): ProviderConfig | undefined {
  return registry.providers.find(p => p.id === id)
}

/**
 * Adds or updates a provider in the registry
 */
export function upsertProvider(registry: ProviderRegistry, config: ProviderConfig): ProviderRegistry {
  const validation = validateProviderConfig(config)
  if (!validation.valid) {
    throw new Error(`Invalid provider config: ${validation.error}`)
  }

  const existingIndex = registry.providers.findIndex(p => p.id === config.id)
  const providers = [...registry.providers]

  if (existingIndex >= 0) {
    providers[existingIndex] = { ...config, id: config.id }
  } else {
    providers.push(config)
  }

  return {
    version: registry.version + 1,
    providers,
    updatedAt: Date.now(),
  }
}

/**
 * Removes a provider from the registry
 */
export function removeProvider(registry: ProviderRegistry, id: string): ProviderRegistry {
  return {
    version: registry.version + 1,
    providers: registry.providers.filter(p => p.id !== id),
    updatedAt: Date.now(),
  }
}

/**
 * Enables/disables a provider
 */
export function setProviderEnabled(registry: ProviderRegistry, id: string, enabled: boolean): ProviderRegistry {
  const provider = registry.providers.find(p => p.id === id)
  if (!provider) throw new Error(`Provider not found: ${id}`)

  return upsertProvider(registry, { ...provider, enabled })
}

/**
 * Sets provider priority
 */
export function setProviderPriority(registry: ProviderRegistry, id: string, priority: number): ProviderRegistry {
  const provider = registry.providers.find(p => p.id === id)
  if (!provider) throw new Error(`Provider not found: ${id}`)

  return upsertProvider(registry, { ...provider, priority: Math.max(1, Math.min(1000, priority)) })
}

/**
 * Parses CSV and imports providers into registry
 */
export function importCsvProviders(csvContent: string, registry: ProviderRegistry): { registry: ProviderRegistry; imported: number; errors: string[] } {
  let currentRegistry = registry
  const errors: string[] = []
  let imported = 0

  for (const batch of parseCsvProvidersBatches(csvContent)) {
    for (const entry of batch) {
      const validation = validateCsvEntry(entry)
      if (!validation.valid) {
        errors.push(`${entry.name}: ${validation.error}`)
        continue
      }

      const config = csvToProviderConfig(entry)
      if (currentRegistry.providers.some(p => p.endpoint === config.endpoint)) {
        errors.push(`${entry.name}: duplicate endpoint`)
        continue
      }

      currentRegistry = upsertProvider(currentRegistry, config)
      imported++
    }
  }

  return { registry: currentRegistry, imported, errors }
}

/**
 * Gets provider status including connection test
 */
export async function getProviderStatus(
  config: ProviderConfig,
  credentials: ProviderCredentials | undefined,
  env: Env,
  request = fetch,
): Promise<ProviderStatus> {
  const base: ProviderStatus = {
    id: config.id,
    name: config.name,
    configured: true,
    enabled: config.enabled,
    authenticated: false,
  }

  if (!config.enabled) return base

  const test = await testProvider(config, credentials || { providerId: config.id }, env, request)
  return {
    ...base,
    authenticated: test.success,
    lastTested: Date.now(),
    error: test.error,
  }
}

/**
 * Gets all provider statuses
 */
export async function getAllProviderStatuses(
  registry: ProviderRegistry,
  credentials: Record<string, ProviderCredentials>,
  env: Env,
  request = fetch,
): Promise<ProviderStatus[]> {
  const enabled = getEnabledProviders(registry)
  const results = await Promise.all(
    enabled.map(config => getProviderStatus(config, credentials[config.id], env, request))
  )
  return results
}

/**
 * Discovers models for all enabled providers
 */
export async function discoverAllModels(
  registry: ProviderRegistry,
  credentials: Record<string, ProviderCredentials>,
  env: Env,
  request = fetch,
): Promise<DiscoveredModels[]> {
  const enabled = getEnabledProviders(registry)
  const results = await Promise.all(
    enabled.map(config => discoverModels(config, credentials[config.id] || { providerId: config.id }, env, request))
  )
  return results
}

/**
 * Gets available models from all providers (for model selector)
 */
export function getAvailableModels(
  cache: ModelsCache,
  registry: ProviderRegistry,
): Array<{ model: ProviderModel; provider: ProviderConfig }> {
  const results: Array<{ model: ProviderModel; provider: ProviderConfig }> = []

  for (const provider of getEnabledProviders(registry)) {
    const discovered = cache.discovered[provider.id]
    if (discovered && !discovered.error) {
      for (const model of discovered.models) {
        results.push({ model, provider })
      }
    }
  }

  return results
}

/**
 * Finds a model by ID across all providers
 */
export function findModel(
  cache: ModelsCache,
  registry: ProviderRegistry,
  modelId: string,
): { model: ProviderModel; provider: ProviderConfig } | undefined {
  for (const provider of getEnabledProviders(registry)) {
    const discovered = cache.discovered[provider.id]
    if (discovered && !discovered.error) {
      const model = discovered.models.find(m => m.id === modelId)
      if (model) return { model, provider }
    }
  }
  return undefined
}

/**
 * Creates a provider from template with overrides
 */
export function createProviderFromTemplateSafe(templateId: string, overrides: Partial<ProviderConfig> = {}): ProviderConfig {
  return createProviderFromTemplate(templateId, overrides)
}

/**
 * Lists available provider templates
 */
export function getProviderTemplates() {
  return listProviderTemplates()
}

/**
 * Validates CSV content and returns preview
 */
export function previewCsvImport(csvContent: string): { valid: CsvProviderEntry[]; invalid: Array<{ entry: CsvProviderEntry; error: string }> } {
  const entries = parseCsvProviders(csvContent)
  const valid: CsvProviderEntry[] = []
  const invalid: Array<{ entry: CsvProviderEntry; error: string }> = []

  for (const entry of entries) {
    const validation = validateCsvEntry(entry)
    if (validation.valid) {
      valid.push(entry)
    } else {
      invalid.push({ entry, error: validation.error || "Invalid entry" })
    }
  }

  return { valid, invalid }
}

/**
 * Exports provider registry to CSV
 */
export function exportProvidersToCsv(registry: ProviderRegistry): string {
  const headers = ["name", "endpoint", "method", "auth", "auth_header", "model", "format", "response_path"]
  const rows = registry.providers.map((p: ProviderConfig) => [
    p.name,
    p.endpoint,
    p.metadata?.method || "POST",
    p.authType,
    p.authHeader,
    p.defaultModel || "",
    p.type,
    p.metadata?.responsePath || "choices.0.message.content",
  ])

  return [headers.join(","), ...rows.map(r => r.map(c => `"${c.replace(/"/g, '""')}"`).join(","))].join("\n")
}

/**
 * Gets the default model for a provider
 */
export function getDefaultModel(config: ProviderConfig, cache: ModelsCache): string | undefined {
  if (config.defaultModel) return config.defaultModel

  const discovered = cache.discovered[config.id]
  if (discovered && !discovered.error && discovered.models.length > 0) {
    return discovered.models[0].id
  }

  return undefined
}

/**
 * Validates if a model belongs to a provider
 */
export function validateModelForProvider(cache: ModelsCache, providerId: string, modelId: string): boolean {
  const discovered = cache.discovered[providerId]
  if (!discovered || discovered.error) return false
  return discovered.models.some(m => m.id === modelId)
}

export type ProviderSelection = {
  model?: string
  credentials?: Record<string, ProviderCredentials>
  registry?: ProviderRegistry
}

/** Loads the OTA-signed provider registry supplied to the gateway. */
export function loadProviderRegistry(env: Env): ProviderRegistry {
  const raw = env("ELEANOR_PROVIDERS_REGISTRY_JSON") || env("ELEANOR_PROVIDERS_OTA_MODULE")
  if (!raw) return { version: 1, providers: [], updatedAt: 0 }
  return parseProviderRegistry(raw)
}

/** Executes generation through the registry-selected provider, model and credentials. */
export async function generateWithRegisteredProvider(
  registry: ProviderRegistry,
  providerId: string,
  selection: ProviderSelection | undefined,
  env: Env,
  prompt: string,
  request = fetch,
  resolveDns?: DnsResolver,
  remainingMs = 30000,
): Promise<{ model: string; text: string } | null> {
  const config = findProvider(registry, providerId)
  if (!config?.enabled || remainingMs <= 0) return null
  const credentials = selection?.credentials?.[providerId] || { providerId }
  const model = selection?.model || config.defaultModel
  return generateWithProvider(config, credentials, env, prompt, request, Math.max(1, Math.floor(remainingMs)), resolveDns, model)
}
