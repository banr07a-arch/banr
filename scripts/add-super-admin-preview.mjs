import { spawnSync } from "node:child_process";
import { copyFileSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, statSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";

if (["preview", "production"].includes(process.env.VERCEL_ENV)) {
  const base = process.cwd();
  const adminOutput = mkdtempSync(join(tmpdir(), "banr-admin-preview-"));
  try {
    const build = spawnSync(process.execPath, [
      join(base, "node_modules", "vite", "bin", "vite.js"),
      "build", "--outDir", adminOutput, "--emptyOutDir",
    ], { cwd: join(base, "super-admin-web"), stdio: "inherit" });
    if (build.error || build.status !== 0) throw build.error ?? new Error("Super Admin build failed");
    const merge = (from, to) => {
      mkdirSync(to, { recursive: true });
      for (const name of readdirSync(from)) {
        const source = join(from, name);
        const target = join(to, name);
        if (statSync(source).isDirectory()) {
          merge(source, target);
          continue;
        }
        try {
          if (!readFileSync(target).equals(readFileSync(source))) {
            throw new Error("Conflicting preview asset: " + name);
          }
        } catch (error) {
          if (error.code !== "ENOENT") throw error;
          mkdirSync(dirname(target), { recursive: true });
          copyFileSync(source, target);
        }
      }
    };
    const output = resolve(base, "dist");
    for (const dir of ["admin", "assets"]) merge(join(adminOutput, dir), join(output, dir));
  } finally {
    rmSync(adminOutput, { recursive: true, force: true });
  }
}
