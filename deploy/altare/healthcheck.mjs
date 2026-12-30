import { connect } from "node:net";

const port = process.env.PORT || process.env.SERVER_PORT || "3000";
function redisReady() {
  return new Promise((resolve, reject) => {
    const socket = connect({ host: "127.0.0.1", port: 6379 });
    let reply = "";
    socket.setTimeout(3000);
    socket.on("connect", () => socket.write("PING\r\n"));
    socket.on("data", (chunk) => {
      reply += chunk;
      if (reply.includes("\r\n")) {
        socket.destroy();
        if (reply.startsWith("+PONG\r\n")) resolve();
        else reject(new Error("Redis did not answer PONG"));
      }
    });
    socket.on("timeout", () => socket.destroy(new Error("Redis timed out")));
    socket.on("error", reject);
    socket.on("close", () => reject(new Error("Redis connection closed")));
  });
}

try {
  const [frontend, backend] = await Promise.all([
    fetch(`http://127.0.0.1:${port}/`, { signal: AbortSignal.timeout(5000) }),
    fetch("http://127.0.0.1:8080/api/profiles/exists", { signal: AbortSignal.timeout(5000) }),
    redisReady(),
  ]);
  process.exit(frontend.ok && (backend.ok || backend.status === 401) ? 0 : 1);
} catch {
  process.exit(1);
}
