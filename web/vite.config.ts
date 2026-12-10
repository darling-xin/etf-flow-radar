import { defineConfig, type Plugin } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import { fetchIntradaySnapshot } from "./functions/api/intraday";

function localIntradayApiPlugin(): Plugin {
  return {
    name: "local-intraday-api",
    configureServer(server) {
      server.middlewares.use("/api/intraday", async (req, res) => {
        try {
          const parsed = new globalThis.URL(req.url || "/", "http://localhost");
          const codes = parsed.searchParams.get("codes") ?? undefined;
          const payload = await fetchIntradaySnapshot(codes);
          res.setHeader("Content-Type", "application/json; charset=utf-8");
          res.end(JSON.stringify(payload));
        } catch (err) {
          res.statusCode = 500;
          res.setHeader("Content-Type", "application/json; charset=utf-8");
          res.end(JSON.stringify({ error: String(err), items: [] }));
        }
      });
    },
  };
}

export default defineConfig({
  plugins: [react(), tailwindcss(), localIntradayApiPlugin()],
});
