import { connect } from "mqtt";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";

type Scenario =
  | "normal"
  | "humid_high"
  | "humid_recover"
  | "sensor_err"
  | "wave"
  | "warmup"
  | "gas_alarm"
  | "temp_alarm";

interface ThresholdConfig {
  version: number;
  hum_on: number;
  hum_off: number;
  temp_alarm: number;
  gas_alarm: number;
}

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
let scenario: Scenario = arg("--scenario", "normal") as Scenario;
const startedAt = Date.now();

let config: ThresholdConfig = {
  version: 0,
  hum_on: 80.0,
  hum_off: 70.0,
  temp_alarm: 45.0,
  gas_alarm: 1500,
};

let currentMode: "auto" | "manual" = "auto";
let manualFan: 0 | 1 = 0;
let manualBuzzer: 0 | 1 = 0;
let lastFan: 0 | 1 = 0;
let lastGasHigh = false;
let lastTempHigh = false;

if (!password) {
  console.error(`Missing MQTT password for ${nodeId}`);
  process.exit(1);
}

const client = connect(mqttUrl, {
  username: nodeId,
  password,
  clientId: `mock-${nodeId}-${Math.random().toString(16).slice(2, 8)}`,
  will: {
    topic: `granary/${nodeId}/status`,
    payload: Buffer.from("offline"),
    qos: 1,
    retain: true,
  },
});

const readSensors = (uptime: number) => {
  switch (scenario) {
    case "humid_high":
      return { temperature: 34.2, humidity: 85.4, gas: 780, sensor_ok: true, mq2_ready: true };
    case "humid_recover":
      return { temperature: 30.1, humidity: 67.5, gas: 620, sensor_ok: true, mq2_ready: true };
    case "sensor_err":
      return { temperature: 0, humidity: 0, gas: 500, sensor_ok: false, mq2_ready: true };
    case "warmup":
      return { temperature: 30.5, humidity: 71.0, gas: 1650, sensor_ok: true, mq2_ready: false };
    case "gas_alarm":
      return { temperature: 33.0, humidity: 74.0, gas: 1850, sensor_ok: true, mq2_ready: true };
    case "temp_alarm":
      return { temperature: 48.2, humidity: 65.0, gas: 650, sensor_ok: true, mq2_ready: true };
    case "wave": {
      const phase = uptime / 25;
      return {
        temperature: Number((31.5 + Math.sin(phase) * 3.0).toFixed(1)),
        humidity: Number((75.0 + Math.cos(phase) * 8.0).toFixed(1)),
        gas: Math.round(700 + Math.sin(phase * 0.7) * 180),
        sensor_ok: true,
        mq2_ready: true,
      };
    }
    default:
      return { temperature: 31.4, humidity: 72.1, gas: 650, sensor_ok: true, mq2_ready: true };
  }
};

const buildTelemetry = () => {
  const uptime = Math.floor((Date.now() - startedAt) / 1000);
  const s = readSensors(uptime);
  const gas_high = s.mq2_ready && s.gas > config.gas_alarm;
  const temperature_high = s.sensor_ok && s.temperature > config.temp_alarm;
  lastGasHigh = gas_high;
  lastTempHigh = temperature_high;

  let fan: 0 | 1;
  let buzzer: 0 | 1;

  if (currentMode === "manual") {
    fan = gas_high ? 0 : manualFan;
    buzzer = gas_high || temperature_high ? 1 : manualBuzzer;
  } else {
    if (gas_high || !s.sensor_ok) {
      fan = 0;
    } else if (s.humidity > config.hum_on) {
      fan = 1;
    } else if (s.humidity < config.hum_off) {
      fan = 0;
    } else {
      fan = lastFan;
    }
    buzzer = gas_high || temperature_high ? 1 : 0;
  }
  lastFan = fan;

  const state =
    gas_high || temperature_high
      ? "ALARM"
      : !s.sensor_ok
        ? "SENSOR_ERROR"
        : s.humidity > config.hum_on
          ? "WARNING"
          : !s.mq2_ready
            ? "WARMUP"
            : "NORMAL";

  return {
    node_id: nodeId,
    temperature: s.temperature,
    humidity: s.humidity,
    gas: s.gas,
    fan,
    buzzer,
    mode: currentMode,
    state,
    sensor_ok: s.sensor_ok,
    rssi: -59,
    uptime,
    mq2_ready: s.mq2_ready,
    gas_high,
    temperature_high,
  };
};

const publishTelemetry = () => {
  const payload = buildTelemetry();
  client.publish(`granary/${nodeId}/telemetry`, JSON.stringify(payload), { qos: 0, retain: false });
  console.log(
    `[${nodeId}] telemetry (${scenario}): T=${payload.temperature}C H=${payload.humidity}% Gas=${payload.gas} mode=${payload.mode} fan=${payload.fan} buzz=${payload.buzzer} state=${payload.state}`,
  );
};

const publishEvent = (payload: Record<string, unknown>) => {
  client.publish(`granary/${nodeId}/event`, JSON.stringify(payload), { qos: 1, retain: false });
};

client.on("connect", () => {
  console.log(`[${nodeId}] Connected to ${mqttUrl} (dropAck=${dropAck})`);
  client.publish(`granary/${nodeId}/status`, "online", { qos: 1, retain: true });
  client.subscribe(
    [`granary/${nodeId}/mock/cmd`, `granary/${nodeId}/cmd`, `granary/${nodeId}/config`],
    { qos: 1 },
    (err) => {
      if (err) console.error(`[${nodeId}] Subscribe error:`, err.message);
    },
  );
  publishTelemetry();
});

client.on("message", (topic, payload) => {
  const raw = payload.toString("utf8");
  if (topic === `granary/${nodeId}/mock/cmd`) {
    try {
      const cmd = JSON.parse(raw) as { command_id?: string; type?: string };
      if (cmd.type === "ping" && typeof cmd.command_id === "string" && !dropAck) {
        client.publish(
          `granary/${nodeId}/mock/ack`,
          JSON.stringify({ command_id: cmd.command_id, status: "pong" }),
          { qos: 1, retain: false },
        );
        console.log(`[${nodeId}] Sent pong for ${cmd.command_id}`);
      }
    } catch (err) {
      console.error(`[${nodeId}] Invalid mock cmd:`, err);
    }
    return;
  }

  if (topic === `granary/${nodeId}/cmd`) {
    if (dropAck) return;
    try {
      const cmd = JSON.parse(raw) as {
        command_id?: string;
        mode?: string;
        fan?: number;
        buzzer?: number;
      };
      if (typeof cmd.command_id !== "string") return;
      if (cmd.mode !== "auto" && cmd.mode !== "manual") {
        publishEvent({
          type: "cmd_ack",
          command_id: cmd.command_id,
          status: "rejected",
          reason: "invalid_payload",
          mode: currentMode,
          fan: lastFan,
          buzzer: lastGasHigh || lastTempHigh ? 1 : manualBuzzer,
        });
        return;
      }

      if (cmd.mode === "auto") {
        currentMode = "auto";
        const snap = buildTelemetry();
        publishEvent({
          type: "cmd_ack",
          command_id: cmd.command_id,
          status: "applied",
          reason: null,
          mode: snap.mode,
          fan: snap.fan,
          buzzer: snap.buzzer,
        });
        publishTelemetry();
        return;
      }

      // Manual mode with safety interlocks
      if (cmd.fan === 1 && lastGasHigh) {
        publishEvent({
          type: "cmd_ack",
          command_id: cmd.command_id,
          status: "rejected",
          reason: "gas_alarm_interlock",
          mode: currentMode,
          fan: 0,
          buzzer: 1,
        });
        return;
      }
      if (cmd.buzzer === 0 && (lastGasHigh || lastTempHigh)) {
        publishEvent({
          type: "cmd_ack",
          command_id: cmd.command_id,
          status: "rejected",
          reason: lastGasHigh ? "gas_alarm_interlock" : "temp_alarm_interlock",
          mode: currentMode,
          fan: lastFan,
          buzzer: 1,
        });
        return;
      }

      currentMode = "manual";
      if (cmd.fan === 0 || cmd.fan === 1) manualFan = cmd.fan;
      if (cmd.buzzer === 0 || cmd.buzzer === 1) manualBuzzer = cmd.buzzer;
      const snap = buildTelemetry();
      publishEvent({
        type: "cmd_ack",
        command_id: cmd.command_id,
        status: "applied",
        reason: null,
        mode: snap.mode,
        fan: snap.fan,
        buzzer: snap.buzzer,
      });
      publishTelemetry();
    } catch (err) {
      console.error(`[${nodeId}] Invalid actuator cmd:`, err);
    }
    return;
  }

  if (topic === `granary/${nodeId}/config`) {
    try {
      const cfg = JSON.parse(raw) as Partial<ThresholdConfig>;
      const valid =
        typeof cfg.version === "number" &&
        Number.isInteger(cfg.version) &&
        cfg.version >= 1 &&
        typeof cfg.hum_on === "number" &&
        cfg.hum_on >= 10 &&
        cfg.hum_on <= 100 &&
        typeof cfg.hum_off === "number" &&
        cfg.hum_off >= 0 &&
        cfg.hum_off <= 95 &&
        cfg.hum_off < cfg.hum_on &&
        typeof cfg.temp_alarm === "number" &&
        cfg.temp_alarm >= 20 &&
        cfg.temp_alarm <= 80 &&
        typeof cfg.gas_alarm === "number" &&
        Number.isInteger(cfg.gas_alarm) &&
        cfg.gas_alarm >= 300 &&
        cfg.gas_alarm <= 4000;
      if (!valid || (cfg.version as number) < config.version) {
        console.warn(`[${nodeId}] Ignored invalid or stale config:`, raw);
        return;
      }
      config = cfg as ThresholdConfig;
      console.log(`[${nodeId}] Applied config v${config.version}:`, config);
      if (!dropAck) {
        publishEvent({ type: "config_applied", version: config.version, status: "applied" });
      }
    } catch (err) {
      console.error(`[${nodeId}] Invalid config payload:`, err);
    }
  }
});

client.on("error", (err) => {
  console.error(`[${nodeId}] MQTT error:`, err.message);
});

const timer = setInterval(publishTelemetry, 10_000);

process.stdin.setEncoding("utf8");
process.stdin.on("data", (line: string) => {
  const next = line.trim() as Scenario;
  if (
    ["normal", "humid_high", "humid_recover", "sensor_err", "wave", "warmup", "gas_alarm", "temp_alarm"].includes(
      next,
    )
  ) {
    scenario = next;
    console.log(`[${nodeId}] Scenario switched to ${scenario}`);
    publishTelemetry();
  }
});

const stop = () => {
  clearInterval(timer);
  client.publish(`granary/${nodeId}/status`, "offline", { qos: 1, retain: true }, () => {
    client.end(true, {}, () => process.exit(0));
  });
};
process.on("SIGINT", stop);
process.on("SIGTERM", stop);
