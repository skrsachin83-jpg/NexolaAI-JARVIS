/**
 * SANDAR COLLECTION business API bridge for Friday.
 *
 * Integration contract:
 *   - Call handleFridayBusinessRequest(request, env, authorizeUser) from the
 *     existing Nexola Worker router for /business/v1/*.
 *   - authorizeUser(request, env) MUST validate the existing authenticated
 *     Nexola user/session and return true only for the account owner.
 *   - Set SANDAR_API_BASE=https://sandar.wuaze.com/api.php and
 *     SANDAR_API_KEY as a Worker secret. Never expose that key to Android.
 *
 * This module deliberately fails closed if authorization is not supplied.
 * It does not implement CORS or authentication itself; the parent Worker must
 * apply its existing origin/session policy before invoking this handler.
 */

const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
  "x-content-type-options": "nosniff",
};

const READ_ROUTES = new Set(["ping", "products", "product", "categories", "orders", "order"]);
const WRITE_ROUTES = new Set(["stock", "product", "order_status"]);

function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}

function fail(message, status = 400) {
  return json({ ok: false, error: message }, status);
}

function validId(value) {
  return /^\d{1,10}$/.test(String(value ?? ""));
}

function cleanQuery(source, allowed) {
  const out = new URLSearchParams();
  for (const key of allowed) {
    const value = source.get(key);
    if (value !== null && value !== "") out.set(key, value.slice(0, 160));
  }
  return out;
}

/**
 * @param {Request} request
 * @param {Record<string, string>} env
 * @param {(request: Request, env: Record<string, string>) => Promise<boolean>} authorizeUser
 */
export async function handleFridayBusinessRequest(request, env, authorizeUser) {
  if (typeof authorizeUser !== "function") {
    return fail("Business authorization is not configured.", 503);
  }

  let authorized = false;
  try {
    authorized = await authorizeUser(request, env);
  } catch {
    return fail("Business authorization failed.", 401);
  }
  if (!authorized) return fail("Unauthorized.", 401);

  if (!env.SANDAR_API_BASE || !env.SANDAR_API_KEY) {
    return fail("SANDAR API secrets are not configured.", 503);
  }

  const incoming = new URL(request.url);
  const route = incoming.pathname.replace(/^\/business\/v1\/?/, "").split("/")[0];
  const method = request.method.toUpperCase();

  if (!READ_ROUTES.has(route) && !WRITE_ROUTES.has(route)) {
    return fail("Unsupported business action.", 404);
  }

  const isWrite = WRITE_ROUTES.has(route);
  if (isWrite && !["POST", "PUT", "PATCH"].includes(method)) {
    return fail("Method not allowed.", 405);
  }
  if (!isWrite && method !== "GET") return fail("Method not allowed.", 405);

  const upstream = new URL(env.SANDAR_API_BASE);
  upstream.searchParams.set("r", route);

  let body;
  if (method === "GET") {
    const allowed = route === "products"
      ? ["page", "per", "q", "category", "stock", "visible"]
      : route === "product" || route === "order"
        ? ["id", "sku"]
        : route === "orders"
          ? ["page", "per", "status", "pay", "country", "from", "to", "items"]
          : [];
    const query = cleanQuery(incoming.searchParams, allowed);
    for (const [key, value] of query) upstream.searchParams.set(key, value);
    if ((route === "product" || route === "order") &&
        !validId(incoming.searchParams.get("id")) &&
        !(route === "product" && /^[A-Za-z0-9_-]{1,80}$/.test(incoming.searchParams.get("sku") || ""))) {
      return fail("A valid product id/SKU or order id is required.");
    }
  } else {
    const contentType = request.headers.get("content-type") || "";
    if (!contentType.toLowerCase().includes("application/json")) {
      return fail("Send JSON content.", 415);
    }
    let input;
    try {
      input = await request.json();
    } catch {
      return fail("Invalid JSON body.");
    }
    if (!input || typeof input !== "object" || Array.isArray(input)) {
      return fail("JSON object required.");
    }

    // Every mutation requires a fresh, explicit user confirmation in the UI.
    if (input.confirmed !== true) {
      return fail("Confirmation required before changing the store.", 409);
    }
    delete input.confirmed;

    if (route === "stock") {
      if ((!validId(input.id) && !/^[A-Za-z0-9_-]{1,80}$/.test(String(input.sku || ""))) ||
          !(Number.isInteger(input.stock) && input.stock >= 0) &&
          !(Number.isInteger(input.delta))) {
        return fail("Stock update needs a product id/SKU and non-negative stock or integer delta.");
      }
    } else if (route === "order_status") {
      if (!validId(input.id) ||
          !["new", "confirmed", "shipped", "delivered", "cancelled"].includes(input.order_status)) {
        return fail("Invalid order status update.");
      }
    } else if (route === "product") {
      if (typeof input.name !== "string" || !input.name.trim() ||
          !Number.isFinite(Number(input.price)) || Number(input.price) <= 0) {
        return fail("Product name and a valid positive price are required.");
      }
    }
    body = JSON.stringify(input);
  }

  const upstreamMethod = method === "PATCH" ? "PATCH" : method;
  let response;
  try {
    response = await fetch(upstream, {
      method: upstreamMethod,
      headers: {
        "x-api-key": env.SANDAR_API_KEY,
        ...(body ? { "content-type": "application/json" } : {}),
        "accept": "application/json",
      },
      body,
      signal: AbortSignal.timeout(12000),
    });
  } catch {
    return fail("SANDAR website API is unreachable.", 502);
  }

  const text = await response.text();
  let data;
  try {
    data = JSON.parse(text);
  } catch {
    return fail("SANDAR API returned an invalid response.", 502);
  }

  // Do not forward upstream headers or HTML/error bodies to the mobile app.
  if (!response.ok) {
    return json({
      ok: false,
      error: typeof data.error === "string" ? data.error.slice(0, 240) : "SANDAR API request failed.",
    }, response.status);
  }
  return json(data, response.status);
}
