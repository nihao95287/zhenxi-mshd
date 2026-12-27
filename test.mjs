import assert from "node:assert/strict";
import { startTest } from "./test-server.mjs";
import { example as code } from "./codec.mjs";
import XLSX from "xlsx";
const proc = await startTest(3109);
const base = "http://127.0.0.1:3109/api/";
let token = "",
  n = 0;
async function api(url, body, status = 200, method = body ? "POST" : "GET") {
  const f = body instanceof FormData;
  const r = await fetch(base + url, {
    method,
    headers: {
      Authorization: "Bearer " + token,
      ...(f ? {} : { "Content-Type": "application/json" }),
    },
    body: f ? body : JSON.stringify(body),
  });
  const data = await r.json();
  assert.equal(r.status, status, url + ": " + data.error);
  n++;
  return data;
}
try {
  const decoded = await api("decode", { code });
  assert.match(decoded.name, /果洛新村/);
  assert.equal(decoded.category, "砖木");
  assert.equal(decoded.indicator, "一般损坏面积");
  for (const bad of [
    code.slice(1),
    code.replace("0522", "0230"),
    code.slice(0, -1) + "9",
    "000000000000" + code.slice(12),
    code.replace("1010302001", "9990302001"),
  ])
    await api("decode", { code: bad }, 400);

  const path = await api("areas/" + decoded.region);
  assert.deepEqual(
    path.map((a) => a.label),
    ["青海省", "果洛藏族自治州", "玛多县", "黄河乡", "果洛新村"],
  );
  let parent = "";
  for (const a of path) {
    const siblings = await api("areas?parent=" + parent);
    if (!parent) {
      assert.equal(siblings.length, 29);
      assert.equal(
        siblings.reduce((sum, item) => sum + item.villages, 0),
        589096,
      );
    }
    const match = siblings.find((v) => v.code === a.code);
    assert.equal(match.label, a.label);
    if (a.tier === 3) assert(Math.abs(match.lon - 98.2) < 0.1);
    if (a.tier > 3) assert.equal(match.lon, null);
    parent = a.code;
  }
  await api("areas?parent=63262", undefined, 400);
  await api("records/1/location", { lon: 98, lat: 34 }, 403, "PUT");

  const data = { code, value: "88 平方米" };
  await api("records", data, 403);
  token = (await api("login", { name: "admin", password: "Zhenxi2026" })).token;
  const event = {
    id: code.slice(0, 12) + "20240522020400",
    title: "测试",
    lon: 98,
    lat: 34,
    mag: 3,
    depth: 12,
  };
  await api("events", event);
  await api("events", { ...event, title: "更新" });
  assert.equal(
    (await api("state")).events.find((a) => a.id === event.id).title,
    "更新",
  );
  await api("events/" + event.id, undefined, 200, "DELETE");
  await api("events/" + decoded.event, undefined, 400, "DELETE");
  const batch = await api("decode", { codes: [code, "bad"] });
  assert(batch[1].error);
  assert.equal(
    (await api("regions?q=" + decoded.region))[0].name,
    decoded.name,
  );
  await api("policy", { days: 1 });
  assert((await api("records?archive=1")).length > 0);
  await api("records", [data, { code: "123" }], 400);
  assert(!(await api("records")).some((a) => a.value === data.value));
  await api("records", [data, data]);
  const rows = (await api("records?code=" + code)).filter(
    (a) => a.value === data.value,
  );
  assert.equal(rows.length, 2);
  const url = "records/" + rows[0].id;

  await api(url + "/location", { lon: 195, lat: 33 }, 400, "PUT");
  await api(url + "/location", { lon: 98.43, lat: 34.65 }, 200, "PUT");
  const pinned = (await api("records?code=" + code)).find(
    (a) => a.id === rows[0].id,
  );
  assert.equal(pinned.siteLat, 34.65);
  assert.equal(pinned.siteLon, 98.43);
  await api(url + "/location", { clear: true }, 200, "PUT");
  assert.equal(
    (await api("records?code=" + code)).find((a) => a.id === rows[0].id)
      .siteLat,
    null,
  );

  await api(url, { value: "12 平方米" }, 200, "PATCH");
  await api(url, { archive: 1 }, 200, "PATCH");
  await api(url, { archive: 0 }, 200, "PATCH");
  await api(url, undefined, 200, "DELETE");
  const book = await (await fetch(base + "export?template=1")).arrayBuffer();
  assert.equal(XLSX.read(book).Sheets["灾情"].A2.v, code);
  const form = new FormData();
  form.append("files", new Blob([book]), "input.xlsx");
  form.append(
    "files",
    new Blob(["\uFEFFID,value\n" + code + ",500 平方米\nabc,23"]),
    "input.csv",
  );
  const img = Buffer.from(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=",
    "base64",
  );
  form.append(
    "files",
    new Blob([img]),
    code.slice(0, 29) + "1" + code.slice(30) + ".png",
  );
  const result = await api("import", form);
  assert.equal(result.count, 3);
  assert.equal(
    (await api("records")).filter((a) => !a.demo && a.value === "500 平方米")
      .length,
    2,
  );
  assert.equal(result.errors.length, 1);
  const media = (await api("records")).find((a) => a.media);
  assert.deepEqual(
    Buffer.from(await (await fetch(base + "file/" + media.id)).arrayBuffer()),
    img,
  );
  await api("demo", undefined, 200, "DELETE");
  assert((await api("state")).events.some((a) => a.id === decoded.event));
  await api("users", {
    name: "operator",
    password: "12345678",
    role: "录入员",
  });
  token = (await api("login", { name: "operator", password: "12345678" }))
    .token;
  await api("purge", undefined, 403, "DELETE");
  await api("records", data);
  await api("logout", {});
  await api("records", data, 403);
  console.log(n + " API checks passed");
} finally {
  proc.kill();
}
