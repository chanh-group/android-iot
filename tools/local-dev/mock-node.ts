import { connect } from "mqtt";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";

type Scenario = "normal" | "humid_high" | "humid_recover" | "sensor_err" | "wave";

const loadBackendEnv = (): Record<string, string> => {
  const envPath = resolve(import.meta.dir, "../../../backend-iot/.env");
  const raw = readFileSync(envPath, "utf8");
  const map: Record<string, string> = {};
  for (const line of raw.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;
    const eq = trimmed.indexOf("=");
    if (eq > 0) {
      map[trimmed.slice(0, eq).trim()] = trimmed.slice(eq + 1).trim();
    }
  }
  return map;
};

const env = loadBackendEnv();
const args = process.argv.slice(2);
const arg = (flag: string, fallback: string) => {
  const idx = args.indexOf(flag);
  return idx >= 0 && args[idx + 1] ? args[idx + 1]! : fallback;
};

const nodeId = arg("--node", "kho_A_01");
const mqttUrl = arg("--url", `mqtt://127.0.0.1:${env.MQTT_PORT ?? "1883"}`);
const password =
  arg("--password", "") ||
  (nodeId === "kho_A_01" ? env.MOCK_KHO_A_01_PASSWORD : env.MOCK_KHO_A_02_PASSWORD) ||
  "";
const dropAck = args.includes("--drop-ack");
let scenario: Scenario = (arg("--scenario", "normal") as Scenario);
const startedAt = Date.now();

if (!password) {
  console.error(`Missing MQTT password for ${nodeId}`);
  process.exit(1);
}

const client = connect(mqttUrl, {
  username: nodeId,
  password,
  clientId: `mock-${nodeId}-${Math.random().toString(16).slice(2, 8)}`,
});

const buildTelemetry = () => {
  const uptime = Math.floor((Date.now() - startedAt) / 1000);
  switch (scenario) {
    case "humid_high":
      return {
        node_id: nodeId,
        temperature: 34.2,
        humidity: 85.4,
        gas: 780,
        fan: 1,
        buzzer: 0,
        mode: "auto",
        state: "WARNING",
        sensor_ok: true,
        rssi: -58,
        uptime,
      };
    case "humid_recover":
      return {
        node_id: nodeId,
        temperature: 30.1,
        humidity: 67.5,
        gas: 620,
        fan: 0,
        buzzer: 0,
        mode: "auto",
        state: "NORMAL",
        sensor_ok: true,
        rssi: -59,
        uptime,
      };
    case "sensor_err":
      return {
        node_id: nodeId,
        temperature: 0,
        humidity: 0,
        gas: 500,
        fan: 0,
        buzzer: 0,
        mode: "auto",
        state: "WARNING",
        sensor_ok: false,
        rssi: -63,
        uptime,
      };
    case "wave": {
      const phase = uptime / 25;
      const temp = Number((31.5 + Math.sin(phase) * 3.0).toFixed(1));
      const hum = Number((75.0 + Math.cos(phase) * 8.0).toFixed(1));
      const gas = Math.round(700 + Math.sin(phase * 0.7) * 180);
      return {
        node_id: nodeId,
        temperature: temp,
        humidity: hum,
        gas,
        fan: hum > 80 ? 1 : 0,
        buzzer: 0,
        mode: "auto",
        state: hum > 80 ? "WARNING" : "NORMAL",
        sensor_ok: true,
        rssi: -59,
        uptime,
      };
    }
    default:
      return {
        node_id: nodeId,
        temperature: 31.4,
        humidity: 72.1,
        gas: 650,
        fan: 0,
        buzzer: 0,
        mode: "auto",
        state: "NORMAL",
        sensor_ok: true,
        rssi: -60,
        uptime,
      };
  }
};

const publishTelemetry = () => {
  const payload = buildTelemetry();
  client.publish(`granary/${nodeId}/telemetry`, JSON.stringify(payload), { qos: 0, retain: false });
  console.log(`[${nodeId}] telemetry (${scenario}): T=${payload.temperature}C H=${payload.humidity}% Gas=${payload.gas}`);
};

client.on("connect", () => {
  console.log(`[${nodeId}] Connected to ${mqttUrl} (dropAck=${dropAck})`);
  client.subscribe(`granary/${nodeId}/mock/cmd`, { qos: 1 }, (err) => {
    if (err) console.error(`[${nodeId}] Subscribe error:`, err.message);
  });
  publishTelemetry();
});

client.on("message", (topic, payload) => {
  if (topic !== `granary/${nodeId}/mock/cmd`) return;
  try {
    const cmd = JSON.parse(payload.toString("utf8")) as { command_id?: string; type?: string };
    console.log(`[${nodeId}] Received command:`, cmd);
    if (cmd.type === "ping" && typeof cmd.command_id === "string") {
      if (dropAck) {
        console.log(`[${nodeId}] --drop-ack enabled, ignoring ping ${cmd.command_id}`);
        return;
      }
      client.publish(
        `granary/${nodeId}/mock/ack`,
        JSON.stringify({ command_id: cmd.command_id, status: "pong" }),
        { qos: 1, retain: false },
      );
      console.log(`[${nodeId}] Sent pong for ${cmd.command_id}`);
    }
  } catch (err) {
    console.error(`[${nodeId}] Invalid command payload:`, err);
  }
});

client.on("error", (err) => {
  console.error(`[${nodeId}] MQTT error:`, err.message);
});

const timer = setInterval(publishTelemetry, 10_000);

process.stdin.setEncoding("utf8");
process.stdin.on("data", (line: string) => {
  const next = line.trim() as Scenario;
  if (["normal", "humid_high", "humid_recover", "sensor_err", "wave"].includes(next)) {
    scenario = next;
    console.log(`[${nodeId}] Scenario switched to ${scenario}`);
    publishTelemetry();
  }
});

const stop = () => {
  clearInterval(timer);
  client.end(true, {}, () => process.exit(0));
};
process.on("SIGINT", stop);
process.on("SIGTERM", stop);
