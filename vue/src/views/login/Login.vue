<script setup>
import { ref, onMounted } from "vue";
import { request, refresh } from "@/static/js/tool";
const challenge = ref({}),
  name = ref(""),
  password = ref(""),
  captcha = ref(""),
  error = ref(""),
  busy = ref(false),
  fetching = ref(false),
  answer = ref();
// 单次只发一个换图请求，避免网络乱序造成提交的编号与图片不一致。
async function renew(reset = false) {
  if (fetching.value) return;
  if (reset) error.value = "";
  fetching.value = true;
  captcha.value = "";
  challenge.value = {};
  try {
    challenge.value = await request("captcha");
  } catch {
    error.value = "验证码加载失败，请点击重试";
  } finally {
    fetching.value = false;
    if (reset) answer.value?.focus();
  }
}
onMounted(renew);
// 每次登录尝试只提交当前图片编号和输入值。失败后换图并保留账号。
async function login() {
  if (busy.value || !challenge.value.challengeId) return;
  busy.value = true;
  error.value = "";
  try {
    await request("login", {
      name: name.value,
      password: password.value,
      captcha: captcha.value,
      challengeId: challenge.value.challengeId,
    });
    await refresh();
  } catch (e) {
    error.value = e.message;
    await renew();
    answer.value?.focus();
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <main class="login">
    <form @submit.prevent="login">
      <div class="brand"><span>麦</span>大麦</div>
      <h2>登录工作台</h2>
      <label
        >账号<input autocomplete="username" required v-model="name" /></label
      ><label
        >密码<input
          type="password"
          required
          autocomplete="current-password"
          v-model="password"
      /></label>
      <div style="display: grid; gap: 5px; min-width: 0">
        <label for="captcha">字母验证码</label>
        <div class="row">
          <input
            ref="answer"
            id="captcha"
            v-model="captcha"
            autocapitalize="characters"
            spellcheck="false"
            autocomplete="off"
            placeholder="不区分大小写"
            required
            maxlength="4"
            pattern="[A-Za-z]{4}"
          /><button
            type="button"
            class="captcha"
            aria-label="点击换一张验证码"
            title="点击换一张"
            @click="renew(true)"
            :disabled="busy || fetching"
          >
            <img
              v-if="challenge.image"
              :src="challenge.image"
              alt="四位字母验证码"
            /><span v-else>{{ fetching ? "加载中…" : "重新获取" }}</span>
          </button>
        </div>
        <small>2 分钟内有效，点击图片换一张</small>
      </div>
      <p role="alert" class="danger">{{ error }}</p>
      <button class="primary" :disabled="busy || !challenge.challengeId">
        {{ busy ? "登录中…" : "登录" }}
      </button>
    </form>
  </main>
</template>
