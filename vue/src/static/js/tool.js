import { webApi } from "./webApi";
export { fileData } from "./webApi";
import { reactive, computed } from "vue";
export const app = reactive({
  me: null,
  views: [],
  people: [],
  scope: "",
  page: "home",
  dialog: null,
  toast: "",
  error: "",
  loading: true,
});
export const nav = {
  home: "首页",
  product: "产品管理",
  cost: "补货与物流",
  cash: "回款与费用",
  invoice: "发票管理",
  shop: "店铺管理",
  users: "用户管理",
};
export const titles = {
  product: "产品",
  stock: "补货清单",
  route: "分仓",
  bill: "物流结算",
  shipment: "货代下单",
  tracking: "物流单号",
  expense: "其他费用",
  payment: "付款",
  payout: "回款",
  card: "信用卡扣款",
  charge: "产品费用",
  invoice: "发票",
  shop: "店铺",
  account: "用户",
  pack: "箱规",
  control: "对账",
};
export const can = (k) =>
  !!app.me && (app.me.admin || app.me.pages.includes(k));
export const list = computed(() =>
  app.views.filter((d) => !app.scope || d.shop === app.scope),
);
export const view = (s) => app.views.find((v) => v.shop === s);
export const active = (r) => !r.off && !r.hold;
export const all = (k, arch = false) =>
  list.value.flatMap((d) =>
    d.records
      .filter((r) => (!k || r.kind === k) && !!r.off === arch)
      .map((r) => ({ ...r, shop: d.shop, store: d.info.name })),
  );
export const sum = (a, k = "amount") =>
  a.reduce((s, r) => s + Math.round((+r[k] || 0) * 100), 0) / 100;
export const money = (v, d = 2) =>
  v == null || v === ""
    ? "—"
    : "¥" +
      Number(v).toLocaleString("zh-CN", {
        minimumFractionDigits: d,
        maximumFractionDigits: d,
      });
export const match = (v, q) =>
  !q ||
  String(v ?? "")
    .toLowerCase()
    .includes(q.trim().toLowerCase());
export const url = (r, type) =>
  "/api/files/" +
  type +
  "/" +
  encodeURIComponent(r.id) +
  "?shop=" +
  encodeURIComponent(r.shop);
export const show = (type, row = {}, extra = {}) =>
  (app.dialog = { type, row, shop: row.shop || list.value[0]?.shop, ...extra });
let timeout;
export function toast(msg) {
  app.toast = msg;
  clearTimeout(timeout);
  timeout = setTimeout(() => (app.toast = ""), 3500);
}
export function clear() {
  Object.assign(app, {
    me: null,
    views: [],
    people: [],
    scope: "",
    page: "home",
    dialog: null,
  });
  history.replaceState(null, "", location.pathname);
}
// 界面状态由当前标签页管理，授权失效立即清空已加载数据。
export const request = (path, payload) => webApi(path, payload, clear);
export async function refresh() {
  const data = await request("state");
  Object.assign(app, data);
  if (!can(app.page)) app.page = Object.keys(nav).find(can);
  if (!view(app.scope)) app.scope = "";
}
// 写请求附带当前操作人和账本版本，由后端核对身份及并发更新。
export function post(action, shop, body = {}) {
  return request(action, {
    shop,
    actor: app.me?.id,
    rev: view(shop)?.rev,
    ...body,
  });
}
// 保存后以服务端重新核算的数据为准，改密或退出时直接返回登录页。
export async function submit(action, shop, data) {
  const dialog = app.dialog;
  const result = await post(action, shop, data);
  if (action === "password" || action === "logout") {
    clear();
    return;
  }
  // 列表刷新完成后才恢复操作，避免全选时漏掉刚保存的商品。
  try {
    await refresh();
  } catch {
    // 写入已成功，刷新失败时关闭表单，避免把同一笔费用再提交一次。
    toast("已保存，列表刷新失败，请重新加载页面后核对");
    return result;
  } finally {
    if (app.dialog === dialog) app.dialog = null;
  }
  toast("已保存");
  return result;
}
export async function confirmAction(action, shop, data, question) {
  if (!window.confirm(question)) return;
  try {
    await submit(action, shop, data);
  } catch (e) {
    toast(e.message);
  }
}
// 导出本次筛选的所有记录，转义可能被电子表格识别为公式的文本。
export function exportRows(rows, title) {
  if (!rows.length) return toast("没有可导出的记录");
  const labels = {
    name: "名称",
    sku: "SKU",
    asin: "ASIN",
    fnsku: "FNSKU",
    unit: "采购单价",
    qty: "件数",
    store: "店铺",
    date: "日期",
    amount: "金额",
    total: "总价",
    batch: "批次",
    paid: "采购金额",
    freight: "物流费",
    extra: "其他费用",
    note: "备注",
    category: "类别",
    kind: "类型",
    supplier: "供应商",
    spec: "规格",
    carton: "箱规",
    boxes: "箱数",
    units: "件/箱",
    weight: "重量",
    fba: "货件",
    track: "单号",
    rate: "费率",
    warehouse: "目的仓",
    link: "关联对象",
    alloc: "核销",
    filename: "原件",
    code: "票号",
    goods: "采购金额",
    source: "来源",
    full: "投入合计",
    boxWeight: "单箱重量",
  };
  const fields = [...new Set(rows.flatMap(Object.keys))].filter(
    (k) =>
      ![
        "id",
        "hash",
        "photo",
        "mime",
        "labelToken",
        "shop",
        "productId",
        "off",
        "count",
      ].includes(k) &&
      rows.some((r) => r[k] != null && typeof r[k] !== "object"),
  );
  const quote = (v) =>
    '"' +
    String(v ?? "")
      .replace(/^[\s]*[=+@-]/, (m) => (typeof v === "number" ? m : "'" + m))
      .replaceAll('"', '""') +
    '"';
  const data = [
    fields.map((k) => labels[k] || k),
    ...rows.map((r) => fields.map((k) => (k === "kind" ? titles[r[k]] : r[k]))),
  ]
    .map((r) => r.map(quote).join(","))
    .join("\r\n");
  const a = document.createElement("a");
  a.href = URL.createObjectURL(
    new Blob(["\ufeff" + data], { type: "text/csv;charset=utf-8" }),
  );
  a.download = title + ".csv";
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}
