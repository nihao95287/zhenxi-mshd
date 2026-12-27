const { CFB } = require("xlsx");
const regions = new Map();
const b = CFB.find(
  CFB.read("region_code(1).xls", { type: "file" }),
  "Workbook",
).content;
// 本实验表采用 BIFF8 共享字符串，按 CONTINUE 边界读取，避免创建数百万个单元格对象
let strings = [],
  row = [];
for (let i = 0; i < b.length - 4;) {
  const type = b.readUInt16LE(i),
    len = b.readUInt16LE(i + 2),
    p = i + 4;
  i = p + len;
  if (type === 252) {
    let pos = p + 8;
    function next() {
      if (b.readUInt16LE(i) !== 60) throw Error("SST");
      pos = i + 4;
      i = pos + b.readUInt16LE(i + 2);
    }
    for (let j = 0; j < b.readUInt32LE(p + 4); j++) {
      if (pos === i) next();
      let n = b.readUInt16LE(pos),
        flag = b[pos + 2];
      pos += 3;
      if (flag > 1) throw Error("unexpected SST format");
      let s = "";
      while (n) {
        if (pos === i) {
          next();
          flag = b[pos++];
        }
        const count = Math.min(n, Math.floor((i - pos) / (flag + 1)));
        if (!count) throw Error("invalid chunk");
        const end = pos + count * (flag + 1);
        s += b.toString(flag ? "utf16le" : "latin1", pos, end);
        pos = end;
        n -= count;
      }
      strings.push(s);
    }
  }
  if (type === 253) {
    const col = b.readUInt16LE(p + 2);
    if (!col) row = [];
    row[col] = strings[b.readUInt32LE(p + 6)];
    if (col === 5 && /^\d{12}$/.test(row[0]))
      regions.set(row[0], row.slice(1, 6));
  }
}

const rows = [...regions.keys()].sort().map((id) => {
  const fields = regions.get(id);
  if (
    fields.length !== 5 ||
    Array.from(fields).some((f) => !f || /[\t\r\n]/.test(f))
  )
    throw Error("Invalid region " + id);
  return [id, ...fields].join("\t");
});
if (rows.length !== 589096)
  throw Error("Unexpected region count " + rows.length);
const data = rows.join("\n") + "\n";
require("fs").writeFileSync(
  "src/main/resources/regions.tsv.gz",
  require("zlib").gzipSync(data),
);
console.log(rows.length, regions.get("632626200206"));
