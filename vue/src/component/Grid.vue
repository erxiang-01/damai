<script setup>
import { computed, ref, watch } from "vue";
import { money } from "@/static/js/tool";
const props = defineProps({
  rows: Array,
  cols: Object,
  title: String,
  resetKey: [String, Number],
  initial: { type: Number, default: 10 },
});
const size = ref(props.initial),
  page = ref(1),
  jump = ref(1);
const pages = computed(() =>
  Math.max(1, Math.ceil(props.rows.length / size.value)),
);
const start = computed(() => (page.value - 1) * size.value);
const slice = computed(() =>
  props.rows.slice(start.value, start.value + size.value),
);
// 筛选、每页条数或数据总数变化时限制页码范围，避免停留在空白页。
function turn(n) {
  page.value = Math.min(Math.max(1, Math.trunc(n) || 1), pages.value);
  jump.value = page.value;
}
watch([size, () => props.resetKey], () => turn(1));
watch(pages, () => turn(page.value));
defineExpose({ slice, turn });
</script>
<template>
  <section class="panel">
    <header v-if="title || $slots.actions" class="row">
      <strong>{{ title }}</strong
      ><small
        >{{
          rows.length
            ? "第 " + (start + 1) + "–" + (start + slice.length) + " 条，"
            : ""
        }}共 {{ rows.length }} 条</small
      >
      <div class="grow" />
      <slot name="actions" :slice="slice" />
    </header>
    <div class="scroll">
      <table>
        <thead>
          <tr>
            <th v-for="(label, key) in cols" :key="key">{{ label }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(r, i) in slice" :key="(r.shop || '') + (r.id || i)">
            <td v-for="(_, key) in cols" :key="key">
              <slot :name="key" :row="r" :index="start + i">{{
                key.startsWith("$") ? money(r[key.slice(1)]) : (r[key] ?? "—")
              }}</slot>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!rows.length" class="empty">暂无符合条件的记录</p>
    <footer class="row" v-if="rows.length">
      <select v-model.number="size" aria-label="每页条数">
        <option
          v-for="n in [...new Set([initial, 10, 20, 50, 100])]"
          :value="n"
        >
          {{ n }} 条 / 页
        </option></select
      ><small>{{ rows.length }} 条</small>
      <div class="grow" />
      <button :disabled="page === 1" @click="turn(page - 1)">上一页</button
      ><button
        v-for="n in Array.from(
          { length: Math.min(pages, 5) },
          (_, i) => Math.max(1, Math.min(pages - 4, page - 2)) + i,
        )"
        :class="{ primary: page === n }"
        @click="turn(n)"
      >
        {{ n }}</button
      ><button :disabled="page === pages" @click="turn(page + 1)">下一页</button
      ><input
        aria-label="跳至页码"
        type="number"
        min="1"
        :max="pages"
        v-model="jump"
        @keyup.enter="turn(jump)"
      /><button @click="turn(jump)">跳转</button>
    </footer>
  </section>
</template>
