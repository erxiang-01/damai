<script setup>
import { ref, computed, watch } from "vue";
import {
  app,
  all,
  can,
  list,
  view,
  show,
  titles,
  match,
  money,
  url,
  sum,
  confirmAction,
} from "@/static/js/tool";
import { batches } from "@/static/js/display";
import Grid from "@/component/Grid.vue";
import Metrics from "@/component/Metrics.vue";
import ShopFilter from "@/component/ShopFilter.vue";
const type = ref(app.page),
  arch = ref(false),
  q = ref(""),
  query = ref({}),
  applied = ref({}),
  year = ref("");
const filter = (r) => !q.value || match(Object.values(r).join(" "), q.value);
const dateSort = (a, b) => (b.date || "").localeCompare(a.date || "");
// 先按页面类型和店铺过滤，再将结果交给统一分页组件。导出与列表使用相同的筛选结果。
const rows = computed(() => {
  const k = type.value;
  if (k === "cost")
    return list.value
      .flatMap((d) => batches(d, arch.value))
      .filter((r) => {
        const f = applied.value;
        return (
          match(r.batch, f.batch) &&
          r.items.some((i) =>
            match([i.sku, i.asin, i.name].join(" "), f.product),
          ) &&
          r.items.some((i) =>
            match([i.way, i.track, i.fba].join(" "), f.tracking),
          )
        );
      })
      .sort(dateSort);
  return all(null, arch.value)
    .filter(
      (r) =>
        !r.deletedBatch &&
        (k === "cash"
          ? ["payout", "card", "charge"].includes(r.kind)
          : r.kind === k) &&
        (!year.value || r.year === year.value) &&
        filter(r),
    )
    .sort(dateSort);
});
defineExpose({ rows });
const metrics = computed(() => {
  const a = rows.value.filter((r) => !r.hold),
    by = (k) => a.filter((r) => r.kind === k);
  switch (type.value) {
    case "cash":
      return {
        回款: money(sum(by("payout"))),
        信用卡扣款: money(sum(by("card"))),
        产品费用: money(sum(by("charge"))),
        收支差额: money(
          sum(by("payout")) -
            sum(by("card").filter((r) => r.count !== "已含在成本")) -
            sum(by("charge").filter((r) => r.count === "单独计入盈亏")),
        ),
      };
    case "invoice":
      return {
        发票数量: a.length,
        价税合计: money(sum(a)),
        已核销: money(sum(a, "alloc")),
        票面余款: money(sum(a) - sum(a, "alloc")),
      };
    case "stock":
      return {
        采购货款: money(sum(a, "paid")),
        账本运费: money(sum(a, "freight")),
        补货合计: money(sum(a, "paid") + sum(a, "freight")),
        补货数量: sum(a, "qty"),
      };
    case "shipment":
      return {
        货件: new Set(a.map((r) => r.shop + r.fba)).size,
        发货数量: sum(a, "qty"),
        装箱数: sum(a, "boxes"),
        下单重量: sum(a, "weight") + " kg",
      };
    case "bill":
      return {
        结算行数: a.length,
        计费重: sum(a, "weight") + " kg",
        应收金额: money(sum(a)),
        待核对: a.filter((r) => r.note).length,
      };
    case "expense":
    case "payment":
      return { 记录数: a.length, 合计: money(sum(a)) };
  }
});
import finance from "../finance/columns";
import invoices from "../invoiceManage/columns";
import replenishment from "../replenishmentManage/columns";
const cols = { ...finance, ...invoices, ...replenishment };
function reset() {
  q.value = "";
  year.value = "";
  query.value = {};
  applied.value = {};
}
watch(type, () => {
  reset();
  arch.value = false;
});
// 整批删除、恢复与单行归档使用不同命令，防止只恢复一部分分仓数据。
function archive(r) {
  const k = type.value === "cost";
  confirmAction(
    k ? "batchStatus" : arch.value ? "restore" : "archive",
    r.shop,
    k ? { batch: r.batch, restore: arch.value } : { id: r.id },
    arch.value
      ? "确认恢复？"
      : k
        ? "确认删除整批记录？发票原件保留，可整批恢复。"
        : "确认归档？归档后退出统计，可恢复。",
  );
}
function more(e, r) {
  const t = e.target.value;
  e.target.value = "";
  if (t) show(t, { batch: r.batch, shop: r.shop });
}
function convert(r) {
  const p = view(r.shop).records.find(
    (s) => s.kind === "product" && s.sku === r.sku,
  );
  show("stock", {
    ...r,
    id: undefined,
    kind: "stock",
    unit: p?.unit,
    sourceLine: r.id,
  });
}
</script>
<template>
  <form class="row filters" @submit.prevent="applied = { ...query }">
    <ShopFilter />
    <select aria-label="明细类型" v-if="app.page === 'cost'" v-model="type">
      <option value="cost">补货批次</option>
      <option
        v-for="k in [
          'bill',
          'shipment',
          'stock',
          'tracking',
          'expense',
          'payment',
        ]"
        :value="k"
      >
        {{ titles[k] }}
      </option>
    </select>
    <template v-if="type === 'cost'"
      ><input v-model="query.batch" placeholder="批次名称" /><input
        v-model="query.product"
        placeholder="品名 / SKU / ASIN"
      /><input v-model="query.tracking" placeholder="FBA / 运单号" /><button
        class="primary"
      >
        查询</button
      ><button
        type="button"
        @click="
          reset();
          app.scope = '';
        "
      >
        重置
      </button></template
    >
    <template v-else
      ><input type="search" v-model="q" :placeholder="'搜索当前明细'" /><select
        v-if="['stock', 'expense'].includes(type)"
        v-model="year"
      >
        <option value="">全部年份</option>
        <option
          v-for="y in new Set(
            all(type, arch)
              .map((r) => r.year)
              .filter(Boolean),
          )"
        >
          {{ y }}
        </option>
      </select></template
    >
    <button
      type="button"
      class="link"
      v-if="!['bill'].includes(type)"
      @click="
        arch = !arch;
        reset();
      "
    >
      {{ arch ? "返回列表" : type === "cost" ? "已删除" : "已归档" }}
    </button>
    <div class="grow" />
    <div class="row" v-if="!arch">
      <template v-if="type === 'cash'"
        ><button
          v-for="k in ['charge', 'card', 'payout']"
          type="button"
          :class="{ primary: k !== 'card' }"
          @click="show(k)"
        >
          ＋ {{ titles[k] }}
        </button></template
      >
      <button
        type="button"
        v-else-if="!['bill', 'stock'].includes(type)"
        class="primary"
        @click="show({ cost: 'bundle' }[type] || type)"
      >
        ＋
        {{ type === "invoice" ? "上传发票" : "新增" }}
      </button>
    </div>
  </form>
  <Metrics v-if="metrics" :values="metrics" />
  <Grid
    :key="type"
    :reset-key="JSON.stringify([q, app.scope, arch, year, applied])"
    :rows="rows"
    :cols="cols[type]"
    :title="
      {
        cash: '收支记录',
        cost: '补货批次',
      }[type] || titles[type]
    "
  >
    <template #name="{ row: r }"
      ><b>{{ r.name || "—" }}</b
      ><small>{{ r.sku }}</small></template
    >
    <template #category="{ row: r }">{{
      r.category || titles[r.kind]
    }}</template>
    <template #batch="{ row: r }"
      ><b>{{ r.batch || "未分批" }}</b
      ><small>{{ r.date }}</small></template
    >
    <template #code="{ row: r }"
      >{{ r.code || r.filename }}<small>{{ r.name }}</small></template
    >
    <template #balance="{ row: r }">{{
      money(r.amount - (r.alloc || 0))
    }}</template>
    <template #fba="{ row: r }"
      >{{ r.fba }}<small>{{ r.track }}</small></template
    >
    <template #status="{ row: r }"
      ><span class="tag">{{ r.status }}</span></template
    >
    <template #note="{ row: r }">{{
      [r.note, r.issue, r.hold ? "暂缓" : ""].filter(Boolean).join(" · ")
    }}</template>
    <template #action="{ row: r }"
      ><div class="ops">
        <button v-if="arch" @click="archive(r)">恢复</button>
        <template v-else-if="type === 'cost'"
          ><button @click="show('detail', r)">查看详情</button
          ><button @click="show('bundle', r)">编辑</button
          ><button
            v-if="can('invoice')"
            @click="show('invoice', { shop: r.shop, link: '批次 ' + r.batch })"
          >
            上传发票</button
          ><select aria-label="更多批次操作" @change="more($event, r)">
            <option value="">更多</option>
            <option value="expense">记其他费用</option>
            <option value="payment">记付款</option>
            <option value="rename">修改批次名</option></select
          ><button class="danger" @click="archive(r)">删除</button></template
        >
        <template v-else-if="type === 'bill'"
          ><button
            v-if="can('invoice')"
            @click="show('invoice', { shop: r.shop, link: '运单 ' + r.way })"
          >
            上传发票
          </button></template
        >
        <template v-else
          ><a v-if="type === 'invoice'" :href="url(r, 'invoice')">下载</a
          ><button v-if="type === 'shipment'" @click="convert(r)">
            转补货
          </button>
          <button
            @click="
              r.bundle
                ? show(
                    'bundle',
                    batches(view(r.shop), false).find(
                      (x) => x.batch === r.batch,
                    ),
                  )
                : show(r.kind, r)
            "
          >
            编辑</button
          ><button v-if="!r.bundle" class="danger" @click="archive(r)">
            归档
          </button></template
        >
      </div></template
    >
  </Grid>
</template>
