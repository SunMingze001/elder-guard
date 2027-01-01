const { state, save, clear } = require("../store/session");
const { request, id } = require("./http");
const network = require("../config/index");
const get = (p, q) => request("GET", p, q);
const post = (p, b) => request("POST", p, b);
const put = (p, b) => request("PUT", p, b);
const names = {
  USER: "老人及家属",
  ADMIN: "平台管理员",
  WORKER: "网格员",
  DRAFT: "草稿",
  PENDING: "待处理",
  PROCESSING: "处理中",
  RESOLVED: "已处置",
  CLOSED: "已关闭",
  FALSE_ALARM: "误报",
  APPROVED: "通过",
  REJECTED: "已退回",
  ACTIVE: "有效",
  INVITED: "邀请中",
  REVOKED: "已解除",
  EXPIRED: "过期",
  PLANNED: "待探访",
  DONE: "已完成",
  UNASSIGNED: "待改派",
  CANCELLED: "已取消",
  NOTIFIED: "待确认",
  TAKEN: "已服",
  SKIPPED: "跳过",
  MISSED: "未确认",
  BP: "血压",
  TEMP: "体温",
  GLUCOSE: "血糖",
  FAMILY: "家属",
  L1: "紧急",
  L2: "重要",
  L3: "关注",
  NORMAL: "正常处置",
  FALSE_REQUEST: "申请误报",
  CONFIRM: "确认解决",
  DISPUTE: "存在异议",
  CLOSE: "关闭归档",
  RETURN: "退回处理",
  FALL: "跌倒",
  ABNORMAL: "异常",
  M: "男",
  F: "女",
  UNKNOWN: "未填写",
  DAY: "按日",
  MONTH: "按月",
  CREATE: "发起",
  ACCEPT: "接单",
  PROGRESS: "进展",
  RESOLVE: "处置",
  REVIEW: "复核",
  FEEDBACK: "反馈",
  TRANSFER: "申请转派",
  DISPATCH: "派单",
  REJECT: "驳回",
  SUPPLEMENT: "补充",
  REVOKE: "回收",
  LEVEL: "升级",
};
// 图标仅辅助辨认，每个入口都保留文字标签。
const shortcuts = {
  "home/index": ["folder", "history", "check", "group"],
  "care/index": ["pills", "pulse", "check", "cal"],
  "mine/index": ["user", "lock", "text", "msg"],
  "worker/tasks": ["group", "bell"],
  "admin/home": ["group", "check", "folder", "cal", "device", "rules", "audit", "archive"],
};
const navIcons = {
  "home/index": "home", "care/index": "care", "mine/messages": "msg", "mine/index": "user",
  "admin/home": "home", "admin/alerts": "bell", "admin/stats": "stats",
  "worker/tasks": "check", "worker/visits": "cal",
};
const label = (x) => names[x] || x;
const choice = (keys) => keys.split(" ").map((value) => ({ label: label(value), value }));
const yes = [
  { value: 0, label: "否" },
  { value: 1, label: "是" },
];
const options = (list, key = "nickname") => list.map((x) => ({ label: x[key] + " · " + x.id, value: x.id }));
const date = (d = new Date()) => new Date(+d + 28800000).toISOString().slice(0, 10);
const time = (x) => (x ? new Date(Date.parse(x) + 28800000).toISOString().slice(0, 16).replace("T", " ") : "—");
const now = () => new Date().toISOString();
const go = (path) => wx[getCurrentPages().length >= 9 ? "redirectTo" : "navigateTo"]({ url: "/pages/" + path });
const root = (path) => wx.reLaunch({ url: "/pages/" + path });
const home = () => ({ USER: "home/index", WORKER: "worker/tasks", ADMIN: "admin/home" })[state.me.role];
const modal = (title, content, showCancel = true) =>
  new Promise((resolve) =>
    wx.showModal({
      title,
      content,
      showCancel,
      confirmColor: "#075E54",
      success: (r) => resolve(r.confirm),
      fail: () => resolve(false),
    }),
  );
function ok(title = "操作成功") {
  wx.showToast({ title, icon: "success" });
}
const clean = (data) =>
  Object.keys(data).reduce((a, k) => {
    if (data[k] !== "" && data[k] != null) a[k] = data[k];
    return a;
  }, {});
function plot(ctx, values, bar, dates) {
  ctx
    .createSelectorQuery()
    .select("#plot")
    .fields({ node: true, size: true })
    .exec((res) => {
      if (!res[0]) return;
      const { node, width: w, height: h } = res[0],
        c = node.getContext("2d"),
        ratio = (wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync()).pixelRatio || 1;
      node.width = w * ratio;
      node.height = h * ratio;
      c.scale(ratio, ratio);
      const all = values.reduce((a, b) => a.concat(b), []),
        high = Math.max(1, ...all),
        low = bar ? 0 : Math.min(...all) - 1;
      const y = (n) => h - 32 - ((n - low) / (high - low)) * (h - 50);
      c.font = "14px sans-serif";
      c.fillStyle = "#40556a";
      [low, (low + high) / 2, high].forEach((n) => {
        c.fillText(String(Math.round(n * 10) / 10), 0, y(n) + 5);
        c.strokeStyle = "#d8e3e4";
        c.beginPath();
        c.moveTo(42, y(n));
        c.lineTo(w, y(n));
        c.stroke();
      });
      values.forEach((series, k) => {
        const gap = (w - 50) / Math.max(1, series.length);
        c.strokeStyle = c.fillStyle = k ? "#af5218" : "#075e54";
        c.lineWidth = 3;
        series.forEach((n, i) => {
          let x = 42 + (i + 0.5) * gap;
          if (!k && dates && (i === 0 || i === series.length - 1 || (series.length > 3 && i === Math.floor(series.length / 2)))) {
            c.textAlign = "center";
            c.fillText(dates[i], Math.min(w - 25, x), h - 7);
            c.textAlign = "left";
          }
          if (bar) c.fillRect(x - gap * 0.33, y(n), gap * 0.66, h - 32 - y(n));
          else {
            c.beginPath();
            if (i) {
              c.moveTo(x - gap, y(series[i - 1]));
              c.lineTo(x, y(n));
              c.stroke();
            }
            c.beginPath();
            c.arc(x, y(n), 4, 0, Math.PI * 2);
            c.fill();
          }
        });
      });
    });
}
function page(path, title) {
  return {
    data: { path, title, unread: 0, loading: true, busy: false },
    onLoad(q) {
      this.q = q;
      this.num = 1;
      this.opts = {
        status: path === "admin/archive" ? "CLOSED" : path === "admin/reviews" ? "PENDING" : "",
        period: "DAY", metric: path === "admin/stats" ? "total" : "BP", days: 7,
        scope: "offers", queue: "unassigned", coverage: "", read: "", plans: false,
        report: false, create: false,
      };
    },
    onShow() {
      // 从相册或后台返回时保留正在填写的内容，提交仍由服务端校验版本。
      if (!this.editing || !this.submitFn || this.data.error) this.reload();
      clearInterval(this.timer);
      this.timer = setInterval(() => this.badge(), 15000);
    },
    onHide() {
      clearInterval(this.timer);
    },
    onUnload() {
      clearInterval(this.timer);
      // 处置图片不随业务数据进入本地缓存，退出详情即清理临时文件。
      for (const filePath of this.previews || []) {
        wx.getFileSystemManager().unlink({filePath,fail(){}});
      }
    },
    onPullDownRefresh() {
      this.reload().finally(() => wx.stopPullDownRefresh());
    },
    tab(e) {
      root(e.currentTarget.dataset.path);
    },
    prev() {
      this.num--;
      this.reload();
    },
    next() {
      this.num++;
      this.reload();
    },
    input(e) {
      this.editing = true;
      this.setData({ ["values." + e.currentTarget.dataset.key]: e.detail.value });
    },
    pick(e) {
      const k = e.currentTarget.dataset.key,
        o = this.data.fields.find((f) => f.key === k).options[e.detail.value];
      this.editing = true;
      if (k === "metric" && this.data.values.metric !== o.value)
        this.setData({ "values.valueMain": "", "values.valueAux": "" });
      const fields = this.data.fields.map(f => f.key === k ? { ...f, selected: Number(e.detail.value) } : f);
      this.setData({ fields, ["values." + k]: o.value, ["labels." + k]: o.label });
    },
    async act(e) {
      return this.run(this.jobs[e.currentTarget.dataset.id]);
    },
    async run(fn) {
      if (this.data.busy || !fn) return;
      this.setData({ busy: true });
      try {
        await fn();
      } catch (e) {
        await modal(path === "auth/login" ? "登录未完成" : "操作未完成", e.message || "请检查网络并重试", false);
      } finally {
        this.setData({ busy: false });
      }
    },
    async submit() {
      return this.run(async () => {
        const values = clean(this.data.values);
        for (const f of this.data.fields) {
          if (["history","allergy","endDay","location","keyword","action","comment"].includes(f.key) ||
              (f.key === "note" && path === "care/checkin") || /^[cmr][1-9]/.test(f.key) ||
              (f.key === "valueAux" && values.metric !== "BP") ||
              (f.key === "workerId" && values.op === "cancel")) continue;
          if (!String(values[f.key] ?? "").trim()) throw Error("请填写或选择" + f.label);
        }
        if (values.mobile && !/^1[3-9]\d{9}$/.test(values.mobile)) throw Error("请输入正确的 11 位手机号");
        if (values.decision === "DISPUTE" && !(values.comment || "").trim()) throw Error("请填写异议原因");
        if (this.confirmText && !(await modal("请确认", this.confirmText))) return;
        await this.submitFn(values);
        this.editing = false;
      });
    },
    async badge() {
      if (!state.me || state.me.mustChange || getApp().hidden) return;
      try {
        const r = await get("/messages/unread-count");
        this.setData({ unread: r.count });
      } catch (e) {}
    },
    phone() {
      modal("拨打急救电话", "确认拨打 120？").then(yes => {
        if (yes) wx.makePhoneCall({ phoneNumber: "120", fail() {} });
      });
    },
    help() {
      return this.run(async () => {
        const key = "pending-" + state.me.id;
        let data = wx.getStorageSync(key),
          a;
        if (!data && !state.elder && this.needChoice) {
          if (!(await modal("尚未选择档案", "继续将为您本人求助。代家人求助请取消，再点「切换档案」。"))) return;
        }
        if (data) {
          try {
            a = await get("/alerts/by-request/" + data.requestId);
          } catch (e) {
            if (e.status !== 404) throw e;
          }
        } else {
          data = { requestId: id() };
          if (state.elder && state.elder.activeRevisionId) data.elderId = state.elder.id;
          wx.setStorageSync(key, data);
        }
        this.setData({ pending: true, notice: "正在核对求助状态，紧急情况请拨打 120" });
        try {
          if (!a) a = await post("/alerts/sos", data);
        } catch (e) {
          if (e.status && e.status < 500) {
            wx.removeStorageSync(key);
            this.setData({ pending: false, notice: "本次求助未提交，请重新选择档案或拨打电话" });
          }
          throw e;
        }
        wx.removeStorageSync(key);
        this.setData({ pending: false, notice: "平台已收到 " + a.number });
        go("alert/detail?id=" + a.id);
      });
    },
    async reload() {
      this.editing = false;
      this.jobs = [];
      this.submitFn = null;
      this.confirmText = "";
      this.setData({ loading: true, error: "" });
      try {
        if (state.token && (!state.me || path === "auth/login")) save(await get("/auth/session"));
        if (!state.me && !path.startsWith("auth/")) return root("auth/login");
        if (state.me && path.startsWith("admin/") && state.me.role !== "ADMIN") return root(home());
        if (state.me && path.startsWith("worker/") && state.me.role !== "WORKER") return root(home());
        if (state.me && state.me.mustChange && path !== "mine/password") return root("mine/password");
        if (state.me && path.startsWith("auth/")) return root(home());
        if (state.me) this.badge();
        await this.render();
      } catch (e) {
        this.setData({ error: e.message, loading: false, phone: true });
      }
    },
    async render() {
      const me = state.me || {},
        admin = me.role === "ADMIN",
        user = me.role === "USER",
        worker = me.role === "WORKER",
        uid = me.id;
      const o = this.opts,
        q = this.q,
        x = q.id,
        back = () => wx.navigateBack(),
        eid = x || (state.elder && state.elder.id);
      const view = {
        intro: "",
        heading: title,
        roleName: label(me.role) || "",
        cards: [],
        buttons: [],
        tiles: [],
        fields: [],
        tabs: [],
        empty: "",
        loading: false,
        notice: "",
        phone: false,
        sos: false,
        large: !!Number(me.largeText),
        pageNum: this.num,
        pages: 0,
        chart: "",
      };
      const tabs = admin
        ? ["admin/home 工作台", "admin/alerts 告警", "admin/stats 统计", "mine/index 我的"]
        : worker
          ? ["worker/tasks 待办", "worker/visits 巡访", "mine/messages 消息", "mine/index 我的"]
          : ["home/index 首页", "care/index 关怀", "mine/messages 消息", "mine/index 我的"];
      if (uid && !me.mustChange)
        view.tabs = tabs.map((t) => ({
          path: t.split(" ")[0],
          label: t.split(" ")[1],
          msg: t.includes("消息"),
          icon: navIcons[t.split(" ")[0]],
        }));
      const action = (label, fn, style = "sub") => ({
        id: this.jobs.push(typeof fn === "string" ? () => go(fn) : fn) - 1,
        label,
        style: fn.selected ? "chosen" : style || "primary",
      });
      const button = (...args) => view.buttons.push(action(...args));
      const tile = (icon, label, fn) => view.tiles.push({
        ...action(label, fn), icon: shortcuts[path][Number(icon) - 1],
      });
      const card = (title, lines = [], actions = [], danger = false, url = "") =>
        view.cards.push({
          key: view.cards.length,
          title,
          lines: lines.filter(Boolean),
          actions: actions.filter(Boolean),
          danger,
          url,
        });
      const form = (title, fields, submit, fn, warning = "") => {
        view.formTitle = title;
        view.submitText = submit;
        view.values = {};
        view.labels = {};
        view.fields = fields.map(([key, label, type = "text", value = ""]) => {
          const opts = Array.isArray(type) ? type : null;
          view.values[key] = opts && value === "" && opts.length ? opts[0].value : value;
          if (opts) view.labels[key] = (opts.find((i) => i.value == view.values[key]) || {}).label || "";
          return { key, label, type: opts ? "picker" : type, options: opts, selected: opts ? Math.max(0,opts.findIndex(i=>i.value==view.values[key])) : 0 };
        });
        this.submitFn = fn;
        this.confirmText = warning;
      };
      const refresh = async (promise) => {
        await promise;
        ok();
        await this.reload();
      };
      const ask = (message, fn) => async () => {
        if (await modal("请确认", message)) await refresh(fn());
      };
      const filter = (k, v) => {
        const apply = async () => {
          o[k] = v;
          this.num = 1;
          await this.reload();
          if (k === "task" && wx.pageScrollTo) wx.pageScrollTo({ scrollTop: 0, duration: 200 });
        };
        apply.selected = o[k] === v && !["sim","task"].includes(k);
        return apply;
      };
      const list = async (url, args = {}) => {
        const data = await get(url, clean({ ...args, page: this.num }));
        view.pages = Math.ceil(data.total / data.size);
        if (this.num > 1 && !data.items.length) {
          view.pageNum = this.num = Math.max(1, view.pages);
          return list(url, args);
        }
        if (!data.items.length) view.empty = "暂无记录，可下拉刷新";
        return data.items;
      };
      const all = async (url, query = {}) => {
        let rows = [],
          p = 1,
          total;
        do {
          const data = await get(url, { ...query, page: p++, size: 100 });
          rows = rows.concat(data.items);
          total = data.total;
        } while (rows.length < total && p < 102);
        return rows;
      };
      const select = (e) => {
        state.elder = e;
        root(worker ? "worker/tasks" : "home/index");
      };
      const alertCard = (a) =>
        card(
          label(a.level) + " · " + label(a.status),
          [a.summary, time(a.createdAt) + (a.late ? " · 已超时" : ""), a.number],
          [action("查看进度", "alert/detail?id=" + a.id)],
          ["PENDING", "PROCESSING"].includes(a.status) && (!!a.late || a.level === "L1"),
        );
      const alertList = async (args) => {
        for (const a of await list("/alerts", args)) alertCard(a);
      };
      const credentials = [
        ["identifier", "账号或手机号"],
        ["password", "密码", "password"],
      ];
      let chartData, chartDates,
        bar = false;
      switch (path) {
        case "auth/login":
          view.heading = "欢迎使用安家守护";
          view.intro = "登录后查看关怀与求助进度";
          if (network.mobile) {
            view.notice = network.base
              ? "真机预览 · 请在可信 Wi-Fi 下使用演示账号。"
              : "请先在电脑开启手机预览，再重新编译并扫码。";
            button("检查连接", async () => {
              await request("GET", "/preview/check");
              ok("连接正常");
            });
          }
          view.phone = true;
          button("注册个人账号", "auth/register");
          form("账号登录", credentials, "登录", async (v) => {
            v.identifier = (v.identifier || "").trim();
            if (!v.identifier || !v.password) throw Error("请输入账号和密码");
            // 密码可能合法地包含空格，只有用户明确同意才清理复制带入的边界字符。
            const cleaned = v.password.replace(/^[\s\u200B\u2060]+|[\s\u200B\u2060]+$/g, "");
            if (cleaned !== v.password) {
              if (!cleaned) throw Error("请输入密码");
              const choice = await new Promise(resolve => wx.showActionSheet({
                alertText: "密码首尾含空白或不可见字符",
                itemList: ["移除首尾空白后登录", "按原密码登录"],
                success: res => resolve(res.tapIndex),
                fail: () => resolve(-1)
              }));
              if (choice === -1) return;
              if (choice === 0) {
                v.password = cleaned;
                this.setData({ "values.password": cleaned });
              }
            }
            save(await post("/auth/login", v));
            root(state.me.mustChange ? "mine/password" : home());
          });
          break;
        case "auth/register":
          view.intro = "注册个人账号后可为自己建档，也可接受家属邀请。手机号码仅校验格式。";
          form(
            "个人资料",
            [
              ["account", "账号 · 字母开头 6 至 32 位"],
              ["nickname", "昵称"],
              ["mobile", "手机号"],
              ["password", "密码 · 至少 10 位字母和数字", "password"],
              ["again", "再次输入密码", "password"],
            ],
            "注册",
            async (v) => {
              if (v.password !== v.again) throw Error("两次密码不一致");
              delete v.again;
              await post("/auth/register", v);
              ok("注册成功");
              back();
            },
          );
          break;
        case "home/index": {
          view.sos = true;
          view.section = "求助动态";
          view.phone = true;
          view.pending = !!wx.getStorageSync("pending-" + uid);
          view.heading = me.nickname + "，您好";
          this.setData({ phone: true, pending: view.pending });
          const rows = await all("/elders");
          state.elder =
            rows.find((e) => state.elder && e.id === state.elder.id) ||
            rows.find((e) => e.ownerId === uid) || (rows.length === 1 ? rows[0] : null);
          this.needChoice = !state.elder && rows.length > 1;
          view.intro = state.elder && state.elder.activeRevisionId ? "当前照护 · " + state.elder.fullName :
            this.needChoice ? "代家人求助请先切换档案" : "本人求助 · 暂无生效档案";
          view.targetName = state.elder && state.elder.activeRevisionId && state.elder.ownerId !== uid
            ? state.elder.fullName : "本人";
          tile("01", "切换档案", "elder/list");
          tile("02", "求助记录", "alert/list");
          tile("03", "今日平安", "care/checkin");
          tile("04", "监护关系", "elder/links");
          if (!rows.some((e) => e.ownerId === uid)) button("为自己建档", "elder/edit");
          const recent = await get("/alerts", clean({ elderId: state.elder && state.elder.activeRevisionId ? state.elder.id : "", size: 3 }));
          recent.items.forEach(alertCard);
          if (!recent.items.length) view.empty = "暂无求助记录";
          break;
        }
        case "mine/index":
          view.heading = me.nickname;
          view.intro = "账号 " + me.account;
          tile("01", "个人资料", "mine/profile");
          tile("02", "修改密码", "mine/password");
          tile("03", "大字模式", "mine/settings");
          tile("04", "消息中心", "mine/messages");
          if (user) button("档案与家属", "elder/list");
          button(
            "退出登录",
            async () => {
              if (await modal("退出登录", "是否结束本次会话？")) {
                await post("/auth/logout");
                clear();
                root("auth/login");
              }
            },
            "warn",
          );
          break;
        case "mine/profile": {
          const m = await get("/me");
          form(
            "修改资料",
            [
              ["nickname", "昵称", "text", m.nickname],
              ["mobile", "手机号（仅格式校验）", "text", m.mobile],
              ["currentPassword", "当前密码", "password"],
            ],
            "保存",
            async (v) => {
              save(await put("/me", { ...v, version: m.version }));
              ok();
              back();
            },
            "确认更新联系方式？",
          );
          break;
        }
        case "mine/password":
          if (me.mustChange) {
            view.notice = "请在原密码栏输入刚领取的临时密码。设置个人密码后，请重新登录。";
            button("退出登录", async () => {
              await post("/auth/logout");
              clear();
              root("auth/login");
            });
          }
          form(
            "更新密码",
            [
              ["oldPassword", "原密码", "password"],
              ["newPassword", "新密码 · 10 至 64 位", "password"],
              ["again", "再输入一次", "password"],
            ],
            "修改并退出",
            async (v) => {
              if (v.newPassword !== v.again) throw Error("两次密码不一致");
              await put("/me/password", v);
              clear();
              root("auth/login");
            },
            "所有设备将重新登录",
          );
          break;
        case "mine/settings":
          form("阅读偏好", [["largeText", "使用大号字体", yes, Number(me.largeText)]], "应用", async (v) => {
            save(await put("/me/preferences", v));
            await this.reload();
            ok();
          });
          break;
        case "mine/messages":
          button("全部", filter("read", ""));
          button("未读", filter("read", "false"));
          const messages = await list("/messages", { read: o.read });
          const unread = messages.filter(m => !m.readAt);
          if (unread.length) button("本页已读", ask("将本页 " + unread.length + " 条消息标为已读？", async () => {
            for (const m of unread) await put("/messages/" + m.id + "/read");
            this.num = 1;
          }));
          for (const m of messages) {
            const dest = {
              ALERT: "alert/detail?id=" + m.bizId,
              DOSE: "care/medicine?task=" + m.bizId,
              ELDER: "elder/detail?id=" + m.bizId,
              REVISION: "admin/reviews",
              LINK: worker ? "worker/elders" : "elder/links",
              VISIT: admin ? "admin/visits" : worker ? "worker/visits" : "care/visits",
            }[m.bizType];
            card(
              (m.readAt ? "" : "未读 · ") + m.title,
              [time(m.createdAt) + (m.bizType === "ALERT" ? " · 告警 #" + m.bizId : ""),
                m.body === "请进入详情查看进展" ? "" : m.body],
              [
                action("查看", async () => {
                  await put("/messages/" + m.id + "/read");
                  if (dest) go(dest);
                  else await this.reload();
                }),
              ],
            );
          }
          break;
        case "care/index":
          view.intro = state.elder ? "当前照护 · " + state.elder.fullName : "请先选择老人档案";
          tile("01", "用药提醒", "care/medicine");
          tile("02", "记录健康", "care/health");
          tile("03", "报平安", "care/checkin");
          tile("04", "探访记录", "care/visits");
          button("选择档案", "elder/list");
          break;
        case "worker/tasks":
          tile("01", "服务名单", "worker/elders");
          tile("02", "待办告警", "alert/list");
          button("待接单", filter("scope", "offers"));
          button("我处理的", filter("scope", "mine"));
          await alertList({ scope: o.scope || "offers" });
          if (view.empty) view.empty = o.scope === "mine" ? "还没有经办记录" : "暂无待接告警，可下拉刷新";
          break;
        case "admin/home":
          view.heading = "社区工作台";
          view.intro = "处置跟进 · 账号与服务管理";
          [
            "账号管理 users",
            "档案审核 reviews",
            "网格分配 coverage",
            "异常巡访 visits",
            "设备管理 devices",
            "监护规则 settings",
            "操作日志 audit",
            "归档记录 archive",
          ].forEach((s, i) => tile("0" + (i + 1), s.split(" ")[0], "admin/" + s.split(" ")[1]));
          button("消息中心", "mine/messages");
          button("无人接单", filter("queue", "unassigned"));
          button("超时队列", filter("queue", "overdue"));
          await alertList(o.queue === "overdue" ? { overdue: true } : { unassigned: true });
          break;
        case "elder/list":
        case "worker/elders":
        case "admin/coverage": {
          const elders = await list("/elders", { coverage: o.coverage });
          if (user) {
            if (!(view.pages > 1 ? await all("/elders") : elders).some(e => e.ownerId === uid))
              button("为自己建档", "elder/edit");
            button("关联家属", "elder/links");
          }
          if (admin) {
            button("全部", filter("coverage", ""));
            button("未覆盖", filter("coverage", 0));
          }
          for (const e of elders) {
            card(
              e.fullName,
              [label(e.status) + " · 网格员 " + e.workers + " 人"],
              admin
                ? [action("分配与管理", "elder/links?id=" + e.id)]
                : [
                    action("查看档案", "elder/detail?id=" + e.id),
                    user && e.activeRevisionId && action("选用", () => select(e)),
                    worker && action("安排探访", "worker/visits?id=" + e.id),
                  ],
            );
          }
          break;
        }
        case "elder/detail":
        case "admin/reviews": {
          if (admin && !x) {
            button("待审", filter("status", "PENDING"));
            button("全部", filter("status", ""));
            for (const r of await list("/admin/revisions", {
              status: o.status === undefined ? "PENDING" : o.status,
            }))
              card(
                r.fullName,
                [label(r.status) + " · 第 " + r.revisionNo + " 版"],
                [action("查看", "admin/reviews?id=" + r.id)],
              );
            break;
          }
          const e = await get(admin ? "/admin/revisions/" + x : "/elders/" + x);
          view.heading = e.fullName;
          view.intro = label(e.status);
          card("基本信息", [
            label(e.sex) + " · " + e.birthDate,
            e.address,
            "健康状况 · " + e.healthStatus,
            e.history && "病史 · " + e.history,
            e.allergy && "过敏 · " + e.allergy,
            e.reason && "审核意见 · " + e.reason,
          ]);
          e.contacts.forEach((c) =>
            card(
              c.relation + " · " + c.name,
              [c.mobile],
              [action("拨打电话", () => wx.makePhoneCall({ phoneNumber: c.mobile }))],
            ),
          );
          if (admin && e.status === "PENDING")
            form(
              "审核档案",
              [
                ["decision", "审核结论", choice("APPROVED REJECTED")],
                ["reason", "审核说明"],
              ],
              "提交审核",
              async (v) => {
                await post("/admin/revisions/" + x + "/review", { ...v, version: e.version });
                ok();
                back();
              },
              "确认审核结果？",
            );
          const effective = !admin && (e.status === "APPROVED" ||
            (await all("/elders")).some(row => row.id === x && row.activeRevisionId));
          if (e.ownerId === uid) {
            if (e.status !== "PENDING") button("编辑档案", "elder/edit?id=" + x);
            if (e.status === "DRAFT")
              button(
                "提交审核",
                ask("确认档案和联系人信息？", () => post("/elders/" + x + "/submit", { version: e.version })),
              );
            if (effective) button("家属关系", "elder/links?id=" + x);
            else view.notice = "首次审核通过后，即可邀请家属、记录健康和设置用药。";
          }
          if (effective) {
            button("健康记录", "care/health?id=" + x);
            button("用药计划", "care/medicine?id=" + x);
          }
          break;
        }
        case "elder/edit": {
          const e = x ? await get("/elders/" + x) : {};
          const fields = [
            ["fullName", "姓名"],
            ["sex", "性别", choice("UNKNOWN F M")],
            ["birthDate", "出生日期", "date"],
            ["address", "居住地址"],
            ["healthStatus", "健康状况"],
            ["history", "病史（选填）", "textarea"],
            ["allergy", "过敏史（选填）"],
          ].map((f) => [...f.slice(0, 2), f[2], e[f[0]] || ""]);
          const contacts = e.contacts || [];
          const count = Math.max(2, contacts.length + 1);
          for (let i = 0; i < count; i++) {
            const c = contacts[i] || {},
              prefix = i ? "备用联系人 " + i + "（可选）" : "首选联系人";
            fields.push(
              ["c" + i, prefix, "text", c.name],
              ["m" + i, "手机", "text", c.mobile],
              ["r" + i, "关系", "text", c.relation],
            );
          }
          form("本人档案", fields, "保存草稿", async (v) => {
            v.contacts = [];
            for (let i = 0; i < count; i++) {
              if (!i || v["c" + i] || v["m" + i] || v["r" + i]) {
                if (![v["c" + i], v["m" + i], v["r" + i]].every(x => x && x.trim()))
                  throw Error("请补齐联系人姓名、手机和关系");
                v.contacts.push({
                  name: v["c" + i],
                  mobile: v["m" + i],
                  relation: v["r" + i],
                  isPrimary: i ? 0 : 1,
                });
              }
              delete v["c" + i];
              delete v["m" + i];
              delete v["r" + i];
            }
            const r = x
              ? await put("/elders/" + x + "/draft", { ...v, version: e.version })
              : await post("/elders", v);
            wx.redirectTo({ url: "/pages/elder/detail?id=" + r.id });
          });
          break;
        }
        case "elder/links": {
          const current = x || (state.elder && state.elder.activeRevisionId && state.elder.ownerId === uid ? state.elder.id : null);
          if (admin && x) {
            const workers = (await all("/admin/users", { role: "WORKER" })).filter((w) => w.enabled);
            form(
              "分配网格员",
              [["workerId", "选择网格员", options(workers)]],
              "分配",
              (v) => refresh(post("/elders/" + x + "/workers", v)),
              "确认分配此档案？",
            );
          } else if (current)
            form(
              "邀请家属",
              [["account", "对方注册账号"]],
              "发送邀请",
              (v) => refresh(post("/elders/" + current + "/invitations", v)),
              "接受后对方可查看您的健康档案",
            );
          for (const l of await list("/links", { elderId: x })) {
            const url = "/links/" + l.id,
              body = { version: l.version },
              actions = [];
            if (l.userId === uid && l.status === "INVITED") {
              ["ACTIVE", "REJECTED"].forEach((decision) =>
                actions.push(
                  action(
                    decision === "ACTIVE" ? "接受" : "拒绝",
                    ask("确认处理邀请？", () => post(url + "/decision", { ...body, decision })),
                  ),
                ),
              );
            } else if (
              (admin ? l.kind === "WORKER" : l.kind === "FAMILY") &&
              ["ACTIVE", "INVITED"].includes(l.status)
            )
              actions.push(
                action(
                  "解除",
                  ask("关联权限将立即失效", () => request("DELETE", url, body)),
                  "warn",
                ),
              );
            card(l.ownerName + " · " + l.nickname, [label(l.kind) + " / " + label(l.status)], actions);
          }
          break;
        }
        case "alert/list":
        case "admin/alerts":
        case "admin/archive": {
          const archived = path === "admin/archive";
          const statuses = archived
            ? ["CLOSED", "FALSE_ALARM"]
            : ["", "PENDING", "PROCESSING", "RESOLVED", "CLOSED", "FALSE_ALARM"];
          statuses.forEach((s) => button(label(s) || "全部", filter("status", s)));
          if (admin && !archived) button("归档记录", "admin/archive");
          await alertList({ status: o.status || statuses[0], from: q.from, to: q.to, includeSimulated: q.sim });
          break;
        }
        case "alert/detail":
        case "alert/handle":
        case "admin/dispatch": {
          const url = "/alerts/" + x,
            a = await get(url),
            owner = a.ownerId === uid,
            base = { version: a.version };
          const send = (verb, body) => post(url + "/" + verb, { ...base, ...body });
          view.heading = label(a.status) + " · " + label(a.level);
          view.intro = "#" + a.id + " · " + a.number;
          const pending = a.status === "PENDING",
            doing = a.status === "PROCESSING";
          if (path === "admin/dispatch") {
            const rows = await get(url + "/candidates");
            form(
              "转派给有效人员",
              [
                ["candidateId", "选择接收人", options(rows)],
                ["reason", "转派原因"],
              ],
              "确认转派",
              async (v) => {
                await send("dispatch", v);
                ok();
                back();
              },
              "原派单将失效，处置时限保持不变",
            );
            break;
          }
          if (path === "alert/handle") {
            if (this.pics) view.notice = "已选 " + this.pics.length + " 张图片";
            view.photoAction = action("选择照片", () =>
              wx.chooseMedia({
                count: 3,
                mediaType: ["image"],
                success: (r) => {
                  this.editing = true;
                  if (r.tempFiles.some(f => f.size > 5 * 1024 * 1024)) {
                    modal("图片过大", "请重新选择，每张不超过 5 MiB。", false);
                    return;
                  }
                  this.pics = r.tempFiles;
                  this.setData({ notice: "已选 " + r.tempFiles.length + " 张图片" });
                },
              }),
            );
            form(
              "处置记录",
              [
                [
                  "type",
                  "操作",
                  [
                    { value: "progress", label: "记录进展" },
                    { value: "transfer-requests", label: "申请转派" },
                    { value: "resolve", label: "提交处置结果" },
                  ],
                ],
                ["outcome", "结案类型", choice("NORMAL FALSE_REQUEST")],
                ["note", "备注、转派理由或处置结果", "textarea"],
              ],
              "提交",
              async (v) => {
                const fileIds = [];
                if (v.type === "resolve")
                  for (const f of this.pics || [])
                    fileIds.push((await request("FILE", url + "/files", f.tempFilePath)).fileId);
                await send(v.type, {
                  resultText: v.note,
                  note: v.note,
                  reason: v.note,
                  outcome: v.outcome,
                  fileIds,
                });
                ok();
                back();
              },
              "确认提交处置记录？",
            );
            break;
          }
          card(
            a.summary,
            [
              time(a.createdAt),
              a.location,
              a.ownerId ? "经办人编号 " + a.ownerId : "平台已收到，等待接单",
              a.late ? "已逾期" : "",
              "处置期限 " + time(a.resolveDueAt),
              a.resultText,
            ],
            [],
            !!a.late,
          );
          if (a.contact)
            card(
              a.contact.name,
              [a.contact.address, a.contact.mobile],
              [action("联系", () => wx.makePhoneCall({ phoneNumber: a.contact.mobile }))],
            );
          if (pending && a.canAccept)
            button(
              "立即接单",
              ask("确认接手此告警？", () => send("accept", { roundNo: a.roundNo })),
              "",
            );
          if (doing && owner) button("填写处置记录", "alert/handle?id=" + x, "");
          if (admin && (pending || doing)) {
            button("派单或转派", "admin/dispatch?id=" + x);
            if (a.transferActionId)
              button(
                "驳回转派",
                ask("维持现有负责人？", () =>
                  send("reject-transfer", { reason: "维持原派单", transferActionId: a.transferActionId }),
                ),
              );
            if (a.level !== "L1")
              form(
                "提高优先级",
                [
                  ["level", "新等级", choice(a.level === "L3" ? "L1 L2" : "L1")],
                  ["reason", "原因"],
                ],
                "升级",
                (v) => refresh(put(url + "/level", { ...base, ...v })),
                "确认缩短响应时限？",
              );
          }
          if (user && (pending || doing))
            form("补充说明", [["note", "地点或误触原因"]], "提交说明", (v) => refresh(send("supplements", v)));
          // 只统计当前处置轮次，异议重开后不得沿用上一轮的确认。
          const round = a.feedback.filter(f => f.resolutionActionId === a.resolutionActionId);
          const sent = round.some(f => f.userId === uid);
          const ready = round.some(f => f.decision === "CONFIRM") || Date.now() - Date.parse(a.resolvedAt) >= 86400000;
          if (a.status === "RESOLVED" && owner) view.notice = "等待其他人员反馈与独立复核。";
          if (a.status === "RESOLVED" && sent) view.notice = "已收到您的反馈，等待管理员复核。";
          if (a.status === "RESOLVED" && !owner && !sent && (user || admin)) {
            if (admin && !ready) view.notice = "收到用户确认或处置满 24 小时后才能归档。现在仅可退回处理。";
            form(
              admin ? "独立复核" : "反馈处理结果",
              admin
                ? [
                    [
                      "decision",
                      "复核决定",
                      choice(!ready ? "RETURN" : a.outcome === "FALSE_REQUEST" ? "FALSE_ALARM RETURN" : "CLOSE RETURN"),
                    ],
                    ["reason", "复核意见"],
                  ]
                : [
                    ["decision", "是否解决", choice("CONFIRM DISPUTE")],
                    ["rating", "评分", choice("5 4 3 2 1")],
                    ["comment", "评价或异议原因"],
                  ],
              "确认提交",
              (v) =>
                refresh(
                  send(admin ? "review" : "feedback", { ...v, resolutionActionId: a.resolutionActionId }),
                ),
              "确认提交本次决定？",
            );
          }
          a.feedback.forEach((f) =>
            card("反馈 · " + label(f.decision), [f.comment, f.rating && f.rating + " 分"]),
          );
          a.actions
            .reverse()
            .forEach((r) => card(label(r.action) + " · " + label(r.afterStatus), [time(r.createdAt), r.note]));
          if (!worker || owner)
            for (const f of a.files) {
              card("处置图片", [], [action("查看照片",async()=>{
                const img = await get("/files/" + f.id + "/content");
                const filePath=wx.env.USER_DATA_PATH+"/guard-"+id()+".jpg";
                wx.getFileSystemManager().writeFileSync(filePath,img.base64,"base64");
                this.previews=(this.previews||[]).concat(filePath);
                wx.previewImage({urls:[filePath]});
              })]);
            }
          button("刷新进度", () => this.reload());
          break;
        }
        case "care/checkin":
        case "care/medicine":
        case "care/plan":
        case "care/health":
        case "care/trend": {
          let e = eid;
          let linkedDose;
          if (q.task) {
            e = null;
            for (const elder of await all("/elders")) {
              if (!elder.activeRevisionId) continue;
              linkedDose = (await all("/elders/" + elder.id + "/doses")).find(t => t.id === q.task);
              if (linkedDose) {
                e = elder.id;
                break;
              }
            }
          }
          if (!e || (!q.task && !(await all("/elders")).some(row => row.id === e && row.activeRevisionId))) {
            view.empty = q.task ? "已无此提醒的访问权限" : "请先选择已审核的档案";
            button("选择档案", "elder/list");
            break;
          }
          const url = "/elders/" + e,
            person = await get(url);
          view.intro = person.fullName;
          if (path === "care/checkin") {
            const checked = (await get(url + "/checkins", { day: date() })).items.length > 0;
            view.notice = checked ? "今天已报平安" : person.ownerId === uid ? "" : "今天尚未打卡，只有老人本人可以报平安。";
            if (!checked && person.ownerId === uid)
              form(
                "每日一次",
                [
                  ["location", "地点（选填）"],
                  ["note", "近况（选填）"],
                ],
                "我今天平安",
                (v) => refresh(post(url + "/checkins", v)),
              );
            for (const r of await list(url + "/checkins")) card(r.dayLocal, [r.location, r.note || "已报平安"]);
          } else if (path === "care/medicine") {
            if (user) {
              button("新建计划", "care/plan?id=" + e);
              button("查看计划", filter("plans", true));
              button("确认记录", q.task ? "care/medicine?id=" + e : filter("plans", false));
            }
            if (o.plans || worker)
              for (const r of await list(url + "/plans"))
                card(
                  r.drugName,
                  [r.doseText, r.localTime, r.startDay + " 起", r.enabled ? "已启用" : "已停用"],
                  [
                    user &&
                      r.enabled &&
                      action(
                        "停用",
                        ask("将取消未来任务", () => put("/plans/" + r.id + "/disable", { version: r.version })),
                      ),
                  ],
                );
            else
              for (const t of linkedDose ? [linkedDose] : await list(url + "/doses"))
                card(
                  (t.status === "PENDING" ? "未到时间" : label(t.status)) + " · " + t.drugName,
                  [time(t.dueAt), t.doseText, t.confirmedBy && "确认人编号 " + t.confirmedBy],
                  t.status === "NOTIFIED"
                    ? ["TAKEN", "SKIPPED"].map((status) =>
                        action(
                          label(status),
                          ask("请按实际服药情况确认", () =>
                            post("/doses/" + t.id + "/confirm", { version: t.version, status }),
                          ),
                        ),
                      )
                    : [],
                  t.status === "MISSED",
                );
          } else if (path === "care/plan") {
            form(
              "每日一个时点",
              [
                ["drugName", "药品名称"],
                ["doseText", "医嘱说明"],
                ["localTime", "提醒时间", "time", "08:00"],
                ["startDay", "开始日期", "date", date()],
                ["endDay", "结束日期（可选）", "date"],
              ],
              "保存计划",
              async (v) => {
                if (v.endDay && v.endDay < v.startDay) throw Error("结束日期不能早于开始日期");
                await post(url + "/plans", v);
                const stack = getCurrentPages(), prev = stack[stack.length - 2];
                if (prev && prev.data.path === "care/medicine") {
                  prev.opts.plans = true;
                  prev.num = 1;
                }
                ok();
                back();
              },
            );
          } else {
            view.notice = "异常区间仅为演示配置，不用于诊断。";
            if (path === "care/health") {
              button("查看趋势", "care/trend?id=" + e);
              form(
                "录入本次测量",
                [
                  ["metric", "项目", choice("BP GLUCOSE TEMP")],
                  ["valueMain", "收缩压 mmHg / 血糖 mmol/L / 体温 ℃", "digit"],
                  ["valueAux", "舒张压 mmHg", "digit"],
                ],
                "保存读数",
                (v) => refresh(post(url + "/health", { ...v, measuredAt: now() })),
              );
              for (const r of await list(url + "/health"))
                card(
                  label(r.metric) +
                    " " +
                    r.valueMain +
                    (r.valueAux ? "/" + r.valueAux : "") +
                    " " +
                    { TEMP: "℃", GLUCOSE: "mmol/L", BP: "mmHg" }[r.metric],
                  [time(r.measuredAt), r.abnormal ? "超出演示范围" : "范围内"],
                  [],
                  !!r.abnormal,
                );
            } else {
              ["BP", "TEMP", "GLUCOSE"].forEach((k) => button(label(k), filter("metric", k)));
              [7, 30].forEach((k) => button(k + " 天", filter("days", k)));
              const metric = o.metric || "BP",
                days = o.days || 7,
                r = await get(url + "/trend", { metric, days });
              if (r.points.length) {
                view.chart =
                  label(metric) +
                  " · " +
                  days +
                  " 天 · " +
                  r.unit +
                  (metric === "BP" ? "（绿为收缩压，橙为舒张压）" : "");
                chartDates = r.points.map(i => time(i.measuredAt).slice(5,10));
                if (chartDates.every(x => x === chartDates[0])) chartDates = r.points.map(i => time(i.measuredAt).slice(11));
                chartData = [r.points.map((i) => Number(i.valueMain))];
                if (metric === "BP") chartData.push(r.points.map((i) => Number(i.valueAux)));
                r.points
                  .slice()
                  .reverse()
                  .forEach((i) =>
                    card(
                      i.valueMain + (i.valueAux ? "/" + i.valueAux : "") + " " + r.unit,
                      [time(i.measuredAt), i.abnormal ? "超出演示范围" : ""],
                      [],
                      !!i.abnormal,
                    ),
                  );
              } else view.empty = "该时段暂无读数";
            }
          }
          break;
        }
        case "care/visits":
        case "worker/visits":
        case "admin/visits": {
          if (worker && x && !o.task)
            form(
              "预约探访",
              [
                ["day", "日期", "date", date()],
                ["at", "时间", "time", "10:00"],
              ],
              "添加预约",
              (v) => refresh(post("/visits", { elderId: x, scheduledAt: v.day + "T" + v.at + ":00+08:00" })),
            );
          if (worker && !x) button("选择老人预约", "worker/elders");
          if (o.task) button("取消编辑", filter("task", null));
          if (o.task) {
            const t = o.task,
              url = "/visits/" + t.id;
            const fields = worker
              ? [
                  ["location", "地点（可选）"],
                  ["conclusion", "探访结论"],
                  ["abnormal", "是否报告异常", yes],
                ]
              : [
                  [
                    "op",
                    "决定",
                    [
                      { value: "reassign", label: "改派" },
                      { value: "cancel", label: "取消" },
                    ],
                  ],
                  [
                    "workerId",
                    "网格员（改派必选）",
                    options(
                      (await all("/links", { elderId: t.elderId }))
                        .filter((l) => l.kind === "WORKER" && l.status === "ACTIVE")
                        .map((l) => ({ ...l, id: l.userId })),
                    ),
                  ],
                  ["reason", "原因"],
                ];
            form(
              "探访任务 " + t.id,
              fields,
              "确认",
              async (v) => {
                await post(url + "/" + (worker ? "checkin" : v.op), { ...v, version: t.version });
                delete o.task;
                ok();
                await this.reload();
              },
              "确认更新任务？",
            );
          }
          const people = await all("/elders");
          for (const v of await list("/visits", { elderId: user ? eid : x }))
            card(
              label(v.status) + " · " + (people.find(p => p.id === v.elderId)?.fullName || "档案 " + v.elderId),
              [time(v.scheduledAt), v.conclusion, v.location, v.changeReason],
              [
                !user &&
                  ["PLANNED", "UNASSIGNED"].includes(v.status) &&
                  action(worker ? "签到" : "处理", filter("task", v)),
                v.alertId && action("查看异常", "alert/detail?id=" + v.alertId),
              ],
            );
          break;
        }
        case "admin/users": {
          button("查找账号", filter("create", false));
          button("创建人员", filter("create", true));
          if (o.create)
            form(
              "创建工作人员",
              [
                ["account", "账号"],
                ["nickname", "姓名"],
                ["mobile", "手机号"],
                ["role", "角色", choice("WORKER ADMIN")],
              ],
              "创建",
              async (v) => {
                const r = await post("/admin/users", v);
                await modal("临时密码，仅本次展示", r.temporaryPassword, false);
                await this.reload();
              },
              "核对授权角色后创建？",
            );
          else
            form("账号检索", [["keyword", "昵称或账号", "text", o.keyword || ""]], "查询", (v) =>
              filter("keyword", v.keyword || "")(),
            );
          for (const r of await list("/admin/users", { keyword: o.keyword }))
            card(
              r.nickname + " · " + label(r.role),
              [r.account, r.enabled ? "启用中" : "已停用"],
              [
                r.id !== uid &&
                  action(
                    r.enabled ? "停用" : "启用",
                    ask("确认变更账号状态？停用将撤销会话与派单权限。", () =>
                      put("/admin/users/" + r.id + "/status", {
                        enabled: r.enabled ? 0 : 1,
                        version: r.version,
                        reason: "平台账号管理",
                      }),
                    ),
                  ),
              ],
            );
          break;
        }
        case "admin/devices": {
          button("登记", filter("report", false));
          button("设备联调", filter("report", true));
          button("上报历史", "admin/events");
          if (!o.report) {
            form(
              "登记设备",
              [
                ["serial", "唯一编号"],
                ["name", "设备名称"],
                ["elderId", "绑定老人", options(await all("/elders"), "fullName")],
              ],
              "登记",
              async (v) => {
                const r = await post("/admin/devices", v);
                await modal("凭证仅本次展示", r.deviceKey, false);
                await this.reload();
              },
            );
          } else
            form(
              "凭证上报测试",
              [
                ["serial", "设备编号"],
                ["deviceKey", "设备密钥", "password"],
                ["eventType", "事件类型", choice("FALL ABNORMAL")],
              ],
              "真实上报接口",
              async (v) => {
                const r = await request(
                  "POST",
                  "/device/events",
                  { eventNo: id(), eventType: v.eventType, occurredAt: now() },
                  v,
                );
                this.setData({ "values.deviceKey": "" });
                go("alert/detail?id=" + r.alertId);
              },
              "将生成正式设备事件，确认继续？",
            );
          for (const r of await list("/admin/devices")) {
            const url = "/admin/devices/" + r.id;
            card(
              r.name + " · " + r.serial,
              ["档案 " + r.elderId, r.enabled ? "启用中" : "已停用"],
              [
                ...["FALL", "ABNORMAL"].map(
                  (k) =>
                    r.enabled &&
                    action("模拟" + label(k), async () => {
                      if (await modal("模拟事件", "生成演示告警？")) {
                        const a = await post(url + "/simulate", {
                          eventNo: id(),
                          eventType: k,
                          occurredAt: now(),
                        });
                        go("alert/detail?id=" + a.alertId);
                      }
                    }),
                ),
                action(
                  r.enabled ? "停用" : "启用",
                  ask("确认更改设备状态？", () =>
                    put(url + "/status", { enabled: r.enabled ? 0 : 1, version: r.version }),
                  ),
                ),
                action("轮换密钥", async () => {
                  if (await modal("轮换密钥", "旧密钥将失效")) {
                    const z = await post(url + "/rotate", { version: r.version });
                    await modal("新凭证仅本次展示", z.deviceKey, false);
                    await this.reload();
                  }
                }),
              ],
            );
          }
          break;
        }
        case "admin/events":
          for (const r of await list("/admin/device-events"))
            card(
              label(r.eventType) + " · " + (r.simulated ? "模拟" : "设备上报"),
              [r.eventNo, time(r.occurredAt)],
              [action("查看告警", "alert/detail?id=" + r.alertId)],
            );
          break;
        case "admin/audit":
          form("审计检索", [["action", "动作关键词", "text", o.action || ""]], "查询", (v) =>
            filter("action", v.action || "")(),
          );
          for (const r of await list("/admin/logs", { action: o.action }))
            card(r.action, [r.result + " · " + time(r.createdAt), "账号 " + (r.actorId || "访客"), r.traceId]);
          break;
        case "admin/settings": {
          const r = await get("/admin/rules"),
            s = r.settings,
            fields = [];
          ["L1", "L2", "L3"].forEach((k) =>
            fields.push(
              [k + "a", k + " 首接分钟", "digit", s[k].acceptMinutes],
              [k + "b", k + " 处置分钟", "digit", s[k].resolveMinutes],
            ),
          );
          const ranges = { bpMain: "收缩压", bpAux: "舒张压", temp: "体温", glucose: "血糖" };
          Object.keys(ranges).forEach((k) =>
            fields.push(
              [k + "a", ranges[k] + " 下限", "digit", s[k].min],
              [k + "b", ranges[k] + " 上限", "digit", s[k].max],
            ),
          );
          fields.push(["on", "健康异常触发演示告警", yes, +s.healthAlertEnabled], ["reason", "变更理由"]);
          form(
            "当前规则版本 " + r.revisionNo,
            fields,
            "发布新版本",
            (v) => {
              ["L1", "L2", "L3"].forEach((k) => {
                s[k] = { acceptMinutes: +v[k + "a"], resolveMinutes: +v[k + "b"] };
              });
              Object.keys(ranges).forEach((k) => {
                s[k] = { min: +v[k + "a"], max: +v[k + "b"] };
              });
              s.healthAlertEnabled = !!Number(v.on);
              return refresh(post("/admin/rules", { settings: s, revisionNo: r.revisionNo, reason: v.reason }));
            },
            "仅影响之后的告警，是否发布？",
          );
          break;
        }
        case "admin/stats": {
          const day = o.period !== "MONTH",
            start = new Date(Date.now() + 28800000),
            end = new Date(start);
          if (day) {
            start.setUTCDate(start.getUTCDate() - 6);
            end.setUTCDate(end.getUTCDate() + 1);
          } else {
            start.setUTCDate(1);
            end.setUTCDate(1);
            start.setUTCMonth(start.getUTCMonth() - 5);
            end.setUTCMonth(end.getUTCMonth() + 1);
          }
          const r = await get("/admin/stats", {
            granularity: day ? "DAY" : "MONTH",
            from: start.toISOString().slice(0, 10),
            to: end.toISOString().slice(0, 10),
            includeSimulated: o.sim !== false,
          });
          view.intro = time(r.asOf) + (o.sim === false ? " · 已排除模拟" : " · 含模拟");
          button("近七日", filter("period", "DAY"));
          button("近六月", filter("period", "MONTH"));
          button(o.sim === false ? "包含模拟" : "排除模拟", filter("sim", o.sim === false));
          const metrics = {
            total: "告警数",
            handledRate: "处置率",
            lateRate: "超时率",
            abnormalRate: "健康异常率",
          };
          Object.keys(metrics).forEach((k) => button(metrics[k], filter("metric", k)));
          const metric = o.metric || "total";
          view.chart = metrics[metric] + (metric === "total" ? "（单）" : "（%）");
          chartDates = r.buckets.map(z => day ? z.period.slice(5) : z.period.slice(2, 7));
          chartData = [r.buckets.map((z) => z[metric] || 0)];
          bar = true;
          const rate = (n, v, d) => (n == null ? "—" : n + "%（" + v + "/" + d + "）");
          r.buckets
            .slice()
            .reverse()
            .forEach((z) => {
              const from = new Date(z.period + "T00:00:00+08:00"),
                to = new Date(from);
              if (day) to.setUTCDate(to.getUTCDate() + 1);
              else {
                to.setTime(Date.parse(z.period + "T00:00:00Z"));
                to.setUTCMonth(to.getUTCMonth() + 1);
                to.setTime(+to - 28800000);
              }
              card(
                z.period + " · " + z.total + " 单",
                [
                  "误报 " + z.falseAlarms + " 单",
                  "处置率 " + rate(z.handledRate, z.handled, z.valid),
                  "超时率 " + rate(z.lateRate, z.late, z.valid),
                  "健康异常率 " + rate(z.abnormalRate, z.abnormal, z.samples),
                ],
                [
                  action(
                    "告警明细",
                    "admin/alerts?from=" +
                      from.toISOString() +
                      "&to=" +
                      to.toISOString() +
                      "&sim=" +
                      (o.sim !== false),
                  ),
                ],
              );
            });
          break;
        }
        default:
          throw Error("页面不存在");
      }
      // 核对资料、告警结果后再填写审核或反馈，避免未看到内容就直接提交。
      if (["alert/detail", "admin/reviews"].includes(path) && x && view.fields.length) {
        view.context = view.cards.splice(0, path === "admin/reviews" ? view.cards.length : 1);
      } else view.context = [];
      this.setData(view, () => {
        if (chartData) plot(this, chartData, bar, chartDates);
      });
    },
  };
}
module.exports = { page };
