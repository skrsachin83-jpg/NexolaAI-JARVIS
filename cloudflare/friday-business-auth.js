const HEADERS = { "content-type":"application/json; charset=utf-8", "cache-control":"no-store", "x-content-type-options":"nosniff" };
const ISSUER = "nexolaai";
const AUDIENCE = "sandar-business";
const TTL_SECONDS = 1200;
const MAX_ATTEMPTS = 8;
const WINDOW_SECONDS = 900;

function json(data, status = 200, cors = {}) {
  return new Response(JSON.stringify(data), { status, headers: { ...HEADERS, ...cors } });
}
function encode(bytes) {
  let value = "";
  for (const byte of new Uint8Array(bytes)) value += String.fromCharCode(byte);
  return btoa(value).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
function decode(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(normalized + "=".repeat((4 - normalized.length % 4) % 4)), c => c.charCodeAt(0));
}
async function digest(value) {
  return crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
}
async function secretMatches(candidate, expected) {
  const challenge = new TextEncoder().encode("nexolaai-friday-owner-token-v1");
  const [expectedKey, candidateKey] = await Promise.all([
    crypto.subtle.importKey("raw", new TextEncoder().encode(expected), { name:"HMAC", hash:"SHA-256" }, false, ["sign"]),
    crypto.subtle.importKey("raw", new TextEncoder().encode(candidate), { name:"HMAC", hash:"SHA-256" }, false, ["verify"]),
  ]);
  const signature = await crypto.subtle.sign("HMAC", expectedKey, challenge);
  return crypto.subtle.verify("HMAC", candidateKey, signature, challenge);
}
async function importSessionKey(secret, usages) {
  return crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name:"HMAC", hash:"SHA-256" }, false, usages);
}
async function issueSession(env) {
  const now = Math.floor(Date.now() / 1000);
  const header = encode(new TextEncoder().encode(JSON.stringify({ alg:"HS256", typ:"JWT" })));
  const payload = encode(new TextEncoder().encode(JSON.stringify({
    iss:ISSUER, aud:AUDIENCE, sub:"store-owner", iat:now, exp:now + TTL_SECONDS
  })));
  const unsigned = header + "." + payload;
  const key = await importSessionKey(env.BUSINESS_SESSION_SECRET, ["sign"]);
  const signature = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(unsigned));
  return unsigned + "." + encode(signature);
}
export async function authorizeFridayBusinessSession(request, env) {
  const secret = String(env.BUSINESS_SESSION_SECRET || "");
  const authorization = String(request.headers.get("Authorization") || "");
  if (secret.length < 32 || !authorization.startsWith("Bearer ")) return false;
  const parts = authorization.slice(7).trim().split(".");
  if (parts.length !== 3 || parts.some(part => !part)) return false;
  try {
    const header = JSON.parse(new TextDecoder().decode(decode(parts[0])));
    const claims = JSON.parse(new TextDecoder().decode(decode(parts[1])));
    if (header.alg !== "HS256" || header.typ !== "JWT") return false;
    const key = await importSessionKey(secret, ["verify"]);
    const valid = await crypto.subtle.verify("HMAC", key, decode(parts[2]), new TextEncoder().encode(parts[0] + "." + parts[1]));
    const now = Math.floor(Date.now() / 1000);
    return valid && claims.iss === ISSUER && claims.aud === AUDIENCE && claims.sub === "store-owner" &&
      Number.isInteger(claims.iat) && Number.isInteger(claims.exp) && claims.iat <= now + 30 &&
      claims.exp > now && claims.exp - claims.iat <= TTL_SECONDS;
  } catch {
    return false;
  }
}
async function consumeAttempt(env, request) {
  if (!env.DB) return false;
  const now = Math.floor(Date.now() / 1000);
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  const ipHash = encode(await digest(ip));
  const bucket = Math.floor(now / WINDOW_SECONDS) + ":" + ipHash;
  try {
    await env.DB.prepare("CREATE TABLE IF NOT EXISTS friday_business_auth_attempts (bucket TEXT PRIMARY KEY, attempts INTEGER NOT NULL, updated_at INTEGER NOT NULL)").run();
    await env.DB.prepare("INSERT INTO friday_business_auth_attempts (bucket,attempts,updated_at) VALUES (?,1,?) ON CONFLICT(bucket) DO UPDATE SET attempts=attempts+1,updated_at=excluded.updated_at").bind(bucket, now).run();
    const row = await env.DB.prepare("SELECT attempts FROM friday_business_auth_attempts WHERE bucket=?").bind(bucket).first();
    await env.DB.prepare("DELETE FROM friday_business_auth_attempts WHERE updated_at<?").bind(now - 86400).run();
    return Number(row?.attempts || 0) <= MAX_ATTEMPTS;
  } catch {
    return false;
  }
}
export async function handleFridayBusinessAuth(request, env, cors = {}) {
  if (request.method !== "POST") return json({ ok:false, error:"Method not allowed." }, 405, cors);
  if (String(env.BUSINESS_OWNER_TOKEN || "").length < 32 || String(env.BUSINESS_SESSION_SECRET || "").length < 32) {
    return json({ ok:false, error:"Business owner authentication is not configured." }, 503, cors);
  }
  if (!await consumeAttempt(env, request)) return json({ ok:false, error:"Too many login attempts or secure rate limiting is unavailable." }, 429, cors);
  if (!(request.headers.get("content-type") || "").toLowerCase().includes("application/json")) {
    return json({ ok:false, error:"Send JSON content." }, 415, cors);
  }
  let body;
  try {
    const raw = await request.text();
    if (raw.length > 2048) return json({ ok:false, error:"Request body is too large." }, 413, cors);
    body = JSON.parse(raw);
  } catch {
    return json({ ok:false, error:"Invalid JSON body." }, 400, cors);
  }
  const supplied = typeof body?.ownerToken === "string" ? body.ownerToken : "";
  if (supplied.length < 32 || supplied.length > 512 || !await secretMatches(supplied, String(env.BUSINESS_OWNER_TOKEN))) {
    return json({ ok:false, error:"Owner authentication failed." }, 401, cors);
  }
  return json({ ok:true, sessionToken:await issueSession(env), tokenType:"Bearer", expiresInSeconds:TTL_SECONDS }, 200, cors);
}
