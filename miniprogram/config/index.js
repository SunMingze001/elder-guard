// 模拟器和真机的回环地址指向不同设备。只在开发版真机使用临时预览通道。

const device = wx.getDeviceInfo ? wx.getDeviceInfo() : wx.getSystemInfoSync ? wx.getSystemInfoSync() : {};
const version = wx.getAccountInfoSync ? wx.getAccountInfoSync().miniProgram.envVersion : "develop";
const desktop = !device.platform || device.platform === "devtools";
const mobile = !desktop && version === "develop";
let local = {};
// 预览文件只供开发版手机读取。生成过程中缺失时，登录页给出开启预览的指引。
if (mobile) {
  try { local = require("./local/preview.js"); } catch (e) { local = {}; }
}
let apiPort = 18080;
if (desktop) {
  try { apiPort = require("./local/port.js"); } catch (e) { /* 未生成本地配置时使用默认端口 */ }
}
const base = desktop ? "http://127.0.0.1:" + apiPort + "/api/v1" : mobile ? local.base : "";
module.exports = {
  base: base || "",
  previewKey: mobile ? local.key : "",
  mobile,
  mode: "mock"
};
