import {
  handleAnalytics,
  handleFeedback,
  handleScheduled,
} from "./handlers.js";
import { parseChannel } from "./validation.js";

const ROUTE_REGEX = /^\/v1\/([^/]+)\/(analytics|feedback)$/;

export default {
  async fetch(
    request: Request,
    env: Env,
    _ctx: ExecutionContext,
  ): Promise<Response> {
    try {
      const url = new URL(request.url);
      const match = ROUTE_REGEX.exec(url.pathname);
      const rawChannel = match?.[1];
      const endpoint = match?.[2];
      const channel =
        rawChannel !== undefined ? parseChannel(rawChannel) : null;

      if (channel === null || (endpoint !== "analytics" && endpoint !== "feedback")) {
        return Response.json({ error: "not_found" }, { status: 404 });
      }

      const nowUtc = Math.floor(Date.now() / 1_000);
      if (endpoint === "analytics") {
        return await handleAnalytics(request, env, channel, nowUtc);
      }
      return await handleFeedback(request, env, channel, nowUtc);
    } catch {
      console.error(
        JSON.stringify({
          route: "router",
          channel: "unknown",
          status: 500,
          code: "unhandled_exception",
        }),
      );
      return Response.json({ error: "internal_error" }, { status: 500 });
    }
  },

  async scheduled(
    _controller: ScheduledController,
    env: Env,
    _ctx: ExecutionContext,
  ): Promise<void> {
    const nowUtc = Math.floor(Date.now() / 1_000);
    await handleScheduled(env, nowUtc);
  },
} satisfies ExportedHandler<Env>;
