<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch } from "vue";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import {
  ArrowLeft,
  Activity,
  Layers,
  MapPin,
  LocateFixed,
  Ruler,
  Monitor,
  Maximize,
  ChevronRight,
  ChevronDown,
  Play,
  Pause,
  Globe2,
  House,
  HeartPulse,
  TriangleAlert,
  UtilityPole,
  RadioTower,
  X,
  Search,
  PanelRight,
  Plus,
  Minus,
} from "lucide-vue-next";
import { groups } from "./codec.mjs";
import {
  atlas,
  point,
  center,
  geoPoint,
  colors,
  escapeHtml,
} from "./atlasData";
import AreaPicker from "./AreaPicker.vue";
import "./atlas.css";
const props = defineProps(["events", "records", "selected", "focus", "now"]);
const emit = defineEmits([
  "select",
  "back",
  "screen",
  "edit",
  "record",
  "related",
  "full",
]);
const el = ref(),
  mode = ref("离线地形"),
  fold = ref(false),
  details = ref(true),
  mobile = ref(innerWidth <= 800),
  group = ref(""),
  min = ref(0),
  area = ref(""),
  path = ref([]),
  text = ref(""),
  matches = ref([]),
  notice = ref(""),
  timeline = ref(0),
  playing = ref(false),
  activeLayer = ref(""),
  measuring = ref(false),
  distance = ref(0),
  coords = ref(""),
  zoom = ref(8),
  heat = ref(false),
  enabled = ref(["行政边界", "交通路网", "河流水系", "距离参考圈", "周边区县"]),
  nearby = ref([]),
  nearOpen = ref(false);
const icons = [RadioTower, HeartPulse, House, UtilityPole, TriangleAlert];
const has = (k) => enabled.value.includes(k);
const prefix = computed(() => path.value.at(-1)?.code || "");
const visible = computed(() =>
  props.events.filter(
    (a, i) =>
      (!timeline.value || i >= props.events.length - timeline.value) &&
      (!min.value || a.mag >= min.value) &&
      a.id.startsWith(prefix.value) &&
      (!group.value ||
        props.records.some((r) => r.event === a.id && r.group === group.value)),
  ),
);
const event = computed(
  () => visible.value.find((a) => a.id === props.selected) || visible.value[0],
);
const site = computed(() => props.records.find((a) => a.id === props.focus));
const filtered = computed(() => {
  const ids = new Set(visible.value.map((a) => a.id));
  return props.records.filter(
    (r) => ids.has(r.event) && (!group.value || group.value === r.group),
  );
});
const records = computed(() =>
  filtered.value.filter((r) => r.event === event.value?.id),
);
const located = computed(() =>
  filtered.value.filter((r) => r.siteLat != null && r.siteLon != null),
);
const activeTime = computed(() =>
  timeline.value
    ? props.events[props.events.length - timeline.value]?.date
    : "全部时间",
);
let map,
  base,
  labels,
  points,
  measure,
  observer,
  player,
  tiles,
  loadId = 0,
  tipTimer,
  tileTimer,
  heatmap,
  paths = [],
  national = [],
  offshore,
  request = 0;
function tip(s) {
  notice.value = s;
  clearTimeout(tipTimer);
  tipTimer = setTimeout(() => (notice.value = ""), 3800);
}
function size() {
  mobile.value = innerWidth <= 800;
  map?.invalidateSize();
}
function marker(pos, cls, html, layer = labels, action) {
  const m = L.marker(pos, {
    icon: L.divIcon({
      className: "gis-icon",
      html: '<div class="' + cls + '">' + html + "</div>",
      iconSize: [0, 0],
    }),
    keyboard: !!action,
    interactive: !!action,
  }).addTo(layer);
  if (action) m.on("click", action);
  return m;
}
function fit(pos, z = 8) {
  if (!map || !pos) return;
  map.setView(pos, z, { animate: false });
  if (!mobile.value) map.panBy([details.value ? 55 : 0, 0], { animate: false });
}
function china() {
  if (!map) return;
  map.fitBounds(
    [
      [3.5, 73],
      [54, 135],
    ],
    {
      paddingTopLeft: [mobile.value ? 15 : 257, 55],
      paddingBottomRight: [!mobile.value && details.value ? 325 : 10, 115],
      animate: false,
    },
  );
}
function locate() {
  const e = event.value;
  if (point(e)) fit(point(e), mobile.value ? 7 : 8);
  else if (center(e)) {
    fit(center(e));
    tip("震中待定位，当前仅显示区县参考中心");
  } else if (e) {
    china();
    tip("无震中或区县坐标，请补录经纬度");
  }
}
function select(id) {
  emit("select", id);
  activeLayer.value = "";
  details.value = true;
  const a = props.events.find((a) => a.id === id);
  if (point(a) || center(a)) fit(point(a) || center(a), mobile.value ? 7 : 8);
  else tip("事件尚未定位");
}
function stepTo(n) {
  timeline.value = n;
  const a = visible.value[0];
  if (a && n) select(a.id);
}
function togglePlay() {
  playing.value = !playing.value;
  if (
    playing.value &&
    (!timeline.value || timeline.value >= props.events.length)
  )
    stepTo(1);
}
function measureClick(e) {
  if (!measuring.value) return;
  const p = e.latlng;
  if (paths.length) distance.value += map.distance(paths.at(-1), p) / 1000;
  paths.push(p);
  L.circleMarker(p, {
    radius: 4,
    color: "#fff",
    fillColor: "#15789f",
    fillOpacity: 1,
  }).addTo(measure);
  L.polyline(paths, { color: "#036a9d", weight: 3, interactive: false }).addTo(
    measure,
  );
  marker(
    p,
    "distance-tag",
    paths.length === 1 ? "起点" : distance.value.toFixed(2) + " km",
    measure,
  );
}
function ruler() {
  measuring.value = !measuring.value;
  measure.clearLayers();
  paths = [];
  distance.value = 0;
  if (measuring.value) tip("依次点击地图测距，再次点击测距按钮清除");
}
async function search() {
  if (!text.value.trim()) return;
  const r = await fetch(
    "/api/regions?q=" + encodeURIComponent(text.value.trim()),
  );
  matches.value = await r.json();
  if (!matches.value.length) tip("区划表中未找到对应名称或编码");
}
async function match(a) {
  matches.value = [];
  text.value = "";
  await selectArea(a.id);
}
async function selectArea(code) {
  const ticket = ++request;
  const parts = [2, 4, 6, 9, 12]
    .filter((n) => n <= code.length)
    .map((n) => code.slice(0, n));
  const nodes = await Promise.all(
    parts.map(async (v, i) => {
      const list = await fetch(
        "/api/areas?parent=" + (parts[i - 1] || ""),
      ).then((r) => r.json());
      return list.find((a) => a.code === v);
    }),
  );
  if (ticket !== request || !map) return;
  if (nodes.some((n) => !n)) {
    tip("该区域在原始区划表中未匹配，保留边界浏览");
    return;
  }
  area.value = code;
  choose(nodes);
}
async function choose(nodes) {
  path.value = nodes;
  activeLayer.value = "";
  timeline.value = 0;
  playing.value = false;
  const code = prefix.value;
  request++;
  if (!code) {
    china();
    return;
  }
  const first = visible.value[0];
  if (first) emit("select", first.id);
  if (nodes.length >= 3) {
    const c = nodes[2];
    if (point(c)) {
      fit(point(c), 9);
      tip("显示" + c.label + "参考中心，非村级坐标");
    } else if (point(first)) fit(point(first));
    else {
      china();
      tip("没有匹配的区县坐标，仅按编码筛选");
    }
  } else {
    const p = national.find((f) =>
      f.properties.id.startsWith(code.slice(0, 2)),
    );
    if (!p) return;
    let f = p;
    if (nodes.length === 2) {
      const child = (await atlas(code.slice(0, 2))).cities.find((v) =>
        v.properties.id.startsWith(code),
      );
      if (prefix.value !== code || !map) return;
      if (child) f = child;
    }
    map.fitBounds(L.geoJSON(f).getBounds(), {
      padding: [60, 60],
      maxZoom: 9,
      animate: false,
    });
  }
  if (mobile.value) fold.value = true;
}
function reset() {
  request++;
  area.value = "";
  path.value = [];
  group.value = "";
  min.value = 0;
  timeline.value = 0;
  playing.value = false;
  activeLayer.value = "";
  china();
}
function tileMode(name) {
  if (name === "分级统计") heat.value = false;
  clearTimeout(tileTimer);
  mode.value = name;
  if (tiles) tiles.remove();
  tiles = null;
  if (name === "在线街道") {
    let errors = 0,
      ready = false;
    const t = L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      attribution:
        '© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
      maxZoom: 19,
    });
    const fail = () => {
      if (tiles === t) {
        tileMode("离线地形");
        tip("在线底图不可用，已切回离线地图");
      }
    };
    tiles = t;
    t.on("tileload", () => {
      ready = true;
      clearTimeout(tileTimer);
    })
      .on("tileerror", () => {
        if (++errors >= 3 && !ready) fail();
      })
      .addTo(map);
    tileTimer = setTimeout(fail, 8500);
  }
  render();
}
function hit(bounds, box) {
  return !(
    box[0] > bounds.getEast() ||
    box[2] < bounds.getWest() ||
    box[1] > bounds.getNorth() ||
    box[3] < bounds.getSouth()
  );
}
const boxes = new WeakMap();
function inView(f, bounds) {
  if (!boxes.has(f)) boxes.set(f, L.geoJSON(f).getBounds());
  return bounds.intersects(boxes.get(f));
}
function shape(feature, style, click) {
  const l = L.geoJSON(feature, {
    style,
    interactive: !!click,
    bubblingMouseEvents: false,
  }).addTo(base);
  if (click)
    l.on("click", (e) => (measuring.value ? measureClick(e) : click(l)));
  return l;
}
async function render() {
  if (!map || !national.length) return;
  const id = ++loadId,
    z = map.getZoom(),
    b = map.getBounds().pad(0.12),
    street = !!tiles,
    stats = mode.value === "分级统计";
  zoom.value = z;
  const provinces = national.filter((f) => inView(f, b));
  let city = [],
    county = [],
    lines = [];
  try {
    if (z >= 5) {
      const parts = await Promise.all(
        provinces.map((f) => atlas(f.properties.id.slice(0, 2))),
      );
      city = parts.flatMap((p) => p.cities).filter((f) => inView(f, b));
      if (z >= 7)
        county = parts.flatMap((p) => p.districts).filter((f) => inView(f, b));
    }
    if (!street && z >= 6)
      lines = await Promise.all(
        ["roads", "rivers_lake_centerlines", "lakes"].map(atlas),
      );
  } catch {
    tip("部分离线图层加载失败");
  }
  if (!map || id !== loadId) return;
  base.clearLayers();
  labels.clearLayers();
  if (has("行政边界") && inView(offshore, b))
    shape(offshore, { color: "#998591", weight: 1.3, fill: false });
  const level = z < 5 ? provinces : z < 7 ? city : county;
  const rows = filtered.value;
  const counts = level.map(
    (f) =>
      rows.filter((a) =>
        a.region.startsWith(
          f.properties.id.slice(
            0,
            z < 5 ? 2 : z < 7 && f.properties.id.endsWith("00") ? 4 : 6,
          ),
        ),
      ).length,
  );
  const max = Math.max(1, ...counts);
  level.forEach((f, i) => {
    const n = counts[i];
    const selected =
      prefix.value.length >= 6 && f.properties.id === prefix.value.slice(0, 6);
    const shade =
      stats && n
        ? "#00897c"
        : selected
          ? "#589fe2"
          : ["#f2f0e5", "#f8f5ec", "#eef3e6", "#f5f3e9"][i % 4];
    shape(
      f,
      {
        fillColor: shade,
        fillOpacity:
          stats && n
            ? 0.24 + (0.62 * n) / max
            : selected
              ? 0.25
              : street
                ? 0
                : 0.85,
        weight: has("行政边界") ? 1 : 0,
        color: selected ? "#197bb1" : "#aaa6a0",
        dashArray: z >= 7 ? "4,4" : null,
      },
      (l) => {
        if (z < 7) {
          const to = map.getBoundsZoom(l.getBounds(), false, L.point(60, 60));
          fit(
            l.getBounds().getCenter(),
            z < 5 ? Math.min(6, Math.max(5, to)) : Math.min(9, Math.max(7, to)),
          );
        } else selectArea(f.properties.id);
      },
    );
  });
  if (!street && lines.length) {
    if (has("河流水系")) {
      const water = lines[1].filter((r) => hit(b, r[0])).map((r) => r[1]);
      if (water.length)
        L.polyline(water, {
          color: "#98c8ed",
          weight: 2,
          interactive: false,
        }).addTo(base);
      for (const [box, ps] of lines[2])
        if (hit(b, box))
          L.polygon(ps, {
            color: "#87bde5",
            weight: 1,
            fillOpacity: 0.65,
            interactive: false,
          }).addTo(base);
    }
    if (has("交通路网"))
      for (const v of [0, 1]) {
        const roads = lines[0]
          .filter((r) => hit(b, r[0]) && r[2] === v)
          .map((r) => r[1]);
        if (roads.length)
          L.polyline(roads, {
            weight: v ? 2.1 : 1.4,
            color: v ? "#b59ae6" : "#f3c269",
            opacity: 0.9,
            interactive: false,
          }).addTo(base);
      }
  }
  if (has("行政边界"))
    for (const f of z >= 7 ? city : provinces)
      shape(f, { fill: false, weight: 1.4, color: "#a091a0", opacity: 0.8 });
  const epic = point(event.value);
  const list = county
    .filter((f) => geoPoint(f) && epic)
    .map((f) => ({
      name: f.properties.name,
      pos: geoPoint(f),
      km: map.distance(epic, geoPoint(f)) / 1000,
    }))
    .sort((a, b) => a.km - b.km);
  nearby.value = list.filter((a) => a.km <= 100).slice(0, 8);
  const used = stats
    ? []
    : visible.value
        .filter(point)
        .map((a) => map.latLngToContainerPoint(point(a)));
  // Give areas with reports priority when labels would otherwise overlap.
  const labelOrder = level
    .map((f, i) => ({ f, i }))
    .sort((a, b) => counts[b.i] - counts[a.i]);
  labelOrder.forEach(({ f, i }) => {
    const p = geoPoint(f);
    if (!p || (!stats && street)) return;
    const xy = map.latLngToContainerPoint(p);
    if (
      used.some((a) => Math.abs(a.x - xy.x) < 69 && Math.abs(a.y - xy.y) < 23)
    )
      return;
    if (!stats && epic && z >= 7 && map.distance(epic, p) < 10000) return;
    used.push(xy);
    marker(
      p,
      "area-label" +
        (z >= 7 ? " county" : "") +
        (stats && counts[i] ? " filled" : ""),
      escapeHtml(f.properties.name) +
        (stats && counts[i] ? " · " + counts[i] : ""),
    );
  });
  draw();
}
function draw() {
  if (!map) return;
  points.clearLayers();
  if (heatmap) {
    heatmap.remove();
    heatmap = null;
  }
  const pos = point(event.value),
    z = map.getZoom();
  if (mode.value === "分级统计") return;
  if (pos && has("距离参考圈") && z >= 6) {
    for (const [i, r] of [100, 50, 30, 10].entries()) {
      L.circle(pos, {
        radius: r * 1000,
        color: "#e64037",
        opacity: 0.58,
        weight: 1.2,
        fillColor: "#ff5149",
        fillOpacity: [0.13, 0.13, 0.16, 0.26][i],
        interactive: false,
      }).addTo(points);
      if (z >= 7)
        marker([pos[0] + r / 111.2, pos[1]], "ring-tag", r + " km", points);
    }
  }
  if (pos && has("周边区县") && z >= 7) {
    const tagPoints = nearby.value.map((a) =>
      map.latLngToContainerPoint(a.pos),
    );
    for (const a of nearby.value) {
      if (a.km < 10) continue;
      L.polyline([pos, a.pos], {
        color: "#834f57",
        dashArray: "5,4",
        weight: 1.3,
        interactive: false,
      }).addTo(points);
      const mid = [(pos[0] + a.pos[0]) / 2, (pos[1] + a.pos[1]) / 2];
      const xy = map.latLngToContainerPoint(mid);
      if (
        a.km >= 45 &&
        z >= 8 &&
        !tagPoints.some(
          (p) => Math.abs(p.x - xy.x) < 62 && Math.abs(p.y - xy.y) < 25,
        )
      ) {
        tagPoints.push(xy);
        marker(mid, "route-tag", a.km.toFixed(1) + " km", points);
      }
    }
  }
  const county = point(path.value[2]) || (!pos && center(event.value));
  if (county) marker(county, "reference", "▣ 区县参考点", points);
  for (const a of visible.value) {
    const p = point(a);
    if (!p) continue;
    const current = event.value?.id === a.id;
    const m = marker(
      p,
      current ? "star" : "other-quake",
      current
        ? "<b>★</b><span>M " + a.mag.toFixed(1) + "</span>"
        : a.mag.toFixed(1),
      points,
      () => select(a.id),
    );
    m.bindTooltip(escapeHtml(a.title) + " · M " + a.mag);
    if (current) m.setZIndexOffset(300);
  }
  const grouped = new Map();
  for (const r of located.value) {
    const key = r.siteLat + "," + r.siteLon;
    if (!grouped.has(key)) grouped.set(key, []);
    grouped.get(key).push(r);
  }
  for (const list of grouped.values()) {
    const r = list[0];
    marker(
      [r.siteLat, r.siteLon],
      "incident",
      '<b style="background:' +
        colors[groups.indexOf(r.group)] +
        '">' +
        (list.length > 1 ? list.length : escapeHtml(r.category.slice(0, 1))) +
        "</b>",
      points,
      () => {
        if (list.length === 1) emit("record", r);
        else {
          activeLayer.value = "site";
          details.value = true;
          shownSites.value = list;
        }
      },
    ).bindTooltip(escapeHtml(r.category) + " · " + list.length + " 条现场记录");
  }
  if (heat.value && L.heatLayer) {
    const data = located.value.map((a) => [a.siteLat, a.siteLon, 1]);
    if (!data.length)
      for (const e of visible.value) {
        const weight = filtered.value.filter((r) => r.event === e.id).length;
        if (point(e) && weight) data.push([...point(e), weight / 5]);
      }
    if (data.length)
      heatmap = L.heatLayer(data, {
        maxZoom: 7,
        radius: 40,
        blur: 26,
        minOpacity: 0.4,
      }).addTo(map);
  }
}
const shownSites = ref([]);
function showGroup(g) {
  if (mobile.value) fold.value = true;
  group.value = group.value === g ? "" : g;
  activeLayer.value = group.value ? "list" : "";
  details.value = true;
}
function jump(r) {
  if (r.siteLat != null) fit([r.siteLat, r.siteLon], 12);
  else if (point(event.value)) locate();
  emit("record", r);
}
watch([group, min], () => {
  if (event.value && event.value.id !== props.selected) select(event.value.id);
});
watch(
  () => [
    prefix.value,
    group.value,
    min.value,
    timeline.value,
    props.selected,
    heat.value,
    enabled.value,
    JSON.stringify(props.events),
    JSON.stringify(props.records.map((a) => [a.id, a.siteLat, a.siteLon])),
  ],
  () => {
    if (map) render();
  },
  { deep: true },
);
onMounted(async () => {
  fold.value = mobile.value;
  details.value = !mobile.value;
  map = L.map(el.value, {
    zoomControl: false,
    preferCanvas: true,
    zoomSnap: 0.25,
    minZoom: 2,
    maxZoom: 18,
    zoomAnimation: false,
    attributionControl: false,
  });
  window.L = L;
  await import("leaflet.heat");
  if (!map) return;
  L.control.attribution({ prefix: false, position: "bottomright" }).addTo(map);
  L.control
    .scale({ imperial: false, position: "bottomleft", maxWidth: 90 })
    .addTo(map);
  base = L.layerGroup().addTo(map);
  labels = L.layerGroup().addTo(map);
  points = L.layerGroup().addTo(map);
  measure = L.layerGroup().addTo(map);
  map
    .on("moveend", render)
    .on("click", measureClick)
    .on(
      "mousemove",
      (e) =>
        (coords.value =
          e.latlng.lng.toFixed(4) + "° E  " + e.latlng.lat.toFixed(4) + "° N"),
    );
  observer = new ResizeObserver(size);
  observer.observe(el.value);
  [national, offshore] = await Promise.all([
    atlas("provinces"),
    atlas("offshore"),
  ]);
  if (!map) return;
  if (site.value?.siteLat != null)
    fit([site.value.siteLat, site.value.siteLon], 11);
  else if (event.value) locate();
  else china();
  render();
  player = setInterval(() => {
    if (playing.value) {
      if (timeline.value >= props.events.length) playing.value = false;
      else stepTo(timeline.value + 1);
    }
  }, 2100);
});
onBeforeUnmount(() => {
  clearInterval(player);
  clearTimeout(tileTimer);
  clearTimeout(tipTimer);
  observer?.disconnect();
  map?.remove();
  map = null;
});
</script>
<template>
  <div class="atlas" :class="{ measuring }">
    <div class="atlas-head">
      <button @click="emit('back')" title="返回综合概览">
        <ArrowLeft /> <span>震析 · 应急地图</span>
      </button>
      <h1>
        {{ event?.demo ? "【演示】" : ""
        }}{{
          event
            ? event.title +
              " " +
              (event.mag != null ? "M " + event.mag.toFixed(1) : "待定位")
            : "地震灾情分布"
        }}
      </h1>
      <div>
        <small>{{
          new Date(now).toLocaleString("zh-CN", { hour12: false })
        }}</small><button title="指挥大屏" @click="emit('screen')">
          <Monitor /></button
        ><button title="全屏" @click="emit('full')"><Maximize /></button>
      </div>
    </div>
    <div ref="el" class="atlas-map"></div>
    <div class="atlas-tools">
      <button title="地图图层" @click="fold = !fold"><Layers />图层</button>
      <button @click="reset"><Globe2 />全国</button>
      <button title="回到震中" @click="locate"><LocateFixed />震中</button>
      <button :class="{ chosen: measuring }" @click="ruler">
        <Ruler />{{ measuring ? "结束" : "测距" }}
      </button>
      <button title="放大" @click="map.zoomIn()"><Plus /></button
      ><button title="缩小" @click="map.zoomOut()"><Minus /></button>
    </div>
    <div v-show="!fold" class="atlas-layers">
      <div class="cap">
        空间图层<button @click="fold = true"><X /></button>
      </div>
      <label
        v-for="n in [
          '行政边界',
          '交通路网',
          '河流水系',
          '距离参考圈',
          '周边区县',
        ]"
        ><input
          type="checkbox"
          :value="n"
          v-model="enabled"
          :disabled="
            mode === '在线街道' && ['交通路网', '河流水系'].includes(n)
          "
        />{{ n }}</label
      >
      <label
        ><input
          type="checkbox"
          v-model="heat"
          :disabled="mode === '分级统计'"
        />上报热力</label
      >
      <div class="cap">灾情筛选</div>
      <button
        v-for="(g, i) in groups"
        :key="g"
        :class="{ chosen: group === g }"
        @click="showGroup(g)"
      >
        <component :is="icons[i]" :style="{ color: colors[i] }" />{{ g
        }}<span>{{ props.records.filter((r) => r.group === g).length }}</span>
      </button>
      <button v-if="group" @click="showGroup(group)">清除筛选</button>
      <select v-model="min">
        <option :value="0">全部震级</option>
        <option v-for="m in [3, 4, 5, 6, 7]" :value="m">M ≥ {{ m }}</option>
      </select>
    </div>
    <div class="atlas-switch">
      <button
        v-for="n in ['离线地形', '在线街道', '分级统计']"
        :class="{ chosen: mode === n }"
        @click="tileMode(n)"
      >
        {{ n === "离线地形" ? "离线地图" : n }}
      </button>
      <button title="信息面板" @click="details = !details">
        <PanelRight />
      </button>
    </div>
    <div class="atlas-panel" v-show="details">
      <div class="atlas-title">
        <span><MapPin />区域检索</span
        ><button @click="details = false"><X /></button>
      </div>
      <div class="ap-inner">
        <div class="a-search">
          <input
            v-model="text"
            placeholder="地名 / 12 位区划码"
            @keyup.enter="search"
          /><button @click="search"><Search /></button>
        </div>
        <div v-if="matches.length" class="a-options">
          <button @click="matches = []">收起结果</button
          ><button v-for="m in matches" @click="match(m)">{{ m.name }}</button>
        </div>
        <AreaPicker v-model="area" compact @choose="choose" />
        <div v-if="path.length" class="a-path">
          {{ path.at(-1)?.label }} · {{ prefix }} ·
          {{ path.at(-1)?.villages ?? 1 }} 个村级编码
          <button @click="reset">清除</button>
        </div>
      </div>
      <div class="atlas-title">
        <span><Activity />震区基本信息</span
        ><b>{{ visible.length }} 起 / {{ filtered.length }} 条</b>
      </div>
      <div v-if="event" class="ap-inner">
        <select
          class="event-select"
          :value="event.id"
          @change="select($event.target.value)"
        >
          <option v-for="a in visible" :value="a.id">
            {{ a.title }} · {{ a.date.slice(0, 10) }}
          </option>
        </select>
        <div class="a-metrics">
          <div>
            <small>震级</small><b>M {{ event.mag?.toFixed(1) ?? "—" }}</b>
          </div>
          <div>
            <small>震源深度</small><b>{{ event.depth ?? "—" }} km</b>
          </div>
          <div>
            <small>关联上报</small><b>{{ records.length }} 条</b>
          </div>
        </div>
        <div class="a-row"><span>发震时间</span>{{ event.date }}</div>
        <div class="a-row">
          <span>震中坐标</span
          >{{
            point(event) ? event.lon + "° E / " + event.lat + "° N" : "待补录"
          }}
        </div>
        <div class="a-row"><span>编码地区</span>{{ event.name }}</div>
        <button class="a-fold" @click="nearOpen = !nearOpen">
          100 km 内最近参考点（最多 8 个） · {{ nearby.length }}<ChevronDown />
        </button>
        <template v-if="nearOpen"
          ><button class="a-row" v-for="a in nearby" @click="fit(a.pos, 9)">
            {{ a.name }}<b>{{ a.km.toFixed(1) }} km</b></button
          ><small v-if="!nearby.length"
            >请定位震中查看周边参考点</small
          ></template
        >
        <button class="a-fold" @click="activeLayer = activeLayer ? '' : 'list'">
          {{ activeLayer === "site" ? "同位置上报" : "灾情明细"
          }}<ChevronDown />
        </button>
        <template v-if="activeLayer"
          ><button
            class="a-record"
            v-for="a in activeLayer === 'site' ? shownSites : records"
            @click="jump(a)"
          >
            <span
              >{{ a.category }} · {{ a.indicator
              }}<small
                >{{ a.siteLat == null ? "仅关联事件" : "含现场坐标" }} ·
                {{ a.carrier }}</small
              ></span
            ><b>{{ a.media ? "查看附件" : a.value }}</b>
          </button></template
        >
        <div class="a-actions">
          <button @click="emit('edit', event)">编辑事件</button
          ><button @click="emit('related', event.id)">
            查看上报<ChevronRight />
          </button>
        </div>
      </div>
      <div v-else class="ap-inner">
        该范围暂无匹配事件。<button @click="reset">重置筛选</button>
      </div>
    </div>
    <div class="atlas-legend">
      <span v-if="mode === '分级统计'"
        ><i />{{ zoom < 5 ? "省级" : zoom < 7 ? "市级" : "区县" }}上报量 ·
        由浅至深</span
      >
      <span v-else-if="heat"
        >{{ located.length ? "按现场坐标" : "按震中汇总" }} · 上报热力</span
      >
      <span v-else>★ 震中　● 上报现场</span>
      <span
        v-if="
          has('距离参考圈') && zoom >= 6 && mode !== '分级统计' && point(event)
        "
        >10 / 30 / 50 / 100 km · 距离圈，非烈度范围</span
      >
    </div>
    <div class="atlas-time">
      <button
        @click="togglePlay"
        :disabled="!events.length"
        :title="playing ? '暂停' : '播放时间轴'"
      >
        <Pause v-if="playing" /><Play v-else /></button
      ><span>{{ activeTime }}</span>
      <input
        type="range"
        min="0"
        :max="events.length"
        :value="timeline"
        @input="
          playing = false;
          stepTo(+$event.target.value);
        "
        aria-label="时间轴"
      /><button
        @click="
          stepTo(0);
          playing = false;
        "
      >
        全部
      </button>
    </div>
    <div class="atlas-foot">
      <span>{{ coords }}　Z{{ zoom }}</span
      >区划 · DataV　路网 / 水系 · Natural Earth
    </div>
    <div v-if="notice || measuring" class="atlas-tip">
      {{ notice || "测距 " + distance.toFixed(2) + " km" }}
    </div>
  </div>
</template>
