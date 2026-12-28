<script setup>
import { ref, computed, onMounted, onUnmounted, watch } from "vue";
import {
  Activity,
  LayoutDashboard,
  MapPinned,
  Monitor,
  RadioTower,
  Files,
  ScanLine,
  ArrowLeftRight,
  Archive,
  Settings,
  ChevronRight,
  ArrowUpRight,
  Plus,
  Upload,
  Download,
  LocateFixed,
  Layers,
  Clock3,
  ArrowLeft,
  Maximize,
  RefreshCw,
  X,
  Menu,
  Search,
  UserRound,
  Globe2,
} from "lucide-vue-next";
import {
  groups,
  sub,
  indicators,
  sources,
  carriers,
  example,
} from "./codec.mjs";
import Atlas from "./Atlas.vue";
import AreaPicker from "./AreaPicker.vue";
const mapFocus = ref(null);
import GeoMap from "./Map.vue";
import Chart from "./Chart.vue";
const nav = [
  "综合概览",
  "灾情地图",
  "指挥大屏",
  "地震事件",
  "灾情管理",
  "编码中心",
  "数据交换",
  "归档管理",
  "系统管理",
];
const icons = [
  LayoutDashboard,
  MapPinned,
  Monitor,
  RadioTower,
  Files,
  ScanLine,
  ArrowLeftRight,
  Archive,
  Settings,
];
const page = ref(+location.hash.slice(1) || 0),
  menu = ref(false),
  state = ref({ records: [], events: [], user: {}, logs: [], users: [] }),
  now = ref(Date.now()),
  msg = ref(""),
  modal = ref(""),
  form = ref({}),
  selected = ref(""),
  search = ref(""),
  group = ref(""),
  filter = ref(""),
  carrier = ref(""),
  limit = ref(1),
  regionQuery = ref(""),
  regions = ref([]),
  code = ref(example),
  result = ref(null),
  files = ref([]),
  outcome = ref(null),
  busy = ref(false),
  days = ref(90);
const batch = ref(""),
  batchRows = ref([]);
async function decodeList() {
  batchRows.value = await api("decode", {
    codes: batch.value.trim().split(/\s+/),
  });
}
const part = ref({
  region: "632626200206",
  date: "2021-05-22T02:04:00",
  source: "101",
  carrier: 0,
  g: 2,
  s: 1,
  i: 0,
});
const pad = (n, k = 2) => String(n).padStart(k, "0");
const generated = computed(() => {
  const a = part.value;
  return (
    a.region +
    a.date.replace(/\D/g, "").padEnd(14, "0") +
    a.source +
    a.carrier +
    (+a.g + 1) +
    pad(+a.s + 1) +
    pad(+a.i + 1, 3)
  );
});
const user = computed(() => state.value.user),
  admin = computed(() => user.value.role === "管理员");
const events = computed(() => state.value.events),
  active = computed(() => state.value.records.filter((a) => !a.archive));
const current = computed(() =>
  events.value.find((a) => a.id === selected.value),
);
const archiveTotal = computed(
  () => state.value.records.filter((a) => a.archive === 1).length,
);
const filtering = computed(() =>
  Boolean(search.value.trim() || filter.value || group.value || carrier.value),
);
function clearFilters() {
  search.value = filter.value = group.value = carrier.value = "";
  limit.value = 1;
}
function showActive() {
  const query = search.value.trim();
  go(4);
  search.value = query;
}
const rows = computed(() =>
  state.value.records.filter(
    (a) =>
      a.archive === +(page.value === 7) &&
      (!filter.value || a.event === filter.value) &&
      (!group.value || a.group === group.value) &&
      (!carrier.value || a.carrier === carrier.value) &&
      (!search.value.trim() ||
        [a.name, a.code, a.group, a.category, a.source, a.value, a.indicator]
          .join(" ")
          .includes(search.value.trim())),
  ),
);
const shown = computed(() =>
  events.value.filter(
    (a) =>
      a.title.includes(search.value) ||
      a.id.includes(search.value) ||
      a.name.includes(search.value),
  ),
);
const mode = ref(false);
const breakdown = computed(() =>
  mode.value
    ? ["业务报送", "泛在感知", "其他数据"].map((name, i) => ({
        name,
        value: active.value.filter((a) => Number(a.code[26]) === i + 1).length,
      }))
    : counts.value,
);
const colors = ["#0ca58b", "#5583ec", "#ffb451", "#8e7adb", "#f17864"];
const counts = computed(() =>
  groups.map((name) => ({
    name,
    value: active.value.filter((a) => a.group === name).length,
  })),
);
const areas = computed(() => {
  const arr = {};
  for (const a of active.value) {
    const k = a.name.split(" ")[0];
    arr[k] = (arr[k] || 0) + 1;
  }
  return Object.entries(arr)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 6);
});
const cards = computed(() => {
  const stats = (arr) => [
    new Set(arr.map((a) => a.event)).size,
    arr.length,
    new Set(arr.map((a) => a.region.slice(0, 6))).size,
    arr.filter((a) => a.media).length,
  ];
  const n = stats(active.value);
  n[0] = events.value.length;
  const trend = Array.from({ length: 14 }, (_, i) =>
    stats(
      active.value.filter((a) => a.stamp <= now.value - (13 - i) * 86400000),
    ),
  );
  return ["地震事件", "灾情记录", "涉及区县", "媒体文件"].map((title, i) => ({
    title,
    num: n[i],
    icon: [Activity, Files, MapPinned, Layers][i],
    unit: ["起", "条", "个", "份"][i],
    color: colors[i],
    points: trend.map((a) => a[i]),
  }));
});
const stamp = (t) => new Date(t).toLocaleString("zh-CN", { hour12: false });
let timeout, timer, poll;
function toast(t) {
  msg.value = t;
  clearTimeout(timeout);
  timeout = setTimeout(() => (msg.value = ""), 3500);
}
async function api(url, body, method = body ? "POST" : "GET") {
  const file = body instanceof FormData;
  const r = await fetch("/api/" + url, {
    method,
    headers: file ? {} : { "Content-Type": "application/json" },
    body: file ? body : JSON.stringify(body),
  });
  const data = await r.json();
  if (!r.ok) {
    toast(data.error);
    throw Object.assign(Error(data.error), { reported: true });
  }
  return data;
}
async function load() {
  state.value = await api("state");
  if (!current.value) selected.value = events.value[0]?.id || "";
}
function go(i) {
  mode.value = false;
  msg.value = "";
  location.hash = i;
  page.value = i;
  menu.value = false;
  modal.value = "";
  clearFilters();
  if (i !== 1) mapFocus.value = null;
  days.value = state.value.days;
  window.scrollTo(0, 0);
}
window.onhashchange = () => {
  if (+location.hash.slice(1) !== page.value) go(+location.hash.slice(1) || 0);
};
onMounted(async () => {
  await load();
  days.value = state.value.days;
  await inspect();
  timer = setInterval(() => (now.value = Date.now()), 1000);
  poll = setInterval(load, 15000);
});
onUnmounted(() => [timer, poll].forEach(clearInterval));
watch(
  () => rows.value.length,
  (n) => {
    limit.value = Math.min(limit.value, Math.max(1, Math.ceil(n / 12)));
  },
);
watch([group, search, filter, carrier], () => (limit.value = 1));
watch(
  () => part.value.g,
  () => {
    part.value.s = part.value.i = 0;
  },
);
function open(name, data = {}) {
  modal.value = name;
  form.value = { ...data };
  regions.value = [];
  regionQuery.value = "";
}
function auth() {
  if (user.value.role !== "只读") return true;
  open("登录", { name: "admin" });
  return false;
}
function pick(id) {
  selected.value = id;
  if (page.value === 0 || page.value === 2) go(1);
}
function related(id) {
  go(4);
  filter.value = id;
}
async function change(path, body, method) {
  await api(path, body, method);
  modal.value = "";
  await load();
  toast("操作成功");
}
async function remove(path) {
  if (
    confirm(
      path === "purge"
        ? "确认永久删除全部 " +
            archiveTotal.value +
            " 条归档记录（含筛选外的记录）？该操作不可撤销。"
        : "确认永久删除？该操作不可撤销。",
    )
  )
    await change(path, undefined, "DELETE");
}
async function inspect() {
  result.value = null;
  result.value = await api("decode", { code: code.value });
}
async function lookup() {
  regions.value = await api(
    "regions?q=" + encodeURIComponent(regionQuery.value),
  );
  if (!regions.value.length) toast("未匹配到地区");
}
function setRegion(id) {
  if (modal.value === "地震事件") form.value.region = id;
  else part.value.region = id;
  regions.value = [];
  regionQuery.value = "";
}
async function send() {
  const a = form.value;
  if (modal.value === "登录") return change("login", a);
  if (modal.value === "新增用户") return change("users", a);
  if (modal.value === "地震事件")
    return change("events", {
      ...a,
      id: a.region + a.time.replace(/\D/g, "").padEnd(14, "0"),
    });
  if (modal.value === "现场定位")
    return change(
      "records/" + a.id + "/location",
      { lon: a.siteLon, lat: a.siteLat },
      "PUT",
    );
  if (modal.value === "录入灾情") return change("records", a);
  if (modal.value === "修改数据")
    return change("records/" + a.id, { value: a.value }, "PATCH");
}
function editEvent(a = {}) {
  if (auth())
    open("地震事件", {
      ...a,
      region: a.id?.slice(0, 12) || "",
      time: a.date?.replace(" ", "T"),
    });
}
async function upload() {
  if (!auth() || !files.value.length) return;
  busy.value = true;
  const data = new FormData();
  for (const file of files.value) data.append("files", file);
  try {
    outcome.value = await api("import", data);
    await load();
    toast("导入完成");
  } finally {
    busy.value = false;
  }
}
function windowTop() {
  window.scrollTo(0, 0);
}
function full() {
  if (document.fullscreenElement) document.exitFullscreen();
  else document.documentElement.requestFullscreen();
}
</script>
<template>
  <div class="shell" :class="{ dark: page === 2, expanded: menu }">
    <aside v-if="page !== 2">
      <div class="brand">
        <b><Activity :size="27" /></b>震析 <small>MSHD 2.0</small>
      </div>
      <template v-for="(n, i) in nav" :key="n"
        ><h6 v-if="[0, 3, 7].includes(i)">
          {{ i === 0 ? "态势感知" : i === 3 ? "数据管理" : "系统维护" }}
        </h6>
        <button :class="{ on: i === page }" @click="go(i)">
          <component :is="icons[i]" />{{ n
          }}<ArrowUpRight v-if="i === 2" class="right" /></button
      ></template>
      <div class="foot">
        <div><i class="dot"></i>本地服务运行中</div>
        <small>MSHD · 地震灾情管理</small>
      </div>
    </aside>
    <main>
      <header v-if="page !== 2">
        <button class="hamb" @click="menu = !menu"><Menu /></button
        ><span>地震灾情综合管理与可视化平台</span>
        <div class="right flex">
          <small
            v-if="
              events.some((a) => a.demo) || state.records.some((a) => a.demo)
            "
            class="badge warn"
            >含演示数据</small
          ><button title="刷新数据" @click="load().then(() => toast('已更新'))">
            <RefreshCw /></button
          ><button
            class="account"
            @click="
              user.name === '访客'
                ? open('登录', { name: 'admin' })
                : open('我的账号')
            "
          >
            <UserRound />{{ user.name === "访客" ? "管理登录" : user.name }}
          </button>
        </div>
      </header>
      <div class="body" @click="menu = false">
        <div v-if="page === 2" class="screenhead">
          <button @click="go(0)"><ArrowLeft />退出大屏</button>
          <h1>地震灾情应急指挥中心</h1>
          <div class="flex">
            {{ stamp(now) }} <button @click="full"><Maximize /></button>
          </div>
        </div>
        <div v-else-if="page !== 1" class="heading">
          <div>
            <h1>{{ nav[page] }}</h1>
            <small v-if="!page"
              ><Clock3 /> {{ stamp(now) }} · 每 15 秒刷新</small
            >
          </div>
          <div class="flex" v-if="!page || page === 4">
            <button @click="go(6)"><Upload />导入数据</button
            ><button class="primary" @click="auth() && open('录入灾情')">
              <Plus />录入灾情
            </button>
          </div>
          <button class="primary" v-if="page === 3" @click="editEvent()">
            <Plus />新增事件
          </button>
        </div>
        <template v-if="page === 0 || page === 2">
          <div v-if="page === 2" class="note">
            教学演示 ·
            {{
              events.some((a) => a.demo) || state.records.some((a) => a.demo)
                ? "含模拟数据 · "
                : ""
            }}仅展示已录入信息
          </div>
          <div class="cards">
            <section
              v-for="(c, i) in cards"
              :key="c.title"
              :style="{ '--c': c.color }"
              @click="go(i === 0 ? 3 : i === 2 ? 1 : 4)"
              title="折线表示近14日按入库时间累计上报的关联数据"
            >
              <div class="flex">
                <b><component :is="c.icon" /></b>{{ c.title }}
              </div>
              <strong>{{ c.num }}</strong> {{ c.unit
              }}<Chart :values="c.points" :color="c.color" />
            </section>
          </div>
          <div class="grid">
            <section class="mapbox">
              <h3>
                <Globe2 />地震分布<span class="badge">全国</span
                ><button class="link right" @click="go(1)">
                  查看地图 <ArrowUpRight />
                </button>
              </h3>
              <GeoMap
                :dark="page === 2"
                :records="active"
                :events="events"
                :selected="selected"
                @select="pick"
              />
              <div v-if="page === 2 && current" class="overlay">
                {{ current.title }} · M {{ current.mag ?? "—" }} ·
                {{ current.date }}
              </div>
            </section>
            <section>
              <h3>
                <Layers />{{ mode ? "数据来源统计" : "灾情分类统计"
                }}<button class="link right" @click="mode = !mode">
                  {{ mode ? "按分类" : "按来源" }}
                </button>
              </h3>
              <div class="ring">
                <Chart :values="breakdown" :donut="true" :dark="page === 2" />
                <div>
                  <strong>{{ active.length }}</strong><small>灾情总数</small>
                </div>
              </div>
              <div
                class="dist"
                v-for="(a, i) in breakdown"
                :key="a.name"
                @click="
                  if (!mode) {
                    go(4);
                    group = a.name;
                  }
                "
              >
                <i :style="{ background: colors[i] }"></i>{{ a.name
                }}<b class="right">{{ a.value }}</b
                ><small
                  >{{
                    ((a.value * 100) / (active.length || 1)).toFixed(1)
                  }}%</small
                >
              </div>
            </section>
          </div>
          <div class="grid bottom">
            <section>
              <h3>
                <RadioTower />最新上报<button class="link right" @click="go(4)">
                  全部记录 <ChevronRight />
                </button>
              </h3>
              <div class="scroll">
                <table>
                  <thead>
                    <tr>
                      <th>灾情类型</th>
                      <th>所在地区</th>
                      <th>指标数据</th>
                      <th>上报时间</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr
                      v-for="a in active.slice(0, 5)"
                      @click="open('灾情详情', a)"
                    >
                      <td>
                        <span
                          class="badge"
                          :style="{ color: colors[groups.indexOf(a.group)] }"
                          >{{ a.category }}</span
                        >
                      </td>
                      <td>{{ a.name.split(" ")[2] }}</td>
                      <td>{{ a.value }}</td>
                      <td>{{ stamp(a.stamp) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p v-if="!active.length">暂无上报</p>
            </section>
            <section>
              <h3><MapPinned />地区上报排行</h3>
              <button
                v-for="([k, v], i) in areas"
                class="rank"
                style="border: 0; width: 100%; padding: 0"
                @click="
                  pick(active.find((a) => a.name.split(' ')[0] === k).event)
                "
              >
                <b>0{{ i + 1 }}</b
                >{{ k
                }}<span
                  ><div
                    :style="{ width: (v / areas[0][1]) * 100 + '%' }"
                  ></div></span
                >{{ v }} 条
              </button>
            </section>
          </div>
        </template>
        <Atlas
          v-if="page === 1 && state.user.name"
          :events="events"
          :records="active"
          :selected="selected"
          :now="now"
          :focus="mapFocus"
          @select="pick"
          @back="go(0)"
          @screen="go(2)"
          @edit="editEvent"
          @related="related"
          @record="open('灾情详情', $event)"
          @full="full"
        />
        <template v-if="page === 3">
          <div class="tools">
            <input v-model="search" placeholder="搜索事件、地点或编码" />
          </div>
          <div class="eventgrid">
            <section v-for="a in shown">
              <h3>
                {{ a.title
                }}<span class="badge right">{{
                  a.mag == null ? "待定位" : "M " + a.mag
                }}</span>
              </h3>
              <small>{{ a.date }}</small>
              <p>{{ a.name }}</p>
              <p>
                震源深度 {{ a.depth ?? "—" }} km ·
                {{ active.filter((b) => b.event === a.id).length }} 条灾情
              </p>
              <div class="flex">
                <button
                  @click="
                    pick(a.id);
                    go(1);
                  "
                >
                  地图</button
                ><button @click="related(a.id)">灾情</button
                ><button @click="editEvent(a)">编辑</button
                ><button
                  class="danger"
                  v-if="admin"
                  @click="remove('events/' + a.id)"
                >
                  删除
                </button>
              </div>
            </section>
          </div>
          <p v-if="!shown.length">暂无匹配事件</p></template
        >
        <section v-if="page === 4 || page === 7">
          <div class="archive-policy" v-if="page === 7">
            <Archive />
            <div>
              <b>已归档 {{ archiveTotal }} 条</b>
              <small
                >入库满
                {{ state.days }} 天自动归档，也可在灾情管理中手动归档。</small
              >
            </div>
            <template v-if="admin">
              <label
                >保留天数<input
                  aria-label="保留天数"
                  type="number"
                  min="1"
                  max="36500"
                  v-model.number="days"
              /></label>
              <button @click="change('policy', { days })">保存并执行</button>
              <button
                class="danger"
                :disabled="!archiveTotal"
                @click="remove('purge')"
              >
                清空全部归档
              </button>
            </template>
          </div>
          <div v-if="page === 4 || archiveTotal" class="tools">
            <input
              placeholder="搜索地区、编码、指标或来源"
              v-model="search"
              type="search"
              aria-label="搜索地区、编码、指标或来源"
            /><select v-model="filter">
              <option value="">全部事件</option>
              <option v-for="a in events" :value="a.id">
                {{ a.title }}
              </option></select
            ><select v-model="group">
              <option value="">所有类别</option>
              <option v-for="v in groups">{{ v }}</option></select
            ><select v-model="carrier">
              <option value="">所有载体</option>
              <option v-for="v in carriers">{{ v }}</option></select
            ><button
              v-if="page === 7 && filtering && rows.length"
              class="link"
              @click="clearFilters"
            >
              清除筛选</button
            ><a v-if="page === 4" :href="'/api/export?event=' + filter"
              ><Download />导出{{ filter ? "该事件" : "全部" }}数据</a
            >
          </div>
          <div
            v-if="page === 7 && !rows.length"
            class="archive-empty"
            role="status"
          >
            <template v-if="!state.user.name">正在加载归档…</template>
            <template v-else-if="!archiveTotal">
              <Archive />
              <h3>暂无归档数据</h3>
              <p>自动归档或手动归档的灾情记录会显示在这里。</p>
              <button class="primary" @click="go(4)">前往灾情管理</button>
            </template>
            <template v-else>
              <Search />
              <h3>未找到匹配的归档记录</h3>
              <p>
                {{
                  search.trim()
                    ? "没有符合“" +
                      search.trim() +
                      "”的记录，请检查关键词或调整筛选条件。"
                    : "请尝试其他事件、类别或载体。"
                }}
              </p>
              <div class="flex">
                <button class="primary" @click="clearFilters">清除筛选</button
                ><button v-if="search.trim()" @click="showActive">
                  在灾情管理中搜索
                </button>
              </div>
            </template>
          </div>
          <div v-else class="scroll">
            <table>
              <thead>
                <tr>
                  <th>地区 / 地震时间</th>
                  <th v-if="page === 7">入库日期</th>
                  <th>灾情类别</th>
                  <th>指标</th>
                  <th>数据</th>
                  <th>载体</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="a in rows.slice((limit - 1) * 12, limit * 12)"
                  @click="open('灾情详情', a)"
                >
                  <td>
                    {{ a.name.split(" ").slice(0, 3).join(" ") }}
                    <small v-if="a.demo">演示</small><br /><small>{{
                      a.date
                    }}</small>
                  </td>
                  <td v-if="page === 7">
                    {{ new Date(a.stamp).toLocaleDateString("zh-CN") }}
                  </td>
                  <td>{{ a.category }}</td>
                  <td>{{ a.indicator }}</td>
                  <td>{{ a.value }}</td>
                  <td>{{ a.carrier }}</td>
                  <td>
                    <button class="link">查看</button
                    ><button
                      class="link"
                      v-if="user.role !== '只读'"
                      @click.stop="
                        change(
                          'records/' + a.id,
                          { archive: 1 - a.archive },
                          'PATCH',
                        )
                      "
                    >
                      {{ a.archive ? "恢复" : "归档" }}
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="tools" v-if="page === 4 || rows.length">
            共 {{ rows.length }} 条<button
              :disabled="limit <= 1"
              @click="limit--"
            >
              上一页</button
            >{{ limit
            }}<button :disabled="limit * 12 >= rows.length" @click="limit++">
              下一页
            </button>
          </div>
        </section>
        <template v-if="page === 5">
          <section>
            <h3><ScanLine />一体化编码解析</h3>
            <div class="tools">
              <input
                style="flex: 1"
                v-model.trim="code"
                @keyup.enter="inspect"
                placeholder="输入36位编码"
              /><button class="primary" @click="inspect">解码</button
              ><button
                @click="
                  code = example;
                  inspect();
                "
              >
                载入示例
              </button>
            </div>
            <div v-if="result">
              <div class="segments">
                <div
                  v-for="(k, i) in [
                    '地理信息',
                    '地震时间',
                    '来源',
                    '载体',
                    '灾情信息',
                  ]"
                  :style="{ color: colors[i] }"
                >
                  <b>{{
                    [
                      result.region,
                      result.event.slice(12),
                      result.code.slice(26, 29),
                      result.code[29],
                      result.code.slice(30),
                    ][i]
                  }}</b>{{ k }}
                </div>
              </div>
              <p>{{ result.name }} · {{ result.date }}</p>
              <p>
                {{ result.source }} / {{ result.carrier }} /
                {{ result.group }} / {{ result.category }} /
                {{ result.indicator }}
              </p>
              <button
                @click="
                  result.carrier === '文字'
                    ? auth() && open('录入灾情', { code: result.code })
                    : go(6)
                "
              >
                {{ result.carrier === "文字" ? "使用此编码录入" : "上传媒体" }}
              </button>
            </div>
          </section>
          <section>
            <h3>生成编码</h3>
            <AreaPicker v-model="part.region" />
            <div class="tools">
              <input
                v-model="regionQuery"
                placeholder="输入地区名称或区划码前缀"
                @keyup.enter="lookup"
              /><button @click="lookup"><Search />查找地区</button>
            </div>
            <select
              v-if="regions.length"
              @change="setRegion($event.target.value)"
            >
              <option disabled selected>选择匹配结果（前40条）</option>
              <option v-for="a in regions" :value="a.id">
                {{ a.id }} {{ a.name }}
              </option>
            </select>
            <div class="fields">
              <label>地理信息码<input v-model.trim="part.region" /></label
              ><label
                >发震时间<input
                  type="datetime-local"
                  step="1"
                  v-model="part.date" /></label
              ><label
                >来源<select v-model="part.source">
                  <option v-for="(s, k) in sources" :value="k">
                    {{ k }} {{ s }}
                  </option>
                </select></label
              >
              <label
                >载体<select v-model="part.carrier">
                  <option v-for="(s, k) in carriers" :value="k">
                    {{ k }} {{ s }}
                  </option>
                </select></label
              >
              <label
                v-for="(list, key) in {
                  g: groups,
                  s: sub[part.g],
                  i: indicators[part.g],
                }"
                >{{ { g: "大类", s: "子类", i: "指标" }[key]
                }}<select v-model="part[key]">
                  <option v-for="(s, k) in list" :value="k">{{ s }}</option>
                </select></label
              >
            </div>
            <div class="tools">
              <code>{{ generated }}</code><button
                class="primary"
                @click="
                  code = generated;
                  inspect();
                  windowTop();
                "
              >
                生成并校验
              </button>
            </div>
          </section>
          <section>
            <h3>批量解码</h3>
            <p>每行一个编码，最多 500 条。仅校验，不写入数据库。</p>
            <textarea
              v-model="batch"
              rows="4"
              placeholder="粘贴编码列表"
            ></textarea
            ><button @click="decodeList" :disabled="!batch.trim()">
              批量解析
            </button>
            <p v-for="a in batchRows">
              {{ a.code }} ·
              {{
                a.error ||
                [
                  a.name,
                  a.date,
                  a.source,
                  a.carrier,
                  a.group,
                  a.category,
                  a.indicator,
                ].join(" / ")
              }}
            </p>
          </section></template
        >
        <template v-if="page === 6"
          ><section>
            <h3>批量导入</h3>
            <p>
              Excel 或 CSV 的前两列依次为 ID（36
              位文本）和灾情指标数据。请保持编码列为文本格式。
            </p>
            <p>
              媒体文件以完整编码命名，例如 36
              位编码.jpg，载体码须与扩展名对应。单个文件不超过 32 MB，每批最多
              20 个。
            </p>
            <div class="tools">
              <a href="/api/export?template=1"><Download />下载模板</a
              ><a href="/api/export">导出全部在用记录</a>
            </div>
            <label class="drop"
              ><Upload />选择 Excel、CSV、图片、音视频、PDF 或 TXT 文件<input
                type="file"
                multiple
                @change="
                  files = $event.target.files;
                  outcome = null;
                "
            /></label>
            <button
              class="primary"
              :disabled="busy || !files.length"
              @click="upload"
            >
              {{ busy ? "导入中…" : "开始导入" }}
            </button>
            <div v-if="outcome">
              <p>
                成功 {{ outcome.count }} 条，失败 {{ outcome.errors.length }} 条
              </p>
              <p v-for="e in outcome.errors">{{ e }}</p>
            </div>
          </section>
          <section>
            <h3>开放接口</h3>
            <p>
              GET /api/records　查询在用数据，可按 event、region、group、code
              筛选。
            </p>
            <p>
              POST /api/records　提交包含 code、value 的 JSON 对象或对象数组。
            </p>
            <p>
              POST /api/import　使用 files 字段上传文件。写入接口需登录，详见
              README。
            </p>
          </section></template
        >
        <template v-if="page === 8"
          ><section>
            <h3>账号与权限</h3>
            <p>{{ user.name }} · {{ user.role }}</p>
            <button v-if="!admin" @click="open('登录', { name: 'admin' })">
              登录管理员
            </button>
            <template v-else
              ><div class="tools">
                <button @click="open('新增用户', { role: '录入员' })">
                  新增用户</button
                ><button class="danger" @click="remove('demo')">
                  清除演示数据
                </button>
              </div>
              <p v-for="a in state.users">
                {{ a.name }} · {{ a.role }}
                <button
                  v-if="a.name !== 'admin' && a.name !== user.name"
                  @click="remove('users/' + a.name)"
                >
                  删除
                </button>
              </p></template
            >
          </section>
          <section v-if="admin">
            <h3>最近操作</h3>
            <p v-for="a in state.logs">
              {{ stamp(a.stamp) }}　{{ a.user }}　{{ a.action }}
            </p>
          </section></template
        >
      </div>
    </main>
    <div v-if="modal" class="shade" @click.self="modal = ''">
      <section class="dialog">
        <h3>
          {{ modal }}<button class="right" @click="modal = ''"><X /></button>
        </h3>
        <template v-if="modal === '灾情详情'"
          ><code>{{ form.code }}</code>
          <p>{{ form.name }}</p>
          <p>发震时间　{{ form.date }}</p>
          <p>{{ form.source }} / {{ form.carrier }}</p>
          <p>{{ form.group }} · {{ form.category }} · {{ form.indicator }}</p>
          <h3>{{ form.value }}</h3>
          <p>
            {{
              form.siteLat != null
                ? "现场坐标 " + form.siteLon + "° E / " + form.siteLat + "° N"
                : "未标注现场坐标，地图仅展示关联事件"
            }}
          </p>
          <div class="tools">
            <button
              v-if="page !== 1 && !form.archive"
              @click="
                selected = form.event;
                mapFocus = form.id;
                go(1);
              "
            >
              地图定位
            </button>
            <button v-if="user.role !== '只读'" @click="open('现场定位', form)">
              标注现场
            </button>
          </div>
          <template v-if="form.media"
            ><img
              v-if="form.carrier === '图像'"
              :src="'/api/file/' + form.id"
            /><video
              v-if="form.carrier === '视频'"
              controls
              :src="'/api/file/' + form.id"
            ></video
            ><audio
              v-if="form.carrier === '音频'"
              controls
              :src="'/api/file/' + form.id"
            ></audio
            ><a :href="'/api/file/' + form.id" :download="form.value"
              >下载文件</a
            ></template
          >
          <p>
            入库时间　{{ stamp(form.stamp) }} {{ form.demo ? "（演示）" : "" }}
          </p>
          <div class="tools">
            <button
              v-if="!form.media && user.role !== '只读'"
              @click="open('修改数据', form)"
            >
              修改数据</button
            ><button
              v-if="admin"
              class="danger"
              @click="remove('records/' + form.id)"
            >
              永久删除
            </button>
          </div></template
        >
        <template v-else-if="modal === '我的账号'"
          ><p>{{ user.name }} · {{ user.role }}</p>
          <button @click="change('logout', {})">退出登录</button
          ><button @click="open('登录')">切换账号</button></template
        >
        <form v-else @submit.prevent="send">
          <template v-if="['登录', '新增用户'].includes(modal)"
            ><label>账号<input required v-model="form.name" /></label
            ><label
              >密码<input
                type="password"
                minlength="8"
                required
                v-model="form.password" /></label
            ><label v-if="modal === '新增用户'"
              >角色<select v-model="form.role">
                <option>录入员</option>
                <option>管理员</option>
                <option>只读</option>
              </select></label
            >
            <p v-else>本地教学账号　admin / Zhenxi2026</p></template
          >
          <template v-if="modal === '地震事件'"
            ><label>事件名称<input required v-model="form.title" /></label
            ><AreaPicker v-if="!form.id" v-model="form.region" />
            <div class="tools" v-if="!form.id">
              <input
                v-model="regionQuery"
                placeholder="地区名称或编码前缀"
              /><button type="button" @click="lookup">查找地区</button>
            </div>
            <select
              v-if="regions.length"
              @change="setRegion($event.target.value)"
            >
              <option disabled selected>请选择地区</option>
              <option v-for="a in regions" :value="a.id">
                {{ a.id }} {{ a.name }}
              </option>
            </select>
            <label
              >12 位地区编码<input
                required
                :disabled="!!form.id"
                v-model="form.region" /></label
            ><label
              >发震时间<input
                required
                :disabled="!!form.id"
                type="datetime-local"
                step="1"
                v-model="form.time"
            /></label>
            <div class="fields">
              <label
                v-for="(s, k) in {
                  lon: '经度',
                  lat: '纬度',
                  mag: '震级',
                  depth: '深度 (km)',
                }"
                >{{ s
                }}<input
                  required
                  type="number"
                  step="any"
                  v-model.number="form[k]"
              /></label></div
          ></template>
          <template v-if="modal === '现场定位'">
            <p>
              请填写上报地点的 WGS84
              经纬度。此位置独立于震中，保存后用于现场图层与热力统计。
            </p>
            <label
              >现场经度<input
                required
                type="number"
                min="-180"
                max="180"
                step="any"
                v-model.number="form.siteLon" /></label
            ><label
              >现场纬度<input
                required
                type="number"
                min="-90"
                max="90"
                step="any"
                v-model.number="form.siteLat"
            /></label>
            <button
              type="button"
              v-if="form.siteLat != null"
              @click="
                change(
                  'records/' + form.id + '/location',
                  { clear: true },
                  'PUT',
                )
              "
            >
              清除现场坐标
            </button>
          </template>
          <template v-if="modal === '录入灾情'"
            ><label
              >36 位文字灾情编码<input
                required
                v-model.trim="form.code" /></label
            ><button type="button" @click="go(5)">
              前往编码中心生成
            </button></template
          >
          <label v-if="['录入灾情', '修改数据'].includes(modal)"
            >指标数据（含单位）<input required v-model="form.value"
          /></label>
          <button class="primary">
            {{ modal === "登录" ? "登录" : "保存" }}
          </button>
        </form>
      </section>
    </div>
    <div class="toast" v-if="msg">{{ msg }}</div>
  </div>
</template>
