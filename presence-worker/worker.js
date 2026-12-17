// Heros live user counter (Cloudflare Worker + Durable Object).
// The app POSTs {"id": "<random uuid>"} once a minute while open.
// We count IDs seen in the last 2.5 minutes. Nothing else is stored, and IDs live only in memory.

export class Presence {
  constructor(state) {
    this.state = state;
    this.seen = new Map();
  }

  async fetch(request) {
    const now = Date.now();
    if (request.method === "POST") {
      try {
        const body = await request.json();
        const id = typeof body.id === "string" ? body.id.slice(0, 64) : "";
        if (id) this.seen.set(id, now);
      } catch (_) {}
    }
    for (const [id, t] of this.seen) if (now - t > 150000) this.seen.delete(id);
    return new Response(JSON.stringify({ online: this.seen.size }), {
      headers: { "content-type": "application/json", "access-control-allow-origin": "*" },
    });
  }
}

export default {
  async fetch(request, env) {
    const stub = env.PRESENCE.get(env.PRESENCE.idFromName("global"));
    return stub.fetch(request);
  },
};
