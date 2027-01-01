const { base, previewKey, mobile } = require("../config/index");
const { state, clear } = require("../store/session");
function id() {
  return Date.now() + "-" + Math.random().toString(36).slice(2);
}
function request(method, path, data = {}, key) {
  return new Promise((resolve, reject) => {
    if (!base || (mobile && !previewKey)) {
      return reject(Error(mobile ? "真机预览未开启，请在电脑启动 preview 后重新编译扫码。" : "当前版本未配置正式 HTTPS 服务地址。"));
    }
    const headers = key
      ? { "X-Device-Serial": key.serial, "X-Device-Key": key.deviceKey }
      : { Authorization: "Bearer " + state.token };
    if (mobile) headers["X-Guard-Preview"] = previewKey;
    const upload = method === "FILE";
    const config = {
      url: base + path,
      timeout: 15000,
      header: headers,
      success(res) {
        let body = res.data;
        if (upload) {
          try {
            body = JSON.parse(body);
          } catch (e) {
            return reject(Error("图片上传失败"));
          }
        }
        if (res.statusCode === 401 && !path.includes("/auth/login")) {
          clear();
          wx.reLaunch({ url: "/pages/auth/login" });
        }
        if (body && body.code === 0) resolve(body.data);
        else {
          const ex = Error(body.message || "服务暂不可用");
          ex.status = res.statusCode;
          reject(ex);
        }
      },
      fail(err) {
        const detail = (err && err.errMsg) || "";
        const prefix = path === "/alerts/sos" ? "尚未确认求助送达，请及时拨打急救电话。" : "";
        let hint = "请确认电脑上的服务已启动。";
        if (/domain list|domain.*valid|https|ssl|tls|certificate/i.test(detail)) {
          hint = "微信限制了请求域名或协议。开发版请开启调试后重试，正式版需配置合法 HTTPS 域名。";
        } else if (/permission|denied|not allowed|access prohibited/i.test(detail)) {
          hint = "请检查微信的本地网络访问权限。";
        } else if (mobile) {
          hint = "请确认手机与电脑连接同一 Wi-Fi，微信允许访问本地网络，电脑预览服务仍在运行。";
        }
        reject(Error(prefix + "无法连接服务。" + hint));
      },
    };
    if (upload) wx.uploadFile({ ...config, filePath: data, name: "file" });
    else wx.request({ ...config, method, data: method === "GET" ? data : { requestId: id(), ...data } });
  });
}
module.exports = { request, id };
