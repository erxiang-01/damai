import { createApp } from "vue";
import App from "./App.vue";
import "./static/css/skins.css";
// 统一入口挂载应用，登录状态和授权菜单由根组件初始化。
createApp(App).mount("#app");
