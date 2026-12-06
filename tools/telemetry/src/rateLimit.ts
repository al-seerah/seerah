const encoder = new TextEncoder();

export async function computeRateLimitKey(
  salt: string,
  nowUtcSeconds: number,
  endpoint: "analytics_stable" | "analytics_test" | "feedback",
  connectingIp: string,
): Promise<string> {
  const utcDate = new Date(nowUtcSeconds * 1_000).toISOString().slice(0, 10);
  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    encoder.encode(salt),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const payload = `${utcDate}:${endpoint}:${connectingIp}`;
  const signature = await crypto.subtle.sign(
    "HMAC",
    cryptoKey,
    encoder.encode(payload),
  );
  const bytes = new Uint8Array(signature);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}
