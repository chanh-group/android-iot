import { connect } from "mqtt";

/**
 * Mock ESP32 node following docs-iot PROTOCOL.md v1.1.0 (iot-new backend):
 * - Topics:
 *   - iot/nodes/<nodeId>/telemetry  (QoS 0, no retain)
 *   - iot/nodes/<nodeId>/alerts     (QoS 0, no retain)
 *   - iot/nodes/<nodeId>/presence   (QoS 0, retain=true + LWT offline)
 *   - iot/nodes/<nodeId>/commands   (subscribe QoS 0)
 *   - iot/nodes/<nodeId>/config     (subscribe QoS 0)
 *   - iot/nodes/<nodeId>/responses  (publish commandAck / configAck)
 *
 * Usage:
 *   bun run mock-node.ts --node node-01 --mqtt mqtt://127.0.0.1:1883 --user node-01 --pass secret --scenario wave
 */

const args = process.argv.slice(2);
const getArg = (name: string, fallback: string): string => {
  const idx = args.indexOf(name);
  return idx >= 0 && args[idx + 1] ? args[idx + 1] : fallback;
};

const nodeId = getArg("--node", "node-01");
const mqttUrl = getArg("--mqtt", process.env.MQTT_URL ?? "mqtt://127.0.0.1:1883");
const username = getArg("--user", process.env.MQTT_USERNAME ?? nodeId);
const password = getArg("--pass", process.env.MQTT_PASSWORD ?? "");
const scenario = getArg("--scenario", "wave"); // normal | wave | temp_high | humidity_high | outdoor_fault
let intervalSec = Math.max(5, Math.min(30, Number(getArg("--interval", "10")) || 10));

const topicTelemetry = `iot/nodes/${nodeId}/telemetry`;
const topicAlerts = `iot/nodes/${nodeId}/alerts`;
const topicPresence = `iot/nodes/${nodeId}/presence`;
const topicCommands = `iot/nodes/${nodeId}/commands`;
const topicConfig = `iot/nodes/${nodeId}/config`;
const topicResponses = `iot/nodes/${nodeId}/responses`;

const bootId = Math.random().toString(16).slice(2, 10);
const startedAt = Date.now();
let seq = 0;
let alertSeq = 0;
let fanMode: "auto" | "manual" = "auto";
let fanOn = false;
let fanStatus = "idle";
let ledOn = false;
let buzzerOn = false;
let tempAlertActive = false;
let humAlertActive = false;
let gasAlertActive = false;
let alarmSilenced = false;

const calcAbsHumidity = (tC: number, rh: number): number => {
  const e = (rh / 100) * 6.112 * Math.exp((17.62 * tC) / (243.12 + tC));
  return Number(((216.7 * e) / (tC + 273.15)).toFixed(2));
};

const uptimeMs = () => Date.now() - startedAt;

const client = connect(mqttUrl, {
  username: username || undefined,
  password: password || undefined,
  keepalive: 15,
  will: {
    topic: topicPresence,
    payload: Buffer.from(
      JSON.stringify({ nodeId, type: "presence", online: false, reason: "lwt", uptimeMs: 0 }),
    ),
    qos: 0,
    retain: true,
  },
});

const publishPresence = () => {
  client.publish(
    topicPresence,
    JSON.stringify({
      nodeId,
      type: "presence",
      online: true,
      intervalSec,
      fanMode,
      ip: "127.0.0.1",
      firmware: "1.1.0-mock",
      uptimeMs: uptimeMs(),
    }),
    { qos: 0, retain: true },
  );
};

const evaluateSample = () => {
  seq += 1;
  const phase = (seq * Math.PI) / 10;
  let temperatureC = 28.5;
  let humidityPct = 66.0;
  let outdoorTemperatureC: number | null = 30.0;
  let outdoorHumidityPct: number | null = 58.0;

  if (scenario === "wave") {
    temperatureC = Number((31.5 + 4.5 * Math.sin(phase)).toFixed(1));
    humidityPct = Number((70.0 + 8.0 * Math.cos(phase)).toFixed(1));
    outdoorTemperatureC = Number((29.0 + 2.0 * Math.sin(phase + 1)).toFixed(1));
    outdoorHumidityPct = Number((56.0 + 5.0 * Math.cos(phase)).toFixed(1));
  } else if (scenario === "temp_high") {
    temperatureC = 36.4;
    humidityPct = 64.0;
  } else if (scenario === "humidity_high") {
    temperatureC = 29.0;
    humidityPct = 79.5;
  } else if (scenario === "outdoor_fault") {
    outdoorTemperatureC = null;
    outdoorHumidityPct = null;
  }

  const indoorAH = calcAbsHumidity(temperatureC, humidityPct);
  const outdoorAH =
    outdoorTemperatureC !== null && outdoorHumidityPct !== null
      ? calcAbsHumidity(outdoorTemperatureC, outdoorHumidityPct)
      : null;

  // Threshold alert transitions (35/34 C, 75/72 %)
  if (!tempAlertActive && temperatureC >= 35.0) {
    tempAlertActive = true;
    alertSeq += 1;
    client.publish(
      topicAlerts,
      JSON.stringify({
        nodeId,
        alertId: `${nodeId}-${bootId}-${alertSeq}`,
        type: "temp_high",
        severity: "warning",
        metric: "temperatureC",
        value: temperatureC,
        threshold: 35.0,
        uptimeMs: uptimeMs(),
      }),
      { qos: 0, retain: false },
    );
  } else if (tempAlertActive && temperatureC <= 34.0) {
    tempAlertActive = false;
  }

  if (!humAlertActive && humidityPct >= 75.0) {
    humAlertActive = true;
    alertSeq += 1;
    client.publish(
      topicAlerts,
      JSON.stringify({
        nodeId,
        alertId: `${nodeId}-${bootId}-${alertSeq}`,
        type: "humidity_high",
        severity: "warning",
        metric: "humidityPct",
        value: humidityPct,
        threshold: 75.0,
        uptimeMs: uptimeMs(),
      }),
      { qos: 0, retain: false },
    );
  } else if (humAlertActive && humidityPct <= 72.0) {
    humAlertActive = false;
  }

  const gasRaw = scenario === "gas_high" ? 2150 : 680;
  const gasWarmup = false;
  if (!gasAlertActive && gasRaw >= 1800) {
    gasAlertActive = true;
    alarmSilenced = false;
    alertSeq += 1;
    client.publish(
      topicAlerts,
      JSON.stringify({
        nodeId,
        alertId: `${nodeId}-${bootId}-${alertSeq}`,
        type: "gas_high",
        severity: "warning",
        metric: "gasRaw",
        value: gasRaw,
        threshold: 1800,
        uptimeMs: uptimeMs(),
      }),
      { qos: 0, retain: false },
    );
  } else if (gasAlertActive && gasRaw <= 1200) {
    gasAlertActive = false;
  }

  const anyAlert = tempAlertActive || humAlertActive || gasAlertActive;
  buzzerOn = anyAlert && !alarmSilenced;
  ledOn = buzzerOn;

  // Auto fan evaluation per PROTOCOL.md section 4.1
  if (fanMode === "auto") {
    if (outdoorTemperatureC === null || outdoorAH === null) {
      fanOn = false;
      fanStatus = "blocked_sensor_fault";
    } else if (humidityPct >= 75.0 || (fanStatus === "on_humidity" && humidityPct > 72.0)) {
      const margin = fanStatus === "on_humidity" ? 0.3 : 1.0;
      if (outdoorAH <= indoorAH - margin) {
        fanOn = true;
        fanStatus = "on_humidity";
      } else {
        fanOn = false;
        fanStatus = "blocked_outdoor_humid";
      }
    } else if (temperatureC >= 35.0 || (fanStatus === "on_temperature" && temperatureC > 34.0)) {
      const margin = fanStatus === "on_temperature" ? 0.3 : 1.0;
      if (outdoorTemperatureC <= temperatureC - margin) {
        fanOn = true;
        fanStatus = "on_temperature";
      } else {
        fanOn = false;
        fanStatus = "blocked_outdoor_warm";
      }
    } else {
      fanOn = false;
      fanStatus = "idle";
    }
  } else {
    fanStatus = fanOn ? "on_manual" : "off_manual";
  }

  const payload: Record<string, unknown> = {
    nodeId,
    seq,
    uptimeMs: uptimeMs(),
    temperatureC,
    humidityPct,
    indoorAbsoluteHumidityGm3: indoorAH,
    fanOn,
    fanMode,
    fanStatus,
    ledOn,
    buzzerOn,
    alertActive: anyAlert,
    gasRaw,
    gasWarmup,
    gasAlertActive,
    intervalSec,
  };
  if (outdoorTemperatureC !== null && outdoorHumidityPct !== null && outdoorAH !== null) {
    payload.outdoorTemperatureC = outdoorTemperatureC;
    payload.outdoorHumidityPct = outdoorHumidityPct;
    payload.outdoorAbsoluteHumidityGm3 = outdoorAH;
  }

  client.publish(topicTelemetry, JSON.stringify(payload), { qos: 0, retain: false });
  console.log(
    `[${nodeId}] telemetry #${seq} (${scenario}): in=${temperatureC}C/${humidityPct}% out=${outdoorTemperatureC ?? "err"}C fan=${fanOn}(${fanStatus}) led=${ledOn} interval=${intervalSec}s`,
  );
};

let timer: ReturnType<typeof setInterval> | null = null;
const resetTimer = () => {
  if (timer) clearInterval(timer);
  timer = setInterval(evaluateSample, intervalSec * 1000);
};

client.on("connect", () => {
  console.log(`[${nodeId}] Connected to ${mqttUrl} (PROTOCOL v1.1.0, scenario=${scenario})`);
  client.subscribe([topicCommands, topicConfig], { qos: 0 }, () => {
    publishPresence();
    evaluateSample();
    resetTimer();
  });
});

client.on("message", (topic, raw) => {
  const text = raw.toString("utf8").trim();
  if (!text) return;
  let data: Record<string, unknown>;
  try {
    data = JSON.parse(text) as Record<string, unknown>;
  } catch {
    return;
  }

  if (topic === topicCommands) {
    const requestId = typeof data.requestId === "string" ? data.requestId : null;
    const cmd = typeof data.cmd === "string" ? data.cmd : "";
    let ok = true;
    let error: string | undefined;

    if (cmd === "setFanMode") {
      if (data.mode === "auto") {
        fanMode = "auto";
      } else if (data.mode === "manual" && typeof data.on === "boolean") {
        fanMode = "manual";
        fanOn = data.on;
        fanStatus = fanOn ? "on_manual" : "off_manual";
      } else {
        ok = false;
        error = "invalid_mode";
      }
    } else if (cmd === "setFan" && typeof data.on === "boolean") {
      fanMode = "manual";
      fanOn = data.on;
      fanStatus = fanOn ? "on_manual" : "off_manual";
    } else if (cmd === "setLed" && typeof data.on === "boolean") {
      alarmSilenced = !data.on;
      ledOn = data.on;
      buzzerOn = data.on;
    } else if (cmd === "setAlertThresholds") {
      ok = true;
    } else if (cmd === "ping") {
      ok = true;
    } else {
      ok = false;
      error = "unsupported_command";
    }

    const ack: Record<string, unknown> = {
      nodeId,
      type: "commandAck",
      requestId,
      cmd,
      ok,
      uptimeMs: uptimeMs(),
    };
    if (ok) {
      ack.state = { fanOn, fanMode, fanStatus, ledOn, buzzerOn, intervalSec };
      publishPresence();
    } else {
      ack.error = error;
    }
    client.publish(topicResponses, JSON.stringify(ack), { qos: 0, retain: false });
    console.log(`[${nodeId}] commandAck cmd=${cmd} ok=${ok}`);
  } else if (topic === topicConfig) {
    const requestId = typeof data.requestId === "string" ? data.requestId : null;
    const nextInterval = data.intervalSec;
    if (typeof nextInterval === "number" && Number.isInteger(nextInterval) && nextInterval >= 5 && nextInterval <= 30) {
      intervalSec = nextInterval;
      resetTimer();
      publishPresence();
      client.publish(
        topicResponses,
        JSON.stringify({ nodeId, type: "configAck", requestId, ok: true, intervalSec, uptimeMs: uptimeMs() }),
        { qos: 0, retain: false },
      );
      console.log(`[${nodeId}] configAck ok=true intervalSec=${intervalSec}`);
    } else {
      client.publish(
        topicResponses,
        JSON.stringify({
          nodeId,
          type: "configAck",
          requestId,
          ok: false,
          error: "interval_out_of_range",
          intervalSec,
          uptimeMs: uptimeMs(),
        }),
        { qos: 0, retain: false },
      );
    }
  }
});

client.on("error", (err) => console.error(`[${nodeId}] MQTT error:`, err.message));
