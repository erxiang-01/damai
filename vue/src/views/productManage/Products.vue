<script setup>
import { ref, computed, watch, onMounted, onUnmounted } from "vue";
import {
  app,
  all,
  can,
  show,
  view,
  match,
  money,
  url,
  confirmAction,
} from "@/static/js/tool";
import { productFigures } from "@/static/js/display";
import Grid from "@/component/Grid.vue";
import Metrics from "@/component/Metrics.vue";
import ShopFilter from "@/component/ShopFilter.vue";
// 根据首次打开时的可用高度选择默认条数，用户手动选择后不随窗口变化重置。
const pageSize = Math.min(
  10,
  Math.max(4, Math.floor((window.innerHeight - 300) / 81)),
);
const grid = ref(),
  filters = ref({}),
  query = ref({}),
  arch = ref(false),
  picked = ref([]),
  detail = ref(null);
const goods = computed(() => all("product", arch.value));
const categories = computed(() => [
  ...new Set(goods.value.map((r) => r.category).filter(Boolean)),
]);
const stockOK = computed(() => can("home") || can("cost")),
  cashOK = computed(() => can("home") || can("cash"));
const full = computed(() => stockOK.value && cashOK.value);
const list = computed(() =>
  goods.value
    .filter((p) => {
      const q = query.value;
      return (
        (match(p.sku, q.sku) || match(p.fnsku, q.sku)) &&
        match(p.asin, q.asin) &&
        match(p.name, q.name) &&
        (!q.category || q.category === p.category)
      );
    })
    .map((p) => ({
      ...p,
      qty: stockOK.value ? productFigures(view(p.shop), p).qty : null,
    })),
);
const stats = computed(
  () => detail.value && productFigures(view(detail.value.shop), detail.value),
);
const rows = computed(() =>
  detail.value
    ? [
        {
          ...detail.value,
          qty: stockOK.value ? stats.value.qty : null,
          total: full.value ? stats.value.total : null,
        },
      ]
    : list.value,
);
defineExpose({ rows, detail });
const id = (p) => p.shop + "|" + p.id;
const selected = computed(() =>
  goods.value.filter((p) => picked.value.includes(id(p))),
);
// 选择键同时包含店铺与记录编号，跨页选择时避免同名商品相互覆盖。
function select(slice) {
  const ids = slice.map(id),
    remove = ids.every((k) => picked.value.includes(k));
  picked.value = remove
    ? picked.value.filter((k) => !ids.includes(k))
    : [...new Set([...picked.value, ...ids])];
}
function search() {
  query.value = { ...filters.value };
  grid.value?.turn(1);
  picked.value = [];
}
function reset() {
  app.scope = "";
  filters.value = {};
  search();
}
watch(() => app.scope, search);
function route() {
  const parts = location.hash.split("/");
  detail.value =
    parts[0] === "#product" && parts.length === 3
      ? all("product").find((r) => r.shop === parts[1] && r.id === parts[2])
      : null;
}
function open(p) {
  location.hash = "product/" + p.shop + "/" + p.id;
}
function archive(p) {
  confirmAction(
    arch.value ? "restore" : "archive",
    p.shop,
    { id: p.id },
    arch.value
      ? "确认恢复本店商品？"
      : "确认删除“" + p.name + "”？历史补货、附件和费用保留，可恢复。",
  );
}
onMounted(() => {
  route();
  window.addEventListener("hashchange", route);
});
onUnmounted(() => window.removeEventListener("hashchange", route));
</script>
<template>
  <div v-show="!detail">
    <form class="filters row" @submit.prevent="search">
      <ShopFilter /><label
        v-for="(title, k) in { sku: 'SKU', asin: 'ASIN', name: '商品名称' }"
        class="row"
        >{{ title
        }}<input
          type="search"
          v-model="filters[k]"
          :placeholder="k === 'sku' ? 'SKU / FNSKU' : '输入' + title" /></label
      ><select aria-label="类目筛选" v-model="filters.category">
        <option :value="undefined">全部类目</option>
        <option v-for="c in categories">{{ c }}</option></select
      ><button class="primary">查询</button
      ><button type="button" @click="reset">重置</button
      ><button type="button" class="primary" @click="show('product')">
        ＋ 新增
      </button>
    </form>
    <Grid
      ref="grid"
      :initial="pageSize"
      :rows="list"
      :cols="{
        store: '店铺',
        name: '商品 / 类目',
        sku: 'SKU / ASIN',
        $unit: '采购单价',
        qty: '总进货数量',
        units: '件 / 箱',
        label: '产品小标签',
        action: '操作',
      }"
      title="产品明细"
    >
      <template #actions="{ slice }"
        ><button
          class="link"
          @click="
            arch = !arch;
            reset();
          "
        >
          {{ arch ? "返回产品列表" : "已删除" }}
        </button>
        <template v-if="!arch"
          ><button class="link" @click="select(slice)">选中本页</button
          ><button class="link" @click="select(list)">选中筛选结果</button>
          <button v-if="selected.length" @click="picked = []">
            清空 {{ selected.length }} 项
          </button>
          <button
            :disabled="!selected.length"
            @click="show('bulk', {}, { selected })"
          >
            批量编辑
          </button>
          <button
            v-if="can('cost')"
            class="primary"
            :disabled="
              !selected.length ||
              new Set(selected.map((p) => p.shop)).size !== 1 ||
              selected.some((p) => !p.sku)
            "
            @click="show('bundle', selected[0], { selected })"
          >
            批量补货
          </button></template
        ></template
      >
      <template #store="{ row: p }"
        ><label class="row"
          ><input
            v-if="!arch"
            type="checkbox"
            v-model="picked"
            :value="id(p)"
            :aria-label="'选择' + p.sku"
          /><span class="tag">{{ p.store }}</span></label
        ></template
      >
      <template #name="{ row: p }"
        ><div class="row">
          <button v-if="p.photo" class="photo" @click="show('photo', p)">
            <img :src="url(p, 'thumb')" :alt="p.name" />
          </button>
          <div>
            <b>{{ p.name }}</b
            ><small>{{ p.category }}</small>
          </div>
        </div></template
      >
      <template #sku="{ row: p }"
        ><b>{{ p.sku || "待补" }}</b
        ><small>{{ p.asin }}</small></template
      >
      <template #label="{ row: p }"
        ><a v-if="p.labelToken" :href="url(p, 'label')">下载小标签</a
        ><span v-else>未上传</span></template
      >
      <template #action="{ row: p }"
        ><button v-if="arch" @click="archive(p)">恢复</button>
        <div class="ops" v-else>
          <button @click="open(p)">查看详情</button
          ><button @click="show('product', p)">编辑</button
          ><button class="danger" @click="archive(p)">删除</button
          ><button
            v-if="can('cost')"
            @click="show('bundle', p, { selected: [p] })"
          >
            补货</button
          ><button
            v-if="can('cash')"
            @click="show('charge', { shop: p.shop, productId: p.id })"
          >
            记费用</button
          ><button @click="show('label', p)">
            {{ p.labelToken ? "更换" : "上传" }}小标签
          </button>
        </div></template
      ></Grid
    >
  </div>
  <template v-if="detail"
    ><div class="row">
      <a href="#product">← 返回产品列表</a>
      <h2>产品详情</h2>
      <span class="tag">{{ detail.store }}</span>
    </div>
    <Metrics
      :values="{
        总进货数量: stockOK ? stats.qty + ' 件' : '—',
        总价: full ? money(stats.total) : '—',
        总采购成本: stockOK ? money(stats.paid) : '—',
        总物流价: stockOK ? money(stats.freight) : '—',
        总其他费用: full ? money(stats.extra) : '—',
      }" />
    <p class="hint" v-if="!full || stats.pending">
      {{ !full ? "部分费用未授权" : "暂估，仅含已知费用" }}
    </p>
    <section class="panel pad row">
      <img
        v-if="detail.photo"
        class="hero"
        :src="url(detail, 'photo')"
        alt="产品主图"
      />
      <div class="grow">
        <h2>{{ detail.name }}</h2>
        <dl>
          <div
            v-for="(label, k) in {
              category: '类目',
              sku: 'SKU',
              asin: 'ASIN',
              fnsku: 'FNSKU',
              parentAsin: '父 ASIN',
              market: '站点',
              listingStatus: '状态',
              unit: '采购单价',
              supplier: '供应商',
              spec: '款式规格',
              units: '每箱件数',
              boxWeight: '单箱重量 kg',
              carton: '外箱尺寸',
              listingTitle: '商品标题',
              listingTags: '标签',
              note: '备注',
              source: '来源',
              file: '导入文件',
            }"
          >
            <dt>{{ label }}</dt>
            <dd>{{ detail[k] ?? "—" }}</dd>
          </div>
        </dl>
        <a v-if="detail.labelToken" :href="url(detail, 'label')">{{
          detail.labelName
        }}</a>
      </div>
    </section>
    <Grid
      v-if="stockOK"
      :rows="stats.purchases"
      title="进货记录"
      :cols="{
        date: '日期',
        batch: '批次',
        qty: '件数',
        $paid: '采购货款',
        $freight: '分摊运费',
        $extra: '批次杂费',
        status: '核算状态',
      }" />
    <Grid
      v-if="cashOK"
      :rows="stats.charges"
      title="产品费用"
      :cols="{ date: '日期', category: '项目', $amount: '金额', note: '备注' }"
  /></template>
</template>
