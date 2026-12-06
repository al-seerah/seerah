import type { Channel, FeedbackCategory } from "./validation.js";

export interface FeedbackIssueInput {
  submissionId: string;
  channel: Channel;
  category: FeedbackCategory | null;
  message: string;
  appVersion: string;
  appVersionCode: number;
  contentVersion: number | null;
  mapVersion: number | null;
  receivedAtUtc: number;
}

export interface FormattedGitHubIssue {
  title: string;
  body: string;
  labels: string[];
}

export type GitHubCreateResult =
  | { ok: true; issueNumber: number }
  | { ok: false; status: number; permanent: boolean };

export function formatFeedbackIssue(
  input: FeedbackIssueInput,
): FormattedGitHubIssue {
  const categoryLabel =
    input.category === "issue"
      ? "Bug / Issue"
      : input.category === "suggestion"
        ? "Suggestion"
        : "General";
  const title = `[v${input.appVersion}][${input.channel}] ${categoryLabel} (${input.submissionId.slice(0, 8)})`;
  const labels = [input.channel, input.category ?? "general"];

  // Prefix every line with 4 spaces so GitHub renders untrusted user text as a literal code block,
  // preventing Markdown tracking pixels, raw HTML, #issue cross-links, and @mention notifications.
  const escapedMessageLines = input.message
    .replace(/\r\n?/g, "\n")
    .split("\n")
    .map((line) => `    ${line}`);

  const receivedIso = new Date(input.receivedAtUtc * 1_000).toISOString();
  const body = [
    "### Metadata",
    "",
    "| Field | Value |",
    "| --- | --- |",
    `| Submission ID | \`${input.submissionId}\` |`,
    `| Channel | \`${input.channel}\` |`,
    `| Category | \`${input.category ?? "none"}\` |`,
    `| App version | \`${input.appVersion}\` (\`${input.appVersionCode}\`) |`,
    `| Content package | \`${input.contentVersion ?? "uninstalled"}\` |`,
    `| Map package | \`${input.mapVersion ?? "uninstalled"}\` |`,
    `| Received (UTC) | \`${receivedIso}\` |`,
    "",
    "### User message",
    "",
    ...escapedMessageLines,
  ].join("\n");

  return { title, body, labels };
}

export async function createGitHubIssue(
  repo: string,
  token: string,
  issue: FormattedGitHubIssue,
): Promise<GitHubCreateResult> {
  let response: Response;
  try {
    response = await fetch(`https://api.github.com/repos/${repo}/issues`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "seerah-telemetry-worker",
        "Content-Type": "application/json",
      },
      body: JSON.stringify(issue),
      signal: AbortSignal.timeout(8_000),
    });
  } catch {
    return { ok: false, status: 599, permanent: false };
  }

  if (response.status !== 201) {
    await response.body?.cancel();
    return {
      ok: false,
      status: response.status,
      permanent: response.status === 400 || response.status === 422,
    };
  }

  const parsed = (await response.json()) as { number?: unknown };
  if (typeof parsed.number !== "number" || !Number.isSafeInteger(parsed.number)) {
    return { ok: false, status: 502, permanent: false };
  }
  return { ok: true, issueNumber: parsed.number };
}
