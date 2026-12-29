import { assertEquals } from "jsr:@std/assert@1";
import { handleUserConnectors } from "../user-connectors/handler.ts";

const env = (k: string) => ({
  AUTH0_DOMAIN: "test.us.auth0.com", AUTH0_AUDIENCE: "https://private.test",
  AUTH0_CONNECTORS_AUDIENCE: "https://public.test", AUTH0_CONNECTORS_NATIVE_CLIENT_ID: "native-test-client",
  AUTH0_CONNECTORS_TOKEN_VAULT_CLIENT_ID: "server-test-id", AUTH0_CONNECTORS_TOKEN_VAULT_CLIENT_SECRET: "fake-test-secret",
  AUTH0_CONNECTORS_SUPABASE_CONNECTION: "supabase-management", AUTH0_CONNECTORS_GITHUB_CONNECTION: "github",
} as Record<string, string>)[k];
function mock() {
  const calls: string[] = [];
  const deps = {
    env,
    verifyUser: async (header: string) => header === "Bearer alice" || header === "Bearer bob"
      ? { ok: true as const, sub: header.slice(7), token: header.slice(7) }
      : { ok: false as const, status: 401, code: "AUTH_REQUIRED" },
    fetchFn: (async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input); calls.push(url);
      if (url.endsWith("/oauth/token")) {
        const form = new URLSearchParams(String(init?.body));
        const user = form.get("subject_token"); const connection = form.get("connection");
        return Response.json({ access_token: `fake-${user}-${connection}-vault` });
      }
      const token = new Headers(init?.headers).get("Authorization");
      const user = token?.includes("alice") ? "alice" : "bob";
      if (url.includes("/user/installations/") && url.includes("/repositories")) {
        if (!token?.includes("github") || !url.includes(user === "alice" ? "/1/" : "/2/")) return Response.json({}, { status: 403 });
        return Response.json({ repositories: [{ full_name: `${user}/private`, private: true }] });
      }
      if (url.includes("/repos/")) {
        if (!url.includes(`/repos/${user}/`)) throw Error("cross-account request");
        return Response.json({ full_name: `${user}/private`, private: true, default_branch: "main", number: 42 });
      }
      if (url === "https://api.supabase.com/v1/projects") {
        if (!token?.includes("supabase-management")) throw Error("wrong provider token");
        return Response.json([{ ref: user === "alice" ? "aaaaaaaaaaaaaaaaaaaa" : "bbbbbbbbbbbbbbbbbbbb", name: user, database: { secret: "should-never-return" } }]);
      }
      throw Error("unexpected upstream");
    }) as typeof fetch,
  };
  return { calls, deps };
}
function request(user: string, body: Record<string, unknown>) {
  return new Request("https://test.invalid", { method: "POST", headers: { authorization: `Bearer ${user}` }, body: JSON.stringify(body) });
}
Deno.test("public endpoint denies anonymous, private timeline actions and never uses owner credentials", async () => {
  const { calls, deps } = mock();
  assertEquals((await handleUserConnectors(request("invalid", { action: "session_status" }), deps)).status, 401);
  assertEquals((await handleUserConnectors(request("alice", { action: "supabase_memory_status" }), deps)).status, 400);
  assertEquals(calls.length, 0);
});
Deno.test("GitHub installations are authorized per user, not caller-supplied subject", async () => {
  const { deps, calls } = mock();
  const good = await handleUserConnectors(request("alice", { action: "github_repo_info", installation_id: 1, repo: "alice/private", sub: "bob" }), deps);
  assertEquals(good.status, 200);
  assertEquals((await good.json()).repo, "alice/private");
  assertEquals((await handleUserConnectors(request("bob", { action: "github_repo_info", installation_id: 1, repo: "alice/private" }), deps)).status, 403);
  assertEquals((await handleUserConnectors(request("alice", { action: "github_repo_info", installation_id: 1, repo: "bob/private" }), deps)).status, 403);
  assertEquals(calls.filter(x => x.includes("/repos/bob/")).length, 0);
  assertEquals((await handleUserConnectors(request("alice", { action: "github_create_issue", installation_id: 1, repo: "alice/private", title: "test", body: "", confirm: false }), deps)).status, 400);
});
Deno.test("Supabase project authorization is isolated and only returns metadata", async () => {
  const { deps } = mock();
  const a = await handleUserConnectors(request("alice", { action: "supabase_projects", sub: "bob" }), deps);
  assertEquals(await a.json(), { ok: true, projects: [{ ref: "aaaaaaaaaaaaaaaaaaaa", name: "alice", region: "", status: "" }] });
  const b = await handleUserConnectors(request("bob", { action: "supabase_project_info", project_ref: "aaaaaaaaaaaaaaaaaaaa" }), deps);
  assertEquals(b.status, 403);
});

Deno.test("GitHub resources on a second page remain authorized for the same user", async () => {
  const { deps } = mock();
  const original = deps.fetchFn;
  deps.fetchFn = (async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = String(input);
    if (url.includes("/user/installations/1/repositories?") && url.endsWith("page=1")) {
      return Response.json({ repositories: Array.from({length: 100}, (_, i) => ({ full_name: "alice/repo" + i })) });
    }
    return original(input, init);
  }) as typeof fetch;
  const response = await handleUserConnectors(request("alice", { action: "github_repo_info", installation_id: 1, repo: "alice/private" }), deps);
  assertEquals(response.status, 200);
});
