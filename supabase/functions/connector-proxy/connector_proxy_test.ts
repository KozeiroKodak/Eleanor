import { assertEquals, assertStringIncludes } from "jsr:@std/assert@1";
import { handleConnectorProxy, isAllowedRepo } from "./handler.ts";

const BASE_ENV: Record<string, string> = {
  AUTH0_DOMAIN: "eleanor-test.us.auth0.com",
  AUTH0_AUDIENCE: "https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1",
  ELEANOR_OWNER_AUTH0_SUB: "auth0|owner123",
  AUTH0_TOKEN_VAULT_CLIENT_ID: "tv-client-id",
  AUTH0_TOKEN_VAULT_CLIENT_SECRET: "tv-client-secret",
  AUTH0_GITHUB_CONNECTION: "github",
  SUPABASE_URL: "https://ilbhnyrcgjcljxzaxuvd.supabase.co",
  SUPABASE_SECRET_KEY: "sb_secret_test_only",
};

const verifyOk = () => Promise.resolve({ ok: true as const, sub: "auth0|owner123", token: "fake.auth0.jwt" });

function post(body: Record<string, unknown>) {
  return new Request("https://example.supabase.co/functions/v1/connector-proxy", {
    method: "POST",
    headers: { Authorization: "Bearer fake.auth0.jwt", "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

Deno.test("isAllowedRepo enforces KozeiroKodak scope", () => {
  assertEquals(isAllowedRepo("KozeiroKodak/Eleanor"), true);
  assertEquals(isAllowedRepo("other/Eleanor"), false);
  assertEquals(isAllowedRepo("KozeiroKodak/../secret"), false);
});

Deno.test("rejects write actions without confirm=true and never exposes GitHub token", async () => {
  let calledExternal = false;
  const res = await handleConnectorProxy(
    post({ action: "github_create_issue", repo: "KozeiroKodak/Eleanor", title: "Teste", body: "Corpo" }),
    {
      env: (k) => BASE_ENV[k],
      verifyOwner: verifyOk,
      fetchFn: () => {
        calledExternal = true;
        throw new Error("should not call upstream");
      },
    },
  );
  assertEquals(res.status, 400);
  assertEquals((await res.json()).error, "CONFIRMATION_REQUIRED");
  assertEquals(calledExternal, false);
});

Deno.test("exchanges Token Vault for GitHub repo read without leaking provider token", async () => {
  const providerToken = "gho_SECRET_NEVER_LEAK_123456";
  const res = await handleConnectorProxy(
    post({ action: "github_repo_info", repo: "KozeiroKodak/Eleanor" }),
    {
      env: (k) => BASE_ENV[k],
      verifyOwner: verifyOk,
      fetchFn: (input) => {
        const url = String(input);
        if (url.endsWith("/oauth/token")) {
          return Promise.resolve(Response.json({ access_token: providerToken }, { status: 200 }));
        }
        if (url === "https://api.github.com/repos/KozeiroKodak/Eleanor") {
          return Promise.resolve(Response.json({
            full_name: "KozeiroKodak/Eleanor",
            private: true,
            default_branch: "main",
            open_issues_count: 3,
          }, { status: 200 }));
        }
        throw new Error(`unexpected url: ${url}`);
      },
    },
  );
  assertEquals(res.status, 200);
  const text = await res.text();
  assertEquals(text.includes(providerToken), false);
  const json = JSON.parse(text);
  assertEquals(json.ok, true);
  assertEquals(json.private, true);
});

Deno.test("maps missing Token Vault config to 503 and disconnected GitHub account to 401", async () => {
  const missing = await handleConnectorProxy(
    post({ action: "github_repo_info", repo: "KozeiroKodak/Eleanor" }),
    {
      env: (k) => k.startsWith("AUTH0_TOKEN_VAULT_") ? undefined : BASE_ENV[k],
      verifyOwner: verifyOk,
      fetchFn: () => { throw new Error("unexpected"); },
    },
  );
  assertEquals(missing.status, 503);
  assertEquals((await missing.json()).error, "TOKEN_VAULT_NOT_CONFIGURED");

  const disconnected = await handleConnectorProxy(
    post({ action: "github_repo_info", repo: "KozeiroKodak/Eleanor" }),
    {
      env: (k) => BASE_ENV[k],
      verifyOwner: verifyOk,
      fetchFn: () => Promise.resolve(Response.json({ error: "access_denied" }, { status: 401 })),
    },
  );
  assertEquals(disconnected.status, 401);
  assertEquals((await disconnected.json()).error, "GITHUB_ACCOUNT_NOT_CONNECTED");
});

Deno.test("appends confirmed note using real eleonor_memory.timeline columns", async () => {
  let capturedBody: Record<string, unknown> | null = null;
  const res = await handleConnectorProxy(
    post({ action: "supabase_append_note", note: "Teste controlado", confirm: true }),
    {
      env: (k) => BASE_ENV[k],
      verifyOwner: verifyOk,
      fetchFn: (_input, init) => {
        capturedBody = JSON.parse(String(init?.body ?? "{}"));
        return Promise.resolve(Response.json([{ id: 999 }], { status: 201 }));
      },
    },
  );
  assertEquals(res.status, 201);
  assertStringIncludes(String(capturedBody?.["entry_key"] ?? ""), "auth0-note-");
  assertEquals(capturedBody?.["category"], "implementacao");
  assertEquals(capturedBody?.["content"], "Teste controlado");
  assertEquals(capturedBody?.["sources"], "auth0:auth0|owner123");
});
