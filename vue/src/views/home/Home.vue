<script setup>
import { ref, computed } from "vue";
import { app, list, match, sum, money } from "@/static/js/tool";
import Grid from "@/component/Grid.vue";
import ShopFilter from "@/component/ShopFilter.vue";
import Metrics from "@/component/Metrics.vue";
const q = ref("");
const matches = (row) =>
  !q.value ||
  match(
    Object.values(row)
      .filter((x) => typeof x !== "object")
      .join(" "),
    q.value,
  );
const cols = {
  store: "店铺",
  name: "产品 / SKU",
  qty: "补货数量",
  $paid: "采购货款",
  $freight: "运费",
  $batchExtra: "批次杂费",
  $amount: "到仓总成本",
  each: "单件到仓",
  $other: "产品费用",
  $total: "合计投入",
};

const reports = computed(() => list.value.map((d) => d.report));
const rows = computed(() =>
  reports.value
    .flatMap((d) => d.products)
    .filter(matches)
    .map((p) => ({ ...p, each: money(p.each, 4) })),
);
const metrics = computed(() => ({
  产品总成本: money(sum(reports.value, "total")),
  总回款: money(sum(reports.value, "payout")),
  信用卡扣款: money(sum(reports.value, "card")),
  "总盈亏 · 暂估": money(sum(reports.value, "net")),
}));
defineExpose({ rows });
</script>
<template>
  <form class="row filters" @submit.prevent>
    <ShopFilter />
    <input type="search" v-model="q" placeholder="搜索产品或 SKU" />
    <div class="grow" />
  </form>
  <Metrics :values="metrics" /><Grid
    title="店铺收支"
    :rows="reports"
    :cols="{
      store: '店铺',
      $total: '产品成本',
      $payout: '回款',
      $card: '信用卡扣款',
      $operating: '产品费用',
      $other: '其他支出',
      $net: '暂估盈亏',
    }"
  />
  <p class="hint">
    按累计投入计算，包含未售库存。{{ sum(reports, "pending") }}
    批待核对，未分摊
    {{ money(sum(reports, "unassigned")) }}。暂估盈亏仅供经营参考。
  </p>
  <Grid
    title="各店产品成本"
    :reset-key="JSON.stringify([q, app.scope])"
    :cols="cols"
    :rows="rows"
  >
    <template #name="{ row: r }"
      ><b>{{ r.name || "—" }}</b
      ><small>{{ r.sku }}</small></template
    >
  </Grid>
</template>
