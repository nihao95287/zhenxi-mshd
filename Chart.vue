<script setup>
import { onMounted, onUnmounted, watch, ref } from "vue";
import * as ec from "echarts";
const p = defineProps(["values", "color", "donut", "dark"]);
const el = ref();
let chart, observer;
function draw() {
  const color = p.color || "#0ca58b";
  chart.setOption(
    p.donut
      ? {
          animation: false,
          color: ["#0ca58b", "#5583ec", "#ffb451", "#8e7adb", "#f17864"],
          tooltip: { trigger: "item" },
          series: [
            {
              type: "pie",
              radius: ["69%", "94%"],
              label: { show: false },
              itemStyle: {
                borderWidth: 3,
                borderColor: p.dark ? "#102c3e" : "white",
                borderRadius: 4,
              },
              data: p.values,
            },
          ],
        }
      : {
          animation: false,
          grid: { top: 4, right: 2, bottom: 2, left: 2 },
          xAxis: { type: "category", show: false, boundaryGap: false },
          yAxis: { type: "value", show: false, min: "dataMin" },
          series: [
            {
              type: "line",
              smooth: 0.4,
              showSymbol: false,
              data: p.values,
              lineStyle: { color, width: 2 },
              areaStyle: {
                color: new ec.graphic.LinearGradient(0, 0, 0, 1, [
                  { offset: 0, color: color + "52" },
                  { offset: 1, color: color + "03" },
                ]),
              },
            },
          ],
        },
  );
}
onMounted(() => {
  chart = ec.init(el.value);
  observer = new ResizeObserver(() => chart.resize());
  observer.observe(el.value);
  draw();
});
watch(() => [p.values, p.dark], draw, { deep: true });
onUnmounted(() => {
  observer.disconnect();
  chart.dispose();
});
</script>
<template><div ref="el" class="chart"></div></template>
