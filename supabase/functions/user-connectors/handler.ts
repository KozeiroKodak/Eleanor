import { type Auth0ConnectorConfig, type Auth0VerifyResult, readAuth0ConnectorConfig, verifyAuth0ConnectorUser } from "../_shared/auth0_jwt.ts";

type Provider = "github" | "supabase";
interface Deps {
  env: (name: string) => string | undefined;
  fetchFn: typeof fetch;
  verifyUser?: (header: string, config: Auth0ConnectorConfig) => Promise<Auth0VerifyResult>;
}
const reply = (status: number, body: Record<string, unknown>) => Response.json(body, {
  status, headers: { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" },
});
async function boundedJson(message: Request | Response, limit: number): Promise<unknown> {
  const reader = message.body?.getReader();
  if (!reader) throw Error("empty");
  const parts: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.length;
      if (total > limit) { await reader.cancel(); throw Error("oversize"); }
      parts.push(value);
    }
  } finally { reader.releaseLock(); }
  const data = new Uint8Array(total);
  let pos = 0;
  for (const part of parts) { data.set(part, pos); pos += part.length; }
  return JSON.parse(new TextDecoder().decode(data));
}
function record(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== "object" || Array.isArray(value)) throw Error("invalid object");
  return value as Record<string, unknown>;
}
function array(value: unknown): unknown[] { if (!Array.isArray(value)) throw Error("invalid array"); return value; }
const str = (v: unknown, max = 200) => typeof v === "string" ? v.slice(0, max) : "";
const safeRepo = (v: unknown): v is string => typeof v === "string" && /^[A-Za-z0-9][A-Za-z0-9-]{0,38}\/[A-Za-z0-9._-]{1,100}$/.test(v) && !v.includes("..") && !v.endsWith("/.");
const safeInstallation = (v: unknown): v is number => typeof v === "number" && Number.isSafeInteger(v) && v > 0;
const safeProject = (v: unknown): v is string => typeof v === "string" && /^[a-z0-9]{20}$/.test(v);

async function exchange(provider: Provider, subjectToken: string, cfg: Auth0ConnectorConfig, deps: Deps): Promise<string | Response> {
  const clientId = deps.env("AUTH0_CONNECTORS_TOKEN_VAULT_CLIENT_ID")?.trim();
  const clientSecret = deps.env("AUTH0_CONNECTORS_TOKEN_VAULT_CLIENT_SECRET")?.trim();
  const connection = deps.env(provider === "github" ? "AUTH0_CONNECTORS_GITHUB_CONNECTION" : "AUTH0_CONNECTORS_SUPABASE_CONNECTION")?.trim();
  if (!clientId || !clientSecret || !connection || !/^[A-Za-z0-9_-]{1,80}$/.test(connection)) return reply(503, { error: "PROVIDER_NOT_CONFIGURED" });
  const form = new URLSearchParams({
    grant_type: "urn:auth0:params:oauth:grant-type:token-exchange:federated-connection-access-token",
    client_id: clientId, client_secret: clientSecret, subject_token: subjectToken,
    subject_token_type: "urn:ietf:params:oauth:token-type:access_token",
    requested_token_type: "http://auth0.com/oauth/token-type/federated-connection-access-token",
    connection,
  });
  const res = await deps.fetchFn(`https://${cfg.domain}/oauth/token`, {
    method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
    body: form.toString(), redirect: "error", signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) {
    await res.body?.cancel();
    return reply(res.status === 400 || res.status === 401 ? 401 : 502, { error: res.status === 400 || res.status === 401 ? "ACCOUNT_NOT_CONNECTED" : "TOKEN_VAULT_UNAVAILABLE" });
  }
  const token = record(await boundedJson(res, 32768)).access_token;
  return typeof token === "string" && token.length >= 10 && token.length <= 16384 ? token : reply(502, { error: "TOKEN_VAULT_INVALID_RESPONSE" });
}
async function providerRequest(provider: Provider, token: string, path: string, deps: Deps, payload?: Record<string, unknown>): Promise<unknown | Response> {
  const host = provider === "github" ? "https://api.github.com" : "https://api.supabase.com";
  const res = await deps.fetchFn(host + path, {
    method: payload ? "POST" : "GET",
    headers: { Authorization: `Bearer ${token}`, Accept: "application/json", ...(provider === "github" ? { "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "Eleanor-Multiuser-Connectors" } : {}), ...(payload ? { "Content-Type": "application/json" } : {}) },
    ...(payload ? { body: JSON.stringify(payload) } : {}), redirect: "error", signal: AbortSignal.timeout(10000),
  });
  if (!res.ok) {
    await res.body?.cancel();
    return reply([401, 403, 404, 429].includes(res.status) ? res.status : 502, { error: "PROVIDER_REQUEST_REJECTED" });
  }
  return await boundedJson(res, 1024 * 1024);
}

export async function handleUserConnectors(req: Request, deps: Deps): Promise<Response> {
  if (req.method !== "POST") return reply(405, { error: "POST_REQUIRED" });
  const cfg = readAuth0ConnectorConfig(deps.env);
  if (!cfg) return reply(503, { error: "CONNECTORS_NOT_CONFIGURED" });
  try {
    const verified = await (deps.verifyUser ?? ((h, c) => verifyAuth0ConnectorUser(h, c, deps.fetchFn)))(req.headers.get("authorization") ?? "", cfg);
    if (!verified.ok) return reply(verified.status, { error: verified.code });
    let body: Record<string, unknown>;
    try { body = record(await boundedJson(req, 8192)); } catch { return reply(400, { error: "INVALID_REQUEST" }); }
    // Never accept a caller-supplied subject, bearer token, URL or connection name.
    const action = body.action;
    if (action === "session_status") return reply(200, { ok: true });
    const provider: Provider | null = ["github_installations", "github_repositories", "github_repo_info", "github_list_issues", "github_create_issue"].includes(String(action)) ? "github" :
      ["supabase_projects", "supabase_project_info"].includes(String(action)) ? "supabase" : null;
    if (!provider) return reply(400, { error: "UNKNOWN_ACTION" });
    if (["github_repositories", "github_repo_info", "github_list_issues", "github_create_issue"].includes(String(action)) && !safeInstallation(body.installation_id)) return reply(400, { error: "INVALID_INSTALLATION" });
    if (["github_repo_info", "github_list_issues", "github_create_issue"].includes(String(action)) && !safeRepo(body.repo)) return reply(400, { error: "INVALID_REPOSITORY" });
    if (action === "supabase_project_info" && !safeProject(body.project_ref)) return reply(400, { error: "INVALID_PROJECT" });
    if (action === "github_create_issue" && (body.confirm !== true || typeof body.title !== "string" || body.title.trim().length < 1 || body.title.trim().length > 120 || typeof body.body !== "string" || body.body.length > 2000)) return reply(400, { error: "CONFIRMATION_OR_PAYLOAD_REQUIRED" });
    const token = await exchange(provider, verified.token, cfg, deps);
    if (token instanceof Response) return token;
    const get = (path: string, payload?: Record<string, unknown>) => providerRequest(provider, token, path, deps, payload);
    // Enumerate only the current user resources. Fail closed rather than silently
    // authorizing from an incomplete page or hiding additional repositories.
    const githubPages = async (path: string, field: string): Promise<unknown[] | Response> => {
      const items: unknown[] = [];
      for (let page = 1; page <= 10; page++) {
        const data = await get(`${path}?per_page=100&page=${page}`);
        if (data instanceof Response) return data;
        const rows = array(record(data)[field]);
        items.push(...rows);
        if (rows.length < 100) return items;
      }
      return reply(422, { error: "RESOURCE_LIMIT_EXCEEDED" });
    };
    if (action === "github_installations") {
      const data = await githubPages("/user/installations", "installations");
      if (data instanceof Response) return data;
      const items = data.map(record).filter(x => safeInstallation(x.id)).map(x => ({ id: x.id, account: str(record(x.account).login) }));
      return reply(200, { ok: true, installations: items });
    }
    if (provider === "github") {
      // Recheck the installation-scoped repositories using this user's token on every action.
      const data = await githubPages(`/user/installations/${body.installation_id}/repositories`, "repositories");
      if (data instanceof Response) return data;
      const repos = data.map(record).filter(x => safeRepo(x.full_name)).map(x => ({ full_name: x.full_name, private: x.private === true }));
      if (action === "github_repositories") return reply(200, { ok: true, repositories: repos });
      if (!repos.some(r => r.full_name === body.repo)) return reply(403, { error: "REPOSITORY_NOT_AUTHORIZED" });
      const repo = body.repo as string;
      if (action === "github_repo_info") {
        const info = await get(`/repos/${repo}`); if (info instanceof Response) return info;
        const v = record(info); return reply(200, { ok: true, repo: str(v.full_name), private: v.private === true, default_branch: str(v.default_branch) });
      }
      if (action === "github_list_issues") {
        const info = await get(`/repos/${repo}/issues?state=open&per_page=20`); if (info instanceof Response) return info;
        return reply(200, { ok: true, issues: array(info).map(record).map(v => ({ number: v.number, title: str(v.title), state: str(v.state) })) });
      }
      const info = await get(`/repos/${repo}/issues`, { title: (body.title as string).trim(), body: body.body }); if (info instanceof Response) return info;
      return reply(201, { ok: true, number: record(info).number });
    }
    const data = await get("/v1/projects"); if (data instanceof Response) return data;
    const projects = array(data).map(record).filter(x => safeProject(x.ref)).map(x => ({ ref: x.ref, name: str(x.name), region: str(x.region), status: str(x.status) }));
    if (action === "supabase_projects") return reply(200, { ok: true, projects });
    const project = projects.find(p => p.ref === body.project_ref);
    return project ? reply(200, { ok: true, project }) : reply(403, { error: "PROJECT_NOT_AUTHORIZED" });
  } catch {
    return reply(502, { error: "CONNECTOR_REQUEST_FAILED" });
  }
}
