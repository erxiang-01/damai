<script setup>
import { onMounted, onUnmounted, ref, computed, watch } from "vue";
import {
  app,
  can,
  nav,
  request,
  refresh,
  show,
  submit,
  clear,
  toast,
  exportRows,
} from "@/static/js/tool";
import Login from "./views/login/Login.vue";
import Products from "./views/productManage/Products.vue";
import Ledger from "./views/common/Ledger.vue";
import Editor from "./views/common/dialog/Editor.vue";
import Home from "./views/home/Home.vue";
import Shops from "./views/shopManage/Shops.vue";
import Users from "./views/userManage/Users.vue";
const pages = { home: Home, product: Products, shop: Shops, users: Users };
const page = ref();
const menu = computed(() => Object.keys(nav).filter(can));
// 从地址恢复页面前先核对模块权限，产品详情由产品页面自行解析。
function route() {
  const key = location.hash
    .slice(1)
    .split("/")[0]
    .replace(/^products$/, "product")
    .replace(/^shops$/, "shop");
  if (app.me && can(key) && nav[key]) app.page = key;
}
function go(key) {
  window.scrollTo(0, 0);
  app.page = key;
  app.dialog = null;
  location.hash = key;
}
// 定期及窗口重新获得焦点时检查登录状态，浏览器账号切换后重新获取授权。
async function check() {
  if (!app.me) return;
  try {
    const user = await request("session");
    if (user.id !== app.me?.id) location.reload();
  } catch (e) {
    toast(e.message);
  }
}
watch(
  () => app.me?.id,
  () => route(),
);
let timer;
onMounted(async () => {
  window.addEventListener("hashchange", route);
  window.addEventListener("focus", check);
  timer = setInterval(check, 30000);
  try {
    await refresh();
    route();
  } catch (e) {
    if (e.message !== "请重新登录") toast(e.message);
  } finally {
    app.loading = false;
  }
});
onUnmounted(() => {
  clearInterval(timer);
  window.removeEventListener("hashchange", route);
  window.removeEventListener("focus", check);
});
async function logout() {
  try {
    await submit("logout");
  } catch (e) {
    toast(e.message);
  }
}
</script>
<template>
  <div v-if="app.loading" class="empty">正在读取账本…</div>
  <Login v-else-if="!app.me" />
  <div v-else class="shell">
    <aside>
      <div class="brand">
        <span
          ><svg viewBox="0 0 48 48" width="38">
            <path
              d="M24 38V12M24 31Q12 30 12 19Q24 19 24 31M24 24Q36 23 36 12Q24 12 24 24"
              stroke="white"
              fill="#f8d77b"
              stroke-width="2"
            /></svg
        ></span>
        <div>大麦<small>店铺工作台</small></div>
      </div>
      <nav>
        <button
          v-for="k in menu"
          :class="{ on: app.page === k }"
          @click="go(k)"
        >
          <svg
            width="20"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.7"
            stroke-linejoin="round"
          >
            <path
              :d="
                {
                  home: 'M3 11l9-8 9 8v10h-7v-6h-4v6H3z',
                  product: 'M3 3h9l10 10-9 9L3 12zM8 8h1',
                  cost: 'M3 4h18v16H3zM3 10h18M10 10v10M10 15h11',
                  cash: 'M3 6h18v14H3zM3 6l15-4v4M21 11h-6v4h6',
                  invoice: 'M5 2h14v20l-4-3-3 3-3-3-4 3zM8 8h8M8 12h7',
                  shop: 'M3 10v11h18V10M2 10l3-7h14l3 7zM9 21v-6h6v6',
                  users:
                    'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 1 0 0 8M18 5q6 3 0 6M18 15q4 1 4 6',
                }[k]
              "
            /></svg
          >{{ nav[k] }}
        </button>
      </nav>
      <div class="account">
        <button
          class="person"
          @click="show('profile', app.me)"
          title="编辑个人信息"
        >
          <span>{{ (app.me.fullName || app.me.name)[0] }}</span>
          <div>
            {{ app.me.fullName || app.me.name
            }}<small>{{
              app.me.position || (app.me.admin ? "超级管理员" : "普通用户")
            }}</small>
          </div>
        </button>
        <div class="row">
          <button @click="show('password')">修改密码</button
          ><button @click="logout">退出登录</button>
        </div>
      </div>
    </aside>
    <main class="workspace">
      <header class="top row">
        <span
          >{{
            app.views.find((v) => v.shop === app.scope)?.info.name ||
            "全部店铺"
          }}　/　{{ nav[app.page] }}</span
        >
        <div class="grow" />
        <button
          v-if="!['shop', 'users'].includes(app.page)"
          @click="exportRows(page.rows, nav[app.page])"
        >
          导出当前明细</button
        ><button
          v-if="
            ['home', 'product', 'cost'].includes(app.page) &&
            (can('product') || can('cost')) &&
            !page?.detail
          "
          class="primary"
          @click="show('import')"
        >
          导入文件
        </button>
      </header>
      <div class="content">
        <component ref="page" :is="pages[app.page] || Ledger" :key="app.page" />
      </div>
    </main>
    <Editor v-if="app.dialog" :key="app.dialog.type" />
  </div>
  <div class="toast" role="status" v-if="app.toast">{{ app.toast }}</div>
</template>
