// Self-check: node test.mjs
import assert from "node:assert/strict";
import { buildTitle, parseRows } from "./logic.js";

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
console.log("all ok");
