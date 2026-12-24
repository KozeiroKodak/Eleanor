// Confidential connector proxy: exchanges Auth0 access token via Token Vault for GitHub
// and performs controlled read/write actions on allowlisted GitHub repos and Supabase eleonor_memory.
import {
  type Auth0VerifierConfig,
  type Auth0VerifyResult,
  readAuth0Config,
  verifyAuth0Owner,
} from "../_shared/auth0_jwt.ts";

export interface ProxyDeps {
  env: (name: string) => string | undefined;
  fetchFn: typeof fetch;
  verifyOwner?: (authHeader: string, cfg: Auth0VerifierConfig) => Promise<Auth0VerifyResult>;
}

const OWNER_PREFIX = "KozeiroKodak/";
const TOKEN_VAULT_GRANT =
  "urn:auth0:params:oauth:grant-type:token-exchange:federated-connection-access-token";
const TOKEN_VAULT_REQUESTED =
  "http://auth0.com/oauth/token-type/federated-connection-access-token";
const SUBJECT_ACCESS_TOKEN = "urn:ietf:params:oauth:token-type:access_token";

const reply = (status: number, body: Record<string, unknown>) =>
  Response.json(body, {
    status,
    headers: { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" },
  });

export function isAllowedRepo(repo: unknown): repo is string {
  if (typeof repo !== "string") return false;
  const r = repo.trim();
  if (!r.startsWith(OWNER_PREFIX)) return false;
  const name = r.slice(OWNER_PREFIX.length);
  return name.length > 0 && name.length <= 100 && !name.includes("..") &&
    !name.includes("/") && /^[A-Za-z0-9._-]+$/.test(name);
}

async function boundedJson(res: Request | Response, max: number): Promise<unknown> {
  const reader = res.body?.getReader();
  if (!reader) throw new Error("empty");
  const parts: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.length;
      if (total > max) {
        await reader.cancel();
        throw new Error("large");
      }
      parts.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const out = new Uint8Array(total);
  let offset = 0;
  for (const part of parts) {
    out.set(part, offset);
    offset += part.length;
  }
  return JSON.parse(new TextDecoder().decode(out));
}

async function exchangeGitHubToken(
  subjectToken: string,
  auth0: Auth0VerifierConfig,
  env: (name: string) => string | undefined,
  fetchFn: typeof fetch,
): Promise<{ ok: true; accessToken: string } | { ok: false; status: number; code: string }> {
  const clientId = (env("AUTH0_TOKEN_VAULT_CLIENT_ID") ?? "").trim();
  const clientSecret = (env("AUTH0_TOKEN_VAULT_CLIENT_SECRET") ?? "").trim();
  const connection = (env("AUTH0_GITHUB_CONNECTION") ?? "github").trim() || "github";
  if (!clientId || !clientSecret) {
    return { ok: false, status: 503, code: "TOKEN_VAULT_NOT_CONFIGURED" };
  }
  const form = new URLSearchParams({
    grant_type: TOKEN_VAULT_GRANT,
    client_id: clientId,
    client_secret: clientSecret,
    subject_token: subjectToken,
    subject_token_type: SUBJECT_ACCESS_TOKEN,
    requested_token_type: TOKEN_VAULT_REQUESTED,
    connection,
  });
  const res = await fetchFn(`https://${auth0.domain}/oauth/token`, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
    body: form.toString(),
    redirect: "error",
    signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) {
    await res.body?.cancel();
    if (res.status === 400 || res.status === 401) {
      return { ok: false, status: 401, code: "GITHUB_ACCOUNT_NOT_CONNECTED" };
    }
    if (res.status === 403) {
      return { ok: false, status: 502, code: "TOKEN_VAULT_FORBIDDEN" };
    }
    return { ok: false, status: 502, code: "TOKEN_VAULT_UNAVAILABLE" };
  }
  const data = await boundedJson(res, 32768) as { access_token?: unknown };
  if (typeof data?.access_token !== "string" || data.access_token.length < 10) {
    return { ok: false, status: 502, code: "TOKEN_VAULT_INVALID_RESPONSE" };
  }
  return { ok: true, accessToken: data.access_token };
}

async function githubRequest(
  path: string,
  method: "GET" | "POST",
  token: string,
  fetchFn: typeof fetch,
  payload?: Record<string, unknown>,
): Promise<Response> {
  return await fetchFn(`https://api.github.com${path}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      "User-Agent": "Eleanor-Connector-Proxy/0.1",
      ...(payload ? { "Content-Type": "application/json" } : {}),
    },
    ...(payload ? { body: JSON.stringify(payload) } : {}),
    redirect: "error",
    signal: AbortSignal.timeout(10000),
  });
}

export async function handleConnectorProxy(req: Request, deps: ProxyDeps): Promise<Response> {
  if (req.method !== "POST") return reply(405, { error: "POST_REQUIRED" });
  const auth0 = readAuth0Config(deps.env);
  if (!auth0) return reply(503, { error: "OWNER_SETUP_REQUIRED" });

  const authHeader = req.headers.get("authorization") ?? "";
  const verify = deps.verifyOwner ?? ((h, cfg) => verifyAuth0Owner(h, cfg, deps.fetchFn));
  const verified = await verify(authHeader, auth0);
  if (!verified.ok) return reply(verified.status, { error: verified.code });

  let body: Record<string, unknown>;
  try {
    const parsed = await boundedJson(req, 8192);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return reply(400, { error: "INVALID_REQUEST" });
    }
    body = parsed as Record<string, unknown>;
  } catch {
    return reply(400, { error: "INVALID_REQUEST" });
  }

  const action = typeof body.action === "string" ? body.action : "";
  try {
    if (action === "github_repo_info" || action === "github_list_issues" || action === "github_create_issue") {
      if (!isAllowedRepo(body.repo)) return reply(400, { error: "REPO_NOT_ALLOWED" });
      const repo = body.repo.trim();

      if (action === "github_create_issue") {
        if (body.confirm !== true) return reply(400, { error: "CONFIRMATION_REQUIRED" });
        const title = typeof body.title === "string" ? body.title.trim() : "";
        const issueBody = typeof body.body === "string" ? body.body.trim() : "";
        if (title.length < 1 || title.length > 120 || issueBody.length > 2000) {
          return reply(400, { error: "INVALID_ISSUE_PAYLOAD" });
        }
      }

      const exchanged = await exchangeGitHubToken(verified.token, auth0, deps.env, deps.fetchFn);
      if (!exchanged.ok) return reply(exchanged.status, { error: exchanged.code });
      // Provider token stays strictly inside this server request; never returned or persisted.

      if (action === "github_repo_info") {
        const res = await githubRequest(`/repos/${repo}`, "GET", exchanged.accessToken, deps.fetchFn);
        if (!res.ok) {
          await res.body?.cancel();
          return reply(res.status === 404 ? 404 : 502, { error: `GITHUB_HTTP_${res.status}` });
        }
        const data = await boundedJson(res, 131072) as Record<string, unknown>;
        return reply(200, {
          ok: true,
          action,
          repo: data.full_name,
          private: Boolean(data.private),
          default_branch: data.default_branch,
          open_issues_count: data.open_issues_count,
          summary: `GitHub autenticado (Token Vault): ${data.full_name} (${data.private ? "privado" : "público"}), branch ${data.default_branch}.`,
        });
      }

      if (action === "github_list_issues") {
        const res = await githubRequest(
          `/repos/${repo}/issues?state=open&per_page=10`,
          "GET",
          exchanged.accessToken,
          deps.fetchFn,
        );
        if (!res.ok) {
          await res.body?.cancel();
          return reply(502, { error: `GITHUB_HTTP_${res.status}` });
        }
        const items = await boundedJson(res, 131072);
        const list = Array.isArray(items)
          ? items.slice(0, 10).map((it: Record<string, unknown>) => ({
            number: it.number,
            title: String(it.title ?? "").slice(0, 120),
            state: it.state,
          }))
          : [];
        return reply(200, {
          ok: true,
          action,
          repo,
          count: list.length,
          issues: list,
          summary: `${list.length} issue(s) aberta(s) em ${repo}.`,
        });
      }

      const title = (body.title as string).trim();
      const issueBody = typeof body.body === "string" ? body.body.trim() : "";
      const res = await githubRequest(`/repos/${repo}/issues`, "POST", exchanged.accessToken, deps.fetchFn, {
        title,
        body: issueBody,
      });
      if (!res.ok) {
        await res.body?.cancel();
        return reply(502, { error: `GITHUB_HTTP_${res.status}` });
      }
      const created = await boundedJson(res, 65536) as Record<string, unknown>;
      return reply(201, {
        ok: true,
        action,
        number: created.number,
        html_url: created.html_url,
        summary: `Issue #${created.number} criada em ${repo}.`,
      });
    }

    if (action === "supabase_memory_status" || action === "supabase_append_note") {
      const supabaseUrl = (deps.env("SUPABASE_URL") ?? "").trim().replace(/\/+$/, "");
      const serverKey = (deps.env("SUPABASE_SECRET_KEY") ?? deps.env("SUPABASE_SERVICE_ROLE_KEY") ?? "").trim();
      if (!supabaseUrl || !serverKey) return reply(503, { error: "SUPABASE_SERVER_NOT_CONFIGURED" });

      if (action === "supabase_memory_status") {
        const res = await deps.fetchFn(
          `${supabaseUrl}/rest/v1/timeline?select=id,title,recorded_at&order=id.desc&limit=1`,
          {
            method: "GET",
            headers: {
              apikey: serverKey,
              Authorization: `Bearer ${serverKey}`,
              "Accept-Profile": "eleonor_memory",
              Accept: "application/json",
            },
            redirect: "error",
            signal: AbortSignal.timeout(8000),
          },
        );
        if (!res.ok) {
          await res.body?.cancel();
          return reply(502, { error: `SUPABASE_HTTP_${res.status}` });
        }
        const rows = await boundedJson(res, 32768);
        const latest = Array.isArray(rows) && rows.length > 0 ? rows[0] as Record<string, unknown> : null;
        return reply(200, {
          ok: true,
          action,
          latest_id: latest?.id ?? null,
          summary: latest
            ? `Supabase autenticado (Auth0): eleonor_memory acessível (último registro #${latest.id}).`
            : "Supabase autenticado (Auth0): eleonor_memory acessível (sem registros).",
        });
      }

      if (body.confirm !== true) return reply(400, { error: "CONFIRMATION_REQUIRED" });
      const note = typeof body.note === "string" ? body.note.trim() : "";
      if (note.length < 1 || note.length > 1000) return reply(400, { error: "INVALID_NOTE_PAYLOAD" });
      const stamp = new Date().toISOString();
      const entryKey = `auth0-note-${Date.now()}-${crypto.randomUUID().slice(0, 8)}`.slice(0, 160);
      const res = await deps.fetchFn(`${supabaseUrl}/rest/v1/timeline`, {
        method: "POST",
        headers: {
          apikey: serverKey,
          Authorization: `Bearer ${serverKey}`,
          "Content-Profile": "eleonor_memory",
          "Content-Type": "application/json",
          Prefer: "return=representation",
        },
        body: JSON.stringify({
          entry_key: entryKey,
          period: stamp.slice(0, 10),
          title: "Nota autenticada via Auth0",
          category: "implementacao",
          content: note,
          sources: `auth0:${verified.sub}`,
        }),
        redirect: "error",
        signal: AbortSignal.timeout(8000),
      });
      if (!res.ok) {
        await res.body?.cancel();
        return reply(502, { error: `SUPABASE_HTTP_${res.status}` });
      }
      const inserted = await boundedJson(res, 32768);
      const row = Array.isArray(inserted) && inserted.length > 0 ? inserted[0] as Record<string, unknown> : null;
      return reply(201, {
        ok: true,
        action,
        id: row?.id ?? null,
        summary: row?.id
          ? `Nota registrada em eleonor_memory (#${row.id}).`
          : "Nota registrada em eleonor_memory.",
      });
    }

    return reply(400, { error: "UNKNOWN_ACTION" });
  } catch (e) {
    return reply(e instanceof DOMException && e.name === "TimeoutError" ? 504 : 502, {
      error: "CONNECTOR_PROXY_UNAVAILABLE",
    });
  }
}
