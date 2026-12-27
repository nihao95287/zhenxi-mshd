<script setup>
import { ref, watch } from "vue";
const props = defineProps({ modelValue: String, compact: Boolean });
const emit = defineEmits(["update:modelValue", "choose"]);
const labels = [
  "省 / 直辖市",
  "市 / 自治州",
  "区 / 县",
  "街道 / 乡镇",
  "村 / 社区",
];
const levels = ref([]),
  selection = ref([]),
  error = ref("");
const branches = new Map();
let seq = 0;
async function branch(code) {
  if (!branches.has(code)) {
    const r = await fetch("/api/areas?parent=" + code);
    if (!r.ok) throw Error();
    branches.set(code, await r.json());
  }
  return branches.get(code);
}
watch(
  () => props.modelValue,
  async (id) => {
    if (
      !props.compact &&
      !id &&
      selection.value.length > 0 &&
      selection.value.length < 5
    )
      return;
    if (id && selection.value.at(-1) === id) return;

    const ticket = ++seq;
    const ids = /^\d{2,12}$/.test(id)
      ? [2, 4, 6, 9, 12]
          .filter((n) => n <= id.length)
          .map((n) => id.slice(0, n))
      : [];
    try {
      const options = await Promise.all(["", ...ids.slice(0, 4)].map(branch));
      if (seq !== ticket) return;
      levels.value = options;
      selection.value = ids;
      error.value = "";
    } catch {
      error.value = "区划加载失败";
    }
  },
  { immediate: true },
);
async function choose(i, code) {
  const ticket = ++seq;
  selection.value = selection.value.slice(0, i);
  levels.value = levels.value.slice(0, i + 1);
  if (code) selection.value.push(code);
  const n = selection.value.length,
    last = selection.value[n - 1];
  const path = selection.value.map((v, j) =>
    levels.value[j].find((o) => o.code === v),
  );
  emit("update:modelValue", props.compact ? last || "" : n === 5 ? last : "");
  emit("choose", path);
  if (n < 5 && code)
    try {
      const list = await branch(code);
      if (ticket === seq) levels.value[i + 1] = list;
    } catch {
      error.value = "无法加载下级区划";
    }
}
</script>
<template>
  <div class="area-picker" :class="{ compact }">
    <select
      v-for="(label, i) in labels"
      :key="i"
      :aria-label="label"
      :disabled="!levels[i]?.length"
      :value="selection[i] || ''"
      @change="choose(i, $event.target.value)"
    >
      <option value="">{{ label }}</option>
      <option v-for="v in levels[i]" :value="v.code" :key="v.code">
        {{ v.label }}
      </option></select
    ><small v-if="error">{{ error }}</small>
  </div>
</template>
<style scoped>
.area-picker {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(132px, 1fr));
  gap: 7px;
  margin: 10px 0;
}
.area-picker select {
  width: 100%;
  text-overflow: ellipsis;
}
.compact {
  grid-template-columns: 1fr 1fr;
}
.compact select {
  font-size: 12px;
  padding: 7px;
}
.compact select:last-of-type {
  grid-column: 1/-1;
}
</style>
