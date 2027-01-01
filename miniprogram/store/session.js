const state = { token: wx.getStorageSync("session") || "", me: null, elder: null };
function clear() {
  state.token = "";
  state.me = null;
  state.elder = null;
  wx.removeStorageSync("session");
}
function save(me) {
  if (me.token) {
    state.token = me.token;
    wx.setStorageSync("session", me.token);
    delete me.token;
  }
  state.me = me;
}
module.exports = { state, save, clear };
