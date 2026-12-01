/** 중계 서버 HTTP 클라이언트(폰의 sync/Relay.kt, design/PROTOCOL.md). */
export class RelayError extends Error {
  constructor(readonly status: number, readonly code: string) { super(`relay ${status} ${code}`); }
}

export interface InOp { seq: number; ek: string; h: string; env: string }
export interface OutOp { ek: string; h: string; env: string }
export interface SpaceMember { deviceId: string; role: string; createdAt: number; seenAt: number; push: boolean; me: boolean }

export class Relay {
  constructor(readonly base: string, private readonly token: () => string | null) {}

  private async call(method: string, path: string, body?: unknown, auth = true, contentType = "application/json"): Promise<string> {
    const headers: Record<string, string> = { accept: "application/json" };
    if (auth) {
      const t = this.token();
      if (!t) throw new RelayError(401, "no_token");
      headers.authorization = `Bearer ${t}`;
    }
    let payload: string | undefined;
    if (body !== undefined) {
      headers["content-type"] = `${contentType}; charset=utf-8`;
      payload = typeof body === "string" ? body : JSON.stringify(body);
    }
    let res: Response;
    try {
      res = await fetch(this.base.replace(/\/$/, "") + path, { method, headers, body: payload, cache: "no-store" });
    } catch {
      throw new RelayError(0, "offline");
    }
    const text = await res.text();
    if (!res.ok) {
      let code = `http_${res.status}`;
      try { code = JSON.parse(text).error || code; } catch { /* 본문이 JSON이 아님 */ }
      throw new RelayError(res.status, code);
    }
    return text;
  }

  private async json<R>(method: string, path: string, body?: unknown, auth = true): Promise<R> {
    const t = await this.call(method, path, body, auth);
    return (t ? JSON.parse(t) : {}) as R;
  }

  register() { return this.json<{ deviceId: string; token: string }>("POST", "/v1/devices", { fcmToken: null }, false); }
  unregister() { return this.json("DELETE", "/v1/devices/me"); }
  claim(inviteId: string) { return this.json<{ spaceId: string; role: string; bundle: string }>("POST", `/v1/invites/${inviteId}/claim`); }
  space(spaceId: string) { return this.json<{ members: SpaceMember[] }>("GET", `/v1/spaces/${spaceId}`); }
  push(spaceId: string, ops: OutOp[]) { return this.json<{ accepted: number; head?: number }>("POST", `/v1/spaces/${spaceId}/ops`, { ops }); }
  pull(spaceId: string, after: number, limit = 500) {
    return this.json<{ ops: InOp[]; next: number; more: boolean }>("GET", `/v1/spaces/${spaceId}/ops?after=${after}&limit=${limit}`);
  }
  getBlob(spaceId: string, id: string) { return this.call("GET", `/v1/spaces/${spaceId}/blobs/${id}`); }
}
