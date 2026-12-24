import { assertEquals } from "jsr:@std/assert@1";
import { bearerIssuer, readAuth0Config, verifyAuth0Owner } from "../_shared/auth0_jwt.ts";

function b64url(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function b64urlJson(obj: Record<string, unknown>): string {
  return b64url(new TextEncoder().encode(JSON.stringify(obj)));
}

async function makeKeyAndJwks(kid = "k1") {
  const pair = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign", "verify"],
  );
  const pub = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const jwks = { keys: [{ ...pub, kid, alg: "RS256", use: "sig" }] };
  return { privateKey: pair.privateKey, jwks };
}

async function signJwt(
  header: Record<string, unknown>,
  claims: Record<string, unknown>,
  privateKey: CryptoKey,
): Promise<string> {
  const input = `${b64urlJson(header)}.${b64urlJson(claims)}`;
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", privateKey, new TextEncoder().encode(input));
  return `${input}.${b64url(new Uint8Array(sig))}`;
}

const CFG = {
  domain: "eleanor-test.us.auth0.com",
  audience: "https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1",
  ownerSub: "auth0|owner123",
};

Deno.test("readAuth0Config rejects invalid domain and accepts valid config", () => {
  assertEquals(readAuth0Config(() => undefined), null);
  assertEquals(readAuth0Config((k) => ({
    AUTH0_DOMAIN: "https://bad.auth0.com",
    AUTH0_AUDIENCE: CFG.audience,
    ELEANOR_OWNER_AUTH0_SUB: CFG.ownerSub,
  })[k]), null);
  const ok = readAuth0Config((k) => ({
    AUTH0_DOMAIN: CFG.domain,
    AUTH0_AUDIENCE: CFG.audience,
    ELEANOR_OWNER_AUTH0_SUB: CFG.ownerSub,
  })[k]);
  assertEquals(ok?.domain, CFG.domain);
});

Deno.test("verifyAuth0Owner accepts valid owner RS256 token and rejects forged/expired/non-owner", async () => {
  const { privateKey, jwks } = await makeKeyAndJwks("test-kid");
  const now = 1_766_540_000;
  const mockFetch: typeof fetch = () =>
    Promise.resolve(new Response(JSON.stringify(jwks), { status: 200 }));

  const valid = await signJwt(
    { alg: "RS256", typ: "JWT", kid: "test-kid" },
    { iss: `https://${CFG.domain}/`, aud: [CFG.audience], sub: CFG.ownerSub, exp: now + 300 },
    privateKey,
  );
  const rOk = await verifyAuth0Owner(`Bearer ${valid}`, CFG, mockFetch, now * 1000, new Map());
  assertEquals(rOk.ok, true);
  if (rOk.ok) assertEquals(rOk.sub, CFG.ownerSub);

  const expired = await signJwt(
    { alg: "RS256", typ: "JWT", kid: "test-kid" },
    { iss: `https://${CFG.domain}/`, aud: CFG.audience, sub: CFG.ownerSub, exp: now - 10 },
    privateKey,
  );
  const rExp = await verifyAuth0Owner(`Bearer ${expired}`, CFG, mockFetch, now * 1000, new Map());
  assertEquals(rExp, { ok: false, status: 401, code: "SESSION_INVALID" });

  const otherUser = await signJwt(
    { alg: "RS256", typ: "JWT", kid: "test-kid" },
    { iss: `https://${CFG.domain}/`, aud: CFG.audience, sub: "auth0|intruder", exp: now + 300 },
    privateKey,
  );
  const rSub = await verifyAuth0Owner(`Bearer ${otherUser}`, CFG, mockFetch, now * 1000, new Map());
  assertEquals(rSub, { ok: false, status: 403, code: "OWNER_REQUIRED" });

  const badAlg = await signJwt(
    { alg: "HS256", typ: "JWT", kid: "test-kid" },
    { iss: `https://${CFG.domain}/`, aud: CFG.audience, sub: CFG.ownerSub, exp: now + 300 },
    privateKey,
  );
  const rAlg = await verifyAuth0Owner(`Bearer ${badAlg}`, CFG, mockFetch, now * 1000, new Map());
  assertEquals(rAlg, { ok: false, status: 401, code: "SESSION_INVALID" });

  const badIss = await signJwt(
    { alg: "RS256", typ: "JWT", kid: "test-kid" },
    { iss: "https://other.auth0.com/", aud: CFG.audience, sub: CFG.ownerSub, exp: now + 300 },
    privateKey,
  );
  const rIss = await verifyAuth0Owner(`Bearer ${badIss}`, CFG, mockFetch, now * 1000, new Map());
  assertEquals(rIss, { ok: false, status: 401, code: "SESSION_INVALID" });

  const tampered = valid.slice(0, -2) + (valid.endsWith("AA") ? "BB" : "AA");
  const rTamper = await verifyAuth0Owner(`Bearer ${tampered}`, CFG, mockFetch, now * 1000, new Map());
  assertEquals(rTamper, { ok: false, status: 401, code: "SESSION_INVALID" });
});

Deno.test("bearerIssuer reads iss for routing without verifying", () => {
  const header = b64urlJson({ alg: "RS256", typ: "JWT", kid: "k1" });
  assertEquals(
    bearerIssuer(`Bearer ${header}.${b64urlJson({ iss: "https://eleanor-test.us.auth0.com/", sub: "x" })}.sig`),
    "https://eleanor-test.us.auth0.com/",
  );
  assertEquals(
    bearerIssuer(`Bearer ${header}.${b64urlJson({ iss: "https://ilbhnyrcgjcljxzaxuvd.supabase.co/auth/v1" })}.sig`),
    "https://ilbhnyrcgjcljxzaxuvd.supabase.co/auth/v1",
  );
  assertEquals(bearerIssuer("Bearer garbage"), undefined);
  assertEquals(bearerIssuer(""), undefined);
  assertEquals(bearerIssuer(`Bearer ${header}.${b64url(new TextEncoder().encode("not-json"))}.sig`), undefined);
});
