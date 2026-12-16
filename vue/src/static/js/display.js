import { sum, active, money, view } from "@/static/js/tool";
// 金额及单价一律读取后台核算结果，仅负责展示和排序。
export function productFigures(d, p) {
  return (
    d.report.products.find((row) => row.id === p.id) || {
      qty: 0,
      purchases: [],
      charges: [],
    }
  );
}

// 按店内批次组织明细。已删除批次保留原行用于整批恢复。
export function batches(d, arch) {
  const by = new Map();
  for (const r of d.records.filter(
    (r) => r.batch && (arch ? r.deletedBatch : active(r)),
  )) {
    if (!by.has(r.batch)) by.set(r.batch, []);
    by.get(r.batch).push(r);
  }
  return [...by].map(([batch, items]) => {
    const c = d.costs.find((x) => x.batch === batch),
      stock = items.filter((r) => r.kind === "stock"),
      routes = items.filter((r) => r.kind === "route");
    return {
      ...c,
      batch,
      shop: d.shop,
      store: d.info.name,
      items,
      stock,
      routes,
      qty: c?.qty || sum(stock, "qty"),
      names: stock.map((r) => r.name || r.sku).join("、"),
      date: items
        .map((r) => r.date || "")
        .sort()
        .at(-1),
      status: arch
        ? "已删除"
        : c?.notes?.join(" · ") || c?.freightSource || "待核实",
    };
  });
}
// 用后端分摊结果生成只读视图，按商品汇总单件成本并匹配相关发票和分仓记录。
export function batchDetails(b) {
  const stock = (id) => b.stock.find((s) => s.id === id) || {};
  const costs = (b.productCosts || []).map((row) => ({
    ...row,
    unit: row.unit == null ? "待补价" : money(row.unit, 4),
    freight: row.freight == null ? "待核对" : money(row.freight, 4),
    extra: money(row.extra, 4),
    each: row.each == null ? "待补价" : money(row.each, 4),
  }));
  const allocations = b.assignments.map((a) => {
    const r = b.items.find((x) => x.id === a.id);
    return {
      ...a,
      label: r?.way || r?.warehouse || r?.name || b.freightSource,
      parts:
        Object.entries(a.parts)
          .map(([id, v]) => stock(id).sku + " " + money(v))
          .join(" / ") || "未分摊",
    };
  });
  const invoices = view(b.shop)
    .records.filter(
      (i) =>
        i.kind === "invoice" &&
        active(i) &&
        (i.link === "批次 " + b.batch ||
          b.items.some(
            (r) =>
              (r.way && i.link === "运单 " + r.way) ||
              (r.fba && i.link === "货件 " + r.fba),
          )),
    )
    .map((i) => ({ ...i, shop: b.shop }));
  const routes = b.routes.map((r) => ({
    ...r,
    parts:
      Object.entries(r.distribution || {})
        .map(([id, v]) => stock(id).sku + " × " + v)
        .join(" / ") || "整批按比例",
  }));
  return { costs, allocations, invoices, routes };
}
