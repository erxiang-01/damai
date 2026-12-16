<script setup>
import { computed, onMounted, ref, reactive, watch } from "vue";
import {
  app,
  nav,
  can,
  url,
  titles,
  active,
  view,
  fileData,
  post,
  submit,
} from "@/static/js/tool";
import Grid from "@/component/Grid.vue";
import BatchDetail from "@/views/replenishmentManage/dialog/BatchDetail.vue";
import BundleEditor from "@/views/replenishmentManage/dialog/BundleEditor.vue";
const { type: k, row: r, selected } = app.dialog;
const sid = ref(app.dialog.shop);
const modal = ref(),
  bundle = ref(),
  busy = ref(false),
  reading = ref(false),
  error = ref(""),
  notice = ref("");
const attachment = ref(),
  label = ref(),
  clear = ref(false),
  removeLabel = ref(false),
  preview = ref();
const now = new Date();
const today = new Date(+now - now.getTimezoneOffset() * 60000)
  .toISOString()
  .slice(0, 10);
const form = reactive(
  JSON.parse(
    JSON.stringify({
      ...(k === "account"
        ? { active: true, pages: [], shops: [] }
        : k === "bulk"
          ? {}
          : { date: today }),
      ...(k === "bundle" ? {} : r),
    }),
  ),
);
const readOnly = ["photo", "detail"].includes(k);
const title =
  {
    photo: r.name,
    detail: "补货详情",
    bundle: r.batch ? "编辑补货" : "新增补货",
    bulk: "批量编辑产品",
    label: "产品小标签",
    rename: "修改批次名",
    profile: "个人信息",
    password: "修改密码",
    import: "导入文件",
  }[k] || (r.id ? "编辑" : k === "invoice" ? "上传" : "新增") + titles[k];
const store = computed(() => view(sid.value));
const products = computed(
  () =>
    store.value?.records.filter(
      (p) => p.kind === "product" && (active(p) || p.id === r.productId),
    ) || [],
);
const fixed = !!r.shop || !!r.id || !!selected;
const batchNames = computed(() => [
  ...new Set(
    store.value?.records
      .filter(active)
      .map((i) => i.batch)
      .filter(Boolean),
  ),
]);
const productFields = {
  unit: "固定采购单价（元）",
  spec: "款式或规格",
  category: "产品类目",
  supplier: "供应商",
  units: "每箱件数",
  boxWeight: "单箱重量（kg）",
  carton: "外箱尺寸",
};
const quantity = { qty: "件数", boxes: "箱数", weight: "计费重量（kg）" },
  route = { fba: "FBA 货件编号", track: "物流单号", warehouse: "目的仓" };
const fields = computed(
  () =>
    ({
      product: {
        name: "商品名称",
        sku: "SKU",
        asin: "ASIN",
        fnsku: "FNSKU",
        ...productFields,
      },
      bulk: productFields,
      shop: { name: "店铺名称", site: "站点" },
      stock: {
        name: "商品名称",
        sku: "SKU",
        ...quantity,
        unit: "采购单价",
        ...route,
        ...(r.historical
          ? { freight: "历史运费" }
          : { mode: "计费方式", rate: "物流单价" }),
      },
      shipment: {
        name: "商品名称",
        sku: "SKU",
        ...quantity,
        ...route,
        channel: "渠道",
        carton: "箱规",
      },
      expense: {
        name: "费用类别",
        sku: "指定 SKU（可选）",
        amount: "金额（元）",
      },
      payment: {
        category: "付款类别",
        name: "收款人",
        track: "交易单号",
        amount: "金额（元）",
      },
      charge: { category: "费用类别", amount: "金额（元）" },
      payout: { name: "回款渠道", amount: "回款金额（元）" },
      card: { name: "扣款项目", amount: "扣款金额（元）" },
      tracking: { fba: "FBA 货件编号", track: "物流单号" },
      invoice: {
        name: "开票方",
        code: "发票号码",
        amount: "价税合计（元）",
        alloc: "已核销金额（元）",
      },
    })[k] || {},
);
const numbers = {
  amount: 0.01,
  alloc: 0.01,
  freight: 0.01,
  unit: 0.0001,
  units: 1,
  qty: 1,
  boxes: 1,
  weight: "any",
  boxWeight: "any",
  rate: "any",
};
onMounted(() => modal.value.showModal());
function close() {
  if (!busy.value && !reading.value) app.dialog = null;
}
watch(sid, async () => {
  form.link = "";
  form.productId = "";
  form.batch = "";
  form.applyFreight = false;
  preview.value = null;
  error.value = "";
  notice.value = "";
  if (k === "import" && attachment.value) {
    reading.value = true;
    try {
      await inspect();
    } catch (e) {
      error.value = e.message;
    } finally {
      reading.value = false;
    }
  }
});
// 先预览再确认，仅在匹配到唯一批次时自动填入批次名。
async function inspect() {
  const res = await post("preview", sid.value, attachment.value);
  preview.value = res;
  const identifiers = res.items.flatMap((i) => [i.fba, i.way]).filter(Boolean);
  const matches = new Set(
    store.value.records
      .filter(
        (i) =>
          active(i) &&
          i.batch &&
          (identifiers.includes(i.fba) || identifiers.includes(i.way)),
      )
      .map((i) => i.batch),
  );
  if (matches.size === 1) form.batch = [...matches][0];
  if (matches.size > 1) notice.value = "识别到多个批次，请按批次分开上传。";
}
async function choose(event, isLabel = false) {
  error.value = "";
  notice.value = "";
  reading.value = true;
  preview.value = null;
  const target = isLabel ? label : attachment;
  target.value = null;
  try {
    const file = event.target.files[0];
    if (!file) return;
    target.value = await fileData(file);
    if (isLabel) {
      removeLabel.value = false;
      return;
    }
    if (k === "import") {
      form.batch = "";
      await inspect();
    }
    if (k === "invoice") {
      const { amount } = await post("invoiceAmount", sid.value, target.value);
      if (amount && !form.amount) form.amount = amount;
      notice.value = amount
        ? "识别金额 " + amount + " 元，请核对。"
        : "未识别出金额，请手动填写。";
    }
  } catch (e) {
    error.value = e.message;
  } finally {
    reading.value = false;
  }
}
// 批量修改按店铺分组并保留各自版本，订单、账号和原件分别走对应的写入接口。
async function save() {
  if (readOnly || busy.value || reading.value) return;
  error.value = "";
  busy.value = true;
  try {
    if (k === "bundle") await bundle.value.save();
    else if (k === "bulk") {
      const changes = Object.fromEntries(
        Object.entries(form).filter(
          ([key, v]) => key in productFields && String(v ?? "").trim(),
        ),
      );
      const groups = {};
      for (const p of selected)
        (groups[p.shop] ??= { rev: view(p.shop).rev, ids: [] }).ids.push(p.id);
      await submit("editProducts", null, { groups, changes });
    } else if (k === "rename")
      await submit("batch", sid.value, { batch: r.batch, new: form.new });
    else if (k === "import")
      await submit("import", sid.value, {
        ...attachment.value,
        batch: form.batch,
      });
    else if (["shop", "account", "profile", "password"].includes(k))
      await submit(k, sid.value, form);
    else {
      if (k === "label" && !removeLabel.value && !label.value)
        throw Error("请选择小标签文件");
      await submit("save", sid.value, {
        record: { ...form, kind: k === "label" ? "product" : k },
        ...attachment.value,
        label: label.value || undefined,
        clear: clear.value,
        removeLabel: removeLabel.value,
      });
    }
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <dialog
    ref="modal"
    :class="{ wide: ['detail', 'bundle', 'import'].includes(k) }"
    @cancel.prevent="close"
    :aria-label="title"
  >
    <header class="row">
      <strong>{{ title }}</strong>
      <div class="grow" />
      <button type="button" aria-label="关闭" class="link" @click="close">
        ✕
      </button>
    </header>
    <div class="dialogBody">
      <img
        v-if="k === 'photo'"
        :src="url(r, 'photo')"
        :alt="r.name"
        class="large"
      />
      <BatchDetail v-else-if="k === 'detail'" />
      <form v-else id="editor" @submit.prevent="save">
        <label
          v-if="!['profile', 'shop', 'account', 'password', 'bulk'].includes(k)"
          >所属店铺<select
            v-model="sid"
            :disabled="fixed || reading || busy"
            required
          >
            <option v-for="d in app.views" :value="d.shop">
              {{ d.info.name }}
            </option>
          </select></label
        >
        <BundleEditor
          v-if="k === 'bundle' && store"
          :key="sid"
          :shop="sid"
          :today="today"
          ref="bundle"
          @error="(e) => (error = e)"
          @reading="(v) => (reading = v)"
        />
        <template v-else-if="k === 'import'">
          <p class="row">
            下载模板
            <a
              v-for="s in [
                can('product') ? '固定单价' : '',
                ...(can('cost') ? ['亚马逊货件', '物流单号'] : []),
              ].filter(Boolean)"
              :href="'/api/samples/' + s + '.csv'"
              >{{ s }}</a
            >
          </p>
          <label
            >选择表格<input
              required
              :disabled="reading"
              type="file"
              accept=".xls,.xlsx,.csv,.txt,.tsv"
              @change="choose($event)"
          /></label>
          <p v-if="preview" class="hint">
            待导入 {{ preview.items.length }} 条，跳过
            {{ preview.skip || 0 }} 条。{{ preview.notes?.join(" · ") }}
          </p>
          <label
            v-if="
              preview?.items.some(
                (i) =>
                  ['shipment', 'stock', 'bill'].includes(i.kind) &&
                  !i.historical,
              )
            "
            >归属批次<input
              v-model.trim="form.batch"
              list="batches"
              placeholder="选择已有批次或填写新名称"
          /></label>
        </template>
        <label v-else-if="k === 'rename'"
          >新批次名<input
            required
            v-model.trim="form.new"
            :placeholder="r.batch"
        /></label>
        <div class="fields" v-else-if="k === 'password'">
          <label
            >原密码<input
              v-model="form.old"
              type="password"
              autocomplete="current-password"
              required /></label
          ><label
            >新密码<input
              v-model="form.password"
              type="password"
              minlength="8"
              autocomplete="new-password"
              required
          /></label>
        </div>
        <template v-else-if="['profile', 'account'].includes(k)">
          <div class="fields">
            <label
              >登录名<input
                required
                v-model.trim="form.name"
                :readonly="k === 'profile'"
            /></label>
            <label v-if="k === 'account'"
              >{{ r.id ? "重置密码（留空不改）" : "初始密码"
              }}<input
                type="password"
                minlength="8"
                autocomplete="new-password"
                v-model="form.password"
                :required="!r.id"
            /></label>
            <label>姓名<input v-model.trim="form.fullName" /></label
            ><label>手机号<input v-model.trim="form.phone" type="tel" /></label
            ><label>职位<input v-model.trim="form.position" /></label>
          </div>
          <template v-if="k === 'account'">
            <fieldset class="row">
              <legend>店铺权限</legend>
              <label class="row" v-for="s in app.views"
                ><input
                  type="checkbox"
                  v-model="form.shops"
                  :value="s.shop"
                />{{ s.info.name }}</label
              >
            </fieldset>
            <fieldset class="row">
              <legend>页面权限</legend>
              <label
                class="row"
                v-for="key in Object.keys(nav).filter((key) => key !== 'users')"
                ><input type="checkbox" v-model="form.pages" :value="key" />{{
                  nav[key]
                }}</label
              >
            </fieldset>
            <label class="row"
              ><input type="checkbox" v-model="form.active" />启用账号</label
            ></template
          >
        </template>
        <template v-else>
          <p v-if="k === 'bulk'" class="hint">
            已选 {{ selected.length }} 款，只更新填写的字段，历史单据保留原价。
          </p>
          <template v-if="k === 'invoice'">
            <label
              >发票原件 {{ r.filename
              }}<input
                type="file"
                :required="!r.id"
                :disabled="reading"
                @change="choose($event)"
            /></label>
            <label
              >关联对象<input
                list="links"
                v-model.trim="form.link"
                @change="
                  !form.link?.startsWith('批次 ') && (form.applyFreight = false)
                "
                required
                placeholder="选择批次、货件或运单" /><datalist id="links">
                <option v-for="v in store?.links" :value="v" /></datalist
            ></label>
            <label
              v-if="can('cost') && form.link?.startsWith('批次 ')"
              class="row"
              ><input
                type="checkbox"
                v-model="form.applyFreight"
              />使用发票金额核算该批运费</label
            >
          </template>
          <div class="fields">
            <label
              v-if="
                [
                  'stock',
                  'shipment',
                  'expense',
                  'payment',
                  'payout',
                  'card',
                  'charge',
                  'invoice',
                ].includes(k)
              "
              >日期<input type="date" v-model="form.date" required
            /></label>
            <label
              v-if="['stock', 'shipment', 'expense', 'payment'].includes(k)"
              >批次名称<input
                list="batches"
                v-model.trim="form.batch"
                :required="
                  !r.historical &&
                  !(r.id && !r.batch && ['expense', 'shipment'].includes(k))
                "
            /></label>
            <label v-if="k === 'charge'"
              >归属产品<select v-model="form.productId" required>
                <option v-for="p in products" :value="p.id">
                  {{ p.sku }}　{{ p.asin }}　{{ p.name }}
                </option>
              </select></label
            >
            <label v-for="(name, key) in fields"
              >{{ name
              }}<select v-if="key === 'mode'" v-model="form[key]">
                <option>整票</option>
                <option>按件</option>
                <option>按箱</option>
                <option>按公斤</option>
              </select>
              <input
                v-else-if="numbers[key]"
                type="number"
                :min="key === 'qty' ? 1 : 0"
                :step="numbers[key]"
                v-model="form[key]"
                :required="['amount', 'qty'].includes(key)" />
              <input
                v-else
                v-model.trim="form[key]"
                :list="key === 'sku' && k !== 'product' ? 'products' : null"
                :required="
                  (k === 'charge' && key === 'category') ||
                  (k === 'product' &&
                    (key === 'name' || (key === 'sku' && !r.pendingSku))) ||
                  (k === 'shop' && key === 'name')
                "
            /></label>
          </div>
          <datalist id="products">
            <option v-for="p in products" :value="p.sku">{{ p.name }}</option>
          </datalist>
          <template v-if="k === 'product'"
            ><label
              >产品主图<input
                type="file"
                accept=".jpg,.jpeg,.png,.webp"
                @change="choose($event)" /></label
            ><label class="row" v-if="r.photo && !attachment"
              ><input type="checkbox" v-model="clear" />移除原主图</label
            ></template
          >
          <template v-if="['label', 'product'].includes(k)"
            ><label
              >产品小标签 {{ r.labelName
              }}<input
                type="file"
                accept=".pdf,.png,.jpg,.jpeg"
                @change="choose($event, true)" /></label
            ><label class="row" v-if="r.labelToken && !label"
              ><input type="checkbox" v-model="removeLabel" />移除原标签</label
            ></template
          >
          <label v-if="!['label', 'bulk'].includes(k)"
            >备注<textarea v-model="form.note" rows="2"></textarea>
          </label>
        </template>
        <datalist id="batches">
          <option v-for="v in batchNames" :value="v" />
        </datalist>
        <p class="hint" v-if="notice">{{ notice }}</p>
      </form>
      <Grid
        v-if="preview"
        title="导入预览"
        :rows="preview.items"
        :cols="{
          kind: '类型',
          batch: '原批次',
          name: '名称',
          sku: 'SKU',
          fba: 'FBA',
          way: '运单',
          qty: '件数',
          $unit: '单价',
          $amount: '金额',
        }"
        ><template #kind="{ row: i }">{{ titles[i.kind] }}</template></Grid
      >
    </div>
    <footer v-if="!readOnly" class="row">
      <span class="danger" role="alert">{{ error }}</span>
      <div class="grow" />
      <button @click="close" :disabled="busy || reading">取消</button
      ><button
        class="primary"
        form="editor"
        :disabled="
          busy || reading || (k === 'import' && !preview?.items.length)
        "
      >
        {{
          reading
            ? "读取中…"
            : busy
              ? "保存中…"
              : k === "import"
                ? "确认导入"
                : "保存"
        }}
      </button>
    </footer>
  </dialog>
</template>
