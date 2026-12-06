import { SELF, env } from "cloudflare:test";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { handleScheduled } from "../src/handlers.js";
import queriesSql from "../queries.sql?raw";

const INSTALL_A = "550e8400-e29b-41d4-a716-446655440000";
const SESSION_A = "f1e2d3c4-7777-4888-9999-000011112222";
const GITHUB_ISSUES_URL =
  "https://api.github.com/repos/al-seerah/seerah-feedback/issues";

function makeUuidV4(seed: number): string {
  const hex = seed.toString(16).padStart(12, "0").slice(-12);
  return `a9b1c2d3-1111-4222-8333-${hex}`;
}

function nowSeconds(): number {
  return Math.floor(Date.now() / 1_000);
}

function makeAnalyticsEnvelope(
  events: Array<Record<string, unknown>>,
  overrides: Record<string, unknown> = {},
): Record<string, unknown> {
  return {
    schema_version: 1,
    install_id: INSTALL_A,
    app_version: "0.1.0",
    app_version_code: 1,
    content_version: 2,
    form_factor: "phone",
    events,
    ...overrides,
  };
}

function makeFeedbackPayload(
  overrides: Record<string, unknown> = {},
): Record<string, unknown> {
  return {
    schema_version: 1,
    submission_id: makeUuidV4(990001),
    category: "issue",
    message: "تقرير تجريبي عن عرض الخريطة",
    app_version: "0.1.0",
    app_version_code: 1,
    content_version: 2,
    map_version: 1,
    ...overrides,
  };
}

async function postJson(
  urlPath: string,
  body: unknown,
  ip = "198.51.100.1",
  headers: Record<string, string> = {},
): Promise<Response> {
  return SELF.fetch(`https://telemetry.example${urlPath}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "CF-Connecting-IP": ip,
      ...headers,
    },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
}

describe("seerah-telemetry Worker", () => {
  beforeEach(async () => {
    await env.TELEMETRY_DB.exec("DELETE FROM analytics_events;");
    await env.TELEMETRY_DB.exec("DELETE FROM feedback_submissions;");
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("rejects unknown routes, GET requests, wrong content-type, and missing IP", async () => {
    const badChannel = await postJson("/v1/preview/analytics", {});
    expect(badChannel.status).toBe(404);

    const getReq = await SELF.fetch(
      "https://telemetry.example/v1/stable/analytics",
    );
    expect(getReq.status).toBe(405);
    expect(getReq.headers.get("Allow")).toBe("POST");

    const plainText = await SELF.fetch(
      "https://telemetry.example/v1/stable/analytics",
      {
        method: "POST",
        headers: {
          "Content-Type": "text/plain",
          "CF-Connecting-IP": "198.51.100.2",
        },
        body: "{}",
      },
    );
    expect(plainText.status).toBe(415);

    const noIp = await SELF.fetch(
      "https://telemetry.example/v1/stable/analytics",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: "{}",
      },
    );
    expect(noIp.status).toBe(400);
  });

  it("accepts all 8 PRD §9 event types, deduplicates retries, and skips stale/future clocks", async () => {
    const ts = nowSeconds() - 10;
    const events = [
      {
        record_id: makeUuidV4(1),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "session_started",
        payload: { mode: "explore" },
      },
      {
        record_id: makeUuidV4(2),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "event_opened",
        payload: { event_id: "hijra_cave_thawr" },
      },
      {
        record_id: makeUuidV4(3),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "situation_opened",
        payload: {
          event_id: "hijra_cave_thawr",
          situation_id: "inside_cave",
          mode: "explore",
        },
      },
      {
        record_id: makeUuidV4(4),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "story_started",
        payload: { story_id: "hijra_main", resumed: false },
      },
      {
        record_id: makeUuidV4(5),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "story_step_viewed",
        payload: {
          story_id: "hijra_main",
          step_index: 2,
          total_steps: 4,
          is_last_step: false,
        },
      },
      {
        record_id: makeUuidV4(6),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "text_detail_opened",
        payload: {
          kind: "explanation",
          event_id: "hijra_cave_thawr",
          situation_id: "inside_cave",
          text_id: "bukhari_3905",
        },
      },
      {
        record_id: makeUuidV4(7),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "event_completed",
        payload: { event_id: "hijra_cave_thawr" },
      },
      {
        record_id: makeUuidV4(8),
        session_id: SESSION_A,
        client_ts_utc: ts,
        type: "session_ended",
        payload: { explore_seconds: 120, story_seconds: 45 },
      },
      {
        record_id: makeUuidV4(9),
        session_id: SESSION_A,
        client_ts_utc: ts - 91 * 86_400,
        type: "event_opened",
        payload: { event_id: "stale_event" },
      },
      {
        record_id: makeUuidV4(10),
        session_id: SESSION_A,
        client_ts_utc: ts + 8 * 86_400,
        type: "event_opened",
        payload: { event_id: "future_event" },
      },
    ];

    const first = await postJson(
      "/v1/stable/analytics",
      makeAnalyticsEnvelope(events),
      "198.51.100.3",
    );
    expect(first.status).toBe(202);
    expect(await first.json()).toEqual({
      accepted: 8,
      duplicates: 0,
      dropped_stale: 2,
    });

    const retry = await postJson(
      "/v1/stable/analytics",
      makeAnalyticsEnvelope(events),
      "198.51.100.4",
    );
    expect(retry.status).toBe(202);
    expect(await retry.json()).toEqual({
      accepted: 0,
      duplicates: 8,
      dropped_stale: 2,
    });
  });

  it("handles 20-event multi-row D1 chunking and rejects malformed or oversized analytics payloads", async () => {
    const ts = nowSeconds();
    const twenty = Array.from({ length: 20 }, (_, i) => ({
      record_id: makeUuidV4(100 + i),
      session_id: SESSION_A,
      client_ts_utc: ts,
      type: "event_opened",
      payload: { event_id: `ev_${i}` },
    }));
    const ok20 = await postJson(
      "/v1/stable/analytics",
      makeAnalyticsEnvelope(twenty),
      "198.51.100.5",
    );
    expect(ok20.status).toBe(202);
    expect(await ok20.json()).toEqual({
      accepted: 20,
      duplicates: 0,
      dropped_stale: 0,
    });

    const extraKey = await postJson(
      "/v1/stable/analytics",
      makeAnalyticsEnvelope([
        {
          record_id: makeUuidV4(150),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "event_opened",
          payload: { event_id: "taif", extra_free_text: "forbidden" },
        },
      ]),
      "198.51.100.6",
    );
    expect(extraKey.status).toBe(400);

    const tooLarge = await postJson(
      "/v1/stable/analytics",
      `{"pad":"${"a".repeat(66_000)}"}`,
      "198.51.100.7",
    );
    expect(tooLarge.status).toBe(413);
  });

  it("rate-limits /v1/test/analytics with 429 and Retry-After", async () => {
    const ts = nowSeconds();
    const one = (n: number) =>
      makeAnalyticsEnvelope([
        {
          record_id: makeUuidV4(200 + n),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "event_opened",
          payload: { event_id: "taif" },
        },
      ]);

    const ip = "203.0.113.10";
    expect((await postJson("/v1/test/analytics", one(1), ip)).status).toBe(202);
    expect((await postJson("/v1/test/analytics", one(2), ip)).status).toBe(202);
    const blocked = await postJson("/v1/test/analytics", one(3), ip);
    expect(blocked.status).toBe(429);
    expect(blocked.headers.get("Retry-After")).toBe("60");
  });

  it("accepts 2,000 Arabic UTF-8 chars (~4 KB+) within 12 KiB limit, escapes Markdown, and scrubs D1 on GitHub 201", async () => {
    const evilAndArabic =
      "![tracker](https://evil.test/pixel.png)\n@everyone #123 <script>alert(1)</script>\n" +
      "ا".repeat(1_900);

    let capturedBody: { title: string; body: string; labels: string[] } | null =
      null;
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockImplementation(async (input, init) => {
        const url = typeof input === "string" ? input : input.toString();
        expect(url).toBe(GITHUB_ISSUES_URL);
        capturedBody = JSON.parse(String(init?.body)) as {
          title: string;
          body: string;
          labels: string[];
        };
        return Response.json({ number: 42 }, { status: 201 });
      });

    const submissionId = makeUuidV4(500);
    const res = await postJson(
      "/v1/stable/feedback",
      makeFeedbackPayload({
        submission_id: submissionId,
        category: "issue",
        message: evilAndArabic,
      }),
      "198.51.100.8",
    );
    expect(res.status).toBe(201);
    expect(await res.json()).toEqual({ status: "accepted" });
    expect(fetchSpy).toHaveBeenCalledTimes(1);

    expect(capturedBody).not.toBeNull();
    expect(capturedBody!.title).toBe(
      `[v0.1.0][stable] Bug / Issue (${submissionId.slice(0, 8)})`,
    );
    expect(capturedBody!.labels).toEqual(["stable", "issue"]);
    expect(capturedBody!.body).toContain(
      "    ![tracker](https://evil.test/pixel.png)",
    );
    expect(capturedBody!.body).toContain(
      "    @everyone #123 <script>alert(1)</script>",
    );

    const row = await env.TELEMETRY_DB.prepare(
      "SELECT message, github_issue_number, forwarded_at_utc FROM feedback_submissions WHERE submission_id = ?",
    )
      .bind(submissionId)
      .first<{
        message: string;
        github_issue_number: number | null;
        forwarded_at_utc: number | null;
      }>();
    expect(row?.message).toBe("");
    expect(row?.github_issue_number).toBe(42);
    expect(row?.forwarded_at_utc).not.toBeNull();

    // Duplicate submission_id must return 200 without calling GitHub again.
    const dup = await postJson(
      "/v1/stable/feedback",
      makeFeedbackPayload({ submission_id: submissionId, message: evilAndArabic }),
      "198.51.100.9",
    );
    expect(dup.status).toBe(200);
    expect(await dup.json()).toEqual({ status: "duplicate" });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it("rejects >2,000 trimmed chars with 400 and >12 KiB feedback bodies with 413", async () => {
    const over2000 = await postJson(
      "/v1/stable/feedback",
      makeFeedbackPayload({
        submission_id: makeUuidV4(601),
        message: "ب".repeat(2_001),
      }),
      "198.51.100.10",
    );
    expect(over2000.status).toBe(400);

    const over12KiB = await postJson(
      "/v1/stable/feedback",
      JSON.stringify(
        makeFeedbackPayload({
          submission_id: makeUuidV4(602),
          message: "ج".repeat(6_200),
        }),
      ),
      "198.51.100.11",
    );
    expect(over12KiB.status).toBe(413);
  });

  it("retries failed GitHub feedback via Cron without logging message or IP on 401, and prunes aged rows", async () => {
    const errorLogs: string[] = [];
    vi.spyOn(console, "error").mockImplementation((arg: unknown) => {
      errorLogs.push(String(arg));
    });

    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockImplementationOnce(
        async () => new Response("Bad credentials", { status: 401 }),
      )
      .mockImplementationOnce(async () =>
        Response.json({ number: 77 }, { status: 201 }),
      );

    const subId = makeUuidV4(700);
    const secretText = "ملاحظة خاصة لا ينبغي ظهورها في السجلات";

    const accepted = await postJson(
      "/v1/test/feedback",
      makeFeedbackPayload({
        submission_id: subId,
        category: "suggestion",
        message: secretText,
      }),
      "198.51.100.12",
    );
    expect(accepted.status).toBe(201);
    expect(errorLogs.join("\n")).toContain("github_pat_unauthorized");
    expect(errorLogs.join("\n")).not.toContain(secretText);
    expect(errorLogs.join("\n")).not.toContain("198.51.100.12");

    const futureNow = nowSeconds() + 120;

    await env.TELEMETRY_DB.prepare(
      `INSERT INTO analytics_events (
         record_id, channel, install_id, session_id, event_type,
         client_ts_utc, received_at_utc, app_version, app_version_code,
         content_version, form_factor, payload_json
       ) VALUES (?, 'stable', ?, ?, 'event_opened', ?, ?, '0.1.0', 1, 1, 'tablet', '{"event_id":"old"}')`,
    )
      .bind(
        makeUuidV4(701),
        INSTALL_A,
        SESSION_A,
        futureNow - 95 * 86_400,
        futureNow - 95 * 86_400,
      )
      .run();

    await env.TELEMETRY_DB.prepare(
      `INSERT INTO feedback_submissions (
         submission_id, channel, category, message, app_version,
         app_version_code, content_version, map_version, received_at_utc,
         github_issue_number, forwarded_at_utc
       ) VALUES (?, 'stable', NULL, '', '0.1.0', 1, 1, 1, ?, 12, ?)`,
    )
      .bind(makeUuidV4(702), futureNow - 35 * 86_400, futureNow - 35 * 86_400)
      .run();

    await handleScheduled(env, futureNow);
    expect(fetchSpy).toHaveBeenCalledTimes(2);

    const retried = await env.TELEMETRY_DB.prepare(
      "SELECT message, github_issue_number, forwarded_at_utc FROM feedback_submissions WHERE submission_id = ?",
    )
      .bind(subId)
      .first<{
        message: string;
        github_issue_number: number | null;
        forwarded_at_utc: number | null;
      }>();
    expect(retried?.message).toBe("");
    expect(retried?.github_issue_number).toBe(77);
    expect(retried?.forwarded_at_utc).toBe(futureNow);

    const remainingAgedAnalytics = await env.TELEMETRY_DB.prepare(
      "SELECT COUNT(*) AS n FROM analytics_events WHERE record_id = ?",
    )
      .bind(makeUuidV4(701))
      .first<{ n: number }>();
    expect(remainingAgedAnalytics?.n).toBe(0);

    const remainingAgedFeedback = await env.TELEMETRY_DB.prepare(
      "SELECT COUNT(*) AS n FROM feedback_submissions WHERE submission_id = ?",
    )
      .bind(makeUuidV4(702))
      .first<{ n: number }>();
    expect(remainingAgedFeedback?.n).toBe(0);
  });

  it("runs all checked-in queries.sql statements cleanly against seeded D1 rows", async () => {
    const ts = nowSeconds() - 10;
    await postJson(
      "/v1/stable/analytics",
      makeAnalyticsEnvelope([
        {
          record_id: makeUuidV4(801),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "session_started",
          payload: { mode: "explore" },
        },
        {
          record_id: makeUuidV4(802),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "event_opened",
          payload: { event_id: "taif" },
        },
        {
          record_id: makeUuidV4(803),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "story_step_viewed",
          payload: {
            story_id: "hijra",
            step_index: 3,
            total_steps: 4,
            is_last_step: true,
          },
        },
        {
          record_id: makeUuidV4(804),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "text_detail_opened",
          payload: {
            kind: "full_narration",
            event_id: "taif",
            situation_id: null,
            text_id: "ibn_hisham_taif",
          },
        },
        {
          record_id: makeUuidV4(805),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "event_completed",
          payload: { event_id: "taif" },
        },
        {
          record_id: makeUuidV4(806),
          session_id: SESSION_A,
          client_ts_utc: ts,
          type: "session_ended",
          payload: { explore_seconds: 90, story_seconds: 30 },
        },
      ]),
      "198.51.100.13",
    );

    const statements = queriesSql
      .split("\n")
      .filter((line) => !line.trimStart().startsWith("--"))
      .join("\n")
      .split(";")
      .map((s) => s.trim())
      .filter((s) => s.length > 0);

    expect(statements.length).toBe(6);

    const sessionsRow = await env.TELEMETRY_DB.prepare(statements[0]!).first<{
      total_active_seconds: number;
    }>();
    expect(sessionsRow?.total_active_seconds).toBe(120);

    const modeRow = await env.TELEMETRY_DB.prepare(statements[1]!).first<{
      explore_seconds: number;
      story_seconds: number;
    }>();
    expect(modeRow?.explore_seconds).toBe(90);
    expect(modeRow?.story_seconds).toBe(30);

    const openRow = await env.TELEMETRY_DB.prepare(statements[2]!).first<{
      event_id: string;
      opens: number;
    }>();
    expect(openRow).toMatchObject({ event_id: "taif", opens: 1 });

    const storyDropRow = await env.TELEMETRY_DB.prepare(statements[3]!).first<{
      max_step_index: number;
      sessions_reaching_end: number;
    }>();
    expect(storyDropRow?.max_step_index).toBe(3);
    expect(storyDropRow?.sessions_reaching_end).toBe(1);

    const completionRow = await env.TELEMETRY_DB.prepare(statements[4]!).first<{
      event_id: string;
      completions: number;
    }>();
    expect(completionRow).toMatchObject({ event_id: "taif", completions: 1 });

    const detailRow = await env.TELEMETRY_DB.prepare(statements[5]!).first<{
      detail_kind: string;
      opens: number;
    }>();
    expect(detailRow).toMatchObject({
      detail_kind: "full_narration",
      opens: 1,
    });
  });

  it("rate-limits /feedback with 429 and marks permanent 422 GitHub errors as non-retryable (retry_count = 99)", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockImplementation(async () => new Response("Unprocessable", { status: 422 }));

    const ip = "203.0.113.20";
    const id1 = makeUuidV4(901);
    expect(
      (
        await postJson(
          "/v1/stable/feedback",
          makeFeedbackPayload({ submission_id: id1 }),
          ip,
        )
      ).status,
    ).toBe(201);
    expect(
      (
        await postJson(
          "/v1/stable/feedback",
          makeFeedbackPayload({ submission_id: makeUuidV4(902) }),
          ip,
        )
      ).status,
    ).toBe(201);
    const limited = await postJson(
      "/v1/stable/feedback",
      makeFeedbackPayload({ submission_id: makeUuidV4(903) }),
      ip,
    );
    expect(limited.status).toBe(429);
    expect(limited.headers.get("Retry-After")).toBe("60");

    const row = await env.TELEMETRY_DB.prepare(
      "SELECT retry_count, last_error_code FROM feedback_submissions WHERE submission_id = ?",
    )
      .bind(id1)
      .first<{ retry_count: number; last_error_code: number | null }>();
    expect(row).toEqual({ retry_count: 99, last_error_code: 422 });

    // Cron must skip retry_count = 99 without calling GitHub again.
    await handleScheduled(env, nowSeconds() + 120);
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });
});
