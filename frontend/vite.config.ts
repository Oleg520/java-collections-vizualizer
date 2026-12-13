import { execFileSync } from "node:child_process";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { defineConfig, normalizePath } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

const motionColor = normalizePath(
  fileURLToPath(new URL("./src/motionColor.ts", import.meta.url)),
);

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
      name: "jcv-browser-distribution",
      enforce: "pre",
      // Replace both the direct mixer import and the motion-dom re-export.
      resolveId(source, importer) {
        if (
          importer?.includes("/node_modules/motion-dom/dist/es/") &&
          source.endsWith("/value/types/color/hsla-to-rgba.mjs")
        )
          return motionColor;
      },
      generateBundle: {
        order: "post",
        handler(_, bundle) {
          const modules = Object.values(bundle).flatMap((file) =>
            file.type === "chunk" ? file.moduleIds : [],
          );
          if (
            !modules.includes(motionColor) ||
            modules.some((id) => id.endsWith("/hsla-to-rgba.mjs"))
          )
            this.error("Review Motion color conversion before distribution");

          const notices = bundle["licenses.txt"];
          if (notices?.type !== "asset" || typeof notices.source !== "string")
            this.error("Missing Vite license report");

          // Vite scans JS chunks, not application code or generated CSS.
          const read = (path: string) =>
            readFileSync(new URL(path, import.meta.url), "utf8").trim();
          // Check a transitive package and both licenses in the icon package.
          for (const name of ["scheduler", "lucide-react"]) {
            if (
              !notices.source.includes(`## ${name} - `) ||
              !notices.source.includes(read(`./node_modules/${name}/LICENSE`))
            )
              this.error(`Incomplete browser notices for ${name}`);
          }
          const mit = read("../LICENSE").match(
            /^MIT License\r?\n.*?^SOFTWARE\.$/ms,
          );
          if (!mit) this.error("Missing JCV MIT license");
          notices.source += [
            "",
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
