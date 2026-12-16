<script setup>
// 指标由调用页面按权限和筛选范围计算，这里只负责展示。
defineProps({ values: Object });
</script>
<template>
  <section class="metrics panel">
    <div v-for="(v, k) in values">
      <small>{{ k }}</small
      ><strong>{{ v }}</strong>
    </div>
  </section>
</template>
