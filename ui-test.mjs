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
  await click("生成并校验");
  await click("使用此编码录入");
  await p.locator("form input").last().fill("45 平方米");
  await click("保存");
  await click("灾情管理");
  await click("45 平方米");
  await click("永久删除").catch(() => {});
  await p.keyboard.press("Escape");
  await p.locator(".dialog h3 button").click();
  for (const n of [1, 2, 3, 4, 5, 6, 7, 8]) {
    await p.goto("http://127.0.0.1:3108/#" + n);
    await p.waitForTimeout(350);
    if (n === 2) await p.screenshot({ path: ".test-ui/screen.png" });
    console.log(n, await p.locator("h1").innerText());
  }
  await p.setViewportSize({ width: 390, height: 844 });
  await p.goto("http://127.0.0.1:3108/#0");
  await p.waitForTimeout(500);
  await p.screenshot({ path: ".test-ui/mobile.png" });
  assert.equal(errs.length, 0);
} finally {
  await b?.close();
  s.kill();
}
