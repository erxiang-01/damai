<script setup>
import { ref, computed } from "vue";
import { app, list, match, show, sum, money, can } from "@/static/js/tool";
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
  name: "店铺",
  site: "站点",
  products: "产品数",
  batches: "发货批次",
  $total: "已知成本",
  $paid: "已付款",
  pending: "待核对",
  note: "备注",
  action: "操作",
};

const rows = computed(() => list.value.map((d) => d.info).filter(matches));
const metrics = computed(() => ({
  管理店铺: rows.value.length + " 家",
  产品总数: can("product") || can("home") ? sum(rows.value, "products") : "—",
  发货批次: can("cost") || can("home") ? sum(rows.value, "batches") : "—",
  已知成本: can("cost") || can("home") ? money(sum(rows.value, "total")) : "—",
}));
defineExpose({ rows });
</script>
<template>
  <form class="row filters" @submit.prevent>
    <ShopFilter />
    <input type="search" v-model="q" placeholder="搜索当前明细" />
    <div class="grow" />
    <button
      v-if="app.me.admin"
      type="button"
      class="primary"
      @click="show('shop')"
    >
      ＋ 新增店铺
    </button>
  </form>
  <Metrics :values="metrics" /><Grid
    title="店铺"
    :cols="cols"
    :rows="rows"
    :reset-key="JSON.stringify([q, app.scope])"
  >
    <template #action="{ row: r }"
      ><button class="link" @click="show('shop', r, { shop: r.id })">
        编辑店铺
      </button></template
    >
  </Grid>
</template>
