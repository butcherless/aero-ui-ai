import { fileURLToPath } from "node:url";
import { defineConfig } from "vite";

// Where sbt writes the app (see build.sbt); main.js imports it as "scalajs:main.js".
const scalaJsOutput = (stage) => fileURLToPath(new URL(`./target/js/${stage}/`, import.meta.url));

// The dev server serves fastLinkJS's output; `vite build` bundles fullLinkJS's.
export default defineConfig(({ command }) => ({
  publicDir: "public",
  build: {
    // One chunk with the whole app and the Scala library, about 700 kB minified (180 kB gzipped)
    chunkSizeWarningLimit: 800
  },
  resolve: {
    alias: [{ find: /^scalajs:/, replacement: scalaJsOutput(command === "build" ? "full" : "fast") }]
  },
  server: {
    port: 5173,
    proxy: {
      // The backend has no CORS support, so route API calls through this
      // same-origin dev-server proxy instead of fetching localhost:8080 directly.
      "/api": {
        target: "http://localhost:8080",
        changeOrigin: true
      }
    }
  }
}));
