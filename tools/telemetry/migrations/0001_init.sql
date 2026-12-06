-- SPDX-FileCopyrightText: 2026 Mohamed Farag
-- SPDX-License-Identifier: Apache-2.0

CREATE TABLE IF NOT EXISTS analytics_events (
    record_id TEXT PRIMARY KEY,
    channel TEXT NOT NULL CHECK (channel IN ('test', 'stable')),
    install_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    event_type TEXT NOT NULL CHECK (
        event_type IN (
            'session_started',
            'session_ended',
            'event_opened',
            'situation_opened',
            'story_started',
            'story_step_viewed',
            'event_completed',
            'text_detail_opened'
        )
    ),
    client_ts_utc INTEGER NOT NULL,
    received_at_utc INTEGER NOT NULL,
    app_version TEXT NOT NULL,
    app_version_code INTEGER NOT NULL,
    content_version INTEGER,
    form_factor TEXT NOT NULL CHECK (form_factor IN ('phone', 'tablet')),
    payload_json TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_analytics_received_at
    ON analytics_events (received_at_utc);

CREATE TABLE IF NOT EXISTS feedback_submissions (
    submission_id TEXT PRIMARY KEY,
    channel TEXT NOT NULL CHECK (channel IN ('test', 'stable')),
    category TEXT CHECK (category IS NULL OR category IN ('issue', 'suggestion')),
    message TEXT NOT NULL,
    app_version TEXT NOT NULL,
    app_version_code INTEGER NOT NULL,
    content_version INTEGER,
    map_version INTEGER,
    received_at_utc INTEGER NOT NULL,
    github_issue_number INTEGER,
    forwarded_at_utc INTEGER,
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_error_code INTEGER,
    last_attempt_at_utc INTEGER
);

CREATE INDEX IF NOT EXISTS idx_feedback_pending
    ON feedback_submissions (forwarded_at_utc, retry_count, received_at_utc);
