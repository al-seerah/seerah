import {
  createGitHubIssue,
  formatFeedbackIssue,
  type FeedbackIssueInput,
} from "./github.js";
import { computeRateLimitKey } from "./rateLimit.js";
import {
  MAX_ANALYTICS_BYTES,
  MAX_FEEDBACK_BYTES,
  readBoundedUtf8Body,
  validateAnalyticsBatch,
  validateFeedbackSubmission,
  type Channel,
  type FeedbackCategory,
  type ValidatedAnalyticsBatch,
} from "./validation.js";

const ANALYTICS_CHUNK_SIZE = 8; // 8 rows * 12 params = 96 <= D1 100 bind-parameter cap
const ANALYTICS_RETENTION_SECONDS = 90 * 86_400;
const FEEDBACK_RETENTION_SECONDS = 30 * 86_400;
const CRON_DELETE_BATCH_SIZE = 2_000;
const CRON_ANALYTICS_DELETE_ROUNDS = 5;
const CRON_RETRY_BATCH_SIZE = 10;
const CRON_MAX_RETRIES = 10;
const CRON_PERMANENT_FAILURE_MARK = 99;
const LIVE_FLIGHT_GRACE_SECONDS = 60;

interface PendingFeedbackRow {
  submission_id: string;
  channel: Channel;
  category: FeedbackCategory | null;
  message: string;
  app_version: string;
  app_version_code: number;
  content_version: number | null;
  map_version: number | null;
  received_at_utc: number;
}

export async function handleAnalytics(
  request: Request,
  env: Env,
  channel: Channel,
  nowUtc: number,
): Promise<Response> {
  const precheck = precheckJsonPost(request, channel, "analytics");
  if (precheck !== null) return precheck;

  const ip = request.headers.get("CF-Connecting-IP")?.trim() ?? "";
  if (ip.length === 0) {
    return jsonError("analytics", channel, 400, "missing_client_ip");
  }
  if (!env.IP_HASH_SALT) {
    return jsonError("analytics", channel, 500, "missing_ip_hash_salt");
  }

  const endpoint =
    channel === "stable" ? "analytics_stable" : "analytics_test";
  const limiter =
    channel === "stable"
      ? env.ANALYTICS_STABLE_LIMITER
      : env.ANALYTICS_TEST_LIMITER;
  const limitKey = await computeRateLimitKey(
    env.IP_HASH_SALT,
    nowUtc,
    endpoint,
    ip,
  );
  const { success } = await limiter.limit({ key: limitKey });
  if (!success) {
    return jsonError("analytics", channel, 429, "rate_limited", {
      "Retry-After": "60",
    });
  }

  const bodyResult = await readBoundedUtf8Body(request, MAX_ANALYTICS_BYTES);
  if (!bodyResult.ok) {
    return jsonError("analytics", channel, bodyResult.status, bodyResult.code);
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(bodyResult.text);
  } catch {
    return jsonError("analytics", channel, 400, "malformed_json");
  }

  const validated = validateAnalyticsBatch(parsed, nowUtc);
  if (!validated.ok) {
    return jsonError("analytics", channel, 400, validated.code);
  }

  const batch = validated.value;
  let accepted = 0;
  if (batch.freshEvents.length > 0) {
    try {
      accepted = await insertAnalyticsEvents(env.TELEMETRY_DB, channel, batch, nowUtc);
    } catch {
      return jsonError("analytics", channel, 503, "d1_unavailable");
    }
  }

  const duplicates = batch.freshEvents.length - accepted;
  logStatus("info", "analytics", channel, 202, "ok");
  return Response.json(
    {
      accepted,
      duplicates,
      dropped_stale: batch.droppedStale,
    },
    { status: 202 },
  );
}

export async function handleFeedback(
  request: Request,
  env: Env,
  channel: Channel,
  nowUtc: number,
): Promise<Response> {
  const precheck = precheckJsonPost(request, channel, "feedback");
  if (precheck !== null) return precheck;

  const ip = request.headers.get("CF-Connecting-IP")?.trim() ?? "";
  if (ip.length === 0) {
    return jsonError("feedback", channel, 400, "missing_client_ip");
  }
  if (!env.IP_HASH_SALT) {
    return jsonError("feedback", channel, 500, "missing_ip_hash_salt");
  }

  const limitKey = await computeRateLimitKey(
    env.IP_HASH_SALT,
    nowUtc,
    "feedback",
    ip,
  );
  const { success } = await env.FEEDBACK_LIMITER.limit({ key: limitKey });
  if (!success) {
    return jsonError("feedback", channel, 429, "rate_limited", {
      "Retry-After": "60",
    });
  }

  const bodyResult = await readBoundedUtf8Body(request, MAX_FEEDBACK_BYTES);
  if (!bodyResult.ok) {
    return jsonError("feedback", channel, bodyResult.status, bodyResult.code);
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(bodyResult.text);
  } catch {
    return jsonError("feedback", channel, 400, "malformed_json");
  }

  const validated = validateFeedbackSubmission(parsed);
  if (!validated.ok) {
    return jsonError("feedback", channel, 400, validated.code);
  }

  const sub = validated.value;
  let inserted = false;
  try {
    const res = await env.TELEMETRY_DB.prepare(
      `INSERT OR IGNORE INTO feedback_submissions (
         submission_id, channel, category, message,
         app_version, app_version_code, content_version, map_version,
         received_at_utc
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    )
      .bind(
        sub.submissionId,
        channel,
        sub.category,
        sub.message,
        sub.appVersion,
        sub.appVersionCode,
        sub.contentVersion,
        sub.mapVersion,
        nowUtc,
      )
      .run();
    inserted = (res.meta.changes ?? 0) > 0;
  } catch {
    return jsonError("feedback", channel, 503, "d1_unavailable");
  }

  if (!inserted) {
    logStatus("info", "feedback", channel, 200, "duplicate");
    return Response.json({ status: "duplicate" }, { status: 200 });
  }

  const deliveryMode: string = env.FEEDBACK_DELIVERY_MODE;
  if (deliveryMode === "github" && env.GITHUB_FEEDBACK_TOKEN) {
    await forwardFeedbackRow(
      env.TELEMETRY_DB,
      env.FEEDBACK_GITHUB_REPO,
      env.GITHUB_FEEDBACK_TOKEN,
      {
        submissionId: sub.submissionId,
        channel,
        category: sub.category,
        message: sub.message,
        appVersion: sub.appVersion,
        appVersionCode: sub.appVersionCode,
        contentVersion: sub.contentVersion,
        mapVersion: sub.mapVersion,
        receivedAtUtc: nowUtc,
      },
      nowUtc,
    );
  } else if (deliveryMode === "github") {
    logStatus("error", "feedback", channel, 201, "missing_github_token");
  }

  logStatus("info", "feedback", channel, 201, "accepted");
  return Response.json({ status: "accepted" }, { status: 201 });
}

export async function handleScheduled(
  env: Env,
  nowUtc: number,
): Promise<void> {
  const deliveryMode: string = env.FEEDBACK_DELIVERY_MODE;
  if (deliveryMode === "github" && env.GITHUB_FEEDBACK_TOKEN) {
    const pending = await env.TELEMETRY_DB.prepare(
      `SELECT submission_id, channel, category, message,
              app_version, app_version_code, content_version, map_version,
              received_at_utc
       FROM feedback_submissions
       WHERE forwarded_at_utc IS NULL
         AND retry_count < ?
         AND received_at_utc < ?
       ORDER BY received_at_utc ASC
       LIMIT ?`,
    )
      .bind(
        CRON_MAX_RETRIES,
        nowUtc - LIVE_FLIGHT_GRACE_SECONDS,
        CRON_RETRY_BATCH_SIZE,
      )
      .all<PendingFeedbackRow>();

    for (const row of pending.results) {
      const outcome = await forwardFeedbackRow(
        env.TELEMETRY_DB,
        env.FEEDBACK_GITHUB_REPO,
        env.GITHUB_FEEDBACK_TOKEN,
        {
          submissionId: row.submission_id,
          channel: row.channel,
          category: row.category,
          message: row.message,
          appVersion: row.app_version,
          appVersionCode: row.app_version_code,
          contentVersion: row.content_version,
          mapVersion: row.map_version,
          receivedAtUtc: row.received_at_utc,
        },
        nowUtc,
      );
      if (
        outcome !== "forwarded" &&
        (outcome === 401 || outcome === 403 || outcome === 429)
      ) {
        break;
      }
    }
  }

  const feedbackCutoff = nowUtc - FEEDBACK_RETENTION_SECONDS;
  await env.TELEMETRY_DB.prepare(
    `DELETE FROM feedback_submissions
     WHERE submission_id IN (
       SELECT submission_id FROM feedback_submissions
       WHERE forwarded_at_utc IS NOT NULL
         AND received_at_utc < ?
       LIMIT ?
     )`,
  )
    .bind(feedbackCutoff, CRON_DELETE_BATCH_SIZE)
    .run();

  const analyticsCutoff = nowUtc - ANALYTICS_RETENTION_SECONDS;
  for (let round = 0; round < CRON_ANALYTICS_DELETE_ROUNDS; round += 1) {
    const result = await env.TELEMETRY_DB.prepare(
      `DELETE FROM analytics_events
       WHERE record_id IN (
         SELECT record_id FROM analytics_events
         WHERE received_at_utc < ?
         LIMIT ?
       )`,
    )
      .bind(analyticsCutoff, CRON_DELETE_BATCH_SIZE)
      .run();
    if ((result.meta.changes ?? 0) < CRON_DELETE_BATCH_SIZE) {
      break;
    }
  }
}

async function insertAnalyticsEvents(
  db: D1Database,
  channel: Channel,
  batch: ValidatedAnalyticsBatch,
  nowUtc: number,
): Promise<number> {
  const statements: D1PreparedStatement[] = [];
  for (let i = 0; i < batch.freshEvents.length; i += ANALYTICS_CHUNK_SIZE) {
    const slice = batch.freshEvents.slice(i, i + ANALYTICS_CHUNK_SIZE);
    const placeholders = slice
      .map(() => "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
      .join(", ");
    const params: Array<string | number | null> = [];
    for (const ev of slice) {
      params.push(
        ev.recordId,
        channel,
        batch.installId,
        ev.sessionId,
        ev.type,
        ev.clientTsUtc,
        nowUtc,
        batch.appVersion,
        batch.appVersionCode,
        batch.contentVersion,
        batch.formFactor,
        ev.payloadJson,
      );
    }
    const stmt = db
      .prepare(
        `INSERT OR IGNORE INTO analytics_events (
           record_id, channel, install_id, session_id, event_type,
           client_ts_utc, received_at_utc, app_version, app_version_code,
           content_version, form_factor, payload_json
         ) VALUES ${placeholders}`,
      )
      .bind(...params);
    statements.push(stmt);
  }

  const results = await db.batch(statements);
  let totalInserted = 0;
  for (const res of results) {
    totalInserted += res.meta.changes ?? 0;
  }
  return totalInserted;
}

async function forwardFeedbackRow(
  db: D1Database,
  repo: string,
  token: string,
  input: FeedbackIssueInput,
  nowUtc: number,
): Promise<"forwarded" | number> {
  const issue = formatFeedbackIssue(input);
  const res = await createGitHubIssue(repo, token, issue);
  if (res.ok) {
    await db
      .prepare(
        `UPDATE feedback_submissions
         SET message = '',
             github_issue_number = ?,
             forwarded_at_utc = ?,
             last_error_code = NULL,
             last_attempt_at_utc = ?
         WHERE submission_id = ?`,
      )
      .bind(res.issueNumber, nowUtc, nowUtc, input.submissionId)
      .run();
    return "forwarded";
  }

  if (res.status === 401) {
    logStatus("error", "feedback", input.channel, 401, "github_pat_unauthorized");
  } else {
    logStatus("error", "feedback", input.channel, res.status, "github_forward_failed");
  }

  await db
    .prepare(
      `UPDATE feedback_submissions
       SET retry_count = CASE WHEN ? THEN ? ELSE retry_count + 1 END,
           last_error_code = ?,
           last_attempt_at_utc = ?
       WHERE submission_id = ?`,
    )
    .bind(
      res.permanent ? 1 : 0,
      CRON_PERMANENT_FAILURE_MARK,
      res.status,
      nowUtc,
      input.submissionId,
    )
    .run();
  return res.status;
}

function precheckJsonPost(
  request: Request,
  channel: Channel,
  route: "analytics" | "feedback",
): Response | null {
  if (request.method !== "POST") {
    return jsonError(route, channel, 405, "method_not_allowed", {
      Allow: "POST",
    });
  }
  const contentType = request.headers.get("Content-Type") ?? "";
  const mediaType = contentType.split(";")[0]?.trim().toLowerCase() ?? "";
  if (mediaType !== "application/json") {
    return jsonError(route, channel, 415, "unsupported_media_type");
  }
  return null;
}

function jsonError(
  route: "analytics" | "feedback" | "router",
  channel: string,
  status: number,
  code: string,
  extraHeaders?: Record<string, string>,
): Response {
  logStatus(status >= 500 ? "error" : "info", route, channel, status, code);
  return Response.json(
    { error: code },
    { status, headers: extraHeaders },
  );
}

function logStatus(
  level: "info" | "error",
  route: "analytics" | "feedback" | "router" | "cron",
  channel: string,
  status: number,
  code: string,
): void {
  const line = JSON.stringify({ route, channel, status, code });
  if (level === "error") {
    console.error(line);
  } else {
    console.log(line);
  }
}
