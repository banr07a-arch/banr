import { defineConfig } from "vite";

export default defineConfig({
  build: {
    rollupOptions: {
      input: {
        admin: "admin/index.html",
        onboardingAdmin: "admin/onboarding.html",
        operationsAdmin: "admin/operations.html",
      },
    },
  },
});
