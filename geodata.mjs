// Optional regeneration. Source paths and terms are documented in README.
import {
  readFileSync as read,
  writeFileSync as write,
  existsSync,
  mkdirSync,
} from "node:fs";
import { simplify } from "@turf/simplify";
import gcoord from "gcoord";
const root = ".tools/china-geojson-offline-main/data/",
  out = "public/atlas/";
mkdirSync(out, { recursive: true });
const load = (path) => JSON.parse(read(path, "utf8")).features;
const save = (file, data) => write(out + file + ".json", JSON.stringify(data));
const rounded = (p) => p.map((v) => +v.toFixed(5));
function convert(p) {
  return typeof p[0] === "number"
    ? rounded(gcoord.transform(p, gcoord.GCJ02, gcoord.WGS84))
    : p.map(convert);
}
function get(file, level) {
  return load(root + file + ".json")
    .filter((f) => f.properties.name && f.geometry)
    .map((f) => {
      let { adcode, name, center } = f.properties;
      const geometry = simplify(f, {
        tolerance: level === 1 ? 0.013 : 0.003,
      }).geometry;
      geometry.coordinates = convert(geometry.coordinates);
      return {
        type: "Feature",
        properties: {
          id: String(adcode),
          name,
          center: center && convert(center),
        },
        geometry,
      };
    });
}
const offshore = load(root + "100000_full.json").find(
  (f) => f.properties.adchar === "JD",
);
offshore.geometry.coordinates = convert(offshore.geometry.coordinates);
save("offshore", offshore);
const provinces = get("100000_full", 1);
const index = [];
for (const p of provinces) {
  const prefix = p.properties.id.slice(0, 2);
  const cities = get(p.properties.id, 2),
    districts = [];
  for (const c of cities) {
    const file = "cities/" + c.properties.id;
    if (existsSync(root + file + ".json")) districts.push(...get(file, 3));
    else districts.push(c);
  }
  for (const d of districts) {
    const { id, name, center } = d.properties;
    if (center && /^\d{6}$/.test(id)) index.push([id, name, ...center]);
  }
  save(prefix, { cities, districts });
}
save("provinces", provinces);
write(
  "src/main/resources/centers.tsv",
  index.map((r) => r.join("\t")).join("\n"),
);
console.log("centers", index.length);
for (const layer of ["roads", "rivers_lake_centerlines", "lakes"]) {
  const paths = [];
  for (const f of load(".tools/" + layer + ".json")) {
    if (!f.geometry) continue;
    let g = simplify(f, { tolerance: 0.002 }).geometry;
    function path(points) {
      if (!points.length) return;
      if (!Array.isArray(points[0][0])) {
        const box = [180, 90, -180, -90];
        for (const [x, y] of points) {
          box[0] = Math.min(box[0], x);
          box[1] = Math.min(box[1], y);
          box[2] = Math.max(box[2], x);
          box[3] = Math.max(box[3], y);
        }
        if (box[2] < 73 || box[0] > 135 || box[1] > 54 || box[3] < 17) return;
        paths.push([
          rounded(box),
          points.map(([x, y]) => rounded([y, x])),
          f.properties.type === "Major Highway" || f.properties.expressway === 1
            ? 1
            : 0,
        ]);
      } else points.forEach(path);
    }
    path(g.coordinates);
  }
  save(layer, paths);
  console.log(layer, paths.length);
}
