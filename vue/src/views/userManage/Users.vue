<script setup>
import { ref, computed } from "vue";
import { app, view, nav, match, show, submit, toast } from "@/static/js/tool";
import Grid from "@/component/Grid.vue";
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
  name: "登录名 / 姓名",
  phone: "手机号",
  position: "职位",
  role: "角色",
  shops: "店铺范围",
  pages: "页面权限",
  status: "状态",
  action: "操作",
};
const rows = computed(() =>
  app.people.filter(
    (r) =>
      matches(r) ||
      match(r.shops.map((s) => view(s)?.info.name).join(" "), q.value) ||
      match(r.pages.map((k) => nav[k]).join(" "), q.value),
  ),
);
async function toggle(r) {
  if (!confirm("确认更改用户状态？")) return;
  try {
    await submit("account", null, { ...r, active: !r.active });
  } catch (e) {
    toast(e.message);
  }
}

defineExpose({ rows });
</script>
<template>
  <form class="row filters" @submit.prevent>
    <input type="search" v-model="q" placeholder="搜索当前明细" />
    <div class="grow" />
    <button type="button" class="primary" @click="show('account')">
      ＋ 新增用户
    </button>
  </form>
  <Grid title="登录账号" :cols="cols" :rows="rows" :reset-key="q">
    <template #name="{ row: r }"
      ><b>{{ r.name }}</b
      ><small>{{ r.fullName }}</small></template
    >
    <template #role="{ row: r }">{{
      r.admin ? "超级管理员" : "普通用户"
    }}</template>
    <template #pages="{ row: r }">{{
      r.admin
        ? "全部页面"
        : r.pages
            .map((k) => nav[k])
            .filter(Boolean)
            .join("、")
    }}</template>
    <template #shops="{ row: r }">{{
      r.admin ? "全部店铺" : r.shops.map((s) => view(s)?.info.name).join("、")
    }}</template>

    <template #status="{ row: r }"
      ><span class="tag">{{ r.active ? "启用" : "停用" }}</span></template
    >
    <template #action="{ row: r }"
      ><div class="ops">
        <span v-if="r.admin">超级管理员</span>
        <template v-else
          ><button @click="show('account', r)">编辑用户</button
          ><button @click="toggle(r)">
            {{ r.active ? "停用" : "启用" }}
          </button></template
        >
      </div></template
    ></Grid
  >
</template>
