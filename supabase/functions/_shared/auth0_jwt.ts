// Shared Auth0 RS256 JWT verifier (Web Crypto, no external dependencies).
interface Auth0AudienceConfig {
  domain: string;
  audience: string;
}

export interface Auth0VerifierConfig extends Auth0AudienceConfig {
  ownerSub: string;
}

export interface Auth0ConnectorConfig extends Auth0AudienceConfig {
  clientId: string;
}

// Separate audience and native client: public connector tokens cannot be used as
// the private owner's gateway audience, and machine identities are not accepted.
export function readAuth0ConnectorConfig(env: (name: string) => string | undefined): Auth0ConnectorConfig | null {
  const domain = (env("AUTH0_DOMAIN") ?? "").trim();
  const audience = (env("AUTH0_CONNECTORS_AUDIENCE") ?? "").trim();
  const ownerAudience = (env("AUTH0_AUDIENCE") ?? "").trim();
  const clientId = (env("AUTH0_CONNECTORS_NATIVE_CLIENT_ID") ?? "").trim();
  if (!isValidAuth0Domain(domain) || !audience.startsWith("https://") || !ownerAudience || audience === ownerAudience || !/^[A-Za-z0-9_-]{8,128}$/.test(clientId)) return null;
  return { domain, audience, clientId };
}

export type Auth0VerifyResult =
  | { ok: true; sub: string; token: string }
  | { ok: false; status: number; code: string };

interface Jwk {
  kty?: string;
  kid?: string;
  use?: string;
  alg?: string;
  n?: string;
  e?: string;
}

interface JwksCacheEntry {
  keys: Map<string, CryptoKey>;
  fetchedAt: number;
}

const JWKS_TTL_MS = 10 * 60 * 1000;
const JWKS_REFRESH_COOLDOWN_MS = 15 * 1000;
const jwksCache = new Map<string, JwksCacheEntry>();

export function isValidAuth0Domain(domain: string): boolean {
  const d = domain.trim();
  return d.length > 0 && !d.includes("://") && !d.includes("/") && !d.includes("@") &&
    !/\s/.test(d) && /^[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(d);
}

/**
 * Read the `iss` claim of a bearer JWT WITHOUT verifying it.
 *
 * Routing hint only — decides which verification path runs (legacy Supabase
 * `/auth/v1/user` vs Auth0 JWKS). Both paths still perform full signature and
 * claim verification before trusting the token, so an attacker-controlled `iss`
 * can only pick a path that will reject the token.
 */
export function bearerIssuer(authHeader: string): string | undefined {
  const m = /^Bearer [A-Za-z0-9_-]+\.([A-Za-z0-9_-]+)\.[A-Za-z0-9_-]+$/.exec(authHeader);
  if (!m) return undefined;
  try {
    const segment = m[1];
    const pad = "=".repeat((4 - (segment.length % 4)) % 4);
    const raw = atob((segment + pad).replace(/-/g, "+").replace(/_/g, "/"));
    const bytes = Uint8Array.from(raw, (c) => c.charCodeAt(0));
    const claims = JSON.parse(new TextDecoder().decode(bytes));
    return claims && typeof claims.iss === "string" ? claims.iss : undefined;
  } catch {
    return undefined;
  }
}

export function readAuth0Config(env: (name: string) => string | undefined): Auth0VerifierConfig | null {
  const domain = (env("AUTH0_DOMAIN") ?? "").trim();
  const audience = (env("AUTH0_AUDIENCE") ?? "").trim();
  const ownerSub = (env("ELEANOR_OWNER_AUTH0_SUB") ?? "").trim();
  if (!isValidAuth0Domain(domain) || !audience.startsWith("https://") || ownerSub.length < 3 || ownerSub.length > 160) {
    return null;
  }
  return { domain, audience, ownerSub };
}

function base64UrlDecode(input: string): Uint8Array {
  const pad = "=".repeat((4 - (input.length % 4)) % 4);
  const b64 = (input + pad).replace(/-/g, "+").replace(/_/g, "/");
  const raw = atob(b64);
  const out = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
  return out;
}

function decodeJsonSegment(segment: string): Record<string, unknown> {
  return JSON.parse(new TextDecoder().decode(base64UrlDecode(segment)));
}

function audienceMatches(claimAud: unknown, expected: string): boolean {
  if (typeof claimAud === "string") return claimAud === expected;
  if (Array.isArray(claimAud)) return claimAud.some((v) => typeof v === "string" && v === expected);
  return false;
}

async function importRsaKey(jwk: Jwk): Promise<CryptoKey | null> {
  if (jwk.kty !== "RSA" || !jwk.n || !jwk.e) return null;
  if (jwk.alg && jwk.alg !== "RS256") return null;
  if (jwk.use && jwk.use !== "sig") return null;
  return await crypto.subtle.importKey(
    "jwk",
    { kty: "RSA", n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
}

async function loadSigningKey(
  domain: string,
  kid: string,
  fetchFn: typeof fetch,
  nowMs: number,
  cache: Map<string, JwksCacheEntry>,
): Promise<CryptoKey | null> {
  const cached = cache.get(domain);
  const fresh = cached && nowMs - cached.fetchedAt < JWKS_TTL_MS;
  if (fresh && cached.keys.has(kid)) return cached.keys.get(kid) ?? null;
  if (cached && nowMs - cached.fetchedAt < JWKS_REFRESH_COOLDOWN_MS) {
    return cached.keys.get(kid) ?? null;
  }
  const res = await fetchFn(`https://${domain}/.well-known/jwks.json`, {
    headers: { Accept: "application/json" },
    redirect: "error",
    signal: AbortSignal.timeout(6000),
  });
  if (!res.ok) {
    await res.body?.cancel();
    throw new Error("JWKS_UNAVAILABLE");
  }
  const payload = await res.json() as { keys?: Jwk[] };
  const keys = new Map<string, CryptoKey>();
  for (const jwk of Array.isArray(payload?.keys) ? payload.keys : []) {
    if (!jwk.kid) continue;
    const key = await importRsaKey(jwk);
    if (key) keys.set(jwk.kid, key);
  }
  cache.set(domain, { keys, fetchedAt: nowMs });
  return keys.get(kid) ?? null;
}

async function verifyAuth0Claims(
  authHeader: string,
  config: Auth0AudienceConfig,
  fetchFn: typeof fetch = fetch,
  nowMs: number = Date.now(),
  cache: Map<string, JwksCacheEntry> = jwksCache,
): Promise<{ ok: true; claims: Record<string, unknown>; token: string } | { ok: false; status: number; code: string }> {
  if (!/^Bearer [A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(authHeader) || authHeader.length > 8192) {
    return { ok: false, status: 401, code: "AUTH_REQUIRED" };
  }
  const token = authHeader.slice("Bearer ".length);
  const parts = token.split(".");
  if (parts.length !== 3) return { ok: false, status: 401, code: "AUTH_REQUIRED" };

  let header: Record<string, unknown>;
  let claims: Record<string, unknown>;
  try {
    header = decodeJsonSegment(parts[0]);
    claims = decodeJsonSegment(parts[1]);
  } catch {
    return { ok: false, status: 401, code: "SESSION_INVALID" };
  }

  if (header.alg !== "RS256" || typeof header.kid !== "string" || !header.kid.length) {
    return { ok: false, status: 401, code: "SESSION_INVALID" };
  }

  let key: CryptoKey | null;
  try {
    key = await loadSigningKey(config.domain, header.kid, fetchFn, nowMs, cache);
  } catch {
    return { ok: false, status: 503, code: "AUTH_SERVICE_UNAVAILABLE" };
  }
  if (!key) return { ok: false, status: 401, code: "SESSION_INVALID" };

  const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  let signature: Uint8Array;
  try {
    signature = base64UrlDecode(parts[2]);
  } catch {
    return { ok: false, status: 401, code: "SESSION_INVALID" };
  }
  const validSig = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    key,
    signature as BufferSource,
    signingInput as BufferSource,
  );
  if (!validSig) return { ok: false, status: 401, code: "SESSION_INVALID" };

  const nowSec = Math.floor(nowMs / 1000);
  const expectedIssuer = `https://${config.domain}/`;
  if (claims.iss !== expectedIssuer) return { ok: false, status: 401, code: "SESSION_INVALID" };
  if (!audienceMatches(claims.aud, config.audience)) return { ok: false, status: 401, code: "SESSION_INVALID" };
  if (typeof claims.exp !== "number" || claims.exp <= nowSec) {
    return { ok: false, status: 401, code: "SESSION_INVALID" };
  }
  if (typeof claims.nbf === "number" && claims.nbf > nowSec + 60) {
    return { ok: false, status: 401, code: "SESSION_INVALID" };
  }
  return { ok: true, claims, token };
}

// Preserve the existing owner-only boundary and error contract.
export async function verifyAuth0Owner(
  authHeader: string, config: Auth0VerifierConfig, fetchFn: typeof fetch = fetch,
  nowMs: number = Date.now(), cache: Map<string, JwksCacheEntry> = jwksCache,
): Promise<Auth0VerifyResult> {
  const result = await verifyAuth0Claims(authHeader, config, fetchFn, nowMs, cache);
  if (!result.ok) return result;
  if (typeof result.claims.sub !== "string" || result.claims.sub !== config.ownerSub) {
    return { ok: false, status: 403, code: "OWNER_REQUIRED" };
  }
  return { ok: true, sub: result.claims.sub, token: result.token };
}

// Public connector boundary. Only the verified end-user subject and designated
// native client may invoke this API; callers cannot specify a different subject.
export async function verifyAuth0ConnectorUser(
  authHeader: string, config: Auth0ConnectorConfig, fetchFn: typeof fetch = fetch,
  nowMs: number = Date.now(), cache: Map<string, JwksCacheEntry> = jwksCache,
): Promise<Auth0VerifyResult> {
  const result = await verifyAuth0Claims(authHeader, config, fetchFn, nowMs, cache);
  if (!result.ok) return result;
  const { sub, azp, gty, scope } = result.claims;
  if (typeof sub !== "string" || sub.length < 3 || sub.length > 160 || sub.endsWith("@clients") || azp !== config.clientId || gty === "client-credentials") {
    return { ok: false, status: 403, code: "CONNECTOR_USER_REQUIRED" };
  }
  if (typeof scope !== "string" || !scope.split(/\s+/).includes("use:connectors")) {
    return { ok: false, status: 403, code: "CONNECTOR_SCOPE_REQUIRED" };
  }
  return { ok: true, sub, token: result.token };
}
