<script setup>
import { reactive, computed, ref } from "vue";
import {
  app,
  view,
  active,
  post,
  fileData,
  sum,
  money,
  submit,
} from "@/static/js/tool";
const props = defineProps({ shop: String, today: String });
const emit = defineEmits(["error", "reading"]);
const { row: b, selected } = app.dialog;
const products = view(props.shop).records.filter(
  (p) => p.kind === "product" && active(p) && p.sku,
);
const product = (id) => products.find((p) => p.id === id);
const find = (s) =>
  products.find(
    (p) =>
      s &&
      [p.sku, p.asin, p.fnsku].some(
        (k) => k?.toLowerCase() === s.toLowerCase(),
      ),
  );
const newLine = (p) => ({
  product: p?.id,
  qty: p?.units || 1,
  unit: p?.unit,
  perBox: p?.units,
});
const existing = b.stock || [];
const lines = existing.map((r) => ({
  id: r.id,
  sku: r.sku,
  product: find(r.sku)?.id,
  unit: r.unit,
  qty: r.qty,
  perBox: r.perBox,
}));
const data = reactive({
  batch: b.batch || "",
  editing: !!b.batch,
  date: existing[0]?.date || props.today,
  batchFreight: existing[0]?.batchFreight,
  lines: lines.length ? lines : selected?.map(newLine) || [],
  routes: (b.routes || []).map((r) => ({
    ...r,
    split: lines.map((l) => r.distribution?.[l.id] || 0),
  })),
  packing: b.routes?.[0]?.packing || "ratio",
});
const picked = ref([]);
const total = computed(() =>
  sum(data.lines.map((l) => ({ amount: l.qty * l.unit }))),
);
const boxes = computed(() => sum(data.routes, "boxes"));
function add() {
  for (const id of picked.value) data.lines.push(newLine(product(id)));
  picked.value = [];
}
// 货件分配数组与商品行顺序一致，移除商品时同步移除各仓对应的分配项。
function remove(i) {
  data.lines.splice(i, 1);
  for (const r of data.routes) r.split.splice(i, 1);
}
function route(r = {}) {
  data.routes.push({ method: "整票", split: data.lines.map(() => 0), ...r });
}
// 外箱标只有明确标出每款件数并全部匹配时才自动分配。混装不根据箱数猜测 SKU。
async function labels(e) {
  const files = [...e.target.files];
  e.target.value = "";
  if (!files.length) return;
  emit("reading", true);
  try {
    if (files.reduce((n, f) => n + f.size, 0) > 20 * 1024 ** 2)
      throw Error("请分次上传，每次合计不超过 20 MB");
    const res = await post("labels", props.shop, {
      files: await Promise.all(files.map(fileData)),
    });
    if (res.routes.some((r) => data.routes.some((a) => a.fba === r.fba)))
      throw Error("该货件已存在，请先核对分仓");
    const complete =
      !data.routes.length &&
      res.routes.every(
        (r) =>
          !r.unknown &&
          Object.keys(r.contents).length &&
          Object.keys(r.contents).every(find),
      );
    if (complete) {
      const totals = new Map();
      for (const r of res.routes)
        for (const [code, n] of Object.entries(r.contents)) {
          const p = find(code);
          totals.set(p, (totals.get(p) || 0) + n);
        }
      if (!data.lines.length)
        data.lines = [...totals].map(([p, qty]) => ({ ...newLine(p), qty }));
      if (
        data.lines.length === totals.size &&
        data.lines.every((l) => totals.get(product(l.product)) === l.qty)
      ) {
        data.packing = "custom";
        for (const r of res.routes)
          r.split = data.lines.map((l) =>
            Object.entries(r.contents).reduce(
              (n, [s, v]) => n + (find(s)?.id === l.product ? v : 0),
              0,
            ),
          );
      }
    }
    res.routes.forEach(route);
  } catch (err) {
    emit("error", err.message);
  } finally {
    emit("reading", false);
  }
}
function save() {
  return submit("bundle", props.shop, data);
}
defineExpose({ save });
</script>
<template>
  <div class="fields">
    <label
      >批次名称<input
        v-model.trim="data.batch"
        :readonly="data.editing"
        required
        maxlength="150"
    /></label>
    <label>补货日期<input type="date" required v-model="data.date" /></label>
    <label
      >整批物流金额（元）<input
        v-model="data.batchFreight"
        type="number"
        min="0"
        step="0.01"
        placeholder="可后补，留空按分仓或结算核算"
    /></label>
    <label
      >装箱方式<select v-model="data.packing">
        <option value="ratio">按整批比例分摊</option>
        <option value="uniform">每箱相同混装</option>
        <option value="custom">逐仓填写数量</option>
      </select></label
    >
  </div>
  <h3>
    补货商品　{{ sum(data.lines, "qty") }} 件 · 已知货款 {{ money(total) }}
  </h3>
  <div class="row">
    <select
      class="grow"
      aria-label="选择多款商品"
      v-model="picked"
      multiple
      size="4"
    >
      <option v-for="p in products" :value="p.id">
        {{ p.sku }}　{{ p.asin }}　{{ p.name }}
      </option>
    </select>
    <button type="button" @click="add" :disabled="!picked.length">
      添加所选 {{ picked.length }} 款
    </button>
  </div>
  <p class="hint">可按住 Ctrl 多选。此处修改单价只影响本批次。</p>
  <div class="row entry" v-for="(l, i) in data.lines">
    <label class="grow"
      >SKU / ASIN / 商品<select
        required
        v-model="l.product"
        @change="Object.assign(l, newLine(product(l.product)))"
      >
        <option v-if="!l.product" :value="undefined">{{ l.sku }}</option>
        <option v-for="p in products" :value="p.id">
          {{ p.sku }}　{{ p.asin }}　{{ p.name }}
        </option>
      </select></label
    >
    <label
      >补货件数<input type="number" min="1" required v-model="l.qty"
    /></label>
    <label
      >采购单价<input
        type="number"
        min="0"
        step="0.0001"
        v-model="l.unit"
        placeholder="待补价"
    /></label>
    <label v-if="data.packing === 'uniform'"
      >每箱件数<input type="number" min="1" required v-model="l.perBox"
    /></label>
    <button type="button" class="link danger" @click="remove(i)">移除</button>
  </div>
  <div class="row">
    <h3>分仓与物流　{{ data.routes.length }} 仓 · {{ boxes }} 箱</h3>
    <div class="grow" />
    <button type="button" @click="route()">＋ 添加目的仓</button>
  </div>
  <label
    >导入亚马逊外箱标（可选多份 PDF）<input
      type="file"
      multiple
      accept=".pdf"
      @change="labels"
  /></label>
  <fieldset v-for="(r, i) in data.routes">
    <legend>目的仓 {{ i + 1 }}　{{ r.filename }}</legend>
    <div class="fields compact">
      <label
        v-for="(label, k) in {
          fba: 'FBA 货件编号',
          warehouse: '仓库',
          address: '收件地址',
          track: '物流单号',
        }"
        >{{ label }}<input v-model.trim="r[k]"
      /></label>
      <label>箱数<input type="number" min="1" v-model="r.boxes" /></label
      ><label
        >计费重量（kg）<input
          type="number"
          min="0"
          step="any"
          v-model="r.weight"
      /></label>
      <label
        >计价方式<select v-model="r.method">
          <option>整票</option>
          <option>按箱</option>
          <option>按公斤</option>
        </select></label
      >
      <label
        >{{ r.method === "整票" ? "整票金额" : "物流单价"
        }}<input v-model="r.rate" type="number" min="0" step="any"
      /></label>
      <template v-if="data.packing === 'custom'"
        ><label v-for="(l, j) in data.lines"
          >{{ product(l.product)?.sku || l.sku }} 件数<input
            type="number"
            min="0"
            v-model="r.split[j]" /></label
      ></template>
    </div>
    <p v-if="r.unknown || (r.declared && r.declared !== r.boxes)" class="hint">
      请核对装箱明细，{{ r.unknown || 0 }} 箱未识别单品数量，标签标注
      {{ r.declared || "—" }} 箱。
    </p>
    <button type="button" class="link danger" @click="data.routes.splice(i, 1)">
      移除此仓
    </button>
  </fieldset>
</template>
