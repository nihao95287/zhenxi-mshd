import { createApp } from "vue";
import App from "./App.vue";
import "./style.css";
const app = createApp(App);
app.config.errorHandler = (err) => {
  if (!err.reported) {
    console.error(err);
    alert("请求失败，请检查服务连接后重试");
  }
};
app.mount("#app");
