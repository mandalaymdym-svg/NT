/**
 * NT Recap — Cloudflare Worker API Relay (No-VPN Proxy)
 *
 * Strictly allowlists only the three upstream APIs used by NT Recap:
 *   /gemini/v1beta/...      -> https://generativelanguage.googleapis.com/v1beta/...
 *   /groq/openai/v1/...     -> https://api.groq.com/openai/v1/...
 *   /assemblyai/v2/...      -> https://api.assemblyai.com/v2/...
 *   /health                 -> JSON health check
 *
 * Security notes:
 * - Zero hardcoded API keys: each request forwards only the caller's own key.
 * - Strict path allowlist & traversal check: cannot be used as an open proxy.
 * - Strips client IP / forwarding headers before sending upstream.
 * - Optional shared secret: set WORKER_RELAY_TOKEN as a Worker Secret if you
 *   want to restrict access to your own installs only.
 */

const ROUTES = [
  {
    prefix: "/gemini/",
    allowedSubPrefix: "v1beta/",
    origin: "https://generativelanguage.googleapis.com",
  },
  {
    prefix: "/groq/",
    allowedSubPrefix: "openai/v1/",
    origin: "https://api.groq.com",
  },
  {
    prefix: "/assemblyai/",
    allowedSubPrefix: "v2/",
    origin: "https://api.assemblyai.com",
  },
];

const ALLOWED_METHODS = new Set(["GET", "POST", "OPTIONS"]);

const FORWARD_REQUEST_HEADERS = [
  "authorization",
  "x-goog-api-key",
  "content-type",
  "accept",
];

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, x-goog-api-key, Content-Type, Accept, X-Relay-Token",
  "Access-Control-Max-Age": "86400",
};

function jsonResponse(body, status = 200, includeCors = true) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...(includeCors ? CORS_HEADERS : {}),
    },
  });
}

function hasUnsafePath(rawPath) {
  if (!rawPath || rawPath.includes("..") || rawPath.includes("\\") || rawPath.includes("\0")) {
    return true;
  }
  if (rawPath.includes("//")) return true;
  let decoded;
  try {
    decoded = decodeURIComponent(rawPath);
  } catch {
    return true;
  }
  return decoded.includes("..") || decoded.includes("\\") || decoded.includes("\0") || decoded.includes("//");
}

function timingSafeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) {
    diff |= ab[i] ^ bb[i];
  }
  return diff === 0;
}

export default {
  async fetch(request, env) {
    const requiredToken = (env && typeof env.WORKER_RELAY_TOKEN === "string")
      ? env.WORKER_RELAY_TOKEN.trim()
      : "";
    const allowCors = requiredToken.length === 0;

    if (!ALLOWED_METHODS.has(request.method)) {
      return jsonResponse({ error: "Method not allowed" }, 405, allowCors);
    }

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: allowCors ? CORS_HEADERS : {} });
    }

    const url = new URL(request.url);
    const pathname = url.pathname;

    if (pathname === "/health" || pathname === "/") {
      return jsonResponse({
        ok: true,
        service: "nt-recap-relay",
        routes: ["/gemini/v1beta/...", "/groq/openai/v1/...", "/assemblyai/v2/..."],
      }, 200, allowCors);
    }

    // Optional relay token gate if configured as a Cloudflare Worker Secret.
    if (requiredToken.length > 0) {
      const provided = request.headers.get("x-relay-token") || "";
      if (!timingSafeEqual(provided, requiredToken)) {
        return jsonResponse({ error: "Unauthorized relay request" }, 401, false);
      }
    }

    const route = ROUTES.find((r) => pathname.startsWith(r.prefix));
    if (!route) {
      return jsonResponse({ error: "Unsupported relay route" }, 403, allowCors);
    }

    const subPath = pathname.slice(route.prefix.length);
    if (!subPath.startsWith(route.allowedSubPrefix) || hasUnsafePath(subPath)) {
      return jsonResponse({ error: "Invalid upstream path" }, 403, allowCors);
    }

    const upstreamUrl = `${route.origin}/${subPath}${url.search}`;
    const headers = new Headers();
    for (const name of FORWARD_REQUEST_HEADERS) {
      const value = request.headers.get(name);
      if (value) headers.set(name, value);
    }

    const init = {
      method: request.method,
      headers,
      redirect: "manual",
    };

    if (request.method !== "GET" && request.method !== "HEAD") {
      init.body = request.body;
    }

    try {
      const upstreamResp = await fetch(upstreamUrl, init);
      const outHeaders = new Headers();
      const contentType = upstreamResp.headers.get("content-type");
      if (contentType) outHeaders.set("Content-Type", contentType);
      const retryAfter = upstreamResp.headers.get("retry-after");
      if (retryAfter) outHeaders.set("Retry-After", retryAfter);
      outHeaders.set("Cache-Control", "no-store");
      if (allowCors) {
        for (const [k, v] of Object.entries(CORS_HEADERS)) {
          outHeaders.set(k, v);
        }
      }

      return new Response(upstreamResp.body, {
        status: upstreamResp.status,
        headers: outHeaders,
      });
    } catch {
      return jsonResponse({ error: "Upstream connection failed" }, 502, allowCors);
    }
  },
};
