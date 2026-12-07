# telemetry

Cloudflare Worker (`src/index.ts`), D1 migration (`migrations/0001_init.sql`), and read-only PRD §9 summary queries (`queries.sql`) backing v1 opt-in usage analytics (`POST /v1/<channel>/analytics`) and in-app feedback (`POST /v1/<channel>/feedback`) per [ADR 0010](../../docs/adr/0010-feedback-and-analytics.md) and the [v1 feedback and analytics specification](../../docs/design/v1-feedback-and-analytics-spec.md).

## Local checks

```sh
cd tools/telemetry
npm ci
npm run types      # regenerate worker-configuration.d.ts after wrangler.jsonc changes
npm run typecheck  # tsc --noEmit
npm test           # Vitest + Miniflare D1 & Rate Limiting tests
```

## Querying analytics locally

```sh
cd tools/telemetry
npx wrangler d1 execute TELEMETRY_DB --remote --file=queries.sql
```

## One-time Cloudflare & GitHub bootstrap (owner only)

Keep secrets off git ([ADR 0008](../../docs/adr/0008-update-hosting-and-index.md), [ADR 0010](../../docs/adr/0010-feedback-and-analytics.md)):

1. Create the private `al-seerah/seerah-feedback` repository (with labels `test`, `stable`, `issue`, `suggestion`, and `general`) and mint a fine-grained PAT scoped strictly to `issues: write` on `al-seerah/seerah-feedback`.
2. Create the D1 database and update `database_id` in `wrangler.jsonc` before live deploy:

   ```sh
   cd tools/telemetry
   npx wrangler d1 create seerah-telemetry
   npx wrangler d1 migrations apply TELEMETRY_DB --remote
   npx wrangler secret put GITHUB_FEEDBACK_TOKEN
   npx wrangler secret put IP_HASH_SALT
   npm run deploy
   ```

3. After deploy, update `stableTelemetryBaseUrl` and `testTelemetryBaseUrl` in `android/app/build.gradle.kts` — together with `STABLE_TELEMETRY_URL_MARKER` and `TEST_TELEMETRY_URL_MARKER` in `tools/android/check_release_channel.py` — to match the deployed `<account-subdomain>.workers.dev` URL (and replace with the custom project domain before public Play launch).
4. Verify with `npx wrangler tail` that `observability.logs.invocation_logs: false` and `traces.enabled: false` emit status-code JSON lines only (no IPs, message text, or `request.cf` metadata).
