import { createClient } from "@supabase/supabase-js";
import { mountAdminBannerDashboard } from "./admin-banner-dashboard.js";

function resolveSupabaseClient(existingClient) {
  if (existingClient) return existingClient;
  const url = import.meta.env.VITE_SUPABASE_URL;
  const key = import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY;
  if (!url || !key) {
    throw new Error("Configure VITE_SUPABASE_URL and VITE_SUPABASE_PUBLISHABLE_KEY.");
  }
  if (!key.startsWith("sb_publishable_")) {
    throw new Error("Use a Supabase publishable key.");
  }
  return createClient(url, key);
}

/**
 * Mounts the Super Admin Banner Management workspace inside the existing /admin/ route.
 * Accepts an existing Supabase client from PR #8/#9 if one is already initialized.
 */
export function initSuperAdminBanners({
  container = document.getElementById("admin-banners-root") || document.getElementById("admin-screen"),
  supabaseClient = null,
} = {}) {
  const client = resolveSupabaseClient(supabaseClient);
  return mountAdminBannerDashboard({ container, supabaseClient: client });
}

if (typeof document !== "undefined") {
  const autoMountEl = document.getElementById("admin-banners-root");
  if (autoMountEl) {
    try {
      initSuperAdminBanners({ container: autoMountEl });
    } catch (err) {
      autoMountEl.textContent = err.message || "Super Admin configuration error.";
    }
  }
}
