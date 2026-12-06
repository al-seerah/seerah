-- SPDX-FileCopyrightText: 2026 Mohamed Farag
-- SPDX-License-Identifier: Apache-2.0
--
-- Read-only PRD §9 summary queries for D1 (last 30 days on channel = 'stable'; adjust filter as needed).
-- Run via: npx wrangler d1 execute TELEMETRY_DB --remote --file=queries.sql

-- 1. Sessions and active usage time (PRD §9: number of uses and active duration)
SELECT
    channel,
    form_factor,
    COUNT(DISTINCT install_id) AS active_installs,
    COUNT(DISTINCT session_id) AS started_sessions,
    COUNT(*) FILTER (WHERE event_type = 'session_ended') AS completed_sessions,
    COALESCE(
        SUM(
            CASE
                WHEN event_type = 'session_ended' THEN
                    json_extract(payload_json, '$.explore_seconds')
                    + json_extract(payload_json, '$.story_seconds')
                ELSE 0
            END
        ),
        0
    ) AS total_active_seconds,
    ROUND(
        AVG(
            CASE
                WHEN event_type = 'session_ended' THEN
                    json_extract(payload_json, '$.explore_seconds')
                    + json_extract(payload_json, '$.story_seconds')
            END
        ),
        1
    ) AS avg_session_seconds
FROM analytics_events
WHERE received_at_utc >= unixepoch('now', '-30 days')
GROUP BY channel, form_factor;

-- 2. Free exploration vs. story mode time and startup mode split (PRD §9)
SELECT
    channel,
    COALESCE(SUM(CASE WHEN event_type = 'session_ended' THEN json_extract(payload_json, '$.explore_seconds') ELSE 0 END), 0) AS explore_seconds,
    COALESCE(SUM(CASE WHEN event_type = 'session_ended' THEN json_extract(payload_json, '$.story_seconds') ELSE 0 END), 0) AS story_seconds,
    COUNT(*) FILTER (WHERE event_type = 'session_started' AND json_extract(payload_json, '$.mode') = 'explore') AS starts_in_explore,
    COUNT(*) FILTER (WHERE event_type = 'session_started' AND json_extract(payload_json, '$.mode') = 'story') AS starts_in_story
FROM analytics_events
WHERE received_at_utc >= unixepoch('now', '-30 days')
GROUP BY channel;

-- 3. Events and situations opened (PRD §9)
SELECT
    channel,
    event_type,
    json_extract(payload_json, '$.event_id') AS event_id,
    json_extract(payload_json, '$.situation_id') AS situation_id,
    json_extract(payload_json, '$.mode') AS mode,
    COUNT(*) AS opens
FROM analytics_events
WHERE event_type IN ('event_opened', 'situation_opened')
  AND received_at_utc >= unixepoch('now', '-30 days')
GROUP BY channel, event_type, event_id, situation_id, mode
ORDER BY opens DESC;

-- 4. Progress and drop-off points in follow-along stories and event completion (PRD §9)
WITH story_max_step AS (
    SELECT
        channel,
        session_id,
        json_extract(payload_json, '$.story_id') AS story_id,
        MAX(CAST(json_extract(payload_json, '$.step_index') AS INTEGER)) AS max_step_index,
        MAX(CAST(json_extract(payload_json, '$.total_steps') AS INTEGER)) AS total_steps,
        MAX(CASE WHEN json_extract(payload_json, '$.is_last_step') IN (1, true) THEN 1 ELSE 0 END) AS reached_last_step
    FROM analytics_events
    WHERE event_type = 'story_step_viewed'
      AND received_at_utc >= unixepoch('now', '-30 days')
    GROUP BY channel, session_id, story_id
)
SELECT
    channel,
    story_id,
    max_step_index,
    total_steps,
    COUNT(*) AS sessions_stopping_or_peaking_here,
    SUM(reached_last_step) AS sessions_reaching_end
FROM story_max_step
GROUP BY channel, story_id, max_step_index, total_steps
ORDER BY channel, story_id, max_step_index;

-- 4b. Events marked complete (PRD §9 progress)
SELECT
    channel,
    json_extract(payload_json, '$.event_id') AS event_id,
    content_version,
    COUNT(*) AS completions
FROM analytics_events
WHERE event_type = 'event_completed'
  AND received_at_utc >= unixepoch('now', '-30 days')
GROUP BY channel, event_id, content_version
ORDER BY completions DESC;

-- 5. Explanations and full narrations opened (PRD §9)
SELECT
    channel,
    json_extract(payload_json, '$.kind') AS detail_kind,
    json_extract(payload_json, '$.event_id') AS event_id,
    json_extract(payload_json, '$.situation_id') AS situation_id,
    json_extract(payload_json, '$.text_id') AS text_id,
    COUNT(*) AS opens
FROM analytics_events
WHERE event_type = 'text_detail_opened'
  AND received_at_utc >= unixepoch('now', '-30 days')
GROUP BY channel, detail_kind, event_id, situation_id, text_id
ORDER BY opens DESC;
