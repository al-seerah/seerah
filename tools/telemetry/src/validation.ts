export const MAX_ANALYTICS_BYTES = 65_536;
export const MAX_FEEDBACK_BYTES = 12_288;
export const MAX_ANALYTICS_EVENTS = 50;
export const MAX_FEEDBACK_CHARS = 2_000;

const MAX_EVENT_AGE_SECONDS = 90 * 86_400;
const MAX_EVENT_FUTURE_SECONDS = 7 * 86_400;
const MAX_ACTIVE_SECONDS = 86_400;
const MAX_STORY_STEPS = 1_000;

const UUID_V4_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const SLUG_REGEX = /^[a-z0-9][a-z0-9_-]{0,63}$/;

export type Channel = "test" | "stable";
export type FormFactor = "phone" | "tablet";
export type FeedbackCategory = "issue" | "suggestion";

export type AnalyticsEventType =
  | "session_started"
  | "session_ended"
  | "event_opened"
  | "situation_opened"
  | "story_started"
  | "story_step_viewed"
  | "event_completed"
  | "text_detail_opened";

export interface ValidatedAnalyticsEvent {
  recordId: string;
  sessionId: string;
  clientTsUtc: number;
  type: AnalyticsEventType;
  payloadJson: string;
}

export interface ValidatedAnalyticsBatch {
  installId: string;
  appVersion: string;
  appVersionCode: number;
  contentVersion: number | null;
  formFactor: FormFactor;
  freshEvents: ValidatedAnalyticsEvent[];
  droppedStale: number;
}

export interface ValidatedFeedbackSubmission {
  submissionId: string;
  category: FeedbackCategory | null;
  message: string;
  appVersion: string;
  appVersionCode: number;
  contentVersion: number | null;
  mapVersion: number | null;
}

export type BodyReadResult =
  | { ok: true; text: string }
  | { ok: false; status: 400 | 413; code: string };

export function parseChannel(raw: string): Channel | null {
  return raw === "test" || raw === "stable" ? raw : null;
}

export async function readBoundedUtf8Body(
  request: Request,
  maxBytes: number,
): Promise<BodyReadResult> {
  const declaredLength = request.headers.get("Content-Length");
  if (declaredLength !== null) {
    const parsedLength = Number(declaredLength);
    if (Number.isFinite(parsedLength) && parsedLength > maxBytes) {
      return { ok: false, status: 413, code: "body_too_large" };
    }
  }

  if (request.body === null) {
    return { ok: true, text: "" };
  }

  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let totalBytes = 0;

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    if (value.byteLength === 0) continue;
    totalBytes += value.byteLength;
    if (totalBytes > maxBytes) {
      await reader.cancel();
      return { ok: false, status: 413, code: "body_too_large" };
    }
    chunks.push(value);
  }

  const combined = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    combined.set(chunk, offset);
    offset += chunk.byteLength;
  }

  try {
    const text = new TextDecoder("utf-8", {
      fatal: true,
      ignoreBOM: false,
    }).decode(combined);
    return { ok: true, text };
  } catch {
    return { ok: false, status: 400, code: "invalid_utf8" };
  }
}

export function validateAnalyticsBatch(
  raw: unknown,
  nowUtc: number,
):
  | { ok: true; value: ValidatedAnalyticsBatch }
  | { ok: false; code: string } {
  const envelope = asRecord(raw);
  if (!envelope) return { ok: false, code: "invalid_json_object" };
  if (
    !hasOnlyKeys(envelope, [
      "schema_version",
      "install_id",
      "app_version",
      "app_version_code",
      "content_version",
      "form_factor",
      "events",
    ])
  ) {
    return { ok: false, code: "unknown_envelope_field" };
  }
  if (envelope.schema_version !== 1) {
    return { ok: false, code: "unsupported_schema_version" };
  }
  const installId = asUuidV4(envelope.install_id);
  if (!installId) return { ok: false, code: "invalid_install_id" };
  const appVersion = asNonEmptyString(envelope.app_version, 32);
  if (!appVersion) return { ok: false, code: "invalid_app_version" };
  const appVersionCode = asPositiveInt(envelope.app_version_code);
  if (appVersionCode === null) {
    return { ok: false, code: "invalid_app_version_code" };
  }
  const contentVersion = asNullablePositiveInt(envelope.content_version);
  if (contentVersion === undefined) {
    return { ok: false, code: "invalid_content_version" };
  }
  const formFactor = envelope.form_factor;
  if (formFactor !== "phone" && formFactor !== "tablet") {
    return { ok: false, code: "invalid_form_factor" };
  }
  if (!Array.isArray(envelope.events)) {
    return { ok: false, code: "invalid_events_array" };
  }
  if (
    envelope.events.length < 1 ||
    envelope.events.length > MAX_ANALYTICS_EVENTS
  ) {
    return { ok: false, code: "invalid_events_count" };
  }

  const freshEvents: ValidatedAnalyticsEvent[] = [];
  let droppedStale = 0;

  for (const item of envelope.events) {
    const validated = validateSingleAnalyticsEvent(item);
    if (!validated.ok) return validated;
    const event = validated.event;
    if (
      event.clientTsUtc < nowUtc - MAX_EVENT_AGE_SECONDS ||
      event.clientTsUtc > nowUtc + MAX_EVENT_FUTURE_SECONDS
    ) {
      droppedStale += 1;
      continue;
    }
    freshEvents.push(event);
  }

  return {
    ok: true,
    value: {
      installId,
      appVersion,
      appVersionCode,
      contentVersion,
      formFactor,
      freshEvents,
      droppedStale,
    },
  };
}

export function validateFeedbackSubmission(
  raw: unknown,
):
  | { ok: true; value: ValidatedFeedbackSubmission }
  | { ok: false; code: string } {
  const body = asRecord(raw);
  if (!body) return { ok: false, code: "invalid_json_object" };
  if (
    !hasOnlyKeys(body, [
      "schema_version",
      "submission_id",
      "category",
      "message",
      "app_version",
      "app_version_code",
      "content_version",
      "map_version",
    ])
  ) {
    return { ok: false, code: "unknown_feedback_field" };
  }
  if (body.schema_version !== 1) {
    return { ok: false, code: "unsupported_schema_version" };
  }
  const submissionId = asUuidV4(body.submission_id);
  if (!submissionId) return { ok: false, code: "invalid_submission_id" };
  const rawCategory = body.category;
  let category: FeedbackCategory | null;
  if (rawCategory === null || rawCategory === undefined) {
    category = null;
  } else if (rawCategory === "issue" || rawCategory === "suggestion") {
    category = rawCategory;
  } else {
    return { ok: false, code: "invalid_category" };
  }
  if (typeof body.message !== "string") {
    return { ok: false, code: "invalid_message" };
  }
  const trimmed = body.message.trim();
  const codePointLength = Array.from(trimmed).length;
  if (codePointLength < 1 || codePointLength > MAX_FEEDBACK_CHARS) {
    return { ok: false, code: "invalid_message_length" };
  }
  const appVersion = asNonEmptyString(body.app_version, 32);
  if (!appVersion) return { ok: false, code: "invalid_app_version" };
  const appVersionCode = asPositiveInt(body.app_version_code);
  if (appVersionCode === null) {
    return { ok: false, code: "invalid_app_version_code" };
  }
  const contentVersion = asNullablePositiveInt(body.content_version);
  if (contentVersion === undefined) {
    return { ok: false, code: "invalid_content_version" };
  }
  const mapVersion = asNullablePositiveInt(body.map_version);
  if (mapVersion === undefined) {
    return { ok: false, code: "invalid_map_version" };
  }

  return {
    ok: true,
    value: {
      submissionId,
      category,
      message: trimmed,
      appVersion,
      appVersionCode,
      contentVersion,
      mapVersion,
    },
  };
}

function validateSingleAnalyticsEvent(
  raw: unknown,
): { ok: true; event: ValidatedAnalyticsEvent } | { ok: false; code: string } {
  const item = asRecord(raw);
  if (!item) return { ok: false, code: "invalid_event_object" };
  if (
    !hasOnlyKeys(item, [
      "record_id",
      "session_id",
      "client_ts_utc",
      "type",
      "payload",
    ])
  ) {
    return { ok: false, code: "unknown_event_field" };
  }
  const recordId = asUuidV4(item.record_id);
  if (!recordId) return { ok: false, code: "invalid_record_id" };
  const sessionId = asUuidV4(item.session_id);
  if (!sessionId) return { ok: false, code: "invalid_session_id" };
  const clientTsUtc = asNonNegativeInt(item.client_ts_utc);
  if (clientTsUtc === null) return { ok: false, code: "invalid_client_ts" };
  if (typeof item.type !== "string") {
    return { ok: false, code: "invalid_event_type" };
  }
  const payload = asRecord(item.payload);
  if (!payload) return { ok: false, code: "invalid_event_payload" };

  const checkedPayload = validatePayload(item.type, payload);
  if (!checkedPayload.ok) return checkedPayload;

  return {
    ok: true,
    event: {
      recordId,
      sessionId,
      clientTsUtc,
      type: checkedPayload.type,
      payloadJson: JSON.stringify(checkedPayload.normalized),
    },
  };
}

function validatePayload(
  type: string,
  payload: Record<string, unknown>,
):
  | { ok: true; type: AnalyticsEventType; normalized: Record<string, unknown> }
  | { ok: false; code: string } {
  switch (type) {
    case "session_started": {
      if (!hasOnlyKeys(payload, ["mode"])) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      if (payload.mode !== "explore" && payload.mode !== "story") {
        return { ok: false, code: "invalid_mode" };
      }
      return { ok: true, type, normalized: { mode: payload.mode } };
    }
    case "session_ended": {
      if (!hasOnlyKeys(payload, ["explore_seconds", "story_seconds"])) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      const exploreSeconds = asBoundedInt(
        payload.explore_seconds,
        0,
        MAX_ACTIVE_SECONDS,
      );
      const storySeconds = asBoundedInt(
        payload.story_seconds,
        0,
        MAX_ACTIVE_SECONDS,
      );
      if (exploreSeconds === null || storySeconds === null) {
        return { ok: false, code: "invalid_session_duration" };
      }
      return {
        ok: true,
        type,
        normalized: {
          explore_seconds: exploreSeconds,
          story_seconds: storySeconds,
        },
      };
    }
    case "event_opened": {
      if (!hasOnlyKeys(payload, ["event_id"])) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      const eventId = asSlug(payload.event_id);
      if (!eventId) return { ok: false, code: "invalid_event_id" };
      return { ok: true, type, normalized: { event_id: eventId } };
    }
    case "situation_opened": {
      if (!hasOnlyKeys(payload, ["event_id", "situation_id", "mode"])) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      const eventId = asSlug(payload.event_id);
      const situationId = asSlug(payload.situation_id);
      if (!eventId || !situationId) {
        return { ok: false, code: "invalid_situation_ids" };
      }
      if (payload.mode !== "explore" && payload.mode !== "story") {
        return { ok: false, code: "invalid_mode" };
      }
      return {
        ok: true,
        type,
        normalized: {
          event_id: eventId,
          situation_id: situationId,
          mode: payload.mode,
        },
      };
    }
    case "story_started": {
      if (!hasOnlyKeys(payload, ["story_id", "resumed"])) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      const storyId = asSlug(payload.story_id);
      if (!storyId || typeof payload.resumed !== "boolean") {
        return { ok: false, code: "invalid_story_started" };
      }
      return {
        ok: true,
        type,
        normalized: { story_id: storyId, resumed: payload.resumed },
      };
    }
    case "story_step_viewed": {
      if (
        !hasOnlyKeys(payload, [
          "story_id",
          "step_index",
          "total_steps",
          "is_last_step",
        ])
      ) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      const storyId = asSlug(payload.story_id);
      const totalSteps = asBoundedInt(payload.total_steps, 1, MAX_STORY_STEPS);
      const stepIndex = asBoundedInt(payload.step_index, 0, MAX_STORY_STEPS - 1);
      if (
        !storyId ||
        totalSteps === null ||
        stepIndex === null ||
        stepIndex >= totalSteps ||
        typeof payload.is_last_step !== "boolean"
      ) {
        return { ok: false, code: "invalid_story_step" };
      }
      return {
        ok: true,
        type,
        normalized: {
          story_id: storyId,
          step_index: stepIndex,
          total_steps: totalSteps,
          is_last_step: payload.is_last_step,
        },
      };
    }
    case "event_completed": {
      if (!hasOnlyKeys(payload, ["event_id"])) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      const eventId = asSlug(payload.event_id);
      if (!eventId) return { ok: false, code: "invalid_event_id" };
      return { ok: true, type, normalized: { event_id: eventId } };
    }
    case "text_detail_opened": {
      if (
        !hasOnlyKeys(payload, ["kind", "event_id", "situation_id", "text_id"])
      ) {
        return { ok: false, code: "invalid_payload_keys" };
      }
      if (
        payload.kind !== "explanation" &&
        payload.kind !== "full_narration"
      ) {
        return { ok: false, code: "invalid_detail_kind" };
      }
      const eventId = asSlug(payload.event_id);
      const textId = asSlug(payload.text_id);
      let situationId: string | null;
      if (payload.situation_id === null || payload.situation_id === undefined) {
        situationId = null;
      } else {
        const parsedSituation = asSlug(payload.situation_id);
        if (!parsedSituation) {
          return { ok: false, code: "invalid_situation_id" };
        }
        situationId = parsedSituation;
      }
      if (!eventId || !textId) {
        return { ok: false, code: "invalid_text_detail_ids" };
      }
      return {
        ok: true,
        type,
        normalized: {
          kind: payload.kind,
          event_id: eventId,
          situation_id: situationId,
          text_id: textId,
        },
      };
    }
    default:
      return { ok: false, code: "unknown_event_type" };
  }
}

function asRecord(value: unknown): Record<string, unknown> | null {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    return null;
  }
  return value as Record<string, unknown>;
}

function hasOnlyKeys(
  record: Record<string, unknown>,
  allowed: readonly string[],
): boolean {
  const allowedSet = new Set(allowed);
  return Object.keys(record).every((key) => allowedSet.has(key));
}

function asUuidV4(value: unknown): string | null {
  if (typeof value !== "string" || !UUID_V4_REGEX.test(value)) return null;
  return value.toLowerCase();
}

function asSlug(value: unknown): string | null {
  if (typeof value !== "string" || !SLUG_REGEX.test(value)) return null;
  return value;
}

function asNonEmptyString(value: unknown, maxLen: number): string | null {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  if (trimmed.length === 0 || trimmed.length > maxLen) return null;
  return trimmed;
}

function asNonNegativeInt(value: unknown): number | null {
  if (typeof value !== "number" || !Number.isSafeInteger(value) || value < 0) {
    return null;
  }
  return value;
}

function asPositiveInt(value: unknown): number | null {
  if (typeof value !== "number" || !Number.isSafeInteger(value) || value < 1) {
    return null;
  }
  return value;
}

function asNullablePositiveInt(value: unknown): number | null | undefined {
  if (value === null || value === undefined) return null;
  const parsed = asPositiveInt(value);
  return parsed === null ? undefined : parsed;
}

function asBoundedInt(value: unknown, min: number, max: number): number | null {
  if (
    typeof value !== "number" ||
    !Number.isSafeInteger(value) ||
    value < min ||
    value > max
  ) {
    return null;
  }
  return value;
}
