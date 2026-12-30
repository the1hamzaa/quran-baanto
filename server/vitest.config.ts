import { cloudflareTest } from "@cloudflare/vitest-plugin";
import { exportJWK, generateKeyPair } from "jose";
import { defineConfig } from "vitest/config";

// A throwaway signing key, so tests can sign in as made-up people. Never used outside tests.
const { publicKey, privateKey } = await generateKeyPair("RS256", { extractable: true });
const pub = { ...(await exportJWK(publicKey)), kid: "test", alg: "RS256", use: "sig" };
const priv = { ...(await exportJWK(privateKey)), kid: "test", alg: "RS256" };

export default defineConfig({
  plugins: [
    cloudflareTest({
      wrangler: { configPath: "./wrangler.jsonc" },
      remoteBindings: false,
      miniflare: {
        bindings: {
          TEST_JWKS: JSON.stringify({ keys: [pub] }),
          TEST_PRIVATE_JWK: JSON.stringify(priv),
          PUSH_TEST_MODE: "1",
        },
      },
    }),
  ],
});
