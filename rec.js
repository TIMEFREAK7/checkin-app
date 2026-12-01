// Pure helpers for record.html, no DOM: tested by test.mjs.

// commands.csv rows (id,kind,text,slots; no quoted fields) -> [{id, text}]
export function parseCommands(csv) {
  return csv.trim().split(/\r?\n/).slice(1).map((l) => {
    const [id, , text] = l.split(",");
    return { id: Number(id), text };
  });
}

// Float32 samples at rate `sr` -> 16 kHz mono 16-bit PCM WAV, what score.py reads.
export function toWav16k(samples, sr) {
  const n = Math.floor(samples.length * 16000 / sr);
  const buf = new ArrayBuffer(44 + n * 2), v = new DataView(buf);
  const str = (o, s) => [...s].forEach((c, i) => v.setUint8(o + i, c.charCodeAt(0)));
  str(0, "RIFF"); v.setUint32(4, 36 + n * 2, true); str(8, "WAVEfmt ");
  v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);
  v.setUint32(24, 16000, true); v.setUint32(28, 32000, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true);
  str(36, "data"); v.setUint32(40, n * 2, true);
  for (let i = 0; i < n; i++) {  // shortcut: linear resample, fine for speech scoring
    const x = i * sr / 16000, j = Math.floor(x), f = x - j;
    const s = (samples[j] ?? 0) * (1 - f) + (samples[j + 1] ?? samples[j] ?? 0) * f;
    v.setInt16(44 + i * 2, Math.max(-1, Math.min(1, s)) * 0x7fff, true);
  }
  return new Uint8Array(buf);
}

const CRC = Array.from({ length: 256 }, (_, n) => {
  for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ (n >>> 1) : n >>> 1;
  return n >>> 0;
});
const crc32 = (d) => { let c = ~0; for (const b of d) c = CRC[(c ^ b) & 0xff] ^ (c >>> 8); return ~c >>> 0; };

// [{name, data: Uint8Array}] -> zip file bytes (stored, no compression: WAV barely compresses)
export function zip(files) {
  const parts = [], dir = [];
  let off = 0;
  for (const { name, data } of files) {
    const nm = new TextEncoder().encode(name), crc = crc32(data);
    const head = (sig, extra) => {
      const h = new DataView(new ArrayBuffer(extra ? 46 : 30));
      h.setUint32(0, sig, true);
      let p = 4;
      if (extra) h.setUint16(p, 20, true), p += 2;          // version made by
      h.setUint16(p, 20, true); p += 6;                    // version needed, flags 0, method 0 (stored)
      p += 4;                                              // time/date 0
      h.setUint32(p, crc, true); h.setUint32(p + 4, data.length, true); h.setUint32(p + 8, data.length, true);
      h.setUint16(p + 12, nm.length, true);
      if (extra) h.setUint32(42, off, true);               // local header offset
      return new Uint8Array(h.buffer);
    };
    parts.push(head(0x04034b50), nm, data);
    dir.push(head(0x02014b50, true), nm);
    off += 30 + nm.length + data.length;
  }
  const dirLen = dir.reduce((a, b) => a + b.length, 0);
  const end = new DataView(new ArrayBuffer(22));
  end.setUint32(0, 0x06054b50, true); end.setUint16(8, files.length, true); end.setUint16(10, files.length, true);
  end.setUint32(12, dirLen, true); end.setUint32(16, off, true);
  return new Blob([...parts, ...dir, new Uint8Array(end.buffer)], { type: "application/zip" });
}
