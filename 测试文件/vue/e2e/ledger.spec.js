import { test, expect } from "@playwright/test";
import { execFileSync } from "node:child_process";
const user = process.env.E2E_NAME;
// 只读取隔离 Redis 内本次测试请求产生的图码，不给正式接口增加验证码后门。
const code = (id) =>
  execFileSync(
    "redis-cli",
    ["-h", "127.0.0.1", "-p", "36379", "--raw", "GET", "daimai:captcha:" + id],
    { encoding: "utf8" },
  ).trim();
const button = (p, name) => p.getByRole("button", { name, exact: true });
test("字母换图、一次性登录、分页、混装、表单和退出", async ({ page: p }) => {
  if (!user || process.env.REDIS_PORT !== "36379")
    throw Error("请使用 测试文件/python/browser_fixture.py");
  const errors = [];
  p.on("pageerror", (e) => errors.push(e.message));
  const challenge = () =>
    p
      .waitForResponse((r) => r.url().endsWith("/api/captcha"))
      .then(async (r) => (await r.json()).data);
  let pending = challenge();
  await p.goto("/");
  const first = await pending;
  await p.locator(".captcha img").waitFor();
  await p.screenshot({ path: "../运行结果/vue/login.png" });
  pending = challenge();
  await p.locator(".captcha").dblclick();
  const second = await pending;
  expect(first.challengeId).not.toBe(second.challengeId);
  await p.getByLabel("账号").fill(user);
  await p.getByLabel("密码").fill(process.env.E2E_PASS);
  const field = p.getByLabel("字母验证码", { exact: true });
  await field.fill("IIII");
  pending = challenge();
  await button(p, "登录").click();
  const next = await pending;
  await expect(p.getByRole("alert")).toContainText("验证码错误");
  expect(code(second.challengeId)).toBe("");
  await expect(field).toHaveValue("");
  await field.fill(code(next.challengeId).toLowerCase());
  await button(p, "登录").click();
  await p.getByText("各店产品成本").waitFor({ timeout: 9000 });
  expect(code(next.challengeId)).toBe("");
  expect(
    (await p.context().cookies()).some(
      (c) => c.name === "DAIMAI_TOKEN" && c.httpOnly && c.sameSite === "Strict",
    ),
  ).toBeTruthy();
  const home = p.locator(".panel").filter({ hasText: "各店产品成本" });
  await button(home, "下一页").click();
  await expect(home).toContainText("第 11");
  await button(p, "产品管理").click();
  await p.getByLabel("店铺筛选").selectOption(process.env.E2E_SHOP);
  await expect(p.locator("tbody tr")).toHaveCount(5);
  expect(await p.evaluate(() => window.scrollY)).toBe(0);
  expect(
    await p.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBeTruthy();
  await p.screenshot({ path: "../运行结果/vue/products.png" });
  await p.getByPlaceholder("SKU / FNSKU").fill(process.env.E2E_SKU);
  await button(p, "查询").click();
  await expect(p.locator("tbody tr")).toHaveCount(1);
  await button(p, "查看详情").click();
  await expect(
    p.locator(".metrics").getByText("总进货数量", { exact: true }),
  ).toBeVisible();
  await expect(button(p, "编辑")).toHaveCount(0);
  await p.getByText("← 返回产品列表").click();
  await button(p, "重置").click();
  await button(p, "店铺管理").click();
  const popup = p.getByRole("dialog");
  async function save() {
    await button(popup, "保存").click();
    await expect(popup).not.toBeVisible();
  }
  await button(p, "＋ 新增店铺").click();
  await popup.getByLabel("店铺名称").fill("浏览器" + user);
  await save();
  await button(p, "产品管理").click();
  await p.getByLabel("店铺筛选").selectOption({ label: "浏览器" + user });
  for (const sku of ["P1", "P2"]) {
    await button(p, "＋ 新增").click();
    await popup.getByLabel("商品名称").fill("验收商品" + sku);
    await popup.getByLabel("SKU", { exact: true }).fill(sku);
    await popup.getByLabel("固定采购单价（元）").fill("20");
    if (sku === "P1") {
      // 用本次页面加载的 PNG 验证上传、图片缩略图和小标签真实下载。
      const image = Buffer.from(next.image.split(",")[1], "base64");
      await popup
        .getByLabel("产品主图")
        .setInputFiles({
          name: "验收主图.png",
          mimeType: "image/png",
          buffer: image,
        });
      await popup
        .getByLabel("产品小标签")
        .setInputFiles({
          name: "验收小标签.png",
          mimeType: "image/png",
          buffer: image,
        });
      const upload = p.waitForResponse((r) =>
        r.url().endsWith("/api/attach/save"),
      );
      await save();
      expect((await upload).status()).toBe(200);
      const link = p.getByRole("link", { name: "下载小标签" });
      await expect(link).toBeVisible();
      const resp = await p.request.get(await link.getAttribute("href"));
      expect((await resp.body()).equals(image)).toBeTruthy();
      continue;
    }
    if (sku === "P2") {
      // 暂停保存后的列表请求，验证慢网络下不会提前关闭编辑窗口并漏选新商品。
      let release;
      const paused = new Promise((resolve) => {
        release = resolve;
      });
      await p.route(
        "**/api/state",
        async (route) => {
          await paused;
          await route.continue();
        },
        { times: 1 },
      );
      const nextList = p.waitForRequest((request) =>
        request.url().endsWith("/api/state"),
      );
      await button(popup, "保存").click();
      await nextList;
      try {
        await expect(popup).toBeVisible();
      } finally {
        release();
      }
      await expect(popup).not.toBeVisible();
    } else {
      await save();
    }
  }
  await button(p, "选中本页").click();
  await expect(button(p, "清空 2 项")).toBeVisible();
  await button(p, "批量补货").click();
  await expect(popup.getByLabel("补货件数")).toHaveCount(2);
  await popup.getByLabel("批次名称").fill("MIX");
  await popup.getByLabel("装箱方式").selectOption("uniform");
  for (const [i, n] of [300, 200].entries()) {
    await popup.getByLabel("补货件数").nth(i).fill(String(n));
    await popup
      .getByLabel("每箱件数")
      .nth(i)
      .fill(String(n / 5));
  }
  for (let i = 0; i < 5; i++) {
    await button(popup, "＋ 添加目的仓").click();
    await popup
      .getByLabel("FBA 货件编号")
      .nth(i)
      .fill("FBA" + i);
    await popup.getByLabel("箱数", { exact: true }).nth(i).fill("1");
  }
  await popup.getByLabel("整批物流金额（元）").fill("100.05");
  await save();
  await button(p, "补货与物流").click();
  await expect(p.locator("tbody")).toContainText("10,100.05");
  await button(p, "查看详情").click();
  await expect(popup).toContainText("单件成本");
  await expect(popup).toContainText("FBA4");
  await expect(button(popup, "编辑")).toHaveCount(0);
  await button(popup, "关闭").click();
  await button(p, "回款与费用").click();
  await button(p, "＋ 产品费用").click();
  await popup.getByLabel("费用类别").fill("手写费用");
  await popup.getByLabel("归属产品").selectOption({ index: 0 });
  await popup.getByLabel("金额（元）").fill("51.50");
  await save();
  await expect(p.locator("tbody")).toContainText("手写费用");
  for (const title of ["发票管理", "用户管理", "店铺管理", "首页"]) {
    await button(p, title).click();
    await expect(p.locator("table").first()).toBeVisible();
  }
  await button(p, "退出登录").click();
  await expect(button(p, "登录")).toBeVisible();
  expect((await p.request.get("/api/state")).status()).toBe(401);
  expect(errors).toEqual([]);
});
