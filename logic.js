// Pure logic, no DOM: imported by index.html and by test.mjs.
export const REPO = "TIMEFREAK7/akuma-briefs";
export const TYPES = ["gym", "walk", "application", "learning", "pcc", "other"];

// The akuma-briefs Action reads the issue title: first word = type, rest = note.
export function buildTitle(type, note) {
  if (!TYPES.includes(type)) throw new Error(`unknown type: ${type}`);
  const clean = note.replace(/[\r\n]+/g, " ").replace(/\s+/g, " ").trim();
  return clean ? `${type} ${clean}` : type;
}

// Last n rows of checkin.md's table, newest first: [{date, type, note}]
export function parseRows(md, n = 5) {
  return md.split("\n")
    .map((l) => l.trim().match(/^\|\s*(\d\d-\d\d-\d{4})\s*\|\s*([^|]*?)\s*\|\s*([^|]*?)\s*\|$/))
    .filter(Boolean)
    .map(([, date, type, note]) => ({ date, type, note }))
    .slice(-n)
    .reverse();
}
