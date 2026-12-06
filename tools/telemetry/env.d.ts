declare namespace Cloudflare {
  interface Env {
    GITHUB_FEEDBACK_TOKEN?: string;
    IP_HASH_SALT?: string;
    TEST_MIGRATIONS?: import("cloudflare:test").D1Migration[];
  }
}

interface Env extends Cloudflare.Env {}

declare module "*.sql?raw" {
  const content: string;
  export default content;
}
