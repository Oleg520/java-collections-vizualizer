import { execFileSync } from "node:child_process";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

export default defineConfig({
  define: {
    __APP_VERSION__: JSON.stringify(
      execFileSync(
        "sh",
        [fileURLToPath(new URL("../scripts/git-version.sh", import.meta.url))],
        {
          encoding: "utf8",
        },
      ).trim(),
    ),
  },
  build: {
    // Single entry with no preload links. Avoid injecting an unreported helper.
    modulePreload: { polyfill: false },
    license: { fileName: "licenses.txt" },
  },
  plugins: [
    react(),
    tailwindcss(),
    {
      name: "jcv-browser-notices",
      generateBundle: {
        order: "post",
        handler(_, bundle) {
          const notices = bundle["licenses.txt"];
          if (notices?.type !== "asset" || typeof notices.source !== "string")
            this.error("Missing Vite license report");

          // Vite scans JS chunks, not application code or generated CSS.
          const read = (path: string) =>
            readFileSync(new URL(path, import.meta.url), "utf8").trim();
          const mit = read("../LICENSE").match(
            /^MIT License\r?\n.*?^SOFTWARE\.$/ms,
          );
          if (!mit) this.error("Missing JCV MIT license");
          notices.source += [
            "",
            "Motion DOM credits https://gist.github.com/mjackson/5311256 for HSL conversion.",
            "## Java Collections Visualizer",
            mit[0],
            "## Tailwind CSS",
            read("./node_modules/tailwindcss/LICENSE"),
            "",
          ].join("\n\n");
        },
      },
    },
  ],
  server: { proxy: { "/api": "http://127.0.0.1:8080" } },
  preview: { proxy: { "/api": "http://127.0.0.1:8080" } },
});
