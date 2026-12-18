import jahia from "@jahia/vite-federation-plugin";
import { defineConfig } from "vite";

export default defineConfig({
  build: {
    outDir: "src/main/resources/javascript/apps",
    emptyOutDir: true,
  },
  plugins: [
    jahia({
      exposes: {
        "./init": "./src/javascript/init.tsx",
      },
    }),
  ],
});
