<script setup>
// 空值表示当前用户有权查看的全部店铺，各页面共享同一筛选范围。
import { app } from "@/static/js/tool";
</script>
<template>
  <label class="row"
    >店铺<select aria-label="店铺筛选" v-model="app.scope">
      <option value="">全部店铺</option>
      <option v-for="v in app.views" :value="v.shop">{{ v.info.name }}</option>
    </select></label
  >
</template>
