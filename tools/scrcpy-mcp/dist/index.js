#!/usr/bin/env node

// src/index.ts
import { createRequire as createRequire2 } from "module";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";

// src/tools/session.ts
import { z } from "zod";

// src/utils/adb.ts
import { execFile } from "child_process";
import { promisify } from "util";

// src/utils/constants.ts
var ADB_PATH = process.env.ADB_PATH || "adb";
var DEFAULT_TIMEOUT = 3e4;
var SCRCPY_SERVER_PORT = 27183;
var SCRCPY_SERVER_PATH_LOCAL = "/data/local/tmp/scrcpy-server.jar";
var SCRCPY_LAUNCHER_PATH_LOCAL = "/data/local/tmp/scrcpy-mcp-launcher.jar";
var SCRCPY_LAUNCHER_CLASS = "ScrcpyMcpLauncher";
var SCRCPY_LAUNCHER_ARGS_ENV = "SCRCPY_MCP_ARGS";
var SCRCPY_SERVER_VERSION = process.env.SCRCPY_SERVER_VERSION || "3.3.4";
var CONTROL_MSG_TYPE_INJECT_KEYCODE = 0;
var CONTROL_MSG_TYPE_INJECT_TEXT = 1;
var CONTROL_MSG_TYPE_INJECT_TOUCH_EVENT = 2;
var CONTROL_MSG_TYPE_INJECT_SCROLL_EVENT = 3;
var CONTROL_MSG_TYPE_EXPAND_NOTIFICATION_PANEL = 5;
var CONTROL_MSG_TYPE_EXPAND_SETTINGS_PANEL = 6;
var CONTROL_MSG_TYPE_COLLAPSE_PANELS = 7;
var CONTROL_MSG_TYPE_GET_CLIPBOARD = 8;
var CONTROL_MSG_TYPE_SET_CLIPBOARD = 9;
var CONTROL_MSG_TYPE_SET_DISPLAY_POWER = 10;
var CONTROL_MSG_TYPE_ROTATE_DEVICE = 11;
var CONTROL_MSG_TYPE_START_APP = 16;
var DEVICE_MSG_TYPE_CLIPBOARD = 0;
var DEVICE_MSG_TYPE_ACK_CLIPBOARD = 1;
var DEVICE_MSG_ACK_CLIPBOARD_SIZE = 9;
var ACTION_DOWN = 0;
var ACTION_UP = 1;
var ACTION_MOVE = 2;
var DISPLAY_POWER_MODE_OFF = 0;
var DISPLAY_POWER_MODE_ON = 1;
var TEXT_MAX_LENGTH = 300;
var JPEG_SOI = 65496;
var JPEG_EOI = 65497;
var MAX_JPEG_BUFFER_SIZE = 10 * 1024 * 1024;
var MAX_CLIPBOARD_BYTES = 1024 * 1024;
var SCRCPY_CLIPBOARD_TEXT_MAX_BYTES = (1 << 18) - 5;
var CLIPBOARD_COPY_KEY_NONE = 0;
var DEVICE_META_SIZE = 76;
var DEVICE_NAME_OFFSET = 0;
var VIDEO_WIDTH_OFFSET = 68;
var VIDEO_HEIGHT_OFFSET = 72;
var V4_DEVICE_META_SIZE = 80;
var V4_VIDEO_WIDTH_OFFSET = 72;
var V4_VIDEO_HEIGHT_OFFSET = 76;
var AUDIO_HEADER_SIZE = 4;
var AUDIO_CODEC_ID_RAW = 7496055;
var AUDIO_CODEC_ID_OPUS = 1869641075;
var AUDIO_CODEC_ID_AAC = 6381923;
var AUDIO_CODEC_ID_FLAC = 1718378851;
var AUDIO_STREAM_DISABLED = 0;
var AUDIO_STREAM_CONFIG_ERROR = 1;
var AUDIO_SAMPLE_RATE = 48e3;
var AUDIO_CHANNELS = 2;
var AUDIO_CHANNEL_LAYOUT = "stereo";
var AUDIO_SAMPLE_FORMAT = "s16le";
var AUDIO_BYTES_PER_SAMPLE = 2;
var AUDIO_HEADER_TIMEOUT_MS = 5e3;

// src/utils/adb.ts
var execFileAsync = promisify(execFile);
async function execAdb(args, timeout = DEFAULT_TIMEOUT) {
  try {
    const { stdout, stderr } = await execFileAsync(ADB_PATH, args, {
      timeout,
      maxBuffer: 50 * 1024 * 1024
    });
    return { stdout: stdout.toString(), stderr: stderr.toString() };
  } catch (error) {
    const err = error;
    throw new Error(
      `ADB command failed: ${ADB_PATH} ${args.join(" ")}
${err.stderr || err.message || String(error)}`,
      { cause: error }
    );
  }
}
async function waitForAdbdRestart(serial, dropTimeoutMs = 5e3, returnTimeoutMs = 2e4) {
  const dropDeadline = Date.now() + dropTimeoutMs;
  while (Date.now() < dropDeadline) {
    try {
      await execAdb(["-s", serial, "get-state"], 2e3);
    } catch {
      break;
    }
    await new Promise((resolve2) => setTimeout(resolve2, 200));
  }
  await execAdb(["-s", serial, "wait-for-device"], returnTimeoutMs);
}
async function execAdbRaw(args, timeout = DEFAULT_TIMEOUT) {
  return new Promise((resolve2, reject) => {
    const chunks = [];
    const proc = execFile(ADB_PATH, args, {
      timeout,
      maxBuffer: 50 * 1024 * 1024,
      encoding: "buffer"
    });
    proc.stdout?.on("data", (chunk) => {
      chunks.push(chunk);
    });
    proc.on("close", (code) => {
      if (code === 0) {
        resolve2(Buffer.concat(chunks));
      } else {
        reject(new Error(`ADB command exited with code ${code}`));
      }
    });
    proc.on("error", (err) => {
      reject(err);
    });
  });
}
async function execAdbShell(serial, command, timeout) {
  const { stdout } = await execAdb(["-s", serial, "shell", command], timeout);
  return stdout.trim();
}
function parseDeviceList(stdout) {
  const lines = stdout.replace(/\r/g, "").trim().split("\n").slice(1);
  const devices = [];
  for (const line of lines) {
    if (!line.trim()) continue;
    const match = line.match(
      /^(\S+)\s+(no permissions|\S+)(?:\s+(.*))?$/
    );
    if (match) {
      const serial = match[1];
      const state = match[2];
      const info = match[3] || "";
      const modelMatch = info.match(/model:(\S+)/);
      const productMatch = info.match(/product:(\S+)/);
      const transportIdMatch = info.match(/transport_id:(\d+)/);
      devices.push({
        serial,
        state,
        model: modelMatch?.[1],
        product: productMatch?.[1],
        transportId: transportIdMatch?.[1]
      });
    }
  }
  return devices;
}
async function getDevices() {
  const { stdout } = await execAdb(["devices", "-l"]);
  return parseDeviceList(stdout);
}
async function resolveSerial(serial) {
  if (serial) {
    return serial;
  }
  const envSerial = process.env.ANDROID_SERIAL;
  if (envSerial) {
    return envSerial;
  }
  const devices = await getDevices();
  if (devices.length === 0) {
    throw new Error("No Android devices connected");
  }
  const authorizedDevices = devices.filter((d) => d.state === "device");
  if (authorizedDevices.length === 0) {
    const unauthorized = devices.find((d) => d.state === "unauthorized");
    if (unauthorized) {
      throw new Error(
        `Device ${unauthorized.serial} is unauthorized. Please authorize USB debugging on the device.`
      );
    }
    throw new Error("No authorized Android devices connected");
  }
  if (authorizedDevices.length > 1) {
    const serials = authorizedDevices.map((d) => d.serial).join(", ");
    throw new Error(
      `Multiple devices connected. Specify serial parameter. Available: [${serials}]`
    );
  }
  return authorizedDevices[0].serial;
}
async function getScreenSize(serial) {
  const output = await execAdbShell(serial, "wm size");
  const match = output.match(/Physical size:\s*(\d+)x(\d+)/);
  if (match) {
    return {
      width: parseInt(match[1], 10),
      height: parseInt(match[2], 10)
    };
  }
  const overrideMatch = output.match(/Override size:\s*(\d+)x(\d+)/);
  if (overrideMatch) {
    return {
      width: parseInt(overrideMatch[1], 10),
      height: parseInt(overrideMatch[2], 10)
    };
  }
  throw new Error(`Could not parse screen size from output: ${output}`);
}
async function getDeviceProperty(serial, property) {
  return execAdbShell(serial, `getprop ${property}`);
}

// src/utils/scrcpy.ts
import { spawn as spawn2, execFileSync as execFileSync3 } from "child_process";
import * as net from "net";
import * as path3 from "path";
import { StringDecoder } from "string_decoder";
import * as fs4 from "fs";

// src/utils/ffmpeg.ts
import { execFileSync } from "child_process";
import { createRequire } from "module";
import * as fs from "fs";
function isExistingFile(p) {
  try {
    return fs.statSync(p).isFile();
  } catch {
    return false;
  }
}
function findFfmpeg() {
  if (process.env.FFMPEG_PATH && fs.existsSync(process.env.FFMPEG_PATH)) {
    return process.env.FFMPEG_PATH;
  }
  try {
    const ffmpegStatic = createRequire(import.meta.url)("ffmpeg-static");
    if (ffmpegStatic && fs.existsSync(ffmpegStatic)) {
      try {
        fs.accessSync(ffmpegStatic, fs.constants.X_OK);
        return ffmpegStatic;
      } catch {
      }
    }
  } catch {
  }
  return "ffmpeg";
}
function findFfplay() {
  return process.env.FFPLAY_PATH || "ffplay";
}
function findOnPath(name) {
  const command = process.platform === "win32" ? "where" : "which";
  try {
    const output = execFileSync(command, [name], {
      encoding: "utf8",
      timeout: 5e3
    });
    const lines = output.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
    for (const line of lines) {
      if (isExistingFile(line)) {
        return line;
      }
    }
  } catch {
  }
  return null;
}
function resolveBinary(resolved) {
  if (resolved.includes("/") || resolved.includes("\\")) {
    return isExistingFile(resolved) ? resolved : null;
  }
  return findOnPath(resolved);
}
function probeBinary(name) {
  if (name === "ffmpeg") {
    return resolveBinary(findFfmpeg());
  }
  if (name === "ffplay") {
    return resolveBinary(findFfplay());
  }
  return findOnPath(name);
}

// src/utils/launcher.ts
import * as fs2 from "fs";
import * as os from "os";
import * as path from "path";

// src/utils/launcher-jar.ts
var LAUNCHER_JAR_BASE64 = [
  "UEsDBBQACAgIAAAAIQAAAAAAAAAAAAAAAAALAAkAY2xhc3Nlcy5kZXhVVAUAAQAAAABtll1oHFUUx8+dnZ39yCbZbNq0XVM7",
  "2VZb2+xHvpqkaaU1tqW4saGppdqWdnb2bnaa3dnpzmRNKP1QEMFHERFabB/UIgoq+FBFRNEXpaIIhT6IIAg+FERQxCfxP3du",
  "mtRm4bfnzLnn3nPuuXfu3DJfiBeGRmjrp87J6jb++e70R+m7t//a9N6V6pW7L9za8kWMyCGihWPDKZK/P6JEoxTYu0GREXVA",
  "vgEZgtyrEK2FPA7J/A4wXteIdMhvVaIfwW1wB/wEfgF/g1SYKAPGQRGcAa+AN8En4DvwK+jGWHmwFxwHp8AZUAZVMAcugdfA",
  "u+BL8CfYHkE/MAqeAaeABWzggQvgZfAquAZugA/ATfAN+B78DH4Dv4N/wL8gjHp0RIO5Ij1CKIKZYCKUj+KgDSRAOwW16gRJ",
  "0EVBrdaDDSANHgpKJsa6irqocsy3oChyXFlWob+vLutXpR6TuiJj+z9Vxv9YDWJ2SHuP1D+DfZ3Ur67Qv1aD/DpXxE1JH4ao",
  "a4QtSnkxV5W2UGAnKTcL2UY54ReXYyQoI3KKU0HO9VEhI7RNzDfoH4Vfv5DtNCCkQkNChmhEzDMYL4aeupAKDYo8YvSIzOcx",
  "KbeLNdBoq6gDox0UrFmXrC/J/XwHoW+CW2JNmfA5L9fBSUZFVfwa+LW9pAbrlaYsnUt2iQglxsjW41jfBPWxVGq0D3NlITqA",
  "Lg5eArQmVfx3iH3CMJZCL2Ecyx9HS2GcFPJJaKnkmJaAb5v/xOxkDL5xNsb8CAqllY2IEqY++Ps76ZzIU3prabZJ5NAjdN9H",
  "Q3uCpZUcbQ4lqVdN4X2bUkNhuxChvlCCbUYdpjQKpzS7sIYMZNeu2cluMdpWrV3zY55LJsRzRolROvQwOXo7qm3rHVSC1U52",
  "ilY/K0Nm5c9xu6groz1i3VRSWKTIEgc2oHGUOr56ijaiFq+/vfD4nhusu+cdZaHK1nfKtYnKOmvIjsl1Ct6BZHC2SD9UbLdl",
  "W97jxA4RK5JSLFKoiL/u4ozZNJ3FKdMpGvO2WeXNCUoXy0atZc3lDdtueIZnNez80Wqz8bw7QR3Fs0bLyFuN/AGrxido7b3n",
  "6aZlezNekxv1CeoKzDXDns1P1gwXPVMrTIdLZ7npTdC2FbYjvFKD0Wrxww5viqj7F0zu+Mr9vRHEsmcnaMMDtifmrVrZn8J9",
  "7ouux+v3UhU2MR2j5M8gu8LcDHLIH7JbDVOkcNRoznJvRSLpVdynuFdtlCeoc2byyOT0s6enJqdP7ztycIZ6Hqhuzu9NoaP7",
  "DhI7RsqxQ6BI7DlKnXiwZN0nVqnZfcalUvSccEWkbN10sjUZ65ROhdXt/8tTt1wdK6273KOR1XuYYi/oFcsu616V64ETejRb",
  "vLlLp9BJdwdphuNwu0y9ZqOem+X2Yr1Rwi7JBc65GeFMWpnXuMcpHsgZXqtQiDebpPIFy6NIpdF82qhziqLwk8a8yykGLagx",
  "tUGdbjawQ7xF0vDA7RZpFtZrjlPEcvfXHTR0+hXKmX4Vc47hVUmtG5ZN7b4+wx0D26vRpIjjb9maTWHXqSFy1GsE9SQVok7h",
  "llGbx6hCHK7QNXbx4pNj5zMlw5zDNDO7MmW+kOnPYLaOVRPbJVtvlDkampia4XI0Vg03ixKac+583c3sqhg1l/dn6padNRwr",
  "s2twoD/jVo3sADrtLFV2jg0OmSWzwodLRmmswM3C+HChNGxWhsrjhRGTDwyMGRWMijq6CIdO47mB3GAhW+atzAVSFDbcy9a3",
  "+acmDt0XL6vXNRa/qbHY5Qhb1yvOgg+XPpDybCB5ZvwQDc76lXZfLt1lFFq+z4Ro+U6j0vK9xv9OLd1tNFq+3zA98PHvOCGp",
  "+98Mlgz8xLdYD2L5dyBVp+Vcpe5/c8JS9789OKaF7uetSbv/bSJp9+9h/wFQSwcIjVTdTJoFAADACQAAUEsBAhQAFAAICAgA",
  "AAAhAI1U3UyaBQAAwAkAAAsACQAAAAAAAAAAAAAAAAAAAGNsYXNzZXMuZGV4VVQFAAEAAAAAUEsFBgAAAAABAAEAQgAAANwF",
  "AAAAAA=="
].join("");

// src/utils/launcher.ts
function launcherEnabled(env = process.env) {
  return env.SCRCPY_MCP_LAUNCHER !== "0";
}
async function withLauncherJar(use) {
  const dir = fs2.mkdtempSync(path.join(os.tmpdir(), "scrcpy-mcp-launcher-"));
  try {
    const jarPath = path.join(dir, "scrcpy-mcp-launcher.jar");
    fs2.writeFileSync(jarPath, Buffer.from(LAUNCHER_JAR_BASE64, "base64"), { mode: 384, flag: "wx" });
    return await use(jarPath);
  } finally {
    fs2.rmSync(dir, { recursive: true, force: true });
  }
}
async function pushLauncher(serial) {
  try {
    await withLauncherJar(
      (jarPath) => execAdb(["-s", serial, "push", jarPath, SCRCPY_LAUNCHER_PATH_LOCAL], 3e4)
    );
    return true;
  } catch (err) {
    console.error(
      `[scrcpy] Could not push the launcher to ${serial}, starting the server directly:`,
      err.message
    );
    return false;
  }
}

// src/utils/h264.ts
var EMPTY = Buffer.alloc(0);
var START_CODE = Buffer.from([0, 0, 1]);
var NAL_TYPE_MASK = 31;
var NAL_TYPE_SPS = 7;
var MAX_SPS_BYTES = 512;
var HIGH_PROFILES = /* @__PURE__ */ new Set([100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135]);
function stripEmulationPrevention(data) {
  const out = Buffer.alloc(data.length);
  let length = 0;
  let zeros = 0;
  for (const byte of data) {
    if (zeros >= 2 && byte === 3) {
      zeros = 0;
      continue;
    }
    zeros = byte === 0 ? zeros + 1 : 0;
    out[length++] = byte;
  }
  return out.subarray(0, length);
}
function createBitReader(data) {
  let position = 0;
  const bit = () => {
    if (position >= data.length * 8) throw new RangeError("SPS truncated");
    const value = data[position >> 3] >> 7 - (position & 7) & 1;
    position++;
    return value;
  };
  const bits = (count) => {
    let value = 0;
    for (let i = 0; i < count; i++) value = value * 2 + bit();
    return value;
  };
  const ue = () => {
    let leadingZeros = 0;
    while (bit() === 0) {
      if (++leadingZeros > 31) throw new RangeError("Invalid exp-golomb code");
    }
    return 2 ** leadingZeros - 1 + bits(leadingZeros);
  };
  const se = () => {
    const code = ue();
    return code % 2 === 0 ? -(code / 2) : (code + 1) / 2;
  };
  return { bit, bits, ue, se };
}
function skipScalingList(reader, size) {
  let lastScale = 8;
  let nextScale = 8;
  for (let i = 0; i < size; i++) {
    if (nextScale !== 0) nextScale = (lastScale + reader.se() + 256) % 256;
    if (nextScale !== 0) lastScale = nextScale;
  }
}
function parseSpsSize(nal) {
  if (nal.length < 4) return null;
  if ((nal[0] & 128) !== 0 || (nal[0] & NAL_TYPE_MASK) !== NAL_TYPE_SPS) return null;
  try {
    const reader = createBitReader(stripEmulationPrevention(nal.subarray(1)));
    const profileIdc = reader.bits(8);
    reader.bits(16);
    reader.ue();
    let chromaArrayType = 1;
    if (HIGH_PROFILES.has(profileIdc)) {
      const chromaFormatIdc = reader.ue();
      const separateColourPlane = chromaFormatIdc === 3 && reader.bit() === 1;
      chromaArrayType = separateColourPlane ? 0 : chromaFormatIdc;
      reader.ue();
      reader.ue();
      reader.bit();
      if (reader.bit() === 1) {
        const listCount = chromaFormatIdc === 3 ? 12 : 8;
        for (let i = 0; i < listCount; i++) {
          if (reader.bit() === 1) skipScalingList(reader, i < 6 ? 16 : 64);
        }
      }
    }
    reader.ue();
    const picOrderCntType = reader.ue();
    if (picOrderCntType === 0) {
      reader.ue();
    } else if (picOrderCntType === 1) {
      reader.bit();
      reader.se();
      reader.se();
      const cycleLength = reader.ue();
      if (cycleLength > 255) return null;
      for (let i = 0; i < cycleLength; i++) reader.se();
    }
    reader.ue();
    reader.bit();
    const widthInMbs = reader.ue() + 1;
    const heightInMapUnits = reader.ue() + 1;
    const frameMbsOnly = reader.bit();
    if (frameMbsOnly === 0) reader.bit();
    reader.bit();
    let cropLeft = 0;
    let cropRight = 0;
    let cropTop = 0;
    let cropBottom = 0;
    if (reader.bit() === 1) {
      cropLeft = reader.ue();
      cropRight = reader.ue();
      cropTop = reader.ue();
      cropBottom = reader.ue();
    }
    const fieldFactor = 2 - frameMbsOnly;
    const cropUnitX = chromaArrayType === 1 || chromaArrayType === 2 ? 2 : 1;
    const cropUnitY = (chromaArrayType === 1 ? 2 : 1) * fieldFactor;
    const width = widthInMbs * 16 - cropUnitX * (cropLeft + cropRight);
    const height = heightInMapUnits * 16 * fieldFactor - cropUnitY * (cropTop + cropBottom);
    if (width <= 0 || height <= 0 || width > 65535 || height > 65535) return null;
    return { width, height };
  } catch {
    return null;
  }
}
function trailingZeros(data) {
  let count = 0;
  while (count < 3 && count < data.length && data[data.length - 1 - count] === 0) count++;
  return count;
}
function createSpsScanner(onSps) {
  let pending = EMPTY;
  return (chunk) => {
    const data = pending.length > 0 ? Buffer.concat([pending, chunk]) : chunk;
    let keepFrom = data.length - trailingZeros(data);
    let position = 0;
    while (position < data.length) {
      const startCode = data.indexOf(START_CODE, position);
      if (startCode === -1) break;
      const from = startCode > 0 && data[startCode - 1] === 0 ? startCode - 1 : startCode;
      const header = startCode + START_CODE.length;
      if (header >= data.length) {
        keepFrom = from;
        break;
      }
      position = header;
      if ((data[header] & NAL_TYPE_MASK) !== NAL_TYPE_SPS) continue;
      const next = data.indexOf(START_CODE, header);
      if (next === -1 && data.length - header < MAX_SPS_BYTES) {
        keepFrom = from;
        break;
      }
      const end = next === -1 ? header + MAX_SPS_BYTES : next;
      const size = parseSpsSize(data.subarray(header, end));
      if (size) onSps(size, Buffer.from(data.subarray(from)));
    }
    pending = keepFrom < data.length ? Buffer.from(data.subarray(keepFrom)) : EMPTY;
  };
}

// src/utils/audio.ts
import { spawn, execFileSync as execFileSync2 } from "child_process";
import * as fs3 from "fs";
import * as os2 from "os";
import * as path2 from "path";
var hubs = /* @__PURE__ */ new Map();
var hubStopListeners = /* @__PURE__ */ new Set();
function onAudioHubStopped(listener) {
  hubStopListeners.add(listener);
  return () => {
    hubStopListeners.delete(listener);
  };
}
function startAudioHub(serial, socket, initial) {
  stopAudioHub(serial);
  const sinks = /* @__PURE__ */ new Map();
  const onData = (chunk) => {
    if (sinks.size === 0) return;
    for (const [id, sink] of sinks) {
      try {
        sink.write(chunk);
      } catch (err) {
        console.error(`[audio] Sink ${id} threw for ${serial}, detaching:`, err);
        sinks.delete(id);
      }
    }
  };
  const onError = (err) => {
    console.error(`[audio] Socket error for ${serial}:`, err.message);
  };
  const onClose = () => {
    stopAudioHub(serial);
  };
  socket.on("data", onData);
  socket.on("error", onError);
  socket.on("close", onClose);
  const pending = [];
  if (initial && initial.length > 0) {
    pending.push(initial);
  }
  hubs.set(serial, { socket, sinks, pending, onData, onError, onClose });
}
function attachAudioSink(serial, sink) {
  const hub = hubs.get(serial);
  if (!hub) {
    console.error(`[audio] No audio hub for ${serial}; cannot attach sink ${sink.id}`);
    return false;
  }
  const isFirst = hub.sinks.size === 0;
  hub.sinks.set(sink.id, sink);
  if (isFirst) {
    for (const chunk of hub.pending) {
      hub.onData(chunk);
    }
    hub.pending = [];
    hub.socket.resume();
  }
  return true;
}
function detachAudioSink(serial, id) {
  const hub = hubs.get(serial);
  if (!hub) return false;
  const sink = hub.sinks.get(id);
  if (!sink) return false;
  hub.sinks.delete(id);
  try {
    sink.end();
  } catch (err) {
    console.error(`[audio] Sink ${id} end() threw for ${serial}:`, err);
  }
  return true;
}
function listAudioSinks(serial) {
  return Array.from(hubs.get(serial)?.sinks.keys() ?? []);
}
function stopAudioHub(serial) {
  const hub = hubs.get(serial);
  if (!hub) return;
  hub.socket.off("data", hub.onData);
  hub.socket.off("error", hub.onError);
  hub.socket.off("close", hub.onClose);
  for (const sink of hub.sinks.values()) {
    try {
      sink.end();
    } catch (err) {
      console.error(`[audio] Stopping sink ${sink.id} for ${serial} threw:`, err);
    }
  }
  hub.sinks.clear();
  hubs.delete(serial);
  for (const listener of hubStopListeners) {
    try {
      listener(serial);
    } catch (err) {
      console.error(`[audio] Hub-stop listener threw for ${serial}:`, err);
    }
  }
}
var MAX_PLAYBACK_STDERR_BYTES = 4096;
function channelArgsFromHelp(help) {
  const hasLayout = /^\s*-ch_layout\b/m.test(help);
  const hasChannels = /^\s*-channels\b/m.test(help);
  if (!hasLayout && hasChannels) return ["-ac", String(AUDIO_CHANNELS)];
  return ["-ch_layout", AUDIO_CHANNEL_LAYOUT];
}
var channelArgsByFfplay = /* @__PURE__ */ new Map();
function playbackChannelArgs(ffplay) {
  const cached = channelArgsByFfplay.get(ffplay);
  if (cached) return cached;
  let help = "";
  try {
    help = execFileSync2(ffplay, ["-hide_banner", "-h", `demuxer=${AUDIO_SAMPLE_FORMAT}`], {
      encoding: "utf8",
      timeout: 5e3,
      stdio: ["ignore", "pipe", "pipe"]
    });
  } catch (err) {
    console.error(`[audio] Could not read ffplay's demuxer options:`, err.message);
  }
  const args = channelArgsFromHelp(help);
  channelArgsByFfplay.set(ffplay, args);
  return args;
}
function playbackArgs(ffplay = findFfplay()) {
  return [
    "-hide_banner",
    "-loglevel",
    "error",
    "-nodisp",
    "-autoexit",
    "-fflags",
    "nobuffer",
    "-flags",
    "low_delay",
    "-f",
    AUDIO_SAMPLE_FORMAT,
    "-ar",
    String(AUDIO_SAMPLE_RATE),
    ...playbackChannelArgs(ffplay),
    "-i",
    "pipe:0"
  ];
}
function createPlaybackSink(serial) {
  const ffplay = findFfplay();
  const proc = spawn(ffplay, playbackArgs(ffplay));
  const ready = new Promise((resolve2, reject) => {
    proc.once("spawn", () => resolve2());
    proc.once("error", reject);
  });
  proc.on("error", (err) => {
    console.error(`[audio] ffplay process error for ${serial}:`, err.message);
  });
  let stderrBuffer = Buffer.alloc(0);
  proc.stderr?.on("data", (data) => {
    stderrBuffer = Buffer.concat([stderrBuffer, data]);
    if (stderrBuffer.length > MAX_PLAYBACK_STDERR_BYTES) {
      stderrBuffer = stderrBuffer.subarray(stderrBuffer.length - MAX_PLAYBACK_STDERR_BYTES);
    }
    console.error(`[audio] ffplay stderr for ${serial}:`, data.toString().trim());
  });
  let stopping = false;
  let exitInfo = null;
  const exited = new Promise((resolve2) => {
    proc.once("exit", (code, signal) => {
      exitInfo = { code, signal };
      if (!stopping) {
        console.error(
          `[audio] ffplay exited unexpectedly (${describePlaybackExit(exitInfo)}) for ${serial}`
        );
      }
      resolve2();
    });
    proc.once("error", () => resolve2());
  });
  const stdin = proc.stdin;
  let backpressured = false;
  if (stdin) {
    stdin.on("drain", () => {
      backpressured = false;
    });
    stdin.on("error", (err) => {
      if (err.code === "EPIPE") {
        console.error(`[audio] ffplay stdin EPIPE for ${serial}`);
      } else {
        console.error(`[audio] ffplay stdin error for ${serial}:`, err.message);
      }
    });
  }
  return {
    id: "playback",
    process: proc,
    ready,
    exited,
    get exit() {
      return exitInfo;
    },
    get stderr() {
      return stderrBuffer.toString("utf8");
    },
    write: (chunk) => {
      if (backpressured) return;
      if (stdin && !stdin.destroyed) {
        try {
          if (!stdin.write(chunk)) {
            backpressured = true;
            console.error(`[audio] ffplay stdin backpressured for ${serial}; dropping audio until drain`);
          }
        } catch {
        }
      }
    },
    end: () => {
      stopping = true;
      if (stdin && !stdin.destroyed) {
        stdin.end();
      }
      if (proc && !proc.killed) {
        proc.kill();
      }
    }
  };
}
function describePlaybackExit(exit) {
  return exit.signal ? `signal ${exit.signal}` : `exit code ${exit.code}`;
}
async function playbackStartupFailure(sink, graceMs) {
  let timer;
  await Promise.race([
    sink.exited,
    new Promise((resolve2) => {
      timer = setTimeout(resolve2, graceMs);
    })
  ]);
  clearTimeout(timer);
  const exit = sink.exit;
  if (!exit) return null;
  const stderr = sink.stderr.trim();
  return `ffplay exited right after starting (${describePlaybackExit(exit)})` + (stderr ? `: ${stderr}` : "");
}
async function startPlayback(serial, graceMs) {
  const sink = createPlaybackSink(serial);
  try {
    await sink.ready;
  } catch (err) {
    sink.end();
    throw new Error(`ffplay failed to start: ${err.message}`, { cause: err });
  }
  if (!attachAudioSink(serial, sink)) {
    sink.end();
    throw new Error(
      "The audio stream is not available for this device; the scrcpy audio hub is not running."
    );
  }
  const failure = await playbackStartupFailure(sink, graceMs);
  if (failure) {
    detachAudioSink(serial, sink.id);
    throw new Error(failure);
  }
  return sink;
}
function classifyFfmpegExit(code, signal, forceKilled) {
  if (signal !== null) {
    return forceKilled && signal === "SIGKILL" ? null : `ffmpeg terminated by ${signal}`;
  }
  return code !== null && code !== 0 ? `ffmpeg exited with code ${code}` : null;
}
function createEncoderSink(serial, id, outputPath, encoderArgs) {
  const proc = spawn(findFfmpeg(), [
    "-hide_banner",
    "-loglevel",
    "error",
    "-nostats",
    "-f",
    AUDIO_SAMPLE_FORMAT,
    "-ar",
    String(AUDIO_SAMPLE_RATE),
    "-ac",
    String(AUDIO_CHANNELS),
    "-i",
    "pipe:0",
    ...encoderArgs,
    "-y",
    outputPath
  ]);
  let resolveClosed = null;
  const closed = new Promise((resolve2) => {
    resolveClosed = resolve2;
  });
  let finalised = false;
  let killed = false;
  let pcmBytes = 0;
  let failure = null;
  const settleClosed = () => {
    if (!finalised) {
      finalised = true;
      resolveClosed?.();
    }
  };
  const ready = new Promise((resolve2, reject) => {
    proc.once("spawn", () => resolve2());
    proc.once("error", reject);
  });
  proc.on("error", (err) => {
    console.error(`[audio] ffmpeg process error for ${serial}:`, err.message);
    failure ??= `ffmpeg process error: ${err.message}`;
    settleClosed();
  });
  proc.stderr?.on("data", (data) => {
    console.error(`[audio] ffmpeg stderr for ${serial}:`, data.toString().trim());
  });
  proc.on("exit", (code, signal) => {
    const reason = classifyFfmpegExit(code, signal, killed);
    if (reason) {
      console.error(`[audio] ${reason} for ${serial}`);
      failure ??= reason;
    }
    settleClosed();
  });
  const stdin = proc.stdin;
  let backpressured = false;
  if (stdin) {
    stdin.on("drain", () => {
      backpressured = false;
    });
    stdin.on("error", (err) => {
      if (err.code === "EPIPE") {
        console.error(`[audio] ffmpeg stdin EPIPE for ${serial}`);
      } else {
        console.error(`[audio] ffmpeg stdin error for ${serial}:`, err.message);
      }
    });
  }
  return {
    id,
    outputPath,
    get killed() {
      return killed;
    },
    get pcmBytes() {
      return pcmBytes;
    },
    get failure() {
      return failure;
    },
    closed,
    ready,
    write: (chunk) => {
      if (backpressured) return;
      if (stdin && !stdin.destroyed) {
        try {
          pcmBytes += chunk.length;
          if (!stdin.write(chunk)) {
            backpressured = true;
            console.error(`[audio] ffmpeg stdin backpressured for ${serial}; dropping audio until drain`);
          }
        } catch {
        }
      }
    },
    end: () => {
      if (finalised) return;
      if (stdin && !stdin.destroyed) {
        stdin.end();
      }
      const killTimer = setTimeout(() => {
        if (!finalised && proc && !proc.killed) {
          killed = true;
          proc.kill("SIGKILL");
        }
      }, 2e3);
      proc.on("exit", () => {
        clearTimeout(killTimer);
      });
    }
  };
}
function createRecordingSink(serial, outputPath, format = "wav") {
  const encoderArgs = format === "opus" ? ["-c:a", "libopus", "-b:a", "96k"] : ["-c:a", "pcm_s16le"];
  return Object.assign(createEncoderSink(serial, "recording", outputPath, encoderArgs), { format });
}
var libopusCache = /* @__PURE__ */ new Map();
function ffmpegHasLibopus() {
  const ffmpegPath = probeBinary("ffmpeg");
  if (!ffmpegPath) return false;
  const cached = libopusCache.get(ffmpegPath);
  if (cached !== void 0) return cached;
  let result;
  try {
    const output = execFileSync2(ffmpegPath, ["-encoders"], {
      encoding: "utf8",
      timeout: 5e3
    });
    result = output.includes("libopus");
  } catch {
    result = false;
  }
  libopusCache.set(ffmpegPath, result);
  return result;
}
function createClipSink(serial, forceFormat) {
  const hasLibopus = forceFormat === void 0 ? ffmpegHasLibopus() : forceFormat === "ogg";
  const format = hasLibopus ? "ogg" : "wav";
  const mimeType = format === "ogg" ? "audio/ogg" : "audio/wav";
  const timestamp = (/* @__PURE__ */ new Date()).toISOString().replace(/[:.]/g, "-");
  const outputPath = path2.join(os2.tmpdir(), `scrcpy-mcp-audio-clip-${serial}-${timestamp}.${format}`);
  const encoderArgs = format === "ogg" ? ["-c:a", "libopus", "-b:a", "48k"] : ["-c:a", "pcm_s16le"];
  const sink = createEncoderSink(serial, "clip", outputPath, encoderArgs);
  return Object.assign(sink, {
    mimeType,
    format,
    collect: async () => {
      await sink.closed;
      let buf;
      try {
        buf = await fs3.promises.readFile(outputPath);
      } catch (err) {
        await fs3.promises.unlink(outputPath).catch(() => {
        });
        throw err;
      }
      await fs3.promises.unlink(outputPath).catch(() => {
      });
      if (buf.length === 0) {
        throw new Error("Audio capture produced an empty clip");
      }
      return buf;
    }
  });
}
function pcmDurationSeconds(pcmBytes) {
  const bytesPerSecond = AUDIO_SAMPLE_RATE * AUDIO_CHANNELS * AUDIO_BYTES_PER_SAMPLE;
  return bytesPerSecond === 0 ? 0 : pcmBytes / bytesPerSecond;
}
function defaultRecordingPath(format = "wav") {
  const timestamp = (/* @__PURE__ */ new Date()).toISOString().replace(/[:.]/g, "-");
  return path2.join(process.cwd(), `scrcpy-mcp-audio-${timestamp}.${format}`);
}

// src/utils/scrcpy.ts
function serializeInjectKeycode(action, keycode, repeat = 0, metaState = 0) {
  const buffer = Buffer.alloc(14);
  let offset = 0;
  buffer.writeUInt8(CONTROL_MSG_TYPE_INJECT_KEYCODE, offset++);
  buffer.writeUInt8(action, offset++);
  buffer.writeInt32BE(keycode, offset);
  offset += 4;
  buffer.writeInt32BE(repeat, offset);
  offset += 4;
  buffer.writeInt32BE(metaState, offset);
  return buffer;
}
function serializeInjectText(text) {
  const textBytes = Buffer.from(text, "utf8");
  if (textBytes.length > TEXT_MAX_LENGTH) {
    throw new Error(`Text too long: ${textBytes.length} bytes (max ${TEXT_MAX_LENGTH})`);
  }
  const buffer = Buffer.alloc(5 + textBytes.length);
  let offset = 0;
  buffer.writeUInt8(CONTROL_MSG_TYPE_INJECT_TEXT, offset++);
  buffer.writeUInt32BE(textBytes.length, offset);
  offset += 4;
  textBytes.copy(buffer, offset);
  return buffer;
}
var floatToU16FP = (f) => {
  f = Math.max(0, Math.min(f, 1));
  const u = Math.round(f * 65536);
  return Math.min(u, 65535);
};
var floatToI16FP = (f) => {
  f = Math.max(-1, Math.min(f, 1));
  const i = Math.round(f * 32768);
  return Math.max(-32768, Math.min(i, 32767));
};
function serializeInjectTouchEvent(action, pointerId, x, y, screenWidth, screenHeight, pressure, buttons = 0, actionButton = 0) {
  const buffer = Buffer.alloc(32);
  buffer.writeUInt8(CONTROL_MSG_TYPE_INJECT_TOUCH_EVENT, 0);
  buffer.writeUInt8(action, 1);
  buffer.writeBigUInt64BE(BigInt.asUintN(64, pointerId), 2);
  buffer.writeInt32BE(x, 10);
  buffer.writeInt32BE(y, 14);
  buffer.writeUInt16BE(screenWidth, 18);
  buffer.writeUInt16BE(screenHeight, 20);
  buffer.writeUInt16BE(floatToU16FP(pressure), 22);
  buffer.writeUInt32BE(actionButton, 24);
  buffer.writeUInt32BE(buttons, 28);
  return buffer;
}
function serializeInjectScrollEvent(x, y, screenWidth, screenHeight, hScroll, vScroll, buttons = 0) {
  const buffer = Buffer.alloc(21);
  buffer.writeUInt8(CONTROL_MSG_TYPE_INJECT_SCROLL_EVENT, 0);
  buffer.writeInt32BE(x, 1);
  buffer.writeInt32BE(y, 5);
  buffer.writeUInt16BE(screenWidth, 9);
  buffer.writeUInt16BE(screenHeight, 11);
  const hNorm = Math.max(-1, Math.min(hScroll / 16, 1));
  const vNorm = Math.max(-1, Math.min(vScroll / 16, 1));
  buffer.writeInt16BE(floatToI16FP(hNorm), 13);
  buffer.writeInt16BE(floatToI16FP(vNorm), 15);
  buffer.writeUInt32BE(buttons, 17);
  return buffer;
}
function serializeSetDisplayPower(on) {
  const buffer = Buffer.alloc(2);
  buffer.writeUInt8(CONTROL_MSG_TYPE_SET_DISPLAY_POWER, 0);
  buffer.writeUInt8(on ? DISPLAY_POWER_MODE_ON : DISPLAY_POWER_MODE_OFF, 1);
  return buffer;
}
function serializeExpandNotificationPanel() {
  return Buffer.from([CONTROL_MSG_TYPE_EXPAND_NOTIFICATION_PANEL]);
}
function serializeExpandSettingsPanel() {
  return Buffer.from([CONTROL_MSG_TYPE_EXPAND_SETTINGS_PANEL]);
}
function serializeCollapsePanels() {
  return Buffer.from([CONTROL_MSG_TYPE_COLLAPSE_PANELS]);
}
function serializeGetClipboard(copyKey = CLIPBOARD_COPY_KEY_NONE) {
  const buffer = Buffer.alloc(2);
  buffer.writeUInt8(CONTROL_MSG_TYPE_GET_CLIPBOARD, 0);
  buffer.writeUInt8(copyKey, 1);
  return buffer;
}
function serializeSetClipboard(sequence, text, paste = false) {
  const textBytes = Buffer.from(text, "utf8");
  const buffer = Buffer.alloc(14 + textBytes.length);
  buffer.writeUInt8(CONTROL_MSG_TYPE_SET_CLIPBOARD, 0);
  buffer.writeBigUInt64BE(sequence, 1);
  buffer.writeUInt8(paste ? 1 : 0, 9);
  buffer.writeUInt32BE(textBytes.length, 10);
  textBytes.copy(buffer, 14);
  return buffer;
}
function serializeRotateDevice() {
  return Buffer.from([CONTROL_MSG_TYPE_ROTATE_DEVICE]);
}
function serializeStartApp(packageName) {
  const nameBytes = Buffer.from(packageName, "utf8");
  if (nameBytes.length > 255) {
    throw new Error(`Package name too long: ${nameBytes.length} bytes (max 255)`);
  }
  const buffer = Buffer.alloc(2 + nameBytes.length);
  buffer.writeUInt8(CONTROL_MSG_TYPE_START_APP, 0);
  buffer.writeUInt8(nameBytes.length, 1);
  nameBytes.copy(buffer, 2);
  return buffer;
}
function sendControlMessage(serial, message) {
  const session = getSession(serial);
  if (!session || !session.controlSocket || session.controlSocket.destroyed) {
    throw new Error(`No active scrcpy session for device ${serial}`);
  }
  session.controlSocket.write(message);
  if (changesScreen(message)) noteInput(session, Date.now());
}
function noteInput(session, now) {
  session.lastInputAt = now;
  session.awaitingFrame = true;
}
function changesScreen(message) {
  const type = message[0];
  if (type === CONTROL_MSG_TYPE_GET_CLIPBOARD) return false;
  if (type === CONTROL_MSG_TYPE_SET_CLIPBOARD) return message[9] === 1;
  return true;
}
var SETTLE_QUIET_MS = 600;
var SETTLE_MAX_MS = 2e3;
var BUSY_FRAME_GAP_MS = 80;
function busyFrameGap(maxFps) {
  if (!maxFps || maxFps <= 0) return BUSY_FRAME_GAP_MS;
  return Math.max(BUSY_FRAME_GAP_MS, Math.ceil(1500 / maxFps));
}
function recordFrameTiming(session, now, busyGapMs = BUSY_FRAME_GAP_MS) {
  const closeBehind = session.lastFrameAt !== void 0 && now - session.lastFrameAt <= busyGapMs;
  if (closeBehind || session.awaitingFrame) {
    session.lastBusyFrameAt = now;
  }
  if (session.awaitingFrame) session.awaitingFrame = false;
  session.lastFrameAt = now;
}
function settleDelay(session, now) {
  const input = session.lastInputAt;
  if (input === void 0) return 0;
  const limit = input + SETTLE_MAX_MS;
  if (session.videoAvailable === true && session.awaitingFrame) {
    return Math.max(0, limit - now);
  }
  const busy = session.lastBusyFrameAt !== void 0 && session.lastBusyFrameAt > input ? session.lastBusyFrameAt : input;
  const readyAt = Math.min(busy + SETTLE_QUIET_MS, limit);
  return Math.max(0, readyAt - now);
}
async function waitForScreenToSettle(serial) {
  const start = Date.now();
  for (; ; ) {
    const session = sessions.get(serial);
    if (!session) break;
    const delay = settleDelay(session, Date.now());
    if (delay <= 0) break;
    await new Promise((resolve2) => setTimeout(resolve2, Math.min(delay, 50)));
  }
  return Date.now() - start;
}
function waitForFrameSizeChange(serial, timeoutMs) {
  return new Promise((resolve2) => {
    const timer = setTimeout(() => {
      remove();
      resolve2(null);
    }, timeoutMs);
    const remove = onFrameSizeChange((changed, size) => {
      if (changed !== serial) return;
      clearTimeout(timer);
      remove();
      resolve2(size);
    });
  });
}
var clipboardSequence = BigInt(0);
function getNextClipboardSequence() {
  clipboardSequence = clipboardSequence + BigInt(1);
  return clipboardSequence;
}
function clipboardMayBeTruncated(text) {
  return Buffer.byteLength(text, "utf8") >= SCRCPY_CLIPBOARD_TEXT_MAX_BYTES - 3;
}
async function getClipboardViaScrcpy(serial, timeout = 5e3) {
  const session = getSession(serial);
  if (!session || !session.controlSocket || session.controlSocket.destroyed) {
    throw new Error(`No active scrcpy session for device ${serial}`);
  }
  session.clipboardContent = null;
  const msg = serializeGetClipboard(CLIPBOARD_COPY_KEY_NONE);
  sendControlMessage(serial, msg);
  const startTime = Date.now();
  while (Date.now() - startTime < timeout) {
    if (session.clipboardContent !== null) {
      return session.clipboardContent;
    }
    await new Promise((resolve2) => setTimeout(resolve2, 50));
  }
  return null;
}
async function setClipboardViaScrcpy(serial, text, paste = false) {
  const session = getSession(serial);
  if (!session || !session.controlSocket || session.controlSocket.destroyed) {
    throw new Error(`No active scrcpy session for device ${serial}`);
  }
  const sequence = getNextClipboardSequence();
  const msg = serializeSetClipboard(sequence, text, paste);
  sendControlMessage(serial, msg);
}
async function startAppViaScrcpy(serial, packageName) {
  const session = getSession(serial);
  if (!session || !session.controlSocket || session.controlSocket.destroyed) {
    throw new Error(`No active scrcpy session for device ${serial}`);
  }
  const msg = serializeStartApp(packageName);
  sendControlMessage(serial, msg);
}
var sessions = /* @__PURE__ */ new Map();
function getSession(serial) {
  return sessions.get(serial);
}
function hasActiveSession(serial) {
  const session = sessions.get(serial);
  return session !== void 0 && session.controlSocket !== null && !session.controlSocket.destroyed;
}
function getLatestFrame(serial) {
  const session = sessions.get(serial);
  return session?.frameBuffer ?? null;
}
function orientToFrame(native, frame) {
  if (isLandscape(native) === isLandscape(frame)) return native;
  return { width: native.height, height: native.width };
}
function isLandscape(size) {
  return size.width > size.height;
}
function trackFrameSize(session, onChange) {
  let streamSize = null;
  return createSpsScanner((size, fromSps) => {
    const changed = streamSize === null ? isLandscape(size) !== isLandscape(session.frameSize) : streamSize.width !== size.width || streamSize.height !== size.height;
    streamSize = size;
    if (!changed) return;
    session.frameSize = size;
    session.screenSize = orientToFrame(session.screenSize, size);
    console.error(
      `[scrcpy] [${session.serial}] Frame size changed to ${size.width}x${size.height}, native size ${session.screenSize.width}x${session.screenSize.height}`
    );
    onChange?.(size, fromSps);
  });
}
function spawnDecoder(session, onFrame, onEnd) {
  const ffmpeg = spawn2(findFfmpeg(), [
    // Keep stderr to genuine errors only: drop the startup banner, the
    // input/output/stream-mapping dump, warnings, and the repeating
    // "frame= …" progress lines. Real decode/encode errors still surface.
    "-hide_banner",
    "-loglevel",
    "error",
    "-nostats",
    "-probesize",
    "1024",
    "-flags",
    "low_delay",
    "-f",
    "h264",
    "-i",
    "pipe:0",
    "-f",
    "image2pipe",
    "-vcodec",
    "mjpeg",
    "-q:v",
    "5",
    "-flush_packets",
    "1",
    "pipe:1"
  ]);
  let jpegBuffer = Buffer.alloc(0);
  ffmpeg.stdout?.on("data", (chunk) => {
    if (session.videoProcess !== ffmpeg) return;
    jpegBuffer = Buffer.concat([jpegBuffer, chunk]);
    if (jpegBuffer.length > MAX_JPEG_BUFFER_SIZE) {
      console.error(`[scrcpy] [${session.serial}] JPEG buffer exceeded max size, resetting`);
      jpegBuffer = Buffer.alloc(0);
      return;
    }
    let soiIdx = -1;
    for (let i = 0; i < jpegBuffer.length - 1; i++) {
      if (jpegBuffer.readUInt16BE(i) === JPEG_SOI) {
        soiIdx = i;
        break;
      }
    }
    if (soiIdx === -1) {
      return;
    }
    if (soiIdx > 0) {
      jpegBuffer = jpegBuffer.subarray(soiIdx);
    }
    while (jpegBuffer.length > 4) {
      let eoiIdx = -1;
      for (let i = 2; i < jpegBuffer.length - 1; i++) {
        if (jpegBuffer.readUInt16BE(i) === JPEG_EOI) {
          eoiIdx = i;
          break;
        }
      }
      if (eoiIdx === -1) {
        break;
      }
      const frame = jpegBuffer.subarray(0, eoiIdx + 2);
      session.frameBuffer = Buffer.from(frame);
      jpegBuffer = jpegBuffer.subarray(eoiIdx + 2);
      onFrame();
    }
  });
  ffmpeg.stderr?.on("data", (data) => {
    console.error(`[scrcpy] [${session.serial}] ffmpeg stderr: ${data.toString().trim()}`);
  });
  ffmpeg.on("error", (err) => {
    console.error(`[scrcpy] ffmpeg error for ${session.serial}:`, err.message);
    if (session.videoProcess !== ffmpeg) return;
    session.frameBuffer = null;
    session.videoProcess = null;
    onEnd();
  });
  ffmpeg.on("exit", (code) => {
    if (session.videoProcess !== ffmpeg) return;
    session.videoProcess = null;
    if (code !== 0 && code !== null) {
      console.error(`[scrcpy] ffmpeg exited with code ${code} for ${session.serial}`);
      session.frameBuffer = null;
      onEnd();
    }
  });
  ffmpeg.stdin?.on("error", (err) => {
    if (err.code === "EPIPE") {
      console.error(`[scrcpy] ffmpeg stdin EPIPE for ${session.serial}`);
    } else {
      console.error(`[scrcpy] ffmpeg stdin error for ${session.serial}:`, err.message);
    }
  });
  return ffmpeg;
}
var frameSizeListeners = /* @__PURE__ */ new Set();
function onFrameSizeChange(listener) {
  frameSizeListeners.add(listener);
  return () => frameSizeListeners.delete(listener);
}
function writeToDecoder(decoder, data) {
  if (!decoder?.stdin || decoder.stdin.destroyed) return;
  try {
    decoder.stdin.write(data);
  } catch {
  }
}
function startVideoStream(session, videoSocket, initialData) {
  let firstFrameReceived = false;
  let resolveFirstFrame = null;
  const firstFramePromise = new Promise((resolve2) => {
    resolveFirstFrame = resolve2;
  });
  const markReady = () => {
    if (firstFrameReceived) return;
    firstFrameReceived = true;
    clearTimeout(firstFrameTimeout);
    resolveFirstFrame?.();
  };
  const firstFrameTimeout = setTimeout(() => {
    if (!firstFrameReceived) {
      const msg = `[scrcpy] [${session.serial}] Timeout waiting for first video frame, proceeding without it`;
      console.error(msg);
      markReady();
    }
  }, 1e4);
  let resizedTo = null;
  const busyGap = busyFrameGap(session.options.maxFps);
  const onFrame = () => {
    const now = Date.now();
    recordFrameTiming(session, now, busyGap);
    if (resizedTo) {
      const size = resizedTo;
      resizedTo = null;
      session.lastInputAt = now;
      for (const listener of frameSizeListeners) {
        try {
          listener(session.serial, size);
        } catch (error) {
          console.error(`[scrcpy] [${session.serial}] frame size listener failed:`, error.message);
        }
      }
    }
    if (firstFrameReceived) return;
    console.error(`[scrcpy] [${session.serial}] First video frame received, session fully ready`);
    markReady();
  };
  session.videoProcess = spawnDecoder(session, onFrame, markReady);
  session.videoSocket = videoSocket;
  const change = { fromSps: null, size: null };
  const scanFrameSize = trackFrameSize(session, (size, fromSps) => {
    change.fromSps = fromSps;
    change.size = size;
  });
  const restartDecoder = (fromSps, size) => {
    const previous = session.videoProcess;
    if (!previous) return;
    resizedTo = size;
    session.frameBuffer = null;
    const next = spawnDecoder(session, onFrame, markReady);
    session.videoProcess = next;
    stopDecoder(previous);
    writeToDecoder(next, fromSps);
  };
  const feed = (chunk) => {
    change.fromSps = null;
    change.size = null;
    scanFrameSize(chunk);
    if (change.fromSps && change.size) {
      restartDecoder(change.fromSps, change.size);
      return;
    }
    writeToDecoder(session.videoProcess, chunk);
  };
  videoSocket.on("error", (err) => {
    console.error(`[scrcpy] Video socket error for ${session.serial}:`, err.message);
    session.videoSocket = null;
  });
  videoSocket.on("close", () => {
    session.videoSocket = null;
    const decoder = session.videoProcess;
    if (decoder?.stdin && !decoder.stdin.destroyed) decoder.stdin.end();
  });
  if (initialData && initialData.length > 0) feed(initialData);
  videoSocket.on("data", feed);
  videoSocket.resume();
  return firstFramePromise;
}
function isExistingFile2(p) {
  try {
    return fs4.statSync(p).isFile();
  } catch {
    return false;
  }
}
function findScrcpyBinaryOnPath() {
  const command = process.platform === "win32" ? "where" : "which";
  try {
    const output = execFileSync3(command, ["scrcpy"], {
      encoding: "utf8",
      timeout: 5e3
    });
    const lines = output.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
    for (const line of lines) {
      if (isExistingFile2(line)) {
        return line;
      }
    }
  } catch {
  }
  return null;
}
var SERVER_FILENAME = "scrcpy-server";
function clientFilename() {
  return process.platform === "win32" ? "scrcpy.exe" : "scrcpy";
}
function installDirsOf(filePath) {
  const dirs = [path3.dirname(filePath)];
  try {
    dirs.unshift(path3.dirname(fs4.realpathSync(filePath)));
  } catch {
  }
  return [...new Set(dirs)];
}
function firstExistingFile(candidates) {
  for (const candidate of candidates) {
    const normalized = path3.normalize(candidate);
    if (isExistingFile2(normalized)) {
      return normalized;
    }
  }
  return null;
}
function clientForServer(serverPath) {
  const candidates = [];
  for (const dir of installDirsOf(serverPath)) {
    candidates.push(path3.join(dir, clientFilename()));
    if (path3.basename(dir) === "scrcpy" && path3.basename(path3.dirname(dir)) === "share") {
      candidates.push(path3.join(dir, "..", "..", "bin", clientFilename()));
    }
  }
  return firstExistingFile(candidates);
}
function serverForClient(clientPath) {
  const candidates = [];
  for (const dir of installDirsOf(clientPath)) {
    candidates.push(path3.join(dir, SERVER_FILENAME));
    if (path3.basename(dir) === "bin") {
      candidates.push(path3.join(dir, "..", "share", "scrcpy", SERVER_FILENAME));
    }
  }
  return firstExistingFile(candidates);
}
var PACKAGE_QUERIES = [
  // Debian ships the jar in its own package, so ask for that one first.
  { command: "dpkg", args: ["-L", "scrcpy-server"] },
  { command: "dpkg", args: ["-L", "scrcpy"] },
  // "<pkg> <path>", and the path may itself contain spaces, so strip only
  // the package name rather than splitting the whole line on whitespace.
  { command: "pacman", args: ["-Ql", "scrcpy"], map: (line) => line.replace(/^\S+\s+/, "") },
  { command: "rpm", args: ["-ql", "scrcpy"] },
  { command: "apk", args: ["info", "-L", "scrcpy"] },
  {
    command: "brew",
    args: ["--prefix", "scrcpy"],
    map: (line) => path3.join(line, "share", "scrcpy", SERVER_FILENAME)
  }
];
function serverFromPackageManager() {
  if (process.platform === "win32") {
    return null;
  }
  for (const query of PACKAGE_QUERIES) {
    let output;
    try {
      output = execFileSync3(query.command, query.args, {
        encoding: "utf8",
        timeout: 5e3,
        // A tool that does not know the package writes to stderr and exits
        // non-zero. That is an expected outcome of asking, not a fault worth
        // showing the user, so keep it out of the MCP server's log.
        stdio: ["ignore", "pipe", "ignore"]
      });
    } catch {
      continue;
    }
    for (const rawLine of output.split(/\r?\n/)) {
      const line = rawLine.trim();
      if (!line) continue;
      let candidate = query.map ? query.map(line) : line;
      if (!candidate) continue;
      if (!path3.isAbsolute(candidate)) {
        candidate = path3.join(path3.sep, candidate);
      }
      if (path3.basename(candidate) === SERVER_FILENAME && isExistingFile2(candidate)) {
        return candidate;
      }
    }
  }
  return null;
}
function computeScrcpyInstall() {
  const envPath = process.env.SCRCPY_SERVER_PATH;
  if (envPath && isExistingFile2(envPath)) {
    return { serverPath: envPath, clientPath: clientForServer(envPath), origin: "env-path" };
  }
  const clientOnPath = findScrcpyBinaryOnPath();
  if (clientOnPath) {
    const serverPath = serverForClient(clientOnPath);
    if (serverPath) {
      return { serverPath, clientPath: clientOnPath, origin: "path" };
    }
  }
  const packagedServer = serverFromPackageManager();
  if (packagedServer) {
    return {
      serverPath: packagedServer,
      clientPath: clientForServer(packagedServer),
      origin: "package-manager"
    };
  }
  return null;
}
var cachedScrcpyInstall = null;
function resolveScrcpyInstall() {
  if (!cachedScrcpyInstall) {
    cachedScrcpyInstall = computeScrcpyInstall();
  }
  return cachedScrcpyInstall;
}
function findScrcpyServer() {
  return resolveScrcpyInstall()?.serverPath ?? null;
}
var cachedScrcpyVersion = null;
var VERSION_SOURCE_BY_ORIGIN = {
  "env-path": "server-sibling",
  path: "binary",
  "package-manager": "package-manager"
};
function probeScrcpyBinaryVersion(binary) {
  try {
    const output = execFileSync3(binary, ["--version"], {
      timeout: 5e3,
      encoding: "utf8"
    });
    const match = output.match(/scrcpy\s+(\d+\.\d+(?:\.\d+)?)/);
    return match ? match[1] : null;
  } catch {
    return null;
  }
}
function computeScrcpyVersionInfo() {
  const envVersion = process.env.SCRCPY_SERVER_VERSION;
  if (envVersion) {
    return { version: envVersion, source: "env" };
  }
  const install = resolveScrcpyInstall();
  if (install?.clientPath) {
    const version2 = probeScrcpyBinaryVersion(install.clientPath);
    if (version2) {
      return { version: version2, source: VERSION_SOURCE_BY_ORIGIN[install.origin] };
    }
  }
  console.error(
    `[scrcpy] Warning: could not detect scrcpy version -- no scrcpy client was found for the resolved scrcpy-server, and SCRCPY_SERVER_VERSION is not set; falling back to default ${SCRCPY_SERVER_VERSION}. Set SCRCPY_SERVER_VERSION if the installed server version differs.`
  );
  return { version: SCRCPY_SERVER_VERSION, source: "default" };
}
function detectScrcpyVersionInfo() {
  if (!cachedScrcpyVersion) {
    cachedScrcpyVersion = computeScrcpyVersionInfo();
  }
  return cachedScrcpyVersion;
}
function detectScrcpyVersion() {
  return detectScrcpyVersionInfo().version;
}
function parseVersion(version2) {
  const parts = version2.split(".").map(Number);
  return {
    major: parts[0] || 0,
    minor: parts[1] || 0,
    patch: parts[2] || 0
  };
}
function isVersionAtLeast(version2, minMajor, minMinor, minPatch) {
  const v = parseVersion(version2);
  if (v.major !== minMajor) return v.major > minMajor;
  if (v.minor !== minMinor) return v.minor > minMinor;
  return v.patch >= minPatch;
}
function generateScid() {
  return Math.floor(Math.random() * 2147483647) + 1;
}
function scidOption(scid) {
  return `scid=${scid.toString(16).padStart(8, "0")}`;
}
function serverKillCommand(scid) {
  const option = scidOption(scid);
  return `pkill -f '${option.slice(0, -1)}[${option.slice(-1)}]'`;
}
async function killServer(serial, scid) {
  try {
    await execAdbShell(serial, serverKillCommand(scid));
  } catch {
  }
}
function getSocketName(scid) {
  if (scid === -1) {
    return "scrcpy";
  }
  return `scrcpy_${scid.toString(16).padStart(8, "0")}`;
}
async function pushScrcpyServer(serial, serverPath) {
  await execAdb(["-s", serial, "push", serverPath, SCRCPY_SERVER_PATH_LOCAL], 3e4);
}
async function setupPortForwarding(serial, port, scid) {
  const socketName = getSocketName(scid);
  await execAdb(
    ["-s", serial, "forward", `tcp:${port}`, `localabstract:${socketName}`]
  );
}
async function removePortForwarding(serial, port) {
  try {
    await execAdb(["-s", serial, "forward", "--remove", `tcp:${port}`]);
  } catch {
  }
}
function buildServerArgs(serial, scid, version2, options = {}, launch = "direct") {
  const serverOptions = buildServerOptions(scid, version2, options);
  if (launch === "direct") {
    return [
      "-s",
      serial,
      "shell",
      `CLASSPATH=${SCRCPY_SERVER_PATH_LOCAL}`,
      "app_process",
      "/",
      "com.genymobile.scrcpy.Server",
      ...serverOptions
    ];
  }
  const unsafe = serverOptions.find((option) => /[\s'"\\]/.test(option));
  if (unsafe !== void 0) {
    throw new Error(`Server option cannot be passed through the launcher: ${unsafe}`);
  }
  return [
    "-s",
    serial,
    "shell",
    `${SCRCPY_LAUNCHER_ARGS_ENV}='${serverOptions.join(" ")}'`,
    // The server jar must come first: the server takes the first entry as its
    // own path, to delete it on exit.
    `CLASSPATH=${SCRCPY_SERVER_PATH_LOCAL}:${SCRCPY_LAUNCHER_PATH_LOCAL}`,
    "app_process",
    "/",
    SCRCPY_LAUNCHER_CLASS,
    // Ignored by the launcher. It puts the session id on the command line, as
    // the direct start does, so killServer can find this session's server.
    scidOption(scid)
  ];
}
function buildServerOptions(scid, version2, options) {
  const {
    maxSize = 1024,
    maxFps = 30,
    videoBitRate = 8e6,
    audio = false,
    audioSource = "output",
    audioDup = false,
    stayAwake = false,
    screenOffTimeout
  } = options;
  const streamMetaArg = isVersionAtLeast(version2, 4, 0, 0) ? "send_stream_meta=true" : "send_codec_meta=true";
  const args = [
    version2,
    scidOption(scid),
    `log_level=verbose`,
    `max_size=${maxSize}`,
    `max_fps=${maxFps}`,
    `video_bit_rate=${videoBitRate}`,
    "tunnel_forward=true",
    "control=true",
    `audio=${audio}`,
    "video=true",
    "cleanup=true",
    "power_off_on_close=false",
    // Off, so the server answers GET_CLIPBOARD with the device clipboard. With
    // autosync on, it never answers that request and only reports a clipboard
    // when it changes, so clipboard_get returned text only when such a change
    // happened to arrive while it waited (right after clipboard_set) and
    // otherwise timed out. Nothing here uses the automatic sync itself.
    "clipboard_autosync=false",
    "downsize_on_error=false",
    "send_device_meta=true",
    "send_frame_meta=false",
    "send_dummy_byte=true",
    streamMetaArg,
    "video_codec=h264"
  ];
  if (audio) {
    args.push(
      "audio_codec=raw",
      `audio_source=${audioSource}`
    );
    if (audioDup) args.push("audio_dup=true");
  }
  if (stayAwake) {
    args.push("stay_awake=true");
  }
  if (screenOffTimeout !== void 0) {
    if (!Number.isInteger(screenOffTimeout) || screenOffTimeout <= 0) {
      throw new Error(
        `screenOffTimeout must be a positive whole number of seconds, got ${screenOffTimeout}`
      );
    }
    if (isVersionAtLeast(version2, 2, 5, 0)) {
      args.push(`screen_off_timeout=${screenOffTimeout * 1e3}`);
    } else {
      console.error(
        `[scrcpy] screen_off_timeout needs scrcpy 2.5+, ignoring it on ${version2}`
      );
    }
  }
  return args;
}
var MAX_SERVER_STDERR_BYTES = 8192;
function formatConnectFailure(port, timeoutMs, server, launch) {
  const lines = [];
  if (server.exit) {
    lines.push(
      `The scrcpy server exited (${describeExit(server.exit)}) before accepting a connection on port ${port}.`
    );
  } else {
    lines.push(
      `Failed to connect to scrcpy server on port ${port} within ${timeoutMs}ms`
    );
  }
  lines.push(...serverDiagnostics(server.stderr, launch));
  return lines.join("\n");
}
function formatServerExitAfterConnect(server, launch) {
  return [
    `The scrcpy server exited (${describeExit(server.exit)}) right after the session connected, before sending a video frame.`,
    ...serverDiagnostics(server.stderr, launch)
  ].join("\n");
}
function describeExit(exit) {
  return exit.signal ? `signal ${exit.signal}` : `exit code ${exit.code}`;
}
function serverDiagnostics(stderr, launch) {
  const lines = [];
  const serverStderr = stderr.trim();
  if (serverStderr) {
    lines.push(`Server stderr:
${serverStderr}`);
  }
  if (/stack corruption detected/.test(serverStderr)) {
    lines.push(samsungAbortHint(launch));
  }
  return lines;
}
function samsungAbortHint(launch) {
  const bug = "This matches a Samsung firmware bug that aborts the server when its command line is long (Genymobile/scrcpy#7169).";
  if (launch === "direct") {
    return `${bug} scrcpy-mcp avoids it by starting the server through its launcher, but this server was started directly: SCRCPY_MCP_LAUNCHER is set to 0, or the launcher could not be pushed or did not start (the MCP server's log says which).`;
  }
  if (launch === "launcher") {
    return `${bug} This server was started through scrcpy-mcp's launcher, which keeps the command line short, so the firmware may be failing on something else.`;
  }
  return `${bug} scrcpy-mcp avoids it by starting the server through its launcher.`;
}
function launcherFailedToStart(server) {
  return server.exit !== null && !/\[server\]/.test(server.stderr);
}
function startScrcpyServer(serial, scid, options = {}, launch = "direct") {
  const version2 = detectScrcpyVersion();
  console.error(`[scrcpy] Using scrcpy server version: ${version2} (${launch})`);
  const serverArgs = buildServerArgs(serial, scid, version2, options, launch);
  const child = spawn2(ADB_PATH, serverArgs, {
    detached: true,
    stdio: ["ignore", "ignore", "pipe"]
  });
  let stderrBuffer = Buffer.alloc(0);
  const stderrDecoder = new StringDecoder("utf8");
  let exitInfo = null;
  child.once("exit", (code, signal) => {
    exitInfo = { code, signal };
  });
  if (child.stderr) {
    child.stderr.on("data", (data) => {
      stderrBuffer = Buffer.concat([stderrBuffer, data]);
      if (stderrBuffer.length > MAX_SERVER_STDERR_BYTES) {
        stderrBuffer = stderrBuffer.subarray(
          stderrBuffer.length - MAX_SERVER_STDERR_BYTES
        );
      }
      const msg = stderrDecoder.write(data).trim();
      if (msg) {
        console.error(`[scrcpy-server] ${msg}`);
      }
    });
  }
  return new Promise((resolve2, reject) => {
    child.once("error", (err) => {
      reject(new Error(
        `Failed to start scrcpy server for ${serial}: ${err.message}`,
        { cause: err }
      ));
    });
    child.once("spawn", () => {
      child.unref();
      resolve2({
        process: child,
        get stderr() {
          return stderrBuffer.toString("utf8");
        },
        get exit() {
          return exitInfo;
        }
      });
    });
  });
}
var connectAndVerify = async (port, timeout = 1e4) => new Promise((resolve2, reject) => {
  const socket = net.createConnection({ port, host: "127.0.0.1" });
  let settled = false;
  const timer = setTimeout(() => {
    if (settled) return;
    settled = true;
    socket.destroy();
    reject(new Error(`Connection timeout to port ${port}`));
  }, timeout);
  const fail = (err) => {
    if (settled) return;
    settled = true;
    clearTimeout(timer);
    socket.destroy();
    reject(err);
  };
  socket.on("error", (err) => fail(
    new Error(`Socket error connecting to port ${port}`, { cause: err })
  ));
  socket.on("connect", () => {
    socket.once("data", (chunk) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      if (chunk.length > 1) {
        socket.unshift(chunk.subarray(1));
      }
      socket.pause();
      resolve2(socket);
    });
    socket.once("close", () => fail(
      new Error("Socket closed before dummy byte received")
    ));
  });
});
var connectToServer = async (port, timeout = 1e4) => new Promise((resolve2, reject) => {
  const socket = net.createConnection({ port, host: "127.0.0.1" });
  const timer = setTimeout(() => {
    socket.destroy();
    reject(new Error(`Connection timeout to port ${port}`));
  }, timeout);
  socket.on("connect", () => {
    clearTimeout(timer);
    resolve2(socket);
  });
  socket.on("error", (err) => {
    clearTimeout(timer);
    reject(new Error(`Socket error connecting to port ${port}`, { cause: err }));
  });
});
function videoMetaLayout(version2) {
  if (isVersionAtLeast(version2, 4, 0, 0)) {
    return {
      metaSize: V4_DEVICE_META_SIZE,
      widthOffset: V4_VIDEO_WIDTH_OFFSET,
      heightOffset: V4_VIDEO_HEIGHT_OFFSET
    };
  }
  return {
    metaSize: DEVICE_META_SIZE,
    widthOffset: VIDEO_WIDTH_OFFSET,
    heightOffset: VIDEO_HEIGHT_OFFSET
  };
}
function parseAudioHeader(buffer) {
  if (buffer.length < AUDIO_HEADER_SIZE) {
    return { kind: "unknown", id: -1 };
  }
  const id = buffer.readUInt32BE(0);
  if (id === AUDIO_STREAM_DISABLED) return { kind: "disabled" };
  if (id === AUDIO_STREAM_CONFIG_ERROR) return { kind: "error" };
  if (id === AUDIO_CODEC_ID_RAW) return { kind: "codec", codec: "raw" };
  if (id === AUDIO_CODEC_ID_OPUS) return { kind: "codec", codec: "opus" };
  if (id === AUDIO_CODEC_ID_AAC) return { kind: "codec", codec: "aac" };
  if (id === AUDIO_CODEC_ID_FLAC) return { kind: "codec", codec: "flac" };
  return { kind: "unknown", id };
}
var receiveAudioHeader = async (socket, port) => new Promise((resolve2) => {
  const timer = setTimeout(() => {
    socket.off("data", onData);
    socket.off("error", onError);
    resolve2({ header: { kind: "disabled" }, overflow: Buffer.alloc(0) });
  }, AUDIO_HEADER_TIMEOUT_MS);
  let buffer = Buffer.alloc(0);
  const onData = (chunk) => {
    buffer = Buffer.concat([buffer, chunk]);
    if (buffer.length >= AUDIO_HEADER_SIZE) {
      clearTimeout(timer);
      socket.off("data", onData);
      socket.off("error", onError);
      socket.pause();
      const header = parseAudioHeader(buffer);
      const overflow = buffer.length > AUDIO_HEADER_SIZE ? Buffer.from(buffer.subarray(AUDIO_HEADER_SIZE)) : Buffer.alloc(0);
      resolve2({ header, overflow });
    }
  };
  const onError = (err) => {
    clearTimeout(timer);
    socket.off("data", onData);
    socket.off("error", onError);
    console.error(
      `[scrcpy] Audio socket error on port ${port}:`,
      err.message
    );
    resolve2({ header: { kind: "disabled" }, overflow: Buffer.alloc(0) });
  };
  socket.on("data", onData);
  socket.on("error", onError);
  socket.resume();
});
var receiveDeviceMeta = async (socket, port, layout) => new Promise((resolve2, reject) => {
  const timer = setTimeout(() => {
    socket.off("data", onData);
    socket.off("error", onError);
    reject(new Error(`Timeout waiting for device metadata on port ${port}`));
  }, 1e4);
  let buffer = Buffer.alloc(0);
  const onData = (chunk) => {
    buffer = Buffer.concat([buffer, chunk]);
    if (buffer.length >= layout.metaSize) {
      clearTimeout(timer);
      socket.off("data", onData);
      socket.off("error", onError);
      socket.pause();
      const deviceName = buffer.subarray(DEVICE_NAME_OFFSET, DEVICE_NAME_OFFSET + 64).toString("utf8").replace(/\0+$/, "");
      console.error(`[scrcpy] Device name: ${deviceName}`);
      const width = buffer.readUInt32BE(layout.widthOffset);
      const height = buffer.readUInt32BE(layout.heightOffset);
      console.error(`[scrcpy] Screen size: ${width}x${height}`);
      const overflow = buffer.length > layout.metaSize ? Buffer.from(buffer.subarray(layout.metaSize)) : Buffer.alloc(0);
      resolve2({ width, height, overflow });
    }
  };
  const onError = (err) => {
    clearTimeout(timer);
    socket.off("data", onData);
    socket.off("error", onError);
    reject(new Error(
      `Socket error receiving device metadata on port ${port}`,
      { cause: err }
    ));
  };
  socket.on("data", onData);
  socket.on("error", onError);
  socket.resume();
});
function consumeDeviceMessages(pending, chunk, handlers) {
  let buffer = Buffer.concat([pending, chunk]);
  while (buffer.length >= 1) {
    const msgType = buffer.readUInt8(0);
    if (msgType === DEVICE_MSG_TYPE_CLIPBOARD) {
      if (buffer.length < 5) break;
      const textLength = buffer.readUInt32BE(1);
      if (textLength > MAX_CLIPBOARD_BYTES) {
        handlers.onError(
          `Clipboard payload too large: ${textLength} bytes (max ${MAX_CLIPBOARD_BYTES}), resetting buffer`
        );
        return Buffer.alloc(0);
      }
      if (buffer.length < 5 + textLength) break;
      handlers.onClipboard(buffer.toString("utf8", 5, 5 + textLength));
      buffer = buffer.subarray(5 + textLength);
    } else if (msgType === DEVICE_MSG_TYPE_ACK_CLIPBOARD) {
      if (buffer.length < DEVICE_MSG_ACK_CLIPBOARD_SIZE) break;
      buffer = buffer.subarray(DEVICE_MSG_ACK_CLIPBOARD_SIZE);
    } else {
      handlers.onError(`Unknown device message type: ${msgType}, resetting buffer`);
      return Buffer.alloc(0);
    }
  }
  return buffer;
}
var startDeviceMessageHandler = (session) => {
  if (!session.controlSocket) return;
  let messageBuffer = Buffer.alloc(0);
  session.controlSocket.on("data", (data) => {
    messageBuffer = consumeDeviceMessages(messageBuffer, data, {
      onClipboard: (text) => {
        session.clipboardContent = text;
      },
      onError: (message) => {
        console.error(`[scrcpy] [${session.serial}] ${message}`);
      }
    });
  });
};
var SESSION_OPTION_DEFAULTS = {
  maxSize: 1024,
  maxFps: 30,
  videoBitRate: 8e6,
  audio: false,
  audioSource: "output",
  audioDup: false,
  stayAwake: false
};
function sessionOptionsMatch(current, requested) {
  const keys = [
    "maxSize",
    "maxFps",
    "videoBitRate",
    "audio",
    "stayAwake",
    "screenOffTimeout"
  ];
  for (const key of keys) {
    const want = requested[key];
    if (want !== void 0 && (current[key] ?? SESSION_OPTION_DEFAULTS[key]) !== want) {
      return false;
    }
  }
  if ((requested.audio ?? false) && (current.audio ?? false)) {
    for (const key of ["audioSource", "audioDup"]) {
      const want = requested[key];
      if (want !== void 0 && (current[key] ?? SESSION_OPTION_DEFAULTS[key]) !== want) {
        return false;
      }
    }
  }
  return true;
}
function watchServerExit(server) {
  let onExit = null;
  const exited = new Promise((resolve2) => {
    if (server.exit) {
      resolve2();
      return;
    }
    onExit = resolve2;
    server.process.once("exit", onExit);
  });
  return {
    exited,
    dispose: () => {
      if (onExit) server.process.removeListener("exit", onExit);
    }
  };
}
var LaunchError = class extends Error {
  launch;
  // Whether the launcher never got the server running (launcherFailedToStart),
  // judged before killServer: a killed server would look the same.
  launcherFailed;
  constructor(message, launch, launcherFailed, options) {
    super(message, options);
    this.launch = launch;
    this.launcherFailed = launcherFailed;
  }
};
async function launchAndConnect(s, serverPath, options, launch) {
  await pushScrcpyServer(s, serverPath);
  const port = SCRCPY_SERVER_PORT;
  const scid = generateScid();
  await setupPortForwarding(s, port, scid);
  let serverProcess;
  try {
    serverProcess = await startScrcpyServer(s, scid, options, launch);
  } catch (err) {
    await removePortForwarding(s, port);
    throw err;
  }
  const connectTimeout = 1e4;
  const retryInterval = 100;
  const deadline = Date.now() + connectTimeout;
  let socket = null;
  let lastError = null;
  while (Date.now() < deadline) {
    try {
      socket = await connectAndVerify(port, 2e3);
      break;
    } catch (err) {
      lastError = err;
      if (serverProcess.exit) {
        break;
      }
      await new Promise((resolve2) => setTimeout(resolve2, retryInterval));
    }
  }
  if (!socket) {
    const failure = new LaunchError(
      formatConnectFailure(port, connectTimeout, serverProcess, launch),
      launch,
      launch === "launcher" && launcherFailedToStart(serverProcess),
      { cause: lastError }
    );
    await killServer(s, scid);
    try {
      await removePortForwarding(s, port);
    } catch {
    }
    throw failure;
  }
  return { port, scid, serverProcess, socket, launch };
}
async function startSession(serial, options = {}) {
  const serverPath = findScrcpyServer();
  if (!serverPath) {
    throw new Error(
      "scrcpy-server not found. Install scrcpy or set SCRCPY_SERVER_PATH environment variable."
    );
  }
  const s = await resolveSerial(serial);
  if (hasActiveSession(s)) {
    const existing = sessions.get(s);
    if (sessionOptionsMatch(existing.options, options)) {
      return existing;
    }
    await stopSession(s);
  }
  const useLauncher = launcherEnabled() && await pushLauncher(s);
  let launched;
  try {
    launched = await launchAndConnect(s, serverPath, options, useLauncher ? "launcher" : "direct");
  } catch (err) {
    if (!(err instanceof LaunchError && err.launcherFailed)) {
      throw err;
    }
    console.error(
      `[scrcpy] The launcher did not start the server on ${s}, retrying without it:`,
      err.message
    );
    launched = await launchAndConnect(s, serverPath, options, "direct");
  }
  const { port, scid, serverProcess, socket, launch } = launched;
  const version2 = detectScrcpyVersion();
  let session = null;
  let audioSocket = null;
  try {
    if (options.audio) {
      let lastAudioError = null;
      const audioConnectDeadline = Date.now() + 5e3;
      while (Date.now() < audioConnectDeadline) {
        try {
          const remaining = audioConnectDeadline - Date.now();
          if (remaining <= 0) break;
          audioSocket = await connectToServer(port, remaining);
          break;
        } catch (err) {
          lastAudioError = err;
          await new Promise((resolve2) => setTimeout(resolve2, 100));
        }
      }
      if (audioSocket) {
        audioSocket.pause();
      } else {
        console.error(
          `[scrcpy] Failed to connect audio socket on port ${port} for device ${s}: ${lastAudioError?.message ?? "timeout"}`
        );
      }
    }
    let controlSocket = null;
    let lastControlError = null;
    const controlConnectDeadline = Date.now() + 5e3;
    while (Date.now() < controlConnectDeadline) {
      try {
        const remaining = controlConnectDeadline - Date.now();
        if (remaining <= 0) break;
        controlSocket = await connectToServer(port, remaining);
        break;
      } catch (err) {
        lastControlError = err;
        await new Promise((resolve2) => setTimeout(resolve2, 100));
      }
    }
    if (!controlSocket) {
      socket.destroy();
      audioSocket?.destroy();
      throw new Error(
        `Failed to connect control socket on port ${port} for device ${s} within timeout`,
        { cause: lastControlError }
      );
    }
    let nativeSize = null;
    try {
      nativeSize = await getScreenSize(s);
    } catch (err) {
      console.error(
        `[scrcpy] Could not read native size for ${s} via wm size:`,
        err.message
      );
    }
    let videoAvailable = true;
    let frameSize;
    let overflow = Buffer.alloc(0);
    try {
      const meta = await receiveDeviceMeta(socket, port, videoMetaLayout(version2));
      frameSize = { width: meta.width, height: meta.height };
      overflow = meta.overflow;
    } catch (err) {
      videoAvailable = false;
      frameSize = nativeSize ?? { width: 0, height: 0 };
      console.error(
        `[scrcpy] Device metadata not received for ${s}; continuing without video (screenshots will use adb screencap):`,
        err.message
      );
      socket.destroy();
    }
    let audioAvailable = false;
    let audioCodec = null;
    let audioOverflow = Buffer.alloc(0);
    if (audioSocket) {
      try {
        const audioMeta = await receiveAudioHeader(audioSocket, port);
        audioOverflow = audioMeta.overflow;
        if (audioMeta.header.kind === "codec" && audioMeta.header.codec === "raw") {
          audioAvailable = true;
          audioCodec = "raw";
        } else if (audioMeta.header.kind === "disabled") {
          console.error(
            `[scrcpy] Audio unavailable for ${s} (Android < 11 or capture failed); continuing without audio.`
          );
        } else if (audioMeta.header.kind === "error") {
          console.error(
            `[scrcpy] Audio configuration error for ${s}; continuing without audio.`
          );
        } else {
          console.error(
            `[scrcpy] Unknown audio header for ${s}: ${audioMeta.header.id?.toString(16) ?? "n/a"}; continuing without audio.`
          );
        }
      } catch (err) {
        console.error(
          `[scrcpy] Audio header read failed for ${s}:`,
          err.message
        );
      }
      if (!audioAvailable && audioSocket) {
        audioSocket.destroy();
        audioSocket = null;
      }
    }
    if (!nativeSize) {
      nativeSize = videoAvailable ? frameSize : { width: 0, height: 0 };
    }
    nativeSize = orientToFrame(nativeSize, frameSize);
    console.error(
      `[scrcpy] Frame size ${frameSize.width}x${frameSize.height}, native size ${nativeSize.width}x${nativeSize.height}` + (videoAvailable ? "" : " (video unavailable)") + (audioAvailable ? " (audio raw)" : options.audio ? " (audio unavailable)" : "")
    );
    session = {
      serial: s,
      scid,
      controlSocket,
      videoSocket: videoAvailable ? socket : null,
      audioSocket: audioAvailable ? audioSocket : null,
      videoProcess: null,
      frameBuffer: null,
      screenSize: nativeSize,
      frameSize,
      videoAvailable,
      audioAvailable,
      audioCodec,
      clipboardContent: null,
      options,
      viewerProcess: null
    };
    const currentSession = session;
    sessions.set(s, currentSession);
    if (videoAvailable) {
      const exitWatch = watchServerExit(serverProcess);
      try {
        await Promise.race([
          startVideoStream(currentSession, socket, overflow),
          exitWatch.exited
        ]);
      } catch (err) {
        const msg = `[scrcpy] Video stream failed for ${s}, session partially ready:`;
        console.error(msg, err.message);
      } finally {
        exitWatch.dispose();
      }
      const exit = serverProcess.exit;
      if (exit && !currentSession.frameBuffer) {
        throw new Error(
          formatServerExitAfterConnect({ stderr: serverProcess.stderr, exit }, launch)
        );
      }
    }
    if (audioAvailable && audioSocket) {
      startAudioHub(s, audioSocket, audioOverflow);
    }
    controlSocket.on("close", () => {
      currentSession.controlSocket = null;
    });
    controlSocket.on("error", (err) => {
      console.error(`[scrcpy] Control socket error for ${s}:`, err.message);
      currentSession.controlSocket = null;
    });
    startDeviceMessageHandler(currentSession);
    return currentSession;
  } catch (err) {
    if (session) {
      if (session.videoProcess) {
        const decoder = session.videoProcess;
        session.videoProcess = null;
        stopDecoder(decoder);
      }
      session.controlSocket?.destroy();
      sessions.delete(s);
    }
    socket.destroy();
    audioSocket?.destroy();
    stopAudioHub(s);
    await killServer(s, scid);
    await removePortForwarding(s, port);
    throw err;
  }
}
var DECODER_STOP_GRACE_MS = 2e3;
function stopDecoder(proc, graceMs = DECODER_STOP_GRACE_MS) {
  if (proc.exitCode !== null || proc.signalCode !== null) return;
  const timer = setTimeout(() => {
    if (proc.exitCode === null && proc.signalCode === null) {
      console.error(`[scrcpy] ffmpeg did not exit within ${graceMs}ms, killing it`);
      proc.kill("SIGKILL");
    }
  }, graceMs);
  timer.unref();
  proc.once("exit", () => clearTimeout(timer));
  proc.stdin?.destroy();
  proc.kill();
}
async function stopSession(serial) {
  const s = await resolveSerial(serial);
  const session = sessions.get(s);
  if (!session) {
    return;
  }
  if (session.videoSocket) {
    session.videoSocket.destroy();
    session.videoSocket = null;
  }
  if (session.audioSocket) {
    session.audioSocket.destroy();
    session.audioSocket = null;
  }
  if (session.controlSocket) {
    session.controlSocket.destroy();
    session.controlSocket = null;
  }
  if (session.videoProcess) {
    const decoder = session.videoProcess;
    session.videoProcess = null;
    stopDecoder(decoder);
  }
  stopAudioHub(s);
  if (session.viewerProcess && !session.viewerProcess.killed) {
    session.viewerProcess.kill();
  }
  session.viewerProcess = null;
  await killServer(s, session.scid);
  await removePortForwarding(s, SCRCPY_SERVER_PORT);
  sessions.delete(s);
}

// src/utils/mjpeg.ts
import http from "http";
import { spawn as spawn3, execFile as execFile2 } from "child_process";

// src/utils/process.ts
import { StringDecoder as StringDecoder2 } from "string_decoder";
function earlyExit(proc, graceMs) {
  if (proc.exitCode !== null || proc.signalCode !== null) {
    return Promise.resolve({ code: proc.exitCode, signal: proc.signalCode });
  }
  return new Promise((resolve2) => {
    const onExit = (code, signal) => {
      clearTimeout(timer);
      resolve2({ code, signal });
    };
    const timer = setTimeout(() => {
      proc.removeListener("exit", onExit);
      resolve2(null);
    }, graceMs);
    proc.once("exit", onExit);
  });
}
function describeExit2(exit) {
  return exit.signal ? `signal ${exit.signal}` : `exit code ${exit.code}`;
}
function outputTail(streams, maxChars = 4096) {
  let tail = "";
  const append = (text) => {
    if (!text) return;
    tail += text;
    if (tail.length > maxChars) {
      tail = tail.slice(tail.length - maxChars);
      if (/^[\uDC00-\uDFFF]/.test(tail)) tail = tail.slice(1);
    }
  };
  for (const stream of streams) {
    if (!stream) continue;
    const decoder = new StringDecoder2("utf8");
    stream.on("data", (chunk) => append(decoder.write(chunk)));
    stream.on("end", () => append(decoder.end()));
  }
  return () => tail.trim();
}

// src/utils/mjpeg.ts
var x11VisualIdPromise = null;
function resolveX11VisualId() {
  if (!x11VisualIdPromise) {
    x11VisualIdPromise = new Promise((resolve2) => {
      if (process.platform !== "linux" || !process.env.DISPLAY) {
        resolve2(null);
        return;
      }
      execFile2("xdpyinfo", (err, stdout) => {
        if (err) {
          resolve2(null);
          return;
        }
        const match = stdout.match(/default visual id:\s*(0x[0-9a-fA-F]+)/);
        resolve2(match ? String(parseInt(match[1], 16)) : null);
      });
    });
  }
  return x11VisualIdPromise;
}
var servers = /* @__PURE__ */ new Map();
var BOUNDARY = "scrcpy_frame";
var FRAME_INTERVAL_MS = 33;
function mjpegPart(frame) {
  const header = Buffer.from(
    `--${BOUNDARY}\r
Content-Type: image/jpeg\r
Content-Length: ${frame.length}\r
\r
`
  );
  return Buffer.concat([header, frame, Buffer.from("\r\n")]);
}
async function startMjpegServer(serial, port) {
  if (servers.has(serial)) stopMjpegServer(serial);
  const clients = /* @__PURE__ */ new Set();
  const server = http.createServer((_req, res) => {
    res.writeHead(200, {
      "Content-Type": `multipart/x-mixed-replace; boundary=${BOUNDARY}`,
      "Cache-Control": "no-cache",
      "Connection": "keep-alive"
    });
    clients.add(res);
    res.on("close", () => clients.delete(res));
    res.flushHeaders();
    const frame = getLatestFrame(serial);
    if (frame) {
      try {
        res.write(mjpegPart(frame));
      } catch (err) {
        console.error(`[mjpeg] Failed to write to client for ${serial}:`, err);
      }
    }
  });
  await new Promise((resolve2, reject) => {
    server.once("error", reject);
    server.listen(port, "127.0.0.1", () => {
      server.removeListener("error", reject);
      resolve2();
    });
  });
  let lastFrame = null;
  const intervalId = setInterval(() => {
    if (clients.size === 0) return;
    const frame = getLatestFrame(serial);
    if (!frame || frame === lastFrame) return;
    lastFrame = frame;
    const chunk = mjpegPart(frame);
    for (const res of clients) {
      try {
        res.write(chunk);
      } catch (err) {
        console.error(`[mjpeg] Failed to write to client for ${serial}:`, err);
        clients.delete(res);
      }
    }
  }, FRAME_INTERVAL_MS);
  server.on("error", (err) => {
    console.error(`[mjpeg] Server error for ${serial}:`, err);
    clearInterval(intervalId);
    for (const res of clients) {
      try {
        res.end();
      } catch (e) {
        console.error(`[mjpeg] Failed to end client for ${serial}:`, e);
      }
    }
    server.close((closeErr) => {
      if (closeErr) console.error(`[mjpeg] Failed to close server for ${serial}:`, closeErr);
    });
    servers.delete(serial);
  });
  servers.set(serial, { server, clients, intervalId, port });
  return `http://127.0.0.1:${port}`;
}
var VIEWER_STARTUP_GRACE_MS = 1e3;
function hasViewerDisplay(env = process.env, platform = process.platform) {
  if (platform !== "linux") return true;
  return Boolean(env.DISPLAY || env.WAYLAND_DISPLAY || env.SDL_VIDEODRIVER);
}
var VIEWER_TITLE = "scrcpy-mcp";
function parseViewerWindows(tree) {
  const line = new RegExp(
    `^\\s*(0x[0-9a-f]+) "${VIEWER_TITLE}":.*\\s\\d+x\\d+\\+(-?\\d+)\\+(-?\\d+)\\s+\\+(-?\\d+)\\+(-?\\d+)\\s*$`,
    "gm"
  );
  return [...tree.matchAll(line)].map((match) => {
    const [relX, relY, absX, absY] = match.slice(2).map(Number);
    const framed = relX !== absX || relY !== absY;
    return {
      id: match[1],
      left: framed ? absX - relX : absX,
      top: framed ? absY - relY : absY
    };
  });
}
function execText(command, args) {
  return new Promise((resolve2) => {
    execFile2(command, args, { timeout: 2e3 }, (err, stdout) => resolve2(err ? null : stdout));
  });
}
async function viewerWindowPosition(pid) {
  if (process.platform !== "linux" || !process.env.DISPLAY) return null;
  const tree = await execText("xwininfo", ["-root", "-tree"]);
  if (!tree) return null;
  for (const window of parseViewerWindows(tree)) {
    const owner = await execText("xprop", ["-id", window.id, "_NET_WM_PID"]);
    if (owner?.match(/=\s*(\d+)/)?.[1] === String(pid)) {
      return { left: window.left, top: window.top };
    }
  }
  return null;
}
var viewerRestarts = /* @__PURE__ */ new Map();
function restartStreamViewer(serial) {
  const previous = viewerRestarts.get(serial) ?? Promise.resolve();
  const next = previous.then(async () => {
    const session = getSession(serial);
    const port = getMjpegPort(serial);
    const viewer = session?.viewerProcess;
    if (!viewer || viewer.killed || port === null) return;
    const position = viewer.pid ? await viewerWindowPosition(viewer.pid) : null;
    const unchanged = getSession(serial) === session && session.viewerProcess === viewer && getMjpegPort(serial) === port;
    if (!unchanged) return;
    const result = await startStreamViewer(serial, `http://127.0.0.1:${port}`, position ?? void 0);
    if (!result.opened) {
      console.error(`[viewer] Could not reopen the viewer for ${serial} after a rotation: ${result.reason}`);
    }
  });
  const settled = next.catch((error) => {
    console.error(`[viewer] Reopening the viewer for ${serial} failed:`, error.message);
  });
  viewerRestarts.set(serial, settled);
  void settled.then(() => {
    if (viewerRestarts.get(serial) === settled) viewerRestarts.delete(serial);
  });
  return settled;
}
onFrameSizeChange((serial) => {
  void restartStreamViewer(serial);
});
async function startStreamViewer(serial, url, position) {
  const session = getSession(serial);
  if (!session) return { opened: false, reason: "no scrcpy session for this device" };
  if (session.viewerProcess && !session.viewerProcess.killed) {
    session.viewerProcess.kill();
  }
  session.viewerProcess = null;
  if (!hasViewerDisplay()) {
    return {
      opened: false,
      reason: "no display on this host (DISPLAY and WAYLAND_DISPLAY are unset)"
    };
  }
  const visualId = await resolveX11VisualId();
  const viewer = spawn3(findFfplay(), [
    "-window_title",
    VIEWER_TITLE,
    ...position ? ["-left", String(position.left), "-top", String(position.top)] : [],
    "-loglevel",
    "error",
    "-f",
    "mpjpeg",
    // MIME multipart-JPEG demuxer (multipart/x-mixed-replace)
    "-fflags",
    "nobuffer",
    // low latency: don't buffer input
    "-flags",
    "low_delay",
    "-framedrop",
    // drop late frames to stay current on a live stream
    url
  ], {
    stdio: ["ignore", "ignore", "pipe"],
    env: {
      ...process.env,
      ...visualId ? { SDL_VIDEO_X11_VISUALID: visualId } : {}
    }
  });
  const stderr = outputTail([viewer.stderr]);
  const spawned = await new Promise((resolve2) => {
    viewer.once("spawn", () => resolve2(null));
    viewer.once("error", (err) => resolve2(err));
  });
  viewer.on("error", (err) => {
    console.error(`[viewer] ffplay error for ${serial}:`, err.message);
  });
  if (spawned) {
    return { opened: false, reason: `ffplay could not be started: ${spawned.message}` };
  }
  session.viewerProcess = viewer;
  viewer.on("exit", () => {
    if (session.viewerProcess === viewer) {
      session.viewerProcess = null;
    }
  });
  const exit = await earlyExit(viewer, VIEWER_STARTUP_GRACE_MS);
  if (exit) {
    const output = stderr();
    return {
      opened: false,
      reason: `ffplay exited right after starting (${describeExit2(exit)})` + (output ? `: ${output}` : "")
    };
  }
  return { opened: true };
}
function stopMjpegServer(serial) {
  const entry = servers.get(serial);
  if (!entry) return false;
  clearInterval(entry.intervalId);
  for (const res of entry.clients) {
    try {
      res.end();
    } catch (err) {
      console.error(`[mjpeg] Failed to end client for ${serial}:`, err);
    }
  }
  entry.server.close();
  const session = getSession(serial);
  if (session) {
    if (session.viewerProcess && !session.viewerProcess.killed) {
      session.viewerProcess.kill();
    }
    session.viewerProcess = null;
  }
  servers.delete(serial);
  return true;
}
function isMjpegServerRunning(serial) {
  return servers.has(serial);
}
function getMjpegPort(serial) {
  return servers.get(serial)?.port ?? null;
}

// src/tools/session.ts
function registerSessionTools(server) {
  server.registerTool(
    "start_session",
    {
      description: "Start a scrcpy session for fast input control and screenshots. When a session is active, tap/swipe/text/screenshot are 10-50x faster. Requires scrcpy-server to be installed.",
      inputSchema: {
        serial: z.string().optional().describe("Device serial number"),
        maxSize: z.number().int().positive().optional().default(1024).describe("Max screen dimension in pixels (default 1024)"),
        maxFps: z.number().int().positive().optional().default(30).describe("Max frames per second (default 30)"),
        audio: z.boolean().optional().default(false).describe("Enable audio capture (opt-in; default false). The default source output mutes the device speakers while capturing."),
        audioSource: z.enum([
          "output",
          "playback",
          "mic",
          "mic-unprocessed",
          "mic-camcorder",
          "mic-voice-recognition",
          "mic-voice-communication",
          "voice-call",
          "voice-call-uplink",
          "voice-call-downlink",
          "voice-performance"
        ]).optional().default("output").describe("Audio source"),
        audioDup: z.boolean().optional().default(false).describe("Keep device playback audible when using playback source (Android 13+)"),
        stayAwake: z.boolean().optional().default(false).describe("Keep the device on while the session lasts (scrcpy --stay-awake). Only applies while the device is plugged in; the original setting is restored when the session ends."),
        screenOffTimeout: z.number().int().positive().optional().describe("Screen-off timeout in seconds to apply while the session lasts (scrcpy --screen-off-timeout). Works on battery too, unlike stayAwake. Needs scrcpy 2.5+; the original timeout is restored when the session ends.")
      },
      outputSchema: {
        status: z.string().describe("Session status (e.g. 'connected')"),
        serial: z.string().describe("Resolved device serial"),
        screenSize: z.object({
          width: z.number().int().describe("Native display width"),
          height: z.number().int().describe("Native display height")
        }).describe("Native display resolution in the device's current orientation (width and height swap when it rotates; when videoAvailable is false the rotation cannot be detected and this stays the natural-orientation size) \u2014 tap/swipe use these native coordinates, matching ui_dump / ui_find_element bounds directly (no scaling)"),
        videoAvailable: z.boolean().describe("Whether the scrcpy video stream is up. When false, the session still works for input/clipboard but screenshots fall back to adb screencap."),
        audioAvailable: z.boolean().describe("Whether audio capture is active. When false, audio was unavailable (Android < 11 or capture failure)."),
        message: z.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Start scrcpy Session",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({
      serial,
      maxSize,
      maxFps,
      audio,
      audioSource,
      audioDup,
      stayAwake,
      screenOffTimeout
    }) => {
      try {
        const s = await resolveSerial(serial);
        const session = await startSession(s, {
          maxSize,
          maxFps,
          audio,
          audioSource,
          audioDup,
          stayAwake,
          screenOffTimeout
        });
        const structured = {
          status: "connected",
          serial: s,
          screenSize: session.screenSize,
          videoAvailable: session.videoAvailable,
          audioAvailable: session.audioAvailable,
          message: session.videoAvailable ? "scrcpy session active. Input and screenshots will use the fast path." : "scrcpy session active for input, but the video stream is unavailable on this device; screenshots will fall back to adb screencap."
        };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to start scrcpy session: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "stop_session",
    {
      description: "Stop the active scrcpy session. Tools will fall back to ADB commands.",
      inputSchema: {
        serial: z.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z.boolean().describe("Whether the session was stopped"),
        message: z.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Stop scrcpy Session",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        await stopSession(s);
        stopMjpegServer(s);
        const message = "scrcpy session stopped. Tools will use ADB fallback.";
        return {
          content: [{ type: "text", text: message }],
          structuredContent: { success: true, message }
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              error: true,
              message: `Failed to stop scrcpy session: ${err.message}`
            })
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "version",
    {
      description: "Report which scrcpy version is being used by the MCP server. The version always describes the scrcpy-server file the session pushes: it comes from the SCRCPY_SERVER_VERSION environment variable, or from the scrcpy client belonging to the same install as that server, or a built-in default.",
      inputSchema: {},
      outputSchema: {
        version: z.string().describe("Scrcpy version string (e.g. '4.0', '2.7')"),
        source: z.enum(["env", "binary", "server-sibling", "package-manager", "default"]).describe("Which rung resolved the install: 'env' (SCRCPY_SERVER_VERSION env var), 'binary' (the scrcpy client found on PATH), 'server-sibling' (the client belonging to the server SCRCPY_SERVER_PATH names), 'package-manager' (the client of an install reported by dpkg/pacman/rpm/apk/brew), or 'default' (built-in constant)")
      },
      annotations: {
        title: "Scrcpy Version",
        readOnlyHint: true,
        openWorldHint: false
      }
    },
    async () => {
      const { version: version2, source } = detectScrcpyVersionInfo();
      return {
        content: [{ type: "text", text: `${version2} (source: ${source})` }],
        structuredContent: { version: version2, source }
      };
    }
  );
}

// src/tools/device.ts
import { z as z2 } from "zod";
var ROTATE_WAIT_MS = 3e3;
var requireActiveSession = (serial, toolName) => {
  if (!hasActiveSession(serial)) {
    return {
      error: true,
      message: `${toolName} requires an active scrcpy session for device ${serial}. Start a session first with start_session.`
    };
  }
  return null;
};
var actionOutputSchema = {
  success: z2.boolean().describe("Whether the action succeeded"),
  message: z2.string().describe("Human-readable description of the result")
};
function actionOk(message, extra = {}) {
  return {
    content: [{ type: "text", text: message }],
    structuredContent: { success: true, message, ...extra }
  };
}
function toolError(message, extra = {}) {
  return {
    content: [{
      type: "text",
      text: JSON.stringify({ error: true, message, ...extra })
    }],
    isError: true
  };
}
var MOBILE_DATA_INTERFACE = /^(rmnet|rev_rmnet|ccmni|v4-|pdp|seth_|ppp)/;
function pickWifiIp(ipAddrOutput) {
  const addresses = [...ipAddrOutput.matchAll(/^\d+:\s+(\S+)\s+inet\s+(\d+\.\d+\.\d+\.\d+)\//gm)].map((match) => ({ iface: match[1], ip: match[2] }));
  const wifi = addresses.find((address) => /^wlan\d*$/.test(address.iface));
  if (wifi) return wifi.ip;
  const other = addresses.find(
    (address) => address.iface !== "lo" && !MOBILE_DATA_INTERFACE.test(address.iface)
  );
  return other?.ip ?? null;
}
function adbConnectSucceeded(output) {
  return /^(already )?connected to /m.test(output);
}
function connectWifiMessage(address, usbSerial, sessionStopped) {
  return `Connected to ${address} over Wi-Fi. It is now safe to unplug the USB cable: the device stays reachable at "${address}", so use it as serial from now on. Once unplugged, the USB serial "${usbSerial}" disappears from device_list.` + (sessionStopped ? ` The scrcpy session was stopped to make the switch; start a new one with serial "${address}".` : "");
}
var WIFI_CONNECT_TIMEOUT_MS = 15e3;
var WIFI_CONNECT_RETRY_MS = 1e3;
function sleep(ms) {
  return new Promise((resolve2) => setTimeout(resolve2, ms));
}
async function connectOverWifi(address) {
  const deadline = Date.now() + WIFI_CONNECT_TIMEOUT_MS;
  let last;
  for (; ; ) {
    try {
      const { stdout, stderr } = await execAdb(["connect", address], 5e3);
      last = (stdout + stderr).trim();
      if (adbConnectSucceeded(last)) {
        const { stdout: state } = await execAdb(["-s", address, "get-state"], 5e3);
        if (state.trim() === "device") return;
        last = `${address} is ${state.trim()}`;
      }
    } catch (error) {
      last = error.message;
    }
    if (Date.now() >= deadline) {
      throw new Error(`could not connect to ${address} within ${WIFI_CONNECT_TIMEOUT_MS / 1e3} s: ${last}`);
    }
    await sleep(WIFI_CONNECT_RETRY_MS);
  }
}
function registerDeviceTools(server) {
  server.registerTool(
    "device_list",
    {
      description: "List all connected Android devices with their serial numbers, state, and model",
      inputSchema: {},
      outputSchema: {
        count: z2.number().int().describe("Number of connected devices"),
        devices: z2.array(
          z2.object({
            serial: z2.string().describe("Device serial number"),
            state: z2.string().describe("Connection state (device, unauthorized, offline, ...)"),
            model: z2.string().optional().describe("Device model"),
            product: z2.string().optional().describe("Product name"),
            transportId: z2.string().optional().describe("ADB transport id")
          })
        ).describe("Connected devices")
      },
      annotations: {
        title: "List Devices",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async () => {
      const devices = await getDevices();
      const structured = { count: devices.length, devices };
      return {
        content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
        structuredContent: structured
      };
    }
  );
  server.registerTool(
    "device_info",
    {
      description: "Get detailed info about a device: model, Android version, screen size, SDK level, battery level",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number. If omitted, uses the only connected device.")
      },
      outputSchema: {
        serial: z2.string().describe("Resolved device serial"),
        model: z2.string().nullable().describe("Device model"),
        brand: z2.string().nullable().describe("Device brand"),
        manufacturer: z2.string().nullable().describe("Device manufacturer"),
        androidVersion: z2.string().nullable().describe("Android release version"),
        sdkLevel: z2.number().int().nullable().describe("Android SDK API level"),
        screenWidth: z2.number().int().describe("Screen width in pixels"),
        screenHeight: z2.number().int().describe("Screen height in pixels"),
        batteryLevel: z2.number().int().nullable().describe("Battery level percentage")
      },
      annotations: {
        title: "Device Info",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        const [model, brand, manufacturer, version2, sdk, screenSize, battery] = await Promise.all([
          getDeviceProperty(s, "ro.product.model"),
          getDeviceProperty(s, "ro.product.brand"),
          getDeviceProperty(s, "ro.product.manufacturer"),
          getDeviceProperty(s, "ro.build.version.release"),
          getDeviceProperty(s, "ro.build.version.sdk"),
          getScreenSize(s),
          execAdbShell(s, "dumpsys battery")
        ]);
        const batteryMatch = battery.match(/level:\s*(\d+)/);
        const batteryLevel = batteryMatch ? parseInt(batteryMatch[1], 10) : null;
        const info = {
          serial: s,
          model: model || null,
          brand: brand || null,
          manufacturer: manufacturer || null,
          androidVersion: version2 || null,
          sdkLevel: sdk ? parseInt(sdk, 10) : null,
          screenWidth: screenSize.width,
          screenHeight: screenSize.height,
          batteryLevel
        };
        return {
          content: [{ type: "text", text: JSON.stringify(info, null, 2) }],
          structuredContent: info
        };
      } catch (error) {
        const err = error;
        return toolError(`Failed to get device info: ${err.message}`);
      }
    }
  );
  server.registerTool(
    "screen_on",
    {
      description: "Wake the device screen (turn screen on)",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Turn Screen On",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          sendControlMessage(s, serializeSetDisplayPower(true));
          return actionOk(`Screen turned on for device ${s} (via scrcpy)`);
        }
        await execAdbShell(s, "input keyevent KEYCODE_WAKEUP");
        return actionOk(`Screen turned on for device ${s}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to turn screen on: ${err.message}`);
      }
    }
  );
  server.registerTool(
    "screen_off",
    {
      description: "Turn the device screen off",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Turn Screen Off",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          sendControlMessage(s, serializeSetDisplayPower(false));
          return actionOk(`Screen turned off for device ${s} (via scrcpy)`);
        }
        await execAdbShell(s, "input keyevent KEYCODE_SLEEP");
        return actionOk(`Screen turned off for device ${s}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to turn screen off: ${err.message}`);
      }
    }
  );
  server.registerTool(
    "connect_wifi",
    {
      description: "Enable WiFi ADB and connect to the device wirelessly. Returns the connection address, to pass as serial from then on. The device must be on Wi-Fi and plugged in over USB. When it returns, the Wi-Fi connection is already up, so the USB cable can be unplugged right away; tell the user. After unplugging, this device's USB entry leaves device_list and it stays listed at the returned address. Switching ADB to Wi-Fi restarts it on the device, so an active scrcpy session is stopped first; start a new one with the returned address.",
      inputSchema: {
        port: z2.number().int().optional().default(5555).describe("TCP port for ADB connection (default: 5555)"),
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z2.boolean().describe("Whether the wireless connection was established"),
        address: z2.string().optional().describe("The host:port the device was connected on; use it as serial"),
        sessionStopped: z2.boolean().optional().describe("Whether a scrcpy session was stopped to make the switch"),
        message: z2.string().describe("Human-readable description of the result")
      },
      annotations: {
        title: "Connect over Wi-Fi",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ port, serial }) => {
      let sessionStopped = false;
      try {
        const s = await resolveSerial(serial);
        const ip = pickWifiIp(await execAdbShell(s, "ip -4 -o addr"));
        if (!ip) {
          return toolError("Could not determine device IP address. Ensure the device is connected to WiFi.");
        }
        const address = `${ip}:${port}`;
        if (getSession(s) !== void 0) {
          await stopSession(s);
          stopMjpegServer(s);
          sessionStopped = true;
        }
        await execAdb(["-s", s, "tcpip", String(port)], 1e4);
        try {
          await waitForAdbdRestart(s);
        } catch (error) {
          console.error(`[connect_wifi] ${s} did not come back over USB: ${error.message}`);
        }
        await connectOverWifi(address);
        const message = connectWifiMessage(address, s, sessionStopped);
        return actionOk(message, { address, sessionStopped });
      } catch (error) {
        const err = error;
        if (!sessionStopped) return toolError(`Failed to connect via WiFi: ${err.message}`);
        return toolError(
          `Failed to connect via WiFi: ${err.message}. The scrcpy session was stopped before the switch; start it again with start_session.`,
          { sessionStopped }
        );
      }
    }
  );
  server.registerTool(
    "disconnect_wifi",
    {
      description: "Disconnect from a wireless ADB device",
      inputSchema: {
        address: z2.string().describe("Device address (e.g., 192.168.1.100:5555)")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Disconnect Wi-Fi",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ address }) => {
      try {
        await execAdb(["disconnect", address]);
        return actionOk(`Disconnected from ${address}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to disconnect from ${address}: ${err.message}`);
      }
    }
  );
  server.registerTool(
    "rotate_device",
    {
      description: "Rotate the device screen between portrait and landscape (requires active scrcpy session). When the session has video, it returns once the screen has turned, at most 3 s, and the message says if it did not (the app in front may be locked to one orientation); without video it returns as soon as the rotation is sent.",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Rotate Device",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      let s = "unknown";
      try {
        s = await resolveSerial(serial);
        const sessionError = requireActiveSession(s, "rotate_device");
        if (sessionError) {
          return toolError(sessionError.message);
        }
        const turned = getSession(s)?.videoSocket ? waitForFrameSizeChange(s, ROTATE_WAIT_MS) : null;
        sendControlMessage(s, serializeRotateDevice());
        if (!turned) return actionOk(`Rotation sent to ${s}`);
        const size = await turned;
        if (!size) {
          return actionOk(
            `Rotation sent to ${s}, but the screen did not change orientation within ${ROTATE_WAIT_MS / 1e3} s. The app in front may be locked to one orientation; take a screenshot to check.`
          );
        }
        return actionOk(`Device rotated for ${s}: the screen is now ${size.width > size.height ? "landscape" : "portrait"}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to rotate device: ${err.message}`, { serial: s || "unknown" });
      }
    }
  );
  server.registerTool(
    "expand_notifications",
    {
      description: "Expand the notification panel (requires active scrcpy session)",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Expand Notifications",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      let s = "unknown";
      try {
        s = await resolveSerial(serial);
        const sessionError = requireActiveSession(s, "expand_notifications");
        if (sessionError) {
          return toolError(sessionError.message);
        }
        sendControlMessage(s, serializeExpandNotificationPanel());
        return actionOk(`Notification panel expanded for ${s}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to expand notifications: ${err.message}`, { serial: s });
      }
    }
  );
  server.registerTool(
    "expand_settings",
    {
      description: "Expand the quick settings panel (requires active scrcpy session)",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Expand Quick Settings",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      let s = "unknown";
      try {
        s = await resolveSerial(serial);
        const sessionError = requireActiveSession(s, "expand_settings");
        if (sessionError) {
          return toolError(sessionError.message);
        }
        sendControlMessage(s, serializeExpandSettingsPanel());
        return actionOk(`Quick settings panel expanded for ${s}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to expand settings: ${err.message}`, { serial: s });
      }
    }
  );
  server.registerTool(
    "collapse_panels",
    {
      description: "Collapse all open panels (notification, settings) (requires active scrcpy session)",
      inputSchema: {
        serial: z2.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema,
      annotations: {
        title: "Collapse Panels",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      let s = "unknown";
      try {
        s = await resolveSerial(serial);
        const sessionError = requireActiveSession(s, "collapse_panels");
        if (sessionError) {
          return toolError(sessionError.message);
        }
        sendControlMessage(s, serializeCollapsePanels());
        return actionOk(`Panels collapsed for ${s}`);
      } catch (error) {
        const err = error;
        return toolError(`Failed to collapse panels: ${err.message}`, { serial: s });
      }
    }
  );
}

// src/tools/vision.ts
import { spawn as spawn4 } from "child_process";
import { z as z3 } from "zod";
var recordingSessions = /* @__PURE__ */ new Map();
var stoppingRecordings = /* @__PURE__ */ new Set();
var finishedRecordings = /* @__PURE__ */ new Map();
var recordingGenerations = /* @__PURE__ */ new Map();
function describeFinishedRecording(serial, finished) {
  if (finished.exit.code === 0) {
    return `Recording on device ${serial} had already ended on its own (time limit reached).`;
  }
  return `Recording on device ${serial} had already ended on its own with an error (${describeExit2(finished.exit)})` + (finished.output ? `: ${finished.output}` : "") + ".";
}
function shellQuote(value) {
  return `'${value.replace(/'/g, "'\\''")}'`;
}
function screenrecordPattern(remotePath) {
  const path6 = remotePath.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  return `^([^ ]*/)?screenrecord (.* )?${path6}$`;
}
var SCREEN_RECORD_FINISH_TIMEOUT_MS = 1e4;
async function stopScreenrecordOnDevice(serial, remotePath) {
  const deadline = Date.now() + SCREEN_RECORD_FINISH_TIMEOUT_MS;
  const pattern = shellQuote(screenrecordPattern(remotePath));
  await execAdbShell(
    serial,
    `p=$(pgrep -f ${pattern}); status=$?; [ "$status" -le 1 ] || exit "$status"; [ -z "$p" ] || kill -INT $p`,
    Math.max(1, deadline - Date.now())
  );
  for (; ; ) {
    const remaining = deadline - Date.now();
    if (remaining <= 0) return false;
    const state = await execAdbShell(
      serial,
      `pgrep -f ${pattern} >/dev/null; status=$?; if [ "$status" -eq 0 ]; then echo running; elif [ "$status" -eq 1 ]; then echo done; else exit "$status"; fi`,
      remaining
    );
    if (state === "done") return true;
    const pause = Math.min(250, deadline - Date.now());
    if (pause <= 0) return false;
    await new Promise((resolve2) => setTimeout(resolve2, pause));
  }
}
var SCREEN_RECORD_STARTUP_GRACE_MS = 1e3;
function registerVisionTools(server) {
  server.registerTool(
    "screenshot",
    {
      description: "Take a screenshot of the Android device screen. Returns the image as base64. With a scrcpy session, right after an input (tap, key, text, rotation, app start) it first waits for the screen to settle, at most 2 s, so the image shows the result of that input.",
      inputSchema: {
        serial: z3.string().optional().describe("Device serial number")
      },
      outputSchema: {
        mimeType: z3.string().describe("MIME type of the returned image"),
        encoding: z3.string().describe("Encoding of the image data in the content block"),
        source: z3.string().describe("Capture path used (scrcpy frame or adb screencap)")
      },
      annotations: {
        title: "Screenshot",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      const s = await resolveSerial(serial);
      const session = getSession(s);
      if (session && session.controlSocket && !session.controlSocket.destroyed) {
        await waitForScreenToSettle(s);
        const frame = getLatestFrame(s);
        if (frame && frame.length > 0) {
          return {
            content: [
              {
                type: "image",
                data: frame.toString("base64"),
                mimeType: "image/jpeg"
              }
            ],
            structuredContent: { mimeType: "image/jpeg", encoding: "base64", source: "scrcpy" }
          };
        }
      }
      const pngBuffer = await execAdbRaw(["-s", s, "exec-out", "screencap", "-p"]);
      return {
        content: [
          {
            type: "image",
            data: pngBuffer.toString("base64"),
            mimeType: "image/png"
          }
        ],
        structuredContent: { mimeType: "image/png", encoding: "base64", source: "adb" }
      };
    }
  );
  server.registerTool(
    "screen_record_start",
    {
      description: "Start recording the screen. Recording continues until screen_record_stop is called.",
      inputSchema: {
        serial: z3.string().optional().describe("Device serial number"),
        remotePath: z3.string().optional().default("/sdcard/scrcpy-mcp-recording.mp4").describe("Path on device to save recording"),
        duration: z3.number().optional().describe("Max recording duration in seconds (optional, device limit usually 180s)")
      },
      outputSchema: {
        success: z3.boolean().describe("Whether recording was started"),
        message: z3.string().describe("Human-readable status message"),
        remotePath: z3.string().optional().describe("Path on the device where the recording is saved")
      },
      annotations: {
        title: "Start Screen Recording",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ serial, remotePath, duration }) => {
      const s = await resolveSerial(serial);
      if (recordingSessions.has(s) || stoppingRecordings.has(s)) {
        const message2 = recordingSessions.has(s) ? `Recording already in progress for device ${s}` : `Recording on device ${s} is still stopping`;
        return {
          content: [{ type: "text", text: message2 }],
          structuredContent: { success: false, message: message2 }
        };
      }
      const args = ["-s", s, "shell", "screenrecord"];
      if (duration !== void 0) {
        args.push("--time-limit", String(duration));
      }
      args.push(remotePath);
      const proc = spawn4(ADB_PATH, args);
      const generation = (recordingGenerations.get(s) ?? 0) + 1;
      recordingGenerations.set(s, generation);
      const recording = { proc, remotePath, generation };
      recordingSessions.set(s, recording);
      finishedRecordings.delete(s);
      const forget = () => {
        if (recordingSessions.get(s) === recording) recordingSessions.delete(s);
      };
      const output = outputTail([proc.stdout, proc.stderr]);
      proc.on("close", (code, signal) => {
        if (recordingSessions.get(s) !== recording) return;
        recordingSessions.delete(s);
        finishedRecordings.set(s, {
          remotePath,
          exit: { code, signal },
          output: output(),
          proc,
          generation
        });
      });
      proc.stderr?.on("data", (data) => {
        console.error(`[screenrecord ${s}] ${data}`);
      });
      const spawnError = await new Promise((resolve2) => {
        proc.once("spawn", () => resolve2(null));
        proc.once("error", (err) => resolve2(err));
      });
      if (spawnError) {
        forget();
        console.error(`[screenrecord ${s}] Failed to start: ${spawnError.message}`);
        return {
          content: [
            {
              type: "text",
              text: `Failed to start recording on device ${s}: ${spawnError.message}`
            }
          ],
          isError: true
        };
      }
      const exit = await earlyExit(proc, SCREEN_RECORD_STARTUP_GRACE_MS);
      if (recording.stopped) {
        const message2 = `Recording on device ${s} was stopped by screen_record_stop while it was starting. Whatever it recorded is at ${remotePath}`;
        return {
          content: [{ type: "text", text: message2 }],
          structuredContent: { success: false, message: message2, remotePath }
        };
      }
      if (exit && exit.code !== 0) {
        forget();
        if (finishedRecordings.get(s)?.proc === proc) finishedRecordings.delete(s);
        const said = output();
        const message2 = `screenrecord failed on device ${s} (${describeExit2(exit)})` + (said ? `: ${said}` : "");
        return {
          content: [{ type: "text", text: message2 }],
          isError: true
        };
      }
      const message = exit ? `Recording on device ${s} already finished (time limit reached). Saved to ${remotePath}` : `Recording started on device ${s}. Will save to ${remotePath}`;
      return {
        content: [{ type: "text", text: message }],
        structuredContent: { success: true, message, remotePath }
      };
    }
  );
  server.registerTool(
    "screen_record_stop",
    {
      description: "Stop screen recording and optionally pull the file to the host.",
      inputSchema: {
        serial: z3.string().optional().describe("Device serial number"),
        pullToHost: z3.boolean().optional().default(false).describe("Pull the recording to the host machine"),
        localPath: z3.string().optional().describe("Local path to save recording (only if pullToHost is true)")
      },
      outputSchema: {
        success: z3.boolean().describe("Whether recording was stopped"),
        message: z3.string().describe("Human-readable status message"),
        localPath: z3.string().optional().describe("Host path the recording was pulled to, if requested")
      },
      annotations: {
        title: "Stop Screen Recording",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial, pullToHost, localPath }) => {
      const s = await resolveSerial(serial);
      const session = recordingSessions.get(s);
      let collected;
      if (session) {
        session.stopped = true;
        recordingSessions.delete(s);
        stoppingRecordings.add(s);
        const closed = new Promise((resolve2) => session.proc.once("close", () => resolve2()));
        try {
          const finishedWriting = await stopScreenrecordOnDevice(
            s,
            session.remotePath
          ).catch((error) => {
            console.error(`[screen_record_stop ${s}] Could not stop screenrecord on the device: ${error.message}`);
            return false;
          });
          session.proc.kill("SIGINT");
          await Promise.race([
            closed,
            new Promise((resolve2) => setTimeout(resolve2, 2e3))
          ]);
          collected = {
            remotePath: session.remotePath,
            exit: { code: 0, signal: null },
            output: "",
            stoppedByStop: true,
            finishedWriting,
            generation: session.generation
          };
        } finally {
          stoppingRecordings.delete(s);
        }
      } else {
        const finished = finishedRecordings.get(s);
        if (!finished) {
          const message2 = `No recording in progress for device ${s}`;
          return {
            content: [{ type: "text", text: message2 }],
            structuredContent: { success: false, message: message2 }
          };
        }
        finishedRecordings.delete(s);
        collected = finished;
      }
      const { remotePath } = collected;
      const summary = collected.stoppedByStop ? "Recording stopped" + (collected.finishedWriting === false ? " (could not confirm that screenrecord finished writing, so the file may not play)" : "") : describeFinishedRecording(s, collected).replace(/\.$/, "");
      if (pullToHost) {
        const targetPath = localPath || `./recording-${s}.mp4`;
        try {
          await execAdb(["-s", s, "pull", remotePath, targetPath]);
          const message2 = `${summary}; saved to ${targetPath}`;
          return {
            content: [{ type: "text", text: message2 }],
            structuredContent: { success: true, message: message2, localPath: targetPath }
          };
        } catch (error) {
          const err = error;
          const retryable = recordingGenerations.get(s) === collected.generation && !recordingSessions.has(s) && !finishedRecordings.has(s);
          if (retryable) finishedRecordings.set(s, collected);
          return {
            content: [
              {
                type: "text",
                text: `${summary}, but pulling it from ${remotePath} to ${targetPath} failed: ${err.message}` + (retryable ? ". Call screen_record_stop again to retry the pull." : "")
              }
            ],
            isError: true
          };
        }
      }
      const message = `${summary}. File saved on device at ${remotePath}`;
      return {
        content: [{ type: "text", text: message }],
        structuredContent: { success: true, message }
      };
    }
  );
}

// src/tools/input.ts
import { z as z4 } from "zod";
var KEYCODE_MAP = {
  HOME: 3,
  BACK: 4,
  CALL: 5,
  END_CALL: 6,
  VOLUME_UP: 24,
  VOLUME_DOWN: 25,
  POWER: 26,
  CAMERA: 27,
  ENTER: 66,
  DELETE: 67,
  TAB: 61,
  MENU: 82,
  APP_SWITCH: 187,
  DPAD_UP: 19,
  DPAD_DOWN: 20,
  DPAD_LEFT: 21,
  DPAD_RIGHT: 22,
  DPAD_CENTER: 23,
  WAKEUP: 224,
  SLEEP: 223,
  MEDIA_PLAY_PAUSE: 85,
  MEDIA_NEXT: 87,
  MEDIA_PREVIOUS: 88,
  BRIGHTNESS_UP: 221,
  BRIGHTNESS_DOWN: 220,
  NOTIFICATION: 83
};
var POINTER_ID_GENERIC_FINGER = BigInt(-2);
function escapeTextForShell(text) {
  return text.replace(/\\/g, "\\\\").replace(/"/g, '\\"').replace(/'/g, "\\'").replace(/ /g, "%s").replace(/\(/g, "\\(").replace(/\)/g, "\\)").replace(/\[/g, "\\[").replace(/\]/g, "\\]").replace(/\{/g, "\\{").replace(/\}/g, "\\}").replace(/\|/g, "\\|").replace(/;/g, "\\;").replace(/</g, "\\<").replace(/>/g, "\\>").replace(/&/g, "\\&").replace(/\*/g, "\\*").replace(/\?/g, "\\?").replace(/\$/g, "\\$").replace(/`/g, "\\`").replace(/!/g, "\\!");
}
function resolveKeycode(keycode) {
  if (typeof keycode === "number") {
    return keycode;
  }
  const upperKey = keycode.toUpperCase();
  if (KEYCODE_MAP[upperKey] !== void 0) {
    return KEYCODE_MAP[upperKey];
  }
  const parsed = parseInt(keycode, 10);
  if (isNaN(parsed)) {
    throw new Error(`Unknown keycode: ${keycode}`);
  }
  return parsed;
}
function sleep2(ms) {
  return new Promise((resolve2) => setTimeout(resolve2, ms));
}
function sendTouchEvent(serial, action, x, y, width, height, pressure) {
  const msg = serializeInjectTouchEvent(
    action,
    POINTER_ID_GENERIC_FINGER,
    x,
    y,
    width,
    height,
    pressure
  );
  sendControlMessage(serial, msg);
}
function nativeToFrame(serial, x, y) {
  const session = getSession(serial);
  if (!session) throw new Error(`No session for ${serial}`);
  const { width: nativeW, height: nativeH } = session.screenSize;
  const { width: frameW, height: frameH } = session.frameSize;
  return {
    x: Math.round(x * frameW / nativeW),
    y: Math.round(y * frameH / nativeH),
    width: frameW,
    height: frameH
  };
}
async function tapViaScrcpy(serial, x, y) {
  const { x: fx, y: fy, width, height } = nativeToFrame(serial, x, y);
  sendTouchEvent(serial, ACTION_DOWN, fx, fy, width, height, 1);
  await sleep2(10);
  sendTouchEvent(serial, ACTION_UP, fx, fy, width, height, 0);
}
async function swipeViaScrcpy(serial, x1, y1, x2, y2, duration) {
  const start = nativeToFrame(serial, x1, y1);
  const end = nativeToFrame(serial, x2, y2);
  const { width, height } = start;
  const steps = Math.max(2, Math.floor(duration / 16));
  const dx = (end.x - start.x) / steps;
  const dy = (end.y - start.y) / steps;
  const stepDelay = duration / steps;
  sendTouchEvent(serial, ACTION_DOWN, start.x, start.y, width, height, 1);
  await sleep2(stepDelay);
  for (let i = 1; i < steps; i++) {
    const x = Math.round(start.x + dx * i);
    const y = Math.round(start.y + dy * i);
    sendTouchEvent(serial, ACTION_MOVE, x, y, width, height, 1);
    await sleep2(stepDelay);
  }
  sendTouchEvent(serial, ACTION_UP, end.x, end.y, width, height, 0);
}
async function longPressViaScrcpy(serial, x, y, duration) {
  const { x: fx, y: fy, width, height } = nativeToFrame(serial, x, y);
  sendTouchEvent(serial, ACTION_DOWN, fx, fy, width, height, 1);
  await sleep2(duration);
  sendTouchEvent(serial, ACTION_UP, fx, fy, width, height, 0);
}
function scrollWheelAmounts(dx, dy) {
  return { hScroll: dx * 16, vScroll: dy === 0 ? 0 : -dy * 16 };
}
function scrollSwipeEnd(x, y, dx, dy, distance) {
  return {
    x: Math.max(0, Math.round(x - dx * distance)),
    y: Math.max(0, Math.round(y - dy * distance))
  };
}
async function scrollViaScrcpy(serial, x, y, dx, dy) {
  const { x: fx, y: fy, width, height } = nativeToFrame(serial, x, y);
  const { hScroll, vScroll } = scrollWheelAmounts(dx, dy);
  sendControlMessage(serial, serializeInjectScrollEvent(fx, fy, width, height, hScroll, vScroll));
}
async function keyEventViaScrcpy(serial, keycode) {
  sendControlMessage(serial, serializeInjectKeycode(ACTION_DOWN, keycode));
  await sleep2(10);
  sendControlMessage(serial, serializeInjectKeycode(ACTION_UP, keycode));
}
async function inputTextViaScrcpy(serial, text) {
  sendControlMessage(serial, serializeInjectText(text));
}
var actionOutputSchema2 = {
  success: z4.boolean().describe("Whether the input action was dispatched to the device"),
  message: z4.string().describe("Human-readable description of the action performed"),
  source: z4.enum(["scrcpy", "adb"]).describe("Mechanism that delivered the input (scrcpy session or adb)")
};
function actionOk2(message, source) {
  return {
    content: [{ type: "text", text: message }],
    structuredContent: { success: true, message, source }
  };
}
function actionError(message, extra = {}) {
  return {
    content: [{
      type: "text",
      text: JSON.stringify({ error: true, message, ...extra })
    }],
    isError: true
  };
}
function registerInputTools(server) {
  server.registerTool(
    "tap",
    {
      description: "Tap at the specified screen coordinates",
      inputSchema: {
        x: z4.number().int().nonnegative().describe("X coordinate"),
        y: z4.number().int().nonnegative().describe("Y coordinate"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Tap Screen",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ x, y, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await tapViaScrcpy(s, x, y);
            return actionOk2(`Tapped at (${x}, ${y})`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[tap] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        await execAdbShell(s, `input tap ${x} ${y}`);
        return actionOk2(`Tapped at (${x}, ${y})`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
  server.registerTool(
    "swipe",
    {
      description: "Perform a swipe gesture from one point to another",
      inputSchema: {
        x1: z4.number().int().nonnegative().describe("Start X coordinate"),
        y1: z4.number().int().nonnegative().describe("Start Y coordinate"),
        x2: z4.number().int().nonnegative().describe("End X coordinate"),
        y2: z4.number().int().nonnegative().describe("End Y coordinate"),
        duration: z4.number().int().positive().optional().default(300).describe("Duration in milliseconds"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Swipe Gesture",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ x1, y1, x2, y2, duration, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await swipeViaScrcpy(s, x1, y1, x2, y2, duration);
            return actionOk2(`Swiped from (${x1}, ${y1}) to (${x2}, ${y2}) in ${duration}ms`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[swipe] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        await execAdbShell(s, `input swipe ${x1} ${y1} ${x2} ${y2} ${duration}`);
        return actionOk2(`Swiped from (${x1}, ${y1}) to (${x2}, ${y2}) in ${duration}ms`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
  server.registerTool(
    "long_press",
    {
      description: "Perform a long press at the specified coordinates",
      inputSchema: {
        x: z4.number().int().nonnegative().describe("X coordinate"),
        y: z4.number().int().nonnegative().describe("Y coordinate"),
        duration: z4.number().int().positive().optional().default(500).describe("Duration in milliseconds"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Long Press",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ x, y, duration, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await longPressViaScrcpy(s, x, y, duration);
            return actionOk2(`Long pressed at (${x}, ${y}) for ${duration}ms`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[long_press] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        await execAdbShell(s, `input swipe ${x} ${y} ${x} ${y} ${duration}`);
        return actionOk2(`Long pressed at (${x}, ${y}) for ${duration}ms`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
  server.registerTool(
    "drag_drop",
    {
      description: "Perform a drag and drop gesture from one point to another. Uses input draganddrop on Android 8.0+ (API 26), falls back to swipe on older versions.",
      inputSchema: {
        startX: z4.number().int().nonnegative().describe("Start X coordinate"),
        startY: z4.number().int().nonnegative().describe("Start Y coordinate"),
        endX: z4.number().int().nonnegative().describe("End X coordinate"),
        endY: z4.number().int().nonnegative().describe("End Y coordinate"),
        duration: z4.number().int().positive().optional().default(300).describe("Duration in milliseconds"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Drag and Drop",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ startX, startY, endX, endY, duration, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await swipeViaScrcpy(s, startX, startY, endX, endY, duration);
            return actionOk2(`Dragged from (${startX}, ${startY}) to (${endX}, ${endY}) in ${duration}ms`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[drag_drop] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        const sdkStr = await getDeviceProperty(s, "ro.build.version.sdk");
        const sdkLevel = parseInt(sdkStr, 10);
        if (!isNaN(sdkLevel) && sdkLevel >= 26) {
          await execAdbShell(s, `input draganddrop ${startX} ${startY} ${endX} ${endY} ${duration}`);
          return actionOk2(`Dragged from (${startX}, ${startY}) to (${endX}, ${endY}) in ${duration}ms`, "adb");
        }
        console.error(`[drag_drop] SDK ${sdkLevel} < 26, using swipe fallback`);
        await execAdbShell(s, `input swipe ${startX} ${startY} ${endX} ${endY} ${duration}`);
        return actionOk2(`Dragged from (${startX}, ${startY}) to (${endX}, ${endY}) in ${duration}ms (swipe fallback)`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
  server.registerTool(
    "input_text",
    {
      description: "Type text into the currently focused input field",
      inputSchema: {
        text: z4.string().describe("Text to type"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Type Text",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ text, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await inputTextViaScrcpy(s, text);
            return actionOk2(`Typed: "${text}"`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[input_text] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        const escaped = escapeTextForShell(text);
        await execAdbShell(s, `input text "${escaped}"`);
        return actionOk2(`Typed: "${text}"`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
  server.registerTool(
    "key_event",
    {
      description: "Send a key event to the device. Supports keycodes like HOME, BACK, ENTER, VOLUME_UP, etc.",
      inputSchema: {
        keycode: z4.union([z4.string(), z4.number()]).describe("Keycode name (e.g., 'HOME', 'BACK') or numeric value"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Send Key Event",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ keycode, serial }) => {
      let code;
      try {
        code = resolveKeycode(keycode);
      } catch (error) {
        const err = error;
        return actionError(err.message, {
          hint: "Use a known keycode name (HOME, BACK, ENTER, VOLUME_UP, etc.) or a numeric value."
        });
      }
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await keyEventViaScrcpy(s, code);
            return actionOk2(`Sent key event: ${keycode} (${code})`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[key_event] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        await execAdbShell(s, `input keyevent ${code}`);
        return actionOk2(`Sent key event: ${keycode} (${code})`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
  server.registerTool(
    "scroll",
    {
      description: "Scroll at the specified position, like a mouse wheel: positive dy reveals the content below, negative dy the content above. dx and dy are scroll amounts in the -1 to 1 range (one wheel notch each way); without a session they become a short ADB swipe.",
      inputSchema: {
        x: z4.number().int().nonnegative().describe("X coordinate to scroll at"),
        y: z4.number().int().nonnegative().describe("Y coordinate to scroll at"),
        dx: z4.number().describe("Horizontal scroll amount (negative=left, positive=right: reveals the content to the right)"),
        dy: z4.number().describe("Vertical scroll amount (negative=up, positive=down: reveals the content below)"),
        serial: z4.string().optional().describe("Device serial number")
      },
      outputSchema: actionOutputSchema2,
      annotations: {
        title: "Scroll",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ x, y, dx, dy, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await scrollViaScrcpy(s, x, y, dx, dy);
            return actionOk2(`Scrolled at (${x}, ${y}) with delta (${dx}, ${dy})`, "scrcpy");
          } catch (error) {
            const err = error;
            console.error(`[scroll] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        const duration = 300;
        const distance = 100;
        const end = scrollSwipeEnd(x, y, dx, dy, distance);
        await execAdbShell(s, `input swipe ${x} ${y} ${end.x} ${end.y} ${duration}`);
        return actionOk2(`Scrolled at (${x}, ${y}) with delta (${dx}, ${dy})`, "adb");
      } catch (error) {
        const err = error;
        return actionError(err.message);
      }
    }
  );
}

// src/tools/apps.ts
import * as path4 from "path";
import * as fs5 from "fs";
import { z as z5 } from "zod";

// src/utils/apk.ts
import { open } from "fs/promises";
import { inflateRawSync } from "zlib";
var EOCD_SIGNATURE = 101010256;
var CENTRAL_ENTRY_SIGNATURE = 33639248;
var LOCAL_HEADER_SIGNATURE = 67324752;
var EOCD_MIN_SIZE = 22;
var MAX_ZIP_COMMENT = 65535;
var MANIFEST_ENTRY = "AndroidManifest.xml";
var MAX_MANIFEST_SIZE = 16 * 1024 * 1024;
var RES_XML_TYPE = 3;
var RES_STRING_POOL_TYPE = 1;
var RES_XML_START_ELEMENT_TYPE = 258;
var STRING_POOL_UTF8_FLAG = 1 << 8;
var NO_INDEX = 4294967295;
var TYPE_STRING = 3;
async function apkPackageName(apkPath) {
  const manifest = await readZipEntry(apkPath, MANIFEST_ENTRY);
  return manifest ? manifestPackageName(manifest) : null;
}
async function readZipEntry(zipPath, entryName) {
  const file = await open(zipPath, "r");
  try {
    const { size } = await file.stat();
    const read = async (position, length) => {
      const buffer = Buffer.alloc(length);
      const { bytesRead } = await file.read(buffer, 0, length, position);
      return buffer.subarray(0, bytesRead);
    };
    const tailLength = Math.min(size, EOCD_MIN_SIZE + MAX_ZIP_COMMENT);
    const tail = await read(size - tailLength, tailLength);
    let eocd = -1;
    for (let i = tail.length - EOCD_MIN_SIZE; i >= 0; i--) {
      if (tail.readUInt32LE(i) === EOCD_SIGNATURE) {
        eocd = i;
        break;
      }
    }
    if (eocd < 0) return null;
    const entryCount = tail.readUInt16LE(eocd + 10);
    const directorySize = tail.readUInt32LE(eocd + 12);
    const directoryOffset = tail.readUInt32LE(eocd + 16);
    const directory = await read(directoryOffset, directorySize);
    let at = 0;
    for (let n = 0; n < entryCount && at + 46 <= directory.length; n++) {
      if (directory.readUInt32LE(at) !== CENTRAL_ENTRY_SIGNATURE) return null;
      const method = directory.readUInt16LE(at + 10);
      const compressedSize = directory.readUInt32LE(at + 20);
      const uncompressedSize = directory.readUInt32LE(at + 24);
      const nameLength = directory.readUInt16LE(at + 28);
      const extraLength = directory.readUInt16LE(at + 30);
      const commentLength = directory.readUInt16LE(at + 32);
      const localOffset = directory.readUInt32LE(at + 42);
      const name = directory.toString("utf8", at + 46, at + 46 + nameLength);
      at += 46 + nameLength + extraLength + commentLength;
      if (name !== entryName) continue;
      if (uncompressedSize > MAX_MANIFEST_SIZE || compressedSize > MAX_MANIFEST_SIZE) return null;
      const local = await read(localOffset, 30);
      if (local.length < 30 || local.readUInt32LE(0) !== LOCAL_HEADER_SIGNATURE) return null;
      const dataOffset = localOffset + 30 + local.readUInt16LE(26) + local.readUInt16LE(28);
      const data = await read(dataOffset, compressedSize);
      if (method === 0) return data;
      if (method === 8) return inflateRawSync(data);
      return null;
    }
    return null;
  } finally {
    await file.close();
  }
}
function manifestPackageName(xml) {
  if (xml.length < 8 || xml.readUInt16LE(0) !== RES_XML_TYPE) return null;
  let strings = [];
  let at = xml.readUInt16LE(2);
  while (at + 8 <= xml.length) {
    const type = xml.readUInt16LE(at);
    const headerSize = xml.readUInt16LE(at + 2);
    const chunkSize = xml.readUInt32LE(at + 4);
    if (chunkSize < 8 || at + chunkSize > xml.length) return null;
    if (type === RES_STRING_POOL_TYPE) {
      strings = readStringPool(xml.subarray(at, at + chunkSize));
    } else if (type === RES_XML_START_ELEMENT_TYPE) {
      const ext = at + headerSize;
      if (strings[xml.readUInt32LE(ext + 4)] !== "manifest") return null;
      const attributeStart = xml.readUInt16LE(ext + 8);
      const attributeSize = xml.readUInt16LE(ext + 10);
      const attributeCount = xml.readUInt16LE(ext + 12);
      for (let i = 0; i < attributeCount; i++) {
        const attr = ext + attributeStart + i * attributeSize;
        if (xml.readUInt32LE(attr) !== NO_INDEX) continue;
        if (strings[xml.readUInt32LE(attr + 4)] !== "package") continue;
        const rawValue = xml.readUInt32LE(attr + 8);
        if (rawValue !== NO_INDEX) return strings[rawValue] ?? null;
        const dataType = xml.readUInt8(attr + 15);
        return dataType === TYPE_STRING ? strings[xml.readUInt32LE(attr + 16)] ?? null : null;
      }
      return null;
    }
    at += chunkSize;
  }
  return null;
}
function readStringPool(chunk) {
  const stringCount = chunk.readUInt32LE(8);
  const utf8 = (chunk.readUInt32LE(16) & STRING_POOL_UTF8_FLAG) !== 0;
  const stringsStart = chunk.readUInt32LE(20);
  const headerSize = chunk.readUInt16LE(2);
  const strings = [];
  for (let i = 0; i < stringCount; i++) {
    let at = stringsStart + chunk.readUInt32LE(headerSize + i * 4);
    if (utf8) {
      at += chunk[at] & 128 ? 2 : 1;
      let length = chunk[at];
      if (length & 128) {
        length = (length & 127) << 8 | chunk[at + 1];
        at += 2;
      } else {
        at += 1;
      }
      strings.push(chunk.toString("utf8", at, at + length));
    } else {
      let length = chunk.readUInt16LE(at);
      if (length & 32768) {
        length = (length & 32767) << 16 | chunk.readUInt16LE(at + 2);
        at += 4;
      } else {
        at += 2;
      }
      strings.push(chunk.toString("utf16le", at, at + length * 2));
    }
  }
  return strings;
}

// src/tools/apps.ts
function isValidPackageName(name) {
  return /^(?:[A-Za-z][A-Za-z0-9_]*)(?:\.(?:[A-Za-z][A-Za-z0-9_]*))+$/.test(name);
}
function isUninstallSuccess(output) {
  return !output.startsWith("Failure") && !output.includes("DELETE_FAILED");
}
function dataOk(structuredContent) {
  return {
    content: [{ type: "text", text: JSON.stringify(structuredContent) }],
    structuredContent
  };
}
function toolError2(message) {
  return {
    content: [{ type: "text", text: JSON.stringify({ error: true, message }) }],
    isError: true
  };
}
function registerAppTools(server) {
  server.registerTool(
    "app_start",
    {
      description: "Launch an app on the device. Uses scrcpy START_APP when a session is active for faster launch, falls back to ADB `am start`. Supports force-stop prefix (+) to stop the app before launching.",
      inputSchema: {
        packageName: z5.string().describe("Package name to launch (e.g., 'com.example.app'). Prefix with '+' to force-stop the app first (e.g., '+com.example.app')"),
        serial: z5.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z5.boolean().describe("Whether the app was launched"),
        message: z5.string().describe("Human-readable description of the result"),
        source: z5.string().optional().describe("Mechanism used to launch the app (scrcpy or adb)")
      },
      annotations: {
        title: "Launch App",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ packageName, serial }) => {
      try {
        const s = await resolveSerial(serial);
        const forceStop = packageName.startsWith("+");
        const actualPackageName = forceStop ? packageName.slice(1) : packageName;
        if (!actualPackageName) {
          return toolError2("Package name is required");
        }
        if (!isValidPackageName(actualPackageName)) {
          return toolError2(`Invalid package name: ${actualPackageName}`);
        }
        if (hasActiveSession(s)) {
          if (forceStop) {
            try {
              await execAdbShell(s, `am force-stop ${actualPackageName}`);
              console.error(`[app_start] Force-stopped ${actualPackageName}`);
            } catch {
            }
          }
          try {
            await startAppViaScrcpy(s, actualPackageName);
            return dataOk({
              success: true,
              message: forceStop ? `App force-stopped and started: ${actualPackageName}` : `App started: ${actualPackageName}`,
              source: "scrcpy"
            });
          } catch (error) {
            const err = error;
            console.error(`[app_start] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        if (forceStop) {
          try {
            await execAdbShell(s, `am force-stop ${actualPackageName}`);
            console.error(`[app_start] Force-stopped ${actualPackageName}`);
          } catch {
          }
        }
        await execAdbShell(s, `monkey -p ${actualPackageName} -c android.intent.category.LAUNCHER 1`);
        return dataOk({
          success: true,
          message: forceStop ? `App force-stopped and started: ${actualPackageName}` : `App started: ${actualPackageName}`,
          source: "adb"
        });
      } catch (error) {
        const err = error;
        return toolError2(err.message);
      }
    }
  );
  server.registerTool(
    "app_stop",
    {
      description: "Force-stop an app on the device.",
      inputSchema: {
        packageName: z5.string().describe("Package name to force-stop (e.g., 'com.example.app')"),
        serial: z5.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z5.boolean().describe("Whether the app was force-stopped"),
        message: z5.string().describe("Human-readable description of the result")
      },
      annotations: {
        title: "Force-Stop App",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ packageName, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (!isValidPackageName(packageName)) {
          return toolError2(`Invalid package name: ${packageName}`);
        }
        await execAdbShell(s, `am force-stop ${packageName}`);
        return dataOk({ success: true, message: `App stopped: ${packageName}` });
      } catch (error) {
        const err = error;
        return toolError2(err.message);
      }
    }
  );
  server.registerTool(
    "app_install",
    {
      description: "Install an APK file on the device from the host machine. Returns the package name the APK declares, for app_start and the other app tools.",
      inputSchema: {
        apkPath: z5.string().describe("Absolute path to the APK file on the host machine"),
        serial: z5.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z5.boolean().describe("Whether the APK installed successfully"),
        message: z5.string().describe("Install result or error output from adb"),
        packageName: z5.string().optional().describe("Package name the APK declares, when it could be read")
      },
      annotations: {
        title: "Install APK",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ apkPath, serial }) => {
      try {
        if (path4.extname(apkPath).toLowerCase() !== ".apk") {
          return toolError2("Invalid apkPath: invalid extension, must be a .apk file");
        }
        if (!path4.isAbsolute(apkPath)) {
          return toolError2("Invalid apkPath: must be an absolute path");
        }
        if (!fs5.existsSync(apkPath)) {
          return toolError2("Invalid apkPath: file does not exist");
        }
        const s = await resolveSerial(serial);
        const { stdout, stderr } = await execAdb(["-s", s, "install", "-r", apkPath]);
        const output = (stdout + stderr).trim();
        const success = output.includes("Success");
        if (!success) return dataOk({ success, message: output });
        const packageName = await apkPackageName(apkPath).catch((error) => {
          console.error(`[app_install] Could not read the package name of ${apkPath}: ${error.message}`);
          return null;
        });
        return dataOk({
          success,
          message: packageName ? `APK installed: ${apkPath} (package ${packageName})` : `APK installed: ${apkPath}`,
          ...packageName ? { packageName } : {}
        });
      } catch (error) {
        const err = error;
        return toolError2(err.message);
      }
    }
  );
  server.registerTool(
    "app_uninstall",
    {
      description: "Uninstall an app from the device.",
      inputSchema: {
        packageName: z5.string().describe("Package name to uninstall (e.g., 'com.example.app')"),
        serial: z5.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z5.boolean().describe("Whether the app was uninstalled"),
        message: z5.string().describe("Uninstall result or error output from adb")
      },
      annotations: {
        title: "Uninstall App",
        readOnlyHint: false,
        destructiveHint: true,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ packageName, serial }) => {
      try {
        if (!isValidPackageName(packageName)) {
          return toolError2(`Invalid package name: ${packageName}`);
        }
        const s = await resolveSerial(serial);
        const { stdout, stderr } = await execAdb(["-s", s, "uninstall", packageName]);
        const output = (stdout + stderr).trim();
        const success = isUninstallSuccess(output);
        return dataOk({
          success,
          message: success ? output || `App uninstalled: ${packageName}` : output
        });
      } catch (error) {
        const err = error;
        return toolError2(err.message);
      }
    }
  );
  server.registerTool(
    "app_list",
    {
      description: "List installed packages on the device. Optionally filter by name or restrict to system/third-party apps.",
      inputSchema: {
        filter: z5.string().optional().describe("Filter packages by name (partial match, case-insensitive)"),
        system: z5.boolean().optional().describe("true = system apps only, false = third-party only, omit = all"),
        serial: z5.string().optional().describe("Device serial number")
      },
      outputSchema: {
        count: z5.number().int().describe("Number of packages returned"),
        packages: z5.array(z5.string()).describe("Installed package names")
      },
      annotations: {
        title: "List Installed Apps",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ filter, system, serial }) => {
      try {
        const s = await resolveSerial(serial);
        const args = ["pm", "list", "packages"];
        if (system === true) {
          args.push("-s");
        } else if (system === false) {
          args.push("-3");
        }
        const output = await execAdbShell(s, args.join(" "));
        let packages = output.split("\n").map((line) => line.replace(/^package:/, "").trim()).filter(Boolean);
        if (filter) {
          const lowerFilter = filter.toLowerCase();
          packages = packages.filter((p) => p.toLowerCase().includes(lowerFilter));
        }
        return dataOk({ count: packages.length, packages });
      } catch (error) {
        const err = error;
        return toolError2(err.message);
      }
    }
  );
  server.registerTool(
    "app_current",
    {
      description: "Get the currently foregrounded app package name and activity.",
      inputSchema: {
        serial: z5.string().optional().describe("Device serial number")
      },
      outputSchema: {
        packageName: z5.string().describe("Package name of the foreground app"),
        activity: z5.string().nullable().describe("Foreground activity name, if resolvable")
      },
      annotations: {
        title: "Current Foreground App",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        const output = await execAdbShell(s, "dumpsys activity activities");
        const match = output.match(
          /m?ResumedActivity\s*[:=]\s*ActivityRecord\{[^}]+\s+u\d+\s+([^\s/}]+)(\/[^\s}]+)?/i
        );
        if (!match) {
          return toolError2("Could not determine current activity");
        }
        const packageName = match[1];
        const activity = match[2] ? match[2].replace(/^\/+/, "") : null;
        return dataOk({ packageName, activity });
      } catch (error) {
        const err = error;
        return toolError2(err.message);
      }
    }
  );
}

// src/tools/clipboard.ts
import { z as z6 } from "zod";
function parseServiceCallParcel(output) {
  const words = [];
  for (const line of output.split("\n")) {
    const match = line.match(/^\s*0x[0-9a-f]{8}:\s*((?:[0-9a-f]{8}(?:\s+|$))+)/i);
    if (!match) continue;
    for (const word of match[1].trim().split(/\s+/)) {
      words.push(parseInt(word, 16));
    }
  }
  if (words.length === 0) return null;
  const buf = Buffer.alloc(words.length * 4);
  words.forEach((word, i) => buf.writeUInt32LE(word >>> 0, i * 4));
  return buf;
}
function parcelException(parcel) {
  if (parcel.length < 4) return null;
  const code = parcel.readInt32LE(0);
  if (code === 0) return null;
  if (parcel.length >= 8) {
    const length = parcel.readInt32LE(4);
    if (length > 0 && 8 + length * 2 <= parcel.length) {
      return { code, message: parcel.subarray(8, 8 + length * 2).toString("utf16le") };
    }
  }
  return { code, message: null };
}
function formatParcelException({ code, message }) {
  return message ? `${message} (code ${code})` : `code ${code}`;
}
var CLIPBOARD_READ_REFUSED = "clipboard_read_refused";
async function getClipboardViaAdb(serial) {
  try {
    const sdkStr = await getDeviceProperty(serial, "ro.build.version.sdk");
    const sdkLevel = parseInt(sdkStr, 10);
    if (!isNaN(sdkLevel) && sdkLevel >= 31) {
      const { stdout, stderr } = await execAdb(["-s", serial, "shell", "cmd clipboard get"]);
      const result = stdout.trim();
      const failed = stderr.trim().length > 0;
      if (failed) {
        console.error(`[clipboard_get] cmd clipboard get unavailable: ${stderr.trim()}`);
      } else if (result && !result.includes("not found") && !result.includes("Error")) {
        return { content: result };
      }
    }
    const serviceResult = await execAdbShell(serial, "service call clipboard 2");
    if (serviceResult) {
      const parcel = parseServiceCallParcel(serviceResult);
      if (parcel) {
        const refusal = parcelException(parcel);
        if (refusal) {
          console.error(
            `[clipboard_get] clipboard service refused the read: ${formatParcelException(refusal)}`
          );
          return { content: null, refusal };
        }
      }
      let text = null;
      let match = serviceResult.match(/result=0[^)]*\)\s*(.+)/i);
      if (match && match[1]) {
        text = match[1].trim();
      }
      if (!text) {
        match = serviceResult.match(/"([^"]*)"/);
        if (match && match[1] !== void 0) {
          text = match[1];
        }
      }
      if (text !== null) {
        text = text.replace(
          /\\(\d{3})/g,
          (_, oct) => String.fromCharCode(parseInt(oct, 8))
        );
        return { content: text };
      }
      if (parcel) {
        console.error(
          "[clipboard_get] clipboard service returned a ClipData parcel, which is not decoded here; use a scrcpy session"
        );
      } else {
        console.error(`[clipboard_get] Could not parse service result: ${serviceResult}`);
      }
    }
    return { content: null };
  } catch {
    return { content: null };
  }
}
async function setClipboardViaAdb(serial, text) {
  try {
    const sdkStr = await getDeviceProperty(serial, "ro.build.version.sdk");
    const sdkLevel = parseInt(sdkStr, 10);
    const base64Text = Buffer.from(text).toString("base64");
    if (!isNaN(sdkLevel) && sdkLevel >= 29) {
      await execAdbShell(serial, `echo "${base64Text}" | base64 -d | cmd clipboard set`);
      return true;
    }
    await execAdbShell(
      serial,
      `echo "${base64Text}" | base64 -d | xargs -0 am broadcast -a clipper.set -e text`
    );
    return true;
  } catch {
    return false;
  }
}
function registerClipboardTools(server) {
  server.registerTool(
    "clipboard_get",
    {
      description: "Get the current clipboard content from the device. Uses scrcpy GET_CLIPBOARD when a session is active (works on Android 10+), falls back to ADB clipboard commands.",
      inputSchema: {
        serial: z6.string().optional().describe("Device serial number")
      },
      outputSchema: {
        content: z6.string().describe("Current clipboard text on the device"),
        source: z6.string().describe("Mechanism used to read the clipboard (scrcpy or adb)"),
        truncated: z6.boolean().optional().describe("True when the text reached scrcpy's size limit (about 256 KB) and may be only the start of the clipboard"),
        note: z6.string().optional().describe("Explanation when truncated is true")
      },
      annotations: {
        title: "Get Clipboard",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            const content = await getClipboardViaScrcpy(s);
            if (content !== null) {
              const structured = clipboardMayBeTruncated(content) ? {
                content,
                source: "scrcpy",
                truncated: true,
                note: "The clipboard text reached the scrcpy server's limit of about 256 KB per message, so it may be only the start of a longer clipboard."
              } : { content, source: "scrcpy" };
              return {
                content: [{ type: "text", text: JSON.stringify(structured) }],
                structuredContent: structured
              };
            }
            console.error("[clipboard_get] scrcpy returned null, trying ADB fallback");
          } catch (error) {
            const err = error;
            console.error(`[clipboard_get] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        const adb = await getClipboardViaAdb(s);
        if (adb.content !== null) {
          const structured = { content: adb.content, source: "adb" };
          return {
            content: [{ type: "text", text: JSON.stringify(structured) }],
            structuredContent: structured
          };
        }
        const failure = adb.refusal ? {
          error: true,
          reason: CLIPBOARD_READ_REFUSED,
          code: adb.refusal.code,
          message: `The device clipboard service refused the read: ${formatParcelException(adb.refusal)}. Since Android 10 the clipboard is readable only by the foreground app or the default IME, and some vendor builds refuse it even over scrcpy.`
        } : {
          error: true,
          message: "Could not retrieve clipboard content. On Android 10+ the clipboard is readable only by the foreground app or the default IME; start a scrcpy session, and note that some vendor builds refuse the read entirely."
        };
        return {
          content: [{ type: "text", text: JSON.stringify(failure) }],
          isError: true
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "clipboard_set",
    {
      description: "Set the clipboard content on the device. Uses scrcpy SET_CLIPBOARD when a session is active (with optional paste flag), falls back to ADB clipboard commands.",
      inputSchema: {
        text: z6.string().describe("Text to set in the clipboard"),
        paste: z6.boolean().optional().default(false).describe("Also simulate paste action (scrcpy only)"),
        serial: z6.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z6.boolean().describe("Whether the clipboard was set"),
        message: z6.string().describe("Human-readable description of the result"),
        source: z6.string().optional().describe("Mechanism used to set the clipboard (scrcpy or adb)")
      },
      annotations: {
        title: "Set Clipboard",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ text, paste, serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (hasActiveSession(s)) {
          try {
            await setClipboardViaScrcpy(s, text, paste);
            const structured = {
              success: true,
              message: paste ? `Clipboard set and paste triggered: "${text}"` : `Clipboard set: "${text}"`,
              source: "scrcpy"
            };
            return {
              content: [{ type: "text", text: JSON.stringify(structured) }],
              structuredContent: structured
            };
          } catch (error) {
            const err = error;
            console.error(`[clipboard_set] scrcpy failed, falling back to ADB: ${err.message}`);
          }
        }
        const success = await setClipboardViaAdb(s, text);
        if (success) {
          const pasteNote = paste ? " Note: Paste action not performed (requires active scrcpy session)." : "";
          const structured = {
            success: true,
            message: `Clipboard set: "${text}".${pasteNote}`,
            source: "adb"
          };
          return {
            content: [{ type: "text", text: JSON.stringify(structured) }],
            structuredContent: structured
          };
        }
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              error: true,
              message: "Could not set clipboard content. On Android 10+, start a scrcpy session for reliable clipboard access."
            })
          }],
          isError: true
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
}

// src/tools/ui.ts
import { z as z7 } from "zod";
function parseUiNodes(xml) {
  const elements = [];
  const nodeRegex = /<node\s([^>]+?)(?:\/>|>)/gs;
  let match;
  while ((match = nodeRegex.exec(xml)) !== null) {
    const attrs = match[1];
    const attr = (name) => {
      const m = attrs.match(new RegExp(`${name}="([^"]*)"`));
      return m ? m[1] : "";
    };
    const bounds = attr("bounds");
    const boundsMatch = bounds.match(/\[(\d+),(\d+)\]\[(\d+),(\d+)\]/);
    if (!boundsMatch) continue;
    const x1 = parseInt(boundsMatch[1], 10);
    const y1 = parseInt(boundsMatch[2], 10);
    const x2 = parseInt(boundsMatch[3], 10);
    const y2 = parseInt(boundsMatch[4], 10);
    elements.push({
      text: attr("text"),
      resourceId: attr("resource-id"),
      className: attr("class"),
      contentDesc: attr("content-desc"),
      bounds,
      tapX: Math.round((x1 + x2) / 2),
      tapY: Math.round((y1 + y2) / 2),
      clickable: attr("clickable") === "true"
    });
  }
  return elements;
}
async function dumpUiXml(serial) {
  const tmpPath = `/sdcard/.ui_dump_${Date.now()}_${Math.random().toString(36).slice(2)}.xml`;
  const raw = await execAdbShell(
    serial,
    `uiautomator dump --compressed ${tmpPath} 2>/dev/null; cat ${tmpPath}; rm -f ${tmpPath}`
  );
  return raw.replace(/UI hier[^\n]*dumped to:[^\n]*/gi, "").trim();
}
function registerUiTools(server) {
  server.registerTool(
    "ui_dump",
    {
      description: "Dump the full UI hierarchy of the current screen as XML. Useful for understanding screen structure before using ui_find_element.",
      inputSchema: {
        serial: z7.string().optional().describe("Device serial number")
      },
      outputSchema: {
        xml: z7.string().describe("The UI hierarchy as a uiautomator XML document")
      },
      annotations: {
        title: "Dump UI Hierarchy",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        const xml = await dumpUiXml(s);
        return {
          content: [{ type: "text", text: xml }],
          structuredContent: { xml }
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "ui_find_element",
    {
      description: "Find UI elements on screen by text, resource ID, class name, or content description. Returns matching elements with their tap coordinates. At least one search criterion must be provided.",
      inputSchema: {
        text: z7.string().optional().describe("Text content to search for (partial match, case-insensitive)"),
        resourceId: z7.string().optional().describe("Resource ID to match exactly (e.g., 'com.app:id/button')"),
        className: z7.string().optional().describe("Class name to match exactly (e.g., 'android.widget.Button')"),
        contentDesc: z7.string().optional().describe("Content description to search for (partial match, case-insensitive)"),
        serial: z7.string().optional().describe("Device serial number")
      },
      outputSchema: {
        count: z7.number().int().describe("Number of matching elements"),
        elements: z7.array(
          z7.object({
            text: z7.string().describe("Visible text of the element"),
            resourceId: z7.string().describe("Resource ID of the element"),
            className: z7.string().describe("Widget class name"),
            contentDesc: z7.string().describe("Content description (accessibility label)"),
            bounds: z7.string().describe("Raw bounds string [x1,y1][x2,y2]"),
            tapX: z7.number().int().describe("X coordinate of the element center"),
            tapY: z7.number().int().describe("Y coordinate of the element center"),
            clickable: z7.boolean().describe("Whether the element is clickable")
          })
        ).describe("Matching UI elements with tap coordinates")
      },
      annotations: {
        title: "Find UI Element",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ text, resourceId, className, contentDesc, serial }) => {
      try {
        if (!text && !resourceId && !className && !contentDesc) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({ error: true, message: "At least one search criterion must be provided" })
            }],
            isError: true
          };
        }
        const s = await resolveSerial(serial);
        const xml = await dumpUiXml(s);
        let results = parseUiNodes(xml);
        if (text) {
          const lower = text.toLowerCase();
          results = results.filter((el) => el.text.toLowerCase().includes(lower));
        }
        if (resourceId) {
          results = results.filter((el) => el.resourceId === resourceId);
        }
        if (className) {
          results = results.filter((el) => el.className === className);
        }
        if (contentDesc) {
          const lower = contentDesc.toLowerCase();
          results = results.filter((el) => el.contentDesc.toLowerCase().includes(lower));
        }
        const structured = { count: results.length, elements: results };
        return {
          content: [{ type: "text", text: JSON.stringify(structured) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
}

// src/tools/shell.ts
import { z as z8 } from "zod";
function registerShellTools(server) {
  server.registerTool(
    "shell_exec",
    {
      description: "Execute an arbitrary ADB shell command on the device and return the output. Use this for any device operation not covered by other tools.",
      inputSchema: {
        command: z8.string().describe("Shell command to execute on the device"),
        serial: z8.string().optional().describe("Device serial number")
      },
      outputSchema: {
        output: z8.string().describe("Combined stdout/stderr text from the command")
      },
      annotations: {
        title: "ADB Shell Command",
        readOnlyHint: false,
        destructiveHint: true,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ command, serial }) => {
      try {
        const s = await resolveSerial(serial);
        const output = await execAdbShell(s, command);
        return {
          content: [{ type: "text", text: output }],
          structuredContent: { output }
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
}

// src/tools/files.ts
import * as nodePath from "path";
import * as fs6 from "fs";
import { z as z9 } from "zod";
function parseLsOutput(output) {
  const entries = [];
  for (const line of output.split("\n")) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("total ")) continue;
    const match = trimmed.match(
      /^([dlbcsp-][rwxst-]{9}[+.]?)\s+\d+\s+(\S+)\s+(\S+)\s+(\d+(?:,\s*\d+)?)\s+(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2})\s+(.+)$/
    );
    if (!match) continue;
    const [, permissions, owner, group, sizeStr, date, namePart] = match;
    const name = namePart.split(" -> ")[0].trim();
    entries.push({
      name,
      permissions,
      owner,
      group,
      size: sizeStr.includes(",") ? 0 : parseInt(sizeStr, 10),
      date,
      isDirectory: permissions.startsWith("d")
    });
  }
  return entries;
}
function registerFileTools(server) {
  server.registerTool(
    "file_push",
    {
      description: "Push a file from the host machine to the device.",
      inputSchema: {
        localPath: z9.string().describe("Absolute path to the file on the host machine"),
        remotePath: z9.string().describe("Destination path on the device (e.g., /sdcard/myfile.txt)"),
        serial: z9.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z9.boolean().describe("Whether the file was pushed"),
        message: z9.string().describe("adb push result or a confirmation message")
      },
      annotations: {
        title: "Push File to Device",
        readOnlyHint: false,
        destructiveHint: true,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ localPath, remotePath, serial }) => {
      try {
        if (!nodePath.isAbsolute(localPath)) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({ error: true, message: "localPath must be an absolute path" })
            }],
            isError: true
          };
        }
        if (!fs6.existsSync(localPath)) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({ error: true, message: `File not found: ${localPath}` })
            }],
            isError: true
          };
        }
        const s = await resolveSerial(serial);
        const { stdout, stderr } = await execAdb(["-s", s, "push", localPath, remotePath]);
        const output = (stdout + stderr).trim();
        const message = output || `Pushed ${localPath} to ${remotePath}`;
        return {
          content: [{ type: "text", text: JSON.stringify({ success: true, message }) }],
          structuredContent: { success: true, message }
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "file_pull",
    {
      description: "Pull a file from the device to the host machine.",
      inputSchema: {
        remotePath: z9.string().describe("Path to the file on the device (e.g., /sdcard/myfile.txt)"),
        localPath: z9.string().describe("Destination absolute path on the host machine"),
        serial: z9.string().optional().describe("Device serial number")
      },
      outputSchema: {
        success: z9.boolean().describe("Whether the file was pulled"),
        message: z9.string().describe("adb pull result or a confirmation message")
      },
      annotations: {
        title: "Pull File from Device",
        readOnlyHint: false,
        destructiveHint: true,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ remotePath, localPath, serial }) => {
      try {
        if (!nodePath.isAbsolute(localPath)) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({ error: true, message: "localPath must be an absolute path" })
            }],
            isError: true
          };
        }
        const s = await resolveSerial(serial);
        const { stdout, stderr } = await execAdb(["-s", s, "pull", remotePath, localPath]);
        const output = (stdout + stderr).trim();
        const message = output || `Pulled ${remotePath} to ${localPath}`;
        return {
          content: [{ type: "text", text: JSON.stringify({ success: true, message }) }],
          structuredContent: { success: true, message }
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "file_list",
    {
      description: "List directory contents on the device.",
      inputSchema: {
        path: z9.string().describe("Absolute path to the directory on the device (e.g., /sdcard/)"),
        serial: z9.string().optional().describe("Device serial number")
      },
      outputSchema: {
        path: z9.string().describe("The directory that was listed"),
        count: z9.number().int().describe("Number of entries returned"),
        entries: z9.array(
          z9.object({
            name: z9.string().describe("Entry name"),
            permissions: z9.string().describe("Permission string (e.g. -rw-r--r--)"),
            owner: z9.string().describe("Owner user"),
            group: z9.string().describe("Owner group"),
            size: z9.number().describe("Size in bytes (0 for special files)"),
            date: z9.string().describe("Modification date/time"),
            isDirectory: z9.boolean().describe("Whether the entry is a directory")
          })
        ).describe("Directory entries")
      },
      annotations: {
        title: "List Directory",
        readOnlyHint: true,
        openWorldHint: true
      }
    },
    async ({ path: devicePath, serial }) => {
      try {
        const s = await resolveSerial(serial);
        const safePath = devicePath.replace(/'/g, "'\\''");
        const output = await execAdbShell(s, `ls -laH '${safePath}'`);
        const entries = parseLsOutput(output);
        const structured = { path: devicePath, count: entries.length, entries };
        return {
          content: [{ type: "text", text: JSON.stringify(structured) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({ error: true, message: err.message })
          }],
          isError: true
        };
      }
    }
  );
}

// src/tools/video.ts
import { z as z10 } from "zod";
function registerVideoTools(server) {
  server.registerTool(
    "start_video_stream",
    {
      description: "Start an HTTP MJPEG video stream of the device screen and open a viewer window (ffplay). Starts a scrcpy session automatically if needed.",
      inputSchema: {
        serial: z10.string().optional().describe("Device serial number"),
        port: z10.number().int().min(1024).max(65535).optional().default(7183).describe("HTTP port for the MJPEG stream (default 7183)")
      },
      outputSchema: {
        status: z10.string().describe("Stream status (e.g. 'started')"),
        url: z10.string().describe("HTTP URL of the MJPEG stream"),
        screenSize: z10.object({
          width: z10.number().int().describe("Native display width"),
          height: z10.number().int().describe("Native display height")
        }).describe("Native display resolution in the device's current orientation (width and height swap when it rotates; if the session has no video stream the rotation cannot be detected and this stays the natural-orientation size) \u2014 tap/swipe use these native coordinates (no scaling)"),
        viewer: z10.string().describe("Viewer status message")
      },
      annotations: {
        title: "Start Video Stream",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ serial, port }) => {
      try {
        const s = await resolveSerial(serial);
        let session = getSession(s);
        if (!session || !hasActiveSession(s)) {
          session = await startSession(s);
        }
        const url = await startMjpegServer(s, port);
        const viewer = await startStreamViewer(s, url);
        const structured = {
          status: "started",
          url,
          screenSize: session.screenSize,
          viewer: viewer.opened ? "ffplay window opened" : `No viewer window: ${viewer.reason}. Open the stream URL manually.`
        };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to start video stream: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "stop_video_stream",
    {
      description: "Stop the HTTP MJPEG video stream and close the viewer window for a device.",
      inputSchema: {
        serial: z10.string().optional().describe("Device serial number")
      },
      outputSchema: {
        status: z10.string().describe("Stream status (e.g. 'stopped')"),
        message: z10.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Stop Video Stream",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        if (!isMjpegServerRunning(s)) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "No video stream is running for this device."
              }, null, 2)
            }],
            isError: true
          };
        }
        stopMjpegServer(s);
        const structured = { status: "stopped", message: "Video stream stopped." };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to stop video stream: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      }
    }
  );
}

// src/tools/audio.ts
import { z as z11 } from "zod";
import * as fs7 from "fs";
import * as path5 from "path";
var playbackSinks = /* @__PURE__ */ new Map();
var PLAYBACK_STARTUP_GRACE_MS = 500;
var clipSinks = /* @__PURE__ */ new Map();
var recordingSinks = /* @__PURE__ */ new Map();
function finaliseRecording(serial, reason, expected) {
  const rec = recordingSinks.get(serial);
  if (!rec || rec.finalised || expected && rec !== expected) return false;
  rec.finalised = true;
  rec.stoppedReason = reason;
  if (rec.timer) {
    clearTimeout(rec.timer);
    rec.timer = null;
  }
  detachAudioSink(serial, "recording");
  return true;
}
onAudioHubStopped((serial) => {
  playbackSinks.delete(serial);
  clipSinks.delete(serial);
  finaliseRecording(serial, "deviceLost");
});
var audioClaims = /* @__PURE__ */ new Map();
function claimAudioSink(serial, kind) {
  const claims = audioClaims.get(serial) ?? /* @__PURE__ */ new Set();
  if (claims.has(kind) || listAudioSinks(serial).includes(kind)) return false;
  claims.add(kind);
  audioClaims.set(serial, claims);
  return true;
}
function releaseAudioSink(serial, kind) {
  const claims = audioClaims.get(serial);
  if (!claims) return;
  claims.delete(kind);
  if (claims.size === 0) audioClaims.delete(serial);
}
var playbackStopRequests = /* @__PURE__ */ new Set();
function requestPlaybackStop(serial) {
  if (!audioClaims.get(serial)?.has("playback")) return false;
  playbackStopRequests.add(serial);
  return true;
}
function takePlaybackStopRequest(serial) {
  return playbackStopRequests.delete(serial);
}
function finishPlaybackStart(serial, sink) {
  if (takePlaybackStopRequest(serial)) {
    detachAudioSink(serial, sink.id);
    return false;
  }
  playbackSinks.set(serial, sink);
  void sink.exited.then(() => {
    if (playbackSinks.get(serial) === sink) {
      playbackSinks.delete(serial);
      detachAudioSink(serial, "playback");
    }
  });
  return true;
}
function stoppedWhileStarting() {
  return {
    content: [{
      type: "text",
      text: JSON.stringify({
        status: "error",
        message: "The audio stream was stopped by stop_audio_stream while it was starting."
      }, null, 2)
    }],
    isError: true
  };
}
function otherAudioUsers(serial, kind) {
  const users = /* @__PURE__ */ new Set([...listAudioSinks(serial), ...audioClaims.get(serial) ?? []]);
  users.delete(kind);
  return Array.from(users);
}
async function ensureAudioSession(serial, kind, options = {}) {
  const s = await resolveSerial(serial);
  const session = getSession(s);
  if (session && session.audioAvailable) {
    const sourceMatch = (session.options.audioSource ?? "output") === (options.audioSource ?? "output");
    const dupMatch = (session.options.audioDup ?? false) === (options.audioDup ?? false);
    if (sourceMatch && dupMatch) {
      return { session, sessionRestarted: false };
    }
  }
  const others = otherAudioUsers(s, kind);
  if (others.length > 0) {
    throw new Error(
      `audio is already in use on ${s} (${others.join(", ")}) with audioSource=${session?.options.audioSource ?? "output"}, audioDup=${session?.options.audioDup ?? false}; stop it first or request the same audioSource/audioDup`
    );
  }
  const wasMjpegRunning = isMjpegServerRunning(s);
  const mjpegPort = getMjpegPort(s) ?? 7183;
  const hadViewer = session?.viewerProcess ? true : false;
  stopMjpegServer(s);
  await stopSession(s);
  const newSession = await startSession(s, {
    ...session?.options,
    ...options,
    audio: true
  });
  if (wasMjpegRunning) {
    const url = await startMjpegServer(s, mjpegPort);
    if (hadViewer) {
      await startStreamViewer(s, url);
    }
  }
  return { session: newSession, sessionRestarted: true };
}
function deviceMuted(audioSource, audioDup) {
  return audioSource === "output" || audioSource === "playback" && !audioDup;
}
var PCM_BYTES_PER_SECOND = 192e3;
var OPUS_BYTES_PER_SECOND = 12e3;
function recordingBudgetBytes(maxDuration, format) {
  return maxDuration * (format === "opus" ? OPUS_BYTES_PER_SECOND : PCM_BYTES_PER_SECOND);
}
async function getAvailableBytes(dir) {
  try {
    const stat = await fs7.promises.statfs(dir);
    return stat.bavail * stat.bsize;
  } catch {
    return Number.MAX_SAFE_INTEGER;
  }
}
var audioSourceEnum = z11.enum([
  "output",
  "playback",
  "mic",
  "mic-unprocessed",
  "mic-camcorder",
  "mic-voice-recognition",
  "mic-voice-communication",
  "voice-call",
  "voice-call-uplink",
  "voice-call-downlink",
  "voice-performance"
]);
var audioSourceSchema = audioSourceEnum.optional().default("output");
function registerAudioTools(server) {
  server.registerTool(
    "audio_record_start",
    {
      description: "Start capturing device audio to a file on the host. Uses REMOTE_SUBMIX by default, which MUTES the device's own speakers while capturing. Use audioSource='playback' with audioDup=true (Android 13+) to keep the device audible. Requires Android 11+. Restarts the scrcpy session if it was started without audio. Recordings are automatically stopped after maxDuration seconds (default 300). Unlike screen_record_* this writes to the host filesystem directly.",
      inputSchema: {
        serial: z11.string().optional().describe("Device serial number"),
        localPath: z11.string().optional().describe("Host path for the recording (default ./scrcpy-mcp-audio-<timestamp>.wav)"),
        format: z11.enum(["wav", "opus"]).optional().default("wav").describe("Recording format: wav (default) or opus"),
        maxDuration: z11.number().int().positive().max(3600).optional().default(300).describe("Maximum recording duration in seconds (default 300)"),
        audioSource: audioSourceSchema.describe("Audio source"),
        audioDup: z11.boolean().optional().default(false).describe("Keep device playback audible when using playback source (Android 13+)")
      },
      outputSchema: {
        status: z11.string().describe("Recording status"),
        localPath: z11.string().describe("Host path the recording is being written to"),
        format: z11.string().describe("Recording format"),
        maxDuration: z11.number().describe("Maximum recording duration in seconds"),
        deviceMuted: z11.boolean().describe("Whether the device's own speakers are muted"),
        sessionRestarted: z11.boolean().describe("Whether the scrcpy session was restarted to enable audio"),
        message: z11.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Start Audio Recording",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ serial, localPath, format, maxDuration, audioSource, audioDup }) => {
      let claimed = null;
      try {
        if (!probeBinary("ffmpeg")) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "ffmpeg was not found on the host. Install ffmpeg or set FFMPEG_PATH."
              }, null, 2)
            }],
            isError: true
          };
        }
        const s = await resolveSerial(serial);
        if (!claimAudioSink(s, "recording")) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "An audio recording is already in progress for this device."
              }, null, 2)
            }],
            isError: true
          };
        }
        claimed = s;
        const { session, sessionRestarted } = await ensureAudioSession(s, "recording", {
          audioSource,
          audioDup
        });
        if (!session.audioAvailable) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "Audio capture is unavailable on this device (Android < 11 or capture failure)."
              }, null, 2)
            }],
            isError: true
          };
        }
        const outputPath = localPath ?? defaultRecordingPath(format);
        const requiredBytes = recordingBudgetBytes(maxDuration, format);
        const outputDir = path5.resolve(path5.dirname(outputPath));
        const availableBytes = await getAvailableBytes(outputDir);
        if (availableBytes < requiredBytes) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: `Not enough free space for a ${maxDuration}s recording: need ${requiredBytes} bytes, only ${availableBytes} bytes available on the target volume.`
              }, null, 2)
            }],
            isError: true
          };
        }
        const sink = createRecordingSink(s, outputPath, format);
        try {
          await sink.ready;
        } catch (err) {
          sink.end();
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: `ffmpeg failed to start: ${err.message}`
              }, null, 2)
            }],
            isError: true
          };
        }
        if (!attachAudioSink(s, sink)) {
          sink.end();
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "The audio stream is not available for this device; the scrcpy audio hub is not running."
              }, null, 2)
            }],
            isError: true
          };
        }
        const rec = {
          sink,
          timer: null,
          stoppedReason: "user",
          finalised: false
        };
        rec.timer = setTimeout(() => {
          finaliseRecording(s, "maxDuration", rec);
        }, maxDuration * 1e3);
        recordingSinks.set(s, rec);
        const structured = {
          status: "recording",
          localPath: outputPath,
          format,
          maxDuration,
          deviceMuted: deviceMuted(audioSource, audioDup),
          sessionRestarted,
          message: `Recording audio to ${outputPath} (${format}, max ${maxDuration}s). Device speakers are ${deviceMuted(audioSource, audioDup) ? "muted" : "audible"}.`
        };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to start audio recording: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      } finally {
        if (claimed) releaseAudioSink(claimed, "recording");
      }
    }
  );
  server.registerTool(
    "audio_record_stop",
    {
      description: "Stop capturing device audio and finalise the file on the host. Returns the file path, size, and duration.",
      inputSchema: {
        serial: z11.string().optional().describe("Device serial number")
      },
      outputSchema: {
        status: z11.string().describe("Recording status"),
        localPath: z11.string().describe("Host path of the recording"),
        sizeBytes: z11.number().describe("Final file size in bytes"),
        durationSeconds: z11.number().describe("Estimated duration in seconds"),
        stoppedReason: z11.enum(["user", "maxDuration", "deviceLost"]).describe("Why the recording stopped"),
        message: z11.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Stop Audio Recording",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        const rec = recordingSinks.get(s);
        if (!rec) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "No audio recording is in progress for this device."
              }, null, 2)
            }],
            isError: true
          };
        }
        finaliseRecording(s, "user");
        recordingSinks.delete(s);
        await rec.sink.closed;
        const sink = rec.sink;
        let sizeBytes = 0;
        let statError = null;
        try {
          const stat = await fs7.promises.stat(sink.outputPath);
          sizeBytes = stat.size;
        } catch (err) {
          statError = err.message;
          console.error(`[audio] Could not stat recording ${sink.outputPath}:`, statError);
        }
        if (sink.failure || statError) {
          const reason = sink.failure ?? `output file is unreadable: ${statError}`;
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                localPath: sink.outputPath,
                message: `Audio recording failed: ${reason}.`
              }, null, 2)
            }],
            isError: true
          };
        }
        const durationSeconds = pcmDurationSeconds(sink.pcmBytes);
        const stoppedReason = rec.stoppedReason;
        const reasonText = {
          user: "",
          maxDuration: " (stopped by maxDuration)",
          deviceLost: " (stopped because the device was lost)"
        }[stoppedReason];
        const structured = {
          status: "stopped",
          localPath: sink.outputPath,
          sizeBytes,
          durationSeconds,
          stoppedReason,
          message: `Recording saved to ${sink.outputPath} (${sizeBytes} bytes${sink.killed ? ", ffmpeg was force-killed" : ""})${reasonText}.`
        };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to stop audio recording: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "start_audio_stream",
    {
      description: "Stream device audio to the host's speakers via ffplay. Uses REMOTE_SUBMIX by default, which MUTES the device's own speakers while streaming. Use audioSource='playback' with audioDup=true (Android 13+) to keep the device audible. Requires Android 11+. Restarts the scrcpy session if it was started without audio.",
      inputSchema: {
        serial: z11.string().optional().describe("Device serial number"),
        audioSource: audioSourceSchema.describe("Audio source"),
        audioDup: z11.boolean().optional().default(false).describe("Keep device playback audible when using playback source (Android 13+)")
      },
      outputSchema: {
        status: z11.string().describe("Stream status"),
        audioSource: z11.string().describe("Audio source"),
        format: z11.string().describe("Audio format"),
        deviceMuted: z11.boolean().describe("Whether the device's own speakers are muted"),
        sessionRestarted: z11.boolean().describe("Whether the scrcpy session was restarted to enable audio"),
        message: z11.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Start Audio Stream",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ serial, audioSource, audioDup }) => {
      let claimed = null;
      try {
        if (!probeBinary("ffplay")) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "ffplay was not found on the host. Install ffmpeg (which includes ffplay) or set FFPLAY_PATH."
              }, null, 2)
            }],
            isError: true
          };
        }
        const s = await resolveSerial(serial);
        if (!claimAudioSink(s, "playback")) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "An audio stream is already playing for this device."
              }, null, 2)
            }],
            isError: true
          };
        }
        claimed = s;
        takePlaybackStopRequest(s);
        const { session, sessionRestarted } = await ensureAudioSession(s, "playback", {
          audioSource,
          audioDup
        });
        if (!session.audioAvailable) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "Audio capture is unavailable on this device (Android < 11 or capture failure)."
              }, null, 2)
            }],
            isError: true
          };
        }
        if (takePlaybackStopRequest(s)) return stoppedWhileStarting();
        let sink;
        try {
          sink = await startPlayback(s, PLAYBACK_STARTUP_GRACE_MS);
        } catch (err) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: err.message
              }, null, 2)
            }],
            isError: true
          };
        }
        if (!finishPlaybackStart(s, sink)) return stoppedWhileStarting();
        const structured = {
          status: "playing",
          audioSource,
          format: "s16le 48000 Hz stereo",
          deviceMuted: deviceMuted(audioSource, audioDup),
          sessionRestarted,
          message: `Streaming audio from ${audioSource} to host speakers. Device speakers are ${deviceMuted(audioSource, audioDup) ? "muted" : "audible"}.`
        };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to start audio stream: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      } finally {
        if (claimed) {
          takePlaybackStopRequest(claimed);
          releaseAudioSink(claimed, "playback");
        }
      }
    }
  );
  server.registerTool(
    "stop_audio_stream",
    {
      description: "Stop streaming device audio to the host's speakers.",
      inputSchema: {
        serial: z11.string().optional().describe("Device serial number")
      },
      outputSchema: {
        status: z11.string().describe("Stream status"),
        message: z11.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Stop Audio Stream",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: true,
        openWorldHint: true
      }
    },
    async ({ serial }) => {
      try {
        const s = await resolveSerial(serial);
        const sink = playbackSinks.get(s);
        if (!sink) {
          if (requestPlaybackStop(s)) {
            const structured2 = {
              status: "stopped",
              message: "The audio stream was still starting; it is cancelled and will not play."
            };
            return {
              content: [{ type: "text", text: JSON.stringify(structured2, null, 2) }],
              structuredContent: structured2
            };
          }
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "No audio stream is playing for this device."
              }, null, 2)
            }],
            isError: true
          };
        }
        playbackSinks.delete(s);
        detachAudioSink(s, "playback");
        const structured = { status: "stopped", message: "Audio stream stopped." };
        return {
          content: [{ type: "text", text: JSON.stringify(structured, null, 2) }],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to stop audio stream: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      }
    }
  );
  server.registerTool(
    "audio_capture",
    {
      description: "Capture a bounded clip of device audio and return it as an audio content block. Uses REMOTE_SUBMIX by default, which MUTES the device's own speakers while capturing. Use audioSource='playback' with audioDup=true (Android 13+) to keep the device audible. Requires Android 11+. Restarts the scrcpy session if it was started without audio. Returns the audio to the caller as an audio content block \u2014 use audio_record_start to write a long capture to a file on the host instead.",
      inputSchema: {
        serial: z11.string().optional().describe("Device serial number"),
        durationSeconds: z11.number().int().positive().max(30).optional().describe("Capture duration in seconds (default 5; halved to 2.5 when libopus is unavailable and WAV fallback is used)"),
        audioSource: audioSourceEnum.optional().describe("Audio source (default: the running audio session's source, so an active recording or stream is not interrupted; otherwise output)"),
        audioDup: z11.boolean().optional().describe("Keep device playback audible when using playback source (Android 13+; default: the running audio session's setting, otherwise false)")
      },
      outputSchema: {
        status: z11.string().describe("Capture status: captured, or truncated when the device audio stream ended before the requested duration"),
        durationSeconds: z11.number().describe("Actual captured duration in seconds"),
        sizeBytes: z11.number().describe("Encoded clip size in bytes"),
        mimeType: z11.string().describe("MIME type of the returned audio (audio/ogg or audio/wav)"),
        audioSource: z11.string().describe("Audio source"),
        deviceMuted: z11.boolean().describe("Whether the device's own speakers are muted"),
        sessionRestarted: z11.boolean().describe("Whether the scrcpy session was restarted to enable audio"),
        message: z11.string().describe("Human-readable status message")
      },
      annotations: {
        title: "Capture Audio Clip",
        readOnlyHint: false,
        destructiveHint: false,
        idempotentHint: false,
        openWorldHint: true
      }
    },
    async ({ serial, durationSeconds, audioSource: requestedSource, audioDup: requestedDup }) => {
      let cleanupHubStop = null;
      let claimed = null;
      let pendingSink = null;
      try {
        if (!probeBinary("ffmpeg")) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "ffmpeg was not found on the host. Install ffmpeg or set FFMPEG_PATH."
              }, null, 2)
            }],
            isError: true
          };
        }
        const s = await resolveSerial(serial);
        if (!claimAudioSink(s, "clip")) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "An audio capture is already in progress for this device."
              }, null, 2)
            }],
            isError: true
          };
        }
        claimed = s;
        const current = getSession(s);
        const currentOptions = current?.audioAvailable ? current.options : void 0;
        const audioSource = requestedSource ?? currentOptions?.audioSource ?? "output";
        const audioDup = requestedDup ?? currentOptions?.audioDup ?? false;
        const { session, sessionRestarted } = await ensureAudioSession(s, "clip", {
          audioSource,
          audioDup
        });
        if (!session.audioAvailable) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "Audio capture is unavailable on this device (Android < 11 or capture failure)."
              }, null, 2)
            }],
            isError: true
          };
        }
        const sink = createClipSink(s);
        pendingSink = sink;
        try {
          await sink.ready;
        } catch (err) {
          sink.end();
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: `ffmpeg failed to start: ${err.message}`
              }, null, 2)
            }],
            isError: true
          };
        }
        if (!attachAudioSink(s, sink)) {
          sink.end();
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: "The audio stream is not available for this device; the scrcpy audio hub is not running."
              }, null, 2)
            }],
            isError: true
          };
        }
        clipSinks.set(s, sink);
        const requestedDuration = durationSeconds ?? 5;
        const effectiveDuration = sink.mimeType === "audio/wav" && durationSeconds === void 0 ? requestedDuration / 2 : requestedDuration;
        let hubStoppedEarly = false;
        let resolveEarly = null;
        const earlyStop = new Promise((resolve2) => {
          resolveEarly = resolve2;
        });
        cleanupHubStop = onAudioHubStopped((stoppedSerial) => {
          if (stoppedSerial === s) {
            hubStoppedEarly = true;
            resolveEarly?.();
          }
        });
        await Promise.race([
          new Promise((resolve2) => setTimeout(resolve2, effectiveDuration * 1e3)),
          earlyStop
        ]);
        if (!hubStoppedEarly) {
          detachAudioSink(s, "clip");
        }
        clipSinks.delete(s);
        await sink.closed;
        let fileBuffer;
        try {
          pendingSink = null;
          fileBuffer = await sink.collect();
        } catch (err) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: `Failed to read captured audio clip: ${err.message}`
              }, null, 2)
            }],
            isError: true
          };
        }
        if (sink.failure) {
          return {
            content: [{
              type: "text",
              text: JSON.stringify({
                status: "error",
                message: `Audio capture failed: ${sink.failure}`
              }, null, 2)
            }],
            isError: true
          };
        }
        const base64 = fileBuffer.toString("base64");
        const capturedSeconds = pcmDurationSeconds(sink.pcmBytes);
        const capturedText = `${capturedSeconds.toFixed(1)}s audio clip (${fileBuffer.length} bytes, ${sink.mimeType})`;
        const structured = {
          status: hubStoppedEarly ? "truncated" : "captured",
          durationSeconds: capturedSeconds,
          sizeBytes: fileBuffer.length,
          mimeType: sink.mimeType,
          audioSource,
          deviceMuted: deviceMuted(audioSource, audioDup),
          sessionRestarted,
          message: hubStoppedEarly ? `Captured only a ${capturedText} of the ${effectiveDuration}s requested: the device audio stream ended early (device lost or scrcpy session stopped).` : `Captured ${capturedText}.`
        };
        return {
          content: [
            { type: "audio", data: base64, mimeType: sink.mimeType },
            { type: "text", text: JSON.stringify(structured, null, 2) }
          ],
          structuredContent: structured
        };
      } catch (error) {
        const err = error;
        return {
          content: [{
            type: "text",
            text: JSON.stringify({
              status: "error",
              message: `Failed to capture audio: ${err.message}`
            }, null, 2)
          }],
          isError: true
        };
      } finally {
        cleanupHubStop?.();
        if (claimed) releaseAudioSink(claimed, "clip");
        if (pendingSink) {
          const leftover = pendingSink;
          leftover.end();
          void leftover.closed.then(() => fs7.promises.unlink(leftover.outputPath)).catch(() => {
          });
        }
      }
    }
  );
}

// src/index.ts
var { version } = createRequire2(import.meta.url)("../package.json");
function createServer() {
  const server = new McpServer({
    name: "scrcpy-mcp",
    version
  });
  registerSessionTools(server);
  registerDeviceTools(server);
  registerVisionTools(server);
  registerInputTools(server);
  registerAppTools(server);
  registerClipboardTools(server);
  registerUiTools(server);
  registerShellTools(server);
  registerFileTools(server);
  registerVideoTools(server);
  registerAudioTools(server);
  return server;
}
async function main() {
  const server = createServer();
  const transport = new StdioServerTransport();
  await server.connect(transport);
  console.error("[scrcpy-mcp] Server running on stdio");
}
main().catch((err) => {
  console.error("[scrcpy-mcp] Fatal error:", err);
  process.exit(1);
});
//# sourceMappingURL=index.js.map