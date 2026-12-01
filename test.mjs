// Self-check: node test.mjs
import assert from "node:assert/strict";
import { buildTitle, buildBody, toDmy, parseRows } from "./logic.js";

assert.equal(buildBody("2026-11-30", "2026-12-01"), "date: 2026-11-30");
assert.equal(buildBody("2026-12-01", "2026-12-01"), "");   // today: no body, the Action uses now
assert.equal(buildBody("", "2026-12-01"), "");             // cleared picker = today
assert.throws(() => buildBody("2026-12-02", "2026-12-01"));
assert.equal(toDmy("2026-11-30"), "30-11-2026");

assert.equal(buildTitle("gym", "  45 min\nchest "), "gym 45 min chest");
assert.equal(buildTitle("walk", ""), "walk");
assert.throws(() => buildTitle("weight", "90"));

const md = `# Check-in log
Format: \`DD-MM-YYYY | type | note\`.
| Date | Type | Note |
|---|---|---|
| 28-11-2026 | walk | 6 km |
| 01-12-2026 | gym | 45 min |
| 01-12-2026 | other |  |
`;
assert.deepEqual(parseRows(md, 2), [
  { date: "01-12-2026", type: "other", note: "" },
  { date: "01-12-2026", type: "gym", note: "45 min" },
]);
assert.equal(parseRows(md).length, 3); // header and divider rows skipped
// recorder helpers
import { parseCommands, toWav16k, zip } from "./rec.js";
import { readFileSync, writeFileSync } from "node:fs";
const cmds = parseCommands(readFileSync(new URL("./commands.csv", import.meta.url), "utf8"));
assert.equal(cmds.length, 50);
assert.deepEqual(cmds[0], { id: 1, text: "open chrome" });

const sine = Float32Array.from({ length: 48000 }, (_, i) => 0.5 * Math.sin(i / 10));  // 1 s at 48 kHz
const wav = toWav16k(sine, 48000);
assert.equal(wav.length, 44 + 16000 * 2);                                    // 1 s at 16 kHz, 16-bit
assert.equal(new TextDecoder().decode(wav.slice(0, 4)), "RIFF");

const z = new Uint8Array(await zip([{ name: "mine/01.wav", data: wav }, { name: "mine/02.wav", data: wav }]).arrayBuffer());
if (process.argv[2]) writeFileSync(process.argv[2], z);  // optional: hand the zip to an outside checker
console.log("all ok");
