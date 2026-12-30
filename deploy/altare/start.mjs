import { spawn } from "node:child_process";
import { setTimeout as delay } from "node:timers/promises";

const required = [
  "DB_URL", "DB_USERNAME", "DB_PASSWORD", "STORAGE_BUCKET",
  "AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY", "MAIL_USERNAME", "MAIL_PASSWORD",
  "JWT_SECRET", "EMAIL_VERIFICATION_JWT_SECRET",
];
const missing = required.filter((name) => !process.env[name]);
if (missing.length) {
  console.error(`Missing environment variables: ${missing.join(", ")}`);
  process.exit(1);
}

const port = process.env.PORT || process.env.SERVER_PORT || "3000";
if (!/^\d+$/.test(port) || Number(port) < 1 || Number(port) > 65535 || [8080, 6379].includes(Number(port))) {
  console.error("Use public port 3000, or another valid port excluding internal ports 8080 and 6379.");
  process.exit(1);
}

const children = new Set();
let stopping = false;
function stop(code, signal = "SIGTERM") {
  if (stopping) return;
  stopping = true;
  process.exitCode = code;
  for (const child of children) child.kill(signal);
  const timer = setTimeout(() => {
    for (const child of children) child.kill("SIGKILL");
  }, 10_000);
  timer.unref();
}

function start(name, command, args, options = {}) {
  const child = spawn(command, args, { stdio: "inherit", ...options });
  children.add(child);
  child.on("error", (error) => {
    console.error(`${name} could not start: ${error.message}`);
    stop(1);
  });
  child.on("close", (code, signal) => {
    children.delete(child);
    if (!stopping) {
      console.error(`${name} stopped (${signal || code}); stopping the app.`);
      stop(code || 1);
    }
  });
}

process.on("SIGTERM", () => stop(0));
process.on("SIGINT", () => stop(0, "SIGINT"));

start("Redis", "redis-server", [
  "--bind", "127.0.0.1", "--port", "6379", "--protected-mode", "yes",
  "--save", "", "--appendonly", "no", "--maxmemory", "128mb",
  "--maxmemory-policy", "allkeys-lru",
]);
start("Backend", "java", [
  "-jar", "/app/backend.jar", "--server.address=127.0.0.1", "--server.port=8080",
], {
  env: {
    ...process.env,
    AWS_ENDPOINT_URL_S3: process.env.AWS_ENDPOINT_URL_S3 || "",
    FRONTEND_URL: (process.env.FRONTEND_URL || process.env.ALTARE_URL || `http://localhost:${port}`).replace(/\/$/, ""),
  },
});

// Wait until the API is serving requests before making the frontend public.
const deadline = Date.now() + 120_000;
let ready = false;
while (!stopping && Date.now() < deadline) {
  try {
    const response = await fetch("http://127.0.0.1:8080/api/profiles/exists", {
      signal: AbortSignal.timeout(1000),
    });
    ready = response.ok || response.status === 401;
    await response.body?.cancel();
    if (ready) break;
  } catch {
    // Spring Boot may still be connecting to the database.
  }
  await delay(1000);
}

if (!stopping && ready) {
  start("Frontend", process.execPath, ["/app/frontend/server.js"], {
    cwd: "/app/frontend",
    env: { ...process.env, HOSTNAME: "0.0.0.0", PORT: port },
  });
} else if (!stopping) {
  console.error("Backend did not become ready within 120 seconds; stopping the app.");
  stop(1);
}
