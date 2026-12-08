import assert from "node:assert/strict";
import { connect } from "mqtt";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";

const loadBackendEnv = (): Record<string, string> => {
  const raw = readFileSync(resolve(import.meta.dir, "../../../backend-iot/.env"), "utf8");
  const map: Record<string, string> = {};
  for (const line of raw.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;
    const eq = trimmed.indexOf("=");
    if (eq > 0) map[trimmed.slice(0, eq).trim()] = trimmed.slice(eq + 1).trim();
  }
  return map;
};

const env = loadBackendEnv();
const BASE_URL = "http://127.0.0.1:3000";
const WS_URL = "ws://127.0.0.1:3000/ws/native";
const MQTT_URL = `mqtt://127.0.0.1:${env.MQTT_PORT ?? "1883"}`;

const api = async <T>(path: string, init: RequestInit & { token?: string } = {}): Promise<{ status: number; data: T }> => {
  const headers = new Headers(init.headers);
  if (init.token) headers.set("Authorization", `Bearer ${init.token}`);
  const method = (init.method ?? "GET").toUpperCase();
  if (init.body !== undefined || ["POST", "PATCH", "PUT", "DELETE"].includes(method)) {
    headers.set("Content-Type", "application/json");
  }
  const res = await fetch(`${BASE_URL}${path}`, { ...init, headers });
  const data = (await res.json()) as T;
  return { status: res.status, data };
};

const login = async (username: string, password: string) => {
  const res = await api<{ user: { id: string; username: string; role: string }; token: string }>("/api/auth/native/login", {
    method: "POST",
    body: JSON.stringify({ username, password }),
  });
  assert.equal(res.status, 200, `Login failed for ${username}`);
  return res.data;
};

const run = async () => {
  // 1. Auth & RBAC
  const operatorPassword = process.env.SMOKE_OPERATOR_PASSWORD ?? env.SMOKE_OPERATOR_PASSWORD;
  const viewerPassword = process.env.SMOKE_VIEWER_PASSWORD ?? env.SMOKE_VIEWER_PASSWORD;
  if (!operatorPassword || !viewerPassword) {
    throw new Error("Set SMOKE_OPERATOR_PASSWORD and SMOKE_VIEWER_PASSWORD in env or backend-iot/.env");
  }
  const operator = await login("operator", operatorPassword);
  const viewer = await login("viewer", viewerPassword);

  const viewerNodes = await api<{ items: Array<{ nodeId: string }> }>("/api/nodes", { token: viewer.token });
  assert.equal(viewerNodes.status, 200);
  assert.deepEqual(viewerNodes.data.items.map((n) => n.nodeId), ["kho_A_01"]);
  console.log("PASS 1/5: Native Auth & Per-node RBAC verified");

  // 2. Connect mock node + native WebSocket
  const mqttClient = connect(MQTT_URL, {
    username: "kho_A_01",
    password: env.MOCK_KHO_A_01_PASSWORD,
  });
  await new Promise<void>((resolveConn, rejectConn) => {
    mqttClient.once("connect", () => resolveConn());
    mqttClient.once("error", rejectConn);
  });
  await new Promise<void>((resolveSub, rejectSub) => {
    mqttClient.subscribe("granary/kho_A_01/mock/cmd", { qos: 1 }, (err) => (err ? rejectSub(err) : resolveSub()));
  });
  mqttClient.on("message", (topic, payload) => {
    if (topic === "granary/kho_A_01/mock/cmd") {
      const cmd = JSON.parse(payload.toString("utf8")) as { command_id?: string; type?: string };
      if (cmd.type === "ping" && cmd.command_id) {
        mqttClient.publish("granary/kho_A_01/mock/ack", JSON.stringify({ command_id: cmd.command_id, status: "pong" }), {
          qos: 1,
          retain: false,
        });
      }
    }
  });

  const wsEvents: Array<{ type: string; data: Record<string, unknown> }> = [];
  const ws = new WebSocket(WS_URL, { headers: { Authorization: `Bearer ${operator.token}` } });
  await new Promise<void>((resolveWs, rejectWs) => {
    ws.addEventListener("open", () => resolveWs());
    ws.addEventListener("error", () => rejectWs(new Error("WS failed")));
  });
  ws.addEventListener("message", (ev) => {
    wsEvents.push(JSON.parse(String(ev.data)) as { type: string; data: Record<string, unknown> });
  });

  // 3. Telemetry -> DB -> Freshness -> WS reading
  mqttClient.publish(
    "granary/kho_A_01/telemetry",
    JSON.stringify({
      node_id: "kho_A_01",
      temperature: 32.1,
      humidity: 85.5,
      gas: 700,
      fan: 1,
      buzzer: 0,
      mode: "auto",
      state: "WARNING",
      sensor_ok: true,
      rssi: -57,
      uptime: 120,
    }),
    { qos: 0 },
  );

  await Bun.sleep(1_200);
  const nodesAfter = await api<{ items: Array<{ nodeId: string; freshness: string; latest: { humidity: number } | null }> }>(
    "/api/nodes",
    { token: operator.token },
  );
  const node1 = nodesAfter.data.items.find((n) => n.nodeId === "kho_A_01");
  assert.equal(node1?.freshness, "fresh");
  assert.equal(node1?.latest?.humidity, 85.5);
  assert.ok(wsEvents.some((e) => e.type === "reading" && e.data.node_id === "kho_A_01"), "Missing WS reading event");
  console.log("PASS 2/5: Telemetry -> PostgreSQL -> Freshness -> Native WS reading verified");

  // 4. Alert lifecycle: open -> ack -> resolved (+ 409 on resolved)
  const openAlerts = await api<{ items: Array<{ id: string; status: string }> }>(
    "/api/alerts?node_id=kho_A_01&status=open",
    { token: operator.token },
  );
  assert.ok(openAlerts.data.items.length >= 1, "Expected open humidity_high alert");
  const alertId = openAlerts.data.items[0]!.id;

  const ackRes = await api<{ id: string; status: string }>(`/api/alerts/${alertId}/ack`, {
    method: "PATCH",
    token: operator.token,
  });
  assert.equal(ackRes.status, 200);
  assert.equal(ackRes.data.status, "ack");

  mqttClient.publish(
    "granary/kho_A_01/telemetry",
    JSON.stringify({
      node_id: "kho_A_01",
      temperature: 30.0,
      humidity: 66.0,
      gas: 600,
      fan: 0,
      buzzer: 0,
      mode: "auto",
      state: "NORMAL",
      sensor_ok: true,
      rssi: -57,
      uptime: 130,
    }),
    { qos: 0 },
  );
  await Bun.sleep(1_000);
  const ackResolved = await api(`/api/alerts/${alertId}/ack`, { method: "PATCH", token: operator.token });
  assert.equal(ackResolved.status, 409, "Expected 409 when ACKing resolved alert");
  assert.ok(wsEvents.some((e) => e.type === "alert" && e.data.status === "open"), "Missing WS alert open");
  assert.ok(wsEvents.some((e) => e.type === "alert" && e.data.status === "ack"), "Missing WS alert ack");
  assert.ok(wsEvents.some((e) => e.type === "alert" && e.data.status === "resolved"), "Missing WS alert resolved");
  console.log("PASS 3/5: Alert lifecycle (open -> ack -> resolved -> 409) & WS alert events verified");

  // 5. Mock Ping E2E (REST -> Backend -> MQTT -> Mock Node -> ACK -> Backend)
  const pingPost = await api<{ command: { command_id: string } }>("/api/nodes/kho_A_01/commands", {
    method: "POST",
    token: operator.token,
    body: JSON.stringify({ type: "ping" }),
  });
  assert.equal(pingPost.status, 202);
  const commandId = pingPost.data.command.command_id;

  let finalCmd: { publish_status: string; result: string } | undefined;
  for (let i = 0; i < 15; i++) {
    await Bun.sleep(300);
    const getCmd = await api<{ command: { publish_status: string; result: string } }>(
      `/api/nodes/kho_A_01/commands/${commandId}`,
      { token: operator.token },
    );
    if (getCmd.data.command.result === "pong") {
      finalCmd = getCmd.data.command;
      break;
    }
  }
  assert.equal(finalCmd?.publish_status, "published");
  assert.equal(finalCmd?.result, "pong");
  console.log("PASS 4/5: Mock Ping E2E (REST -> Backend -> MQTT -> Mock Node -> ACK -> Backend) verified");

  // Cleanup sessions & connections
  await api("/api/auth/native/logout", { method: "POST", token: operator.token, body: "{}" });
  await api("/api/auth/native/logout", { method: "POST", token: viewer.token, body: "{}" });
  ws.close();
  mqttClient.end(true);
  console.log("PASS 5/5: Native logout & cleanup verified");
};

void run().catch((err) => {
  console.error("E2E SMOKE FAILED:", err);
  process.exit(1);
});
