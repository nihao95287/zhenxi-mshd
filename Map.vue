<script setup>
import { onMounted, onUnmounted, ref, watch } from "vue";
import * as ec from "echarts";
const props = defineProps(["events", "dark", "selected", "records"]);
const emit = defineEmits(["select"]);
const el = ref();
let chart, observer;
function paint() {
  if (!chart) return;
  const d = props.dark;
  const data = props.events
    .filter((a) => a.lon != null)
    .map((a) => ({
      name: a.title,
      id: a.id,
      value: [a.lon, a.lat, a.mag],
      itemStyle: {
        color: a.mag >= 6 ? "#fa6347" : a.mag >= 4 ? "#f9a329" : "#0bb99a",
      },
    }));
  const provinces = ec.getMap("cn").geoJSON.features.map((f) => {
    const count = props.records.filter((r) =>
      r.region.startsWith(String(f.properties.adcode).slice(0, 2)),
    ).length;
    return {
      name: f.properties.name,
      value: count,
      itemStyle: count
        ? {
            areaColor: d
              ? count > 10
                ? "#137c89"
                : "#15596a"
              : count > 10
                ? "#61bfac"
                : "#9bd7c8",
          }
        : {},
    };
  });
  const points = {
    coordinateSystem: "geo",
    data,
    symbolSize: (v) => 7 + v[2] * 1.1,
  };
  chart.setOption({
    animation: false,
    tooltip: {
      trigger: "item",
      renderMode: "richText",
      formatter: (p) =>
        p.data?.id
          ? p.name + "   M " + p.value[2].toFixed(1)
          : p.name +
            " · " +
            (provinces.find((v) => v.name === p.name)?.value || 0) +
            " 条",
    },
    geo: {
      map: "cn",
      regions: provinces,
      roam: true,
      scaleLimit: { min: 0.7, max: 20 },
      layoutCenter: ["50%", "51%"],
      layoutSize: "99%",
      aspectScale: 1.03,
      itemStyle: {
        areaColor: d ? "#133e54" : "#c9e6df",
        borderColor: d ? "#287088" : "#fcfffe",
        borderWidth: 1.2,
        shadowColor: d ? "#053e51" : "#abcdca",
        shadowBlur: 3,
        shadowOffsetY: 2,
      },
      label: {
        show: true,
        fontSize: 10,
        color: d ? "#82b5be" : "#628a85",
        formatter: (p) =>
          /北京|天津|上海|香港|澳门|海南|河北|宁夏/.test(p.name)
            ? ""
            : p.name.replace(
                /维吾尔自治区|回族自治区|壮族自治区|自治区|省|市|特别行政区/g,
                "",
              ),
      },
      emphasis: {
        itemStyle: { areaColor: d ? "#185d6d" : "#94d6c7" },
        label: { color: "#12665b" },
      },
    },
    series: [
      {
        ...points,
        type: "scatter",
        silent: true,
        symbolSize: (v) => v[2] * 5,
        itemStyle: { opacity: 0.18 },
      },
      {
        ...points,
        type: "scatter",
        itemStyle: { borderColor: "white", borderWidth: 1.7, opacity: 1 },
      },
      {
        type: "effectScatter",
        coordinateSystem: "geo",
        symbolSize: 15,
        rippleEffect: { scale: 3.3 },
        data: data.filter((a) => a.id === props.selected),
        z: 5,
      },
    ],
  });
}
function zoom(k) {
  if (!chart) return;
  if (!k) {
    chart.clear();
    paint();
    return;
  }
  const geo = chart.getOption().geo[0];
  chart.setOption({
    geo: {
      zoom: k ? Math.min(20, Math.max(0.7, geo.zoom * k)) : 1,
      center: k ? geo.center : [104, 31],
    },
  });
}
onMounted(async () => {
  const map = await fetch("/china.json").then((r) => r.json());
  if (!el.value) return;
  if (!ec.getMap("cn")) ec.registerMap("cn", map);
  chart = ec.init(el.value);
  chart.on("click", (p) => {
    if (p.data?.id) emit("select", p.data.id);
    else {
      const f = ec
        .getMap("cn")
        .geoJSON.features.find((f) => f.properties.name === p.name);
      const a = props.events.find((a) =>
        a.region.startsWith(String(f?.properties.adcode).slice(0, 2)),
      );
      if (a) emit("select", a.id);
    }
  });
  observer = new ResizeObserver(() => chart.resize());
  observer.observe(el.value);
  paint();
});
watch(() => [props.events, props.selected, props.dark, props.records], paint, {
  deep: true,
});
onUnmounted(() => {
  observer?.disconnect();
  chart?.dispose();
});
</script>
<template>
  <div class="mapwrap">
    <div ref="el" class="canvas"></div>
    <div class="zoom">
      <button @click="zoom(1.35)">＋</button
      ><button @click="zoom(0.74)">−</button><button @click="zoom(0)">◎</button>
    </div>
    <div class="legend">
      <span><i style="background: #fa6347"></i>≥ 6.0</span
      ><span><i style="background: #f9a329"></i>4.0 – 5.9</span
      ><span><i style="background: #0bb99a"></i>＜ 4.0</span>
    </div>
  </div>
</template>
