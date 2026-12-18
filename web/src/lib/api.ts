// Browser-side API client. The access token lives only in memory (never in
// localStorage); the refresh token is an httpOnly cookie the browser sends to
// /api/auth automatically.

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly errors: { field: string; message: string }[] = [],
  ) {
    super(message);
  }
}

type Session = { accessToken: string; user: import("./types").User };

let accessToken: string | null = null;
let onSession: (s: Session | null) => void = () => {};
let inflight: Promise<Session | null> | null = null;

export function setSessionListener(fn: (s: Session | null) => void) {
  onSession = fn;
}

export function setSession(s: Session | null) {
  accessToken = s?.accessToken ?? null;
  onSession(s);
}

export const getAccessToken = () => accessToken;

/**
 * Trades the refresh cookie for a new access token. Refresh tokens are single
 * use, and reusing one is treated as theft (the server logs everyone out).
 * So refreshes must never overlap: concurrent callers in this tab share one
 * request, and the Web Locks API serializes refreshes across tabs (the next
 * tab then uses the cookie the previous one just received).
 */
export function refreshSession(): Promise<Session | null> {
  inflight ??= (async () => {
    const run = async () => {
      const res = await fetch("/api/auth/refresh", { method: "POST", credentials: "same-origin" });
      const s = res.ok ? ((await res.json()) as Session) : null;
      setSession(s);
      return s;
    };
    try {
      return typeof navigator !== "undefined" && navigator.locks
        ? await navigator.locks.request("forkful-refresh", run)
        : await run();
    } catch {
      setSession(null);
      return null;
    } finally {
      inflight = null;
    }
  })();
  return inflight;
}

async function parse(res: Response) {
  if (res.status === 204) return undefined;
  const text = await res.text();
  const body = text ? JSON.parse(text) : undefined;
  if (!res.ok) {
    // Spring answers with RFC 9457 problem details: { code, detail, errors? }
    throw new ApiError(res.status, body?.code ?? "error", body?.detail ?? res.statusText, body?.errors ?? []);
  }
  return body;
}

export async function api<T>(
  path: string,
  init: { method?: string; body?: unknown; headers?: Record<string, string> } = {},
): Promise<T> {
  const send = () =>
    fetch(`/api${path}`, {
      method: init.method ?? "GET",
      credentials: "same-origin",
      headers: {
        ...(init.body !== undefined ? { "Content-Type": "application/json" } : {}),
        ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
        ...init.headers,
      },
      body: init.body !== undefined ? JSON.stringify(init.body) : undefined,
    });
  let res = await send();
  // Access tokens live 15 minutes: refresh once and retry transparently.
  if (res.status === 401 && accessToken && !path.startsWith("/auth/")) {
    if (await refreshSession()) res = await send();
  }
  return (await parse(res)) as T;
}
