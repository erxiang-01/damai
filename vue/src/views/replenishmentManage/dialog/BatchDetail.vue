<script setup>
import Grid from "@/component/Grid.vue";
import Metrics from "@/component/Metrics.vue";
import { app, money, url, can, titles } from "@/static/js/tool";
import { batchDetails } from "@/static/js/display";
// 只读展示成本、分仓、分摊和发票，编辑入口统一保留在批次列表。
const b = app.dialog.row;
const { costs, allocations, invoices, routes } = batchDetails(b);
const fees = b.items
  .filter((r) => !["stock", "route"].includes(r.kind))
  .map((r) => ({
    ...r,
    kind: titles[r.kind],
    subject: r.name || r.fee || r.category || r.way,
    reference: r.track || r.way || r.fba,
  }));
</script>
<template>
  <h3>{{ b.store }}　{{ b.batch }}</h3>
  <Metrics
    :values="{
      总件数: b.qty,
      采购货款: money(b.goods),
      物流费用: money(b.freight),
      其他费用: money(b.extra),
      合计: money(b.total),
    }"
  />
  <p class="hint">
    {{ b.status }}　已付 {{ money(b.paid) }}　未分摊 {{ money(b.unassigned) }}
  </p>
  <Grid
    title="单件成本"
    :rows="costs"
    :cols="{
      sku: 'SKU',
      name: '商品',
      qty: '件数',
      unit: '采购单价',
      freight: '单件运费',
      extra: '单件其他',
      each: '单件已知成本',
      $total: '已知合计',
    }"
  />
  <Grid
    v-if="routes.length"
    title="分仓与运单"
    :rows="routes"
    :cols="{
      fba: '货件',
      warehouse: '仓库',
      address: '地址',
      boxes: '箱数',
      parts: '装箱明细',
      track: '运单号',
      method: '计价方式',
      weight: '计费重',
      rate: '单价',
      $amount: '运费',
      filename: '来源',
    }"
  />
  <Grid
    v-if="fees.length"
    title="结算、费用和付款"
    :rows="fees"
    :cols="{
      kind: '类型',
      date: '日期',
      subject: '项目',
      reference: '单号',
      weight: '重量',
      rate: '单价',
      $amount: '金额',
      note: '备注',
    }"
  />
  <Grid
    v-if="allocations.length"
    title="费用分摊"
    :rows="allocations"
    :cols="{
      label: '费用来源',
      rule: '分摊依据',
      $amount: '金额',
      parts: '分摊结果',
    }"
  />
  <Grid
    v-if="can('invoice')"
    title="关联发票"
    :rows="invoices"
    :cols="{
      code: '发票号',
      name: '开票方',
      date: '日期',
      link: '关联对象',
      $amount: '金额',
      $alloc: '已核销',
      filename: '原件',
    }"
    ><template #filename="{ row: r }"
      ><a :href="url(r, 'invoice')">{{ r.filename }}</a></template
    ></Grid
  >
</template>
