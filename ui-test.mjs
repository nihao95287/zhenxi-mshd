import { chromium } from "playwright-core";
import { startTest } from "./test-server.mjs";
import assert from "node:assert/strict";
const s = await startTest(3108);
let b;
try {
  b = await chromium.launch({ channel: "chrome", headless: true });
  const p = await b.newPage({ viewport: { width: 1366, height: 850 } });
  const errs = [];
  p.on("pageerror", (e) => {
    errs.push(e);
    console.log(e.message);
  });
  p.setDefaultTimeout(4000);
  await p.goto("http://127.0.0.1:3108");
  await p.waitForTimeout(900);
  await p.screenshot({ path: ".test-ui/main.png" });
  const click = (t) => p.getByText(t, { exact: true }).first().click();
  await click("管理登录");
  await p.locator("input[type=password]").fill("Zhenxi2026");
  await p.locator("form .primary").click();
  await click("编码中心");

  async function chooseArea() {
    for (const [i, value] of [
      "63",
      "6326",
      "632626",
      "632626200",
      "632626200206",
    ].entries())
      await p.locator(".area-picker select").nth(i).selectOption(value);
  }
  await p.locator(".area-picker select").first().selectOption("51");
  await chooseArea();

  await click("生成并校验");
  await click("使用此编码录入");
  await p.locator("form input").last().fill("45 平方米");
  await click("保存");
  await click("灾情管理");
  await click("45 平方米");

  await click("标注现场");
  await p.locator(".dialog input").first().fill("98.4");
  await p.locator(".dialog input").last().fill("34.78");
  await p.locator("form .primary").click();
  await p.locator(".dialog").waitFor({ state: "hidden" });
  await click("45 平方米");
  await click("地图定位");
  await p.locator(".incident").first().waitFor();
  await p.locator(".incident b").first().click();
  await p.getByText("现场坐标", { exact: false }).first().waitFor();
  await p.locator(".dialog h3 button").click();
  await p.locator(".atlas-head>button").click();
  await click("灾情管理");
  await click("45 平方米");

  await click("永久删除").catch(() => {});
  await p.keyboard.press("Escape");
  await p.locator(".dialog h3 button").click();
  for (const n of [1, 2, 3, 4, 5, 6, 7, 8]) {
    await p.goto("http://127.0.0.1:3108/#" + n);
    await p.waitForTimeout(350);

    if (n === 1) {
      await p.locator(".star b").first().waitFor();
      await chooseArea();
      await p
        .locator(".a-path")
        .getByText(/果洛新村/)
        .waitFor();
      await p.locator(".reference").waitFor();
      assert.equal(await p.locator(".ring-tag").count(), 4);
      await click("上报热力");
      await p.locator("canvas.leaflet-heatmap-layer").waitFor();
      await click("上报热力");
      await click("全国");
      await click("分级统计");
      await p.locator(".area-label.filled").first().waitFor();
      await p.route("https://tile.openstreetmap.org/**", (r) => r.abort());
      await click("在线街道");
      await p
        .locator(".atlas-tip")
        .filter({ hasText: "已切回离线地图" })
        .waitFor({ timeout: 11000 });
      await p.locator(".atlas-tools button").nth(2).click();
      await p.locator(".ring-tag").first().waitFor();
      await p.locator('button[title="播放时间轴"]').click();
      await p
        .getByText("2021-05-22 02:04:00", { exact: true })
        .first()
        .waitFor();
      await p.locator('button[title="暂停"]').click();
      await click("全部");
    }

    if (n === 7) {
      const box = p.getByRole("searchbox");
      const results = p.locator("tbody tr");
      assert.equal(await results.count(), 6);
      await box.fill("四川");
      assert.equal(await results.count(), 2);
      await box.fill("不存在的地区");
      await p.getByText("未找到匹配的归档记录").waitFor();
      await p.screenshot({ path: ".test-ui/archives-no-result.png" });
      await click("清除筛选");
      assert.equal(await results.count(), 6);
      await box.fill("腾冲");
      await click("在灾情管理中搜索");
      assert.equal(await box.inputValue(), "腾冲");
      assert((await results.count()) > 0);
      await click("归档管理");
      // Restore only the six demo records in the isolated zxui test database.
      for (let remaining = 6; remaining > 0; remaining--) {
        await click("恢复");
        await p.waitForFunction(
          (count) => document.querySelectorAll("tbody tr").length === count,
          remaining - 1,
        );
      }
      await p.getByText("暂无归档数据", { exact: true }).waitFor();
      await p.screenshot({ path: ".test-ui/archives-empty.png" });
      await click("前往灾情管理");
      await click("归档管理");
    }
    if (n === 2) await p.screenshot({ path: ".test-ui/screen.png" });
    console.log(n, await p.locator("h1").innerText());
  }
  await p.setViewportSize({ width: 390, height: 844 });
  await p.goto("http://127.0.0.1:3108/#0");
  await p.waitForTimeout(500);
  await p.screenshot({ path: ".test-ui/mobile.png" });

  await p.goto("http://127.0.0.1:3108/#1");
  await p.reload();
  await p.locator(".ring-tag").first().waitFor();
  await p.screenshot({ path: ".test-ui/mobile-atlas.png" });

  assert.equal(errs.length, 0);
} finally {
  await b?.close();
  s.kill();
}
